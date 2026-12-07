package br.com.gavision.afericao.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.os.SystemClock
import android.util.Range
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import br.com.gavision.afericao.calibration.CalibrationFile
import br.com.gavision.afericao.core.Vec2
import br.com.gavision.afericao.diagnostics.Availability
import br.com.gavision.afericao.diagnostics.BlinkDetector
import br.com.gavision.afericao.diagnostics.CalibrationDiagnostics
import br.com.gavision.afericao.diagnostics.CameraDiagnostics
import br.com.gavision.afericao.diagnostics.Counter
import br.com.gavision.afericao.diagnostics.DebugSettings
import br.com.gavision.afericao.diagnostics.DiagLine
import br.com.gavision.afericao.diagnostics.GazeEstimate
import br.com.gavision.afericao.diagnostics.GazeEstimator
import br.com.gavision.afericao.diagnostics.HeadPoseEstimator
import br.com.gavision.afericao.diagnostics.Layer
import br.com.gavision.afericao.diagnostics.MeasurementDiagnostics
import br.com.gavision.afericao.diagnostics.PerformanceMonitor
import br.com.gavision.afericao.diagnostics.PerformanceSnapshot
import br.com.gavision.afericao.diagnostics.Size
import br.com.gavision.afericao.diagnostics.Stage
import br.com.gavision.afericao.diagnostics.TrackingDiagnostics
import br.com.gavision.afericao.diagnostics.TrackingStatus
import br.com.gavision.afericao.diagnostics.Validity
import br.com.gavision.afericao.tracking.FaceMesh
import br.com.gavision.afericao.tracking.FaceObservation
import br.com.gavision.afericao.tracking.GrayPatch
import br.com.gavision.afericao.tracking.HeadPose
import br.com.gavision.afericao.tracking.LandmarkStabilizer
import br.com.gavision.afericao.tracking.PoseObservation
import br.com.gavision.afericao.tracking.PupilRefiner
import br.com.gavision.afericao.vision.Backend
import br.com.gavision.afericao.vision.BodyTracker
import br.com.gavision.afericao.vision.FaceTracker
import br.com.gavision.afericao.vision.ImageMetrics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

/** Controles de desenvolvimento alteraveis em tempo de execucao. */
data class Controls(
    val targetSize: Size = Size(1280, 720),
    val fps: Int? = null,
    val backend: Backend = Backend.CPU,
    val mountQuarterTurns: Int = 1,
    val frozen: Boolean = false,
)

/** Pupila refinada pelo algoritmo proprio, em px da imagem processada, ao lado do ponto do MediaPipe. */
data class RefinedPupil(val mediapipe: Vec2, val refined: Vec2?, val confidence: Double?)

/** Tudo que um quadro produziu. Imutavel; a UI so le. */
class DebugState(
    val bitmap: Bitmap,
    val face: FaceObservation?,
    val pose: PoseObservation?,
    val head: HeadPose?,
    val gaze: GazeEstimate?,
    val eyesClosed: Boolean,
    val blinkCount: Int,
    val pupils: List<RefinedPupil>,
    val stabilizedPupils: List<Vec2>,
    val perf: PerformanceSnapshot,
    val tracking: TrackingStatus,
    val camera: CameraDiagnostics,
    val system: SystemStatus,
    val measurementLines: List<DiagLine>,
    val calibrationLines: List<DiagLine>,
    val timeSeconds: Double,
)

/** Estado do hardware da camera lido do Camera2. Campos ausentes = indisponivel. */
private class CameraCaps(
    val name: String,
    val sizes: List<Size>,
    val fpsRanges: List<Range<Int>>,
    val afModes: String?,
    val awbLock: Boolean?,
    val sensorOrientation: Int?,
    val level: String?,
    val fovText: String?,
)

@SuppressLint("UnsafeOptInUsageWarning")
@OptIn(ExperimentalCamera2Interop::class)
class DebugEngine(private val context: Context, private val owner: LifecycleOwner) {
    val settings = MutableStateFlow(DebugSettings())
    val controls = MutableStateFlow(Controls())
    private val _state = MutableStateFlow<DebugState?>(null)
    val state: StateFlow<DebugState?> = _state
    val perf = PerformanceMonitor()
    val log = ErrorLog()
    val probe = SystemProbe(context)
    val modelInfo = MutableStateFlow<List<String>>(emptyList())

    /** Calibracao gravada pelo modo Calibration; null = nenhuma (ou arquivo invalido). */
    val calibration = MutableStateFlow<CalibrationFile?>(null)

    fun loadCalibration() {
        val f = java.io.File(context.filesDir, "calibration.json")
        calibration.value = if (f.exists()) CalibrationFile.fromJson(f.readText()) else null
    }

    private val executor = Executors.newSingleThreadExecutor { Thread(it, "debug-vision-analysis") }
    private val tracking = TrackingDiagnostics()
    private val head = HeadPoseEstimator()
    private var gaze = GazeEstimator(cameraFacesUser = true)
    private var blink = BlinkDetector()
    private val stabilizer = LandmarkStabilizer()
    private val imageMetrics by lazy { ImageMetrics() }
    private val measurement = MeasurementDiagnostics { null }

    private var face: FaceTracker? = null
    private var body: BodyTracker? = null
    private var provider: ProcessCameraProvider? = null
    private var caps: CameraCaps? = null
    private val lastCapture = AtomicReference<TotalCaptureResult?>(null)
    private var systemStatus = SystemStatus(Availability.Unavailable("coletando"), 0.0, 0.0, Availability.Unavailable("coletando"), Availability.Unavailable("-"))
    private var lastSystemAt = 0L
    private var frameCount = 0L
    private var sharpness: Availability<Double> = Availability.Unavailable("coletando")
    private var luma: Availability<Double> = Availability.Unavailable("coletando")
    private var lastPerf: PerformanceSnapshot = perf.snapshot()
    private var lastPerfAt = 0L
    val availableSizes = MutableStateFlow<List<Size>>(emptyList())
    val availableFps = MutableStateFlow<List<Int>>(emptyList())
    val usbCameras = MutableStateFlow<List<String>>(emptyList())

    fun start() {
        loadCalibration()
        usbCameras.value = probe.usbCameras()
        restartModels()
        bindCamera()
    }

    fun update(block: (Controls) -> Controls) {
        val old = controls.value
        controls.value = block(old)
        val new = controls.value
        if (new.backend != old.backend) restartModels()
        if (new.targetSize != old.targetSize || new.fps != old.fps) bindCamera()
    }

    fun toggle(layer: Layer) {
        settings.value = settings.value.toggled(layer)
    }

    fun restartModels() {
        executor.execute {
            runCatching {
                face?.close()
                body?.close()
            }
            face = null
            body = null
            val backend = controls.value.backend
            face =
                runCatching { FaceTracker(context, FACE_MODEL, backend) }.getOrElse {
                    log.error("FaceTracker($backend) falhou: ${it.message}")
                    if (backend == Backend.GPU) fallbackCpu() else null
                }
            body =
                runCatching { BodyTracker(context, POSE_MODEL, backend) }.getOrElse {
                    log.error("BodyTracker($backend) falhou: ${it.message}")
                    if (backend == Backend.GPU) runCatching { BodyTracker(context, POSE_MODEL, Backend.CPU) }.getOrNull() else null
                }
            modelInfo.value =
                listOf(FACE_MODEL, POSE_MODEL).map { name ->
                    val size = runCatching { context.assets.openFd(name).use { it.length } }.getOrNull()
                    "$name (${size?.let { "%.2f MB".format(it / MB) } ?: "?"}) backend=${face?.activeBackend ?: "indisponivel"}"
                }
            tracking.reset()
            stabilizer.reset()
            log.info("modelos (re)iniciados: ${modelInfo.value}")
        }
    }

    private fun fallbackCpu(): FaceTracker? {
        log.warn("GPU indisponivel: usando CPU")
        return runCatching { FaceTracker(context, FACE_MODEL, Backend.CPU) }.getOrNull()
    }

    fun resetTracking() {
        tracking.reset()
        stabilizer.reset()
        blink = BlinkDetector()
        perf.reset()
        log.info("rastreamento e telemetria reiniciados")
    }

    fun bindCamera() {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val p = future.get()
            provider = p
            p.unbindAll()
            val infos = p.availableCameraInfos
            val facing =
                listOf(CameraSelector.LENS_FACING_EXTERNAL, CameraSelector.LENS_FACING_FRONT, CameraSelector.LENS_FACING_BACK)
                    .firstOrNull { f -> infos.any { it.lensFacing == f } }
            if (facing == null) {
                log.error("nenhuma camera disponivel")
                return@addListener
            }
            val selector = CameraSelector.Builder().requireLensFacing(facing).build()
            val c = controls.value
            val builder =
                ImageAnalysis.Builder()
                    .setResolutionSelector(
                        ResolutionSelector.Builder()
                            .setResolutionStrategy(
                                ResolutionStrategy(android.util.Size(c.targetSize.width, c.targetSize.height), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                            ).build(),
                    )
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            val ext = Camera2Interop.Extender(builder)
            ext.setSessionCaptureCallback(
                object : CameraCaptureSession.CaptureCallback() {
                    override fun onCaptureCompleted(
                        session: CameraCaptureSession,
                        request: CaptureRequest,
                        result: TotalCaptureResult,
                    ) {
                        perf.tick(Counter.CAPTURE)
                        lastCapture.set(result)
                    }
                },
            )
            c.fps?.let { ext.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(it, it)) }
            val analysis = builder.build()
            analysis.setAnalyzer(executor, ::analyze)
            val camera = p.bindToLifecycle(owner, selector, analysis)
            caps = readCaps(Camera2CameraInfo.from(camera.cameraInfo), facing)
            availableSizes.value = caps?.sizes.orEmpty()
            availableFps.value = caps?.fpsRanges?.filter { it.lower == it.upper }?.map { it.upper }?.distinct()?.sorted().orEmpty()
            log.info("camera ligada: ${caps?.name} alvo=${c.targetSize} fps=${c.fps ?: "auto"}")
        }, ContextCompat.getMainExecutor(context))
    }

    private fun readCaps(
        info: Camera2CameraInfo,
        facing: Int,
    ): CameraCaps {
        fun <T> ch(key: CameraCharacteristics.Key<T>): T? = runCatching { info.getCameraCharacteristic(key) }.getOrNull()
        val sizes =
            ch(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                ?.getOutputSizes(android.graphics.ImageFormat.YUV_420_888)?.map { Size(it.width, it.height) }?.sortedByDescending { it.width * it.height }
                .orEmpty()
        val sensor = ch(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val focal = ch(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
        val fov =
            if (sensor != null && focal != null && focal > 0) {
                "%.1f graus (calculado: sensor %.2f mm, f %.2f mm)".format(Math.toDegrees(2 * kotlin.math.atan(sensor.width / (2.0 * focal))), sensor.width, focal)
            } else {
                null
            }
        return CameraCaps(
            name = "${when (facing) {
                CameraSelector.LENS_FACING_EXTERNAL -> "externa/USB"
                CameraSelector.LENS_FACING_FRONT -> "frontal"
                else -> "traseira"
            }} id=${info.cameraId}",
            sizes = sizes,
            fpsRanges = ch(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)?.toList().orEmpty(),
            afModes = ch(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)?.joinToString(",") { afName(it) },
            awbLock = ch(CameraCharacteristics.CONTROL_AWB_LOCK_AVAILABLE),
            sensorOrientation = ch(CameraCharacteristics.SENSOR_ORIENTATION),
            level = ch(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)?.let { hwLevel(it) },
            fovText = fov,
        )
    }

    private fun afName(m: Int) =
        when (m) {
            0 -> "OFF"
            1 -> "AUTO"
            2 -> "MACRO"
            3 -> "CONTINUOUS_VIDEO"
            4 -> "CONTINUOUS_PICTURE"
            5 -> "EDOF"
            else -> "$m"
        }

    private fun hwLevel(l: Int) =
        when (l) {
            0 -> "LIMITED"
            1 -> "FULL"
            2 -> "LEGACY"
            3 -> "LEVEL_3"
            4 -> "EXTERNAL"
            else -> "$l"
        }

    private fun analyze(image: ImageProxy) {
        val tStart = SystemClock.elapsedRealtimeNanos()
        val sensorTs = image.imageInfo.timestamp
        perf.tick(Counter.DELIVERED)
        val raw =
            try {
                perf.time(Stage.CONVERT) { image.toBitmap() }
            } catch (e: Exception) {
                log.error("toBitmap falhou: ${e.message}")
                perf.dropFrame()
                return
            } finally {
                image.close()
            }
        val ctl = controls.value
        val bmp = rotate(raw, ctl.mountQuarterTurns)
        val now = SystemClock.elapsedRealtimeNanos() / NANOS
        val cfg = settings.value

        val faceObs = perf.time(Stage.FACE_INFERENCE) { runCatching { face?.detect(bmp) }.onFailure { log.error("face: ${it.message}") }.getOrNull() }
        val poseObs =
            if (cfg.isOn(Layer.BODY_SKELETON)) {
                perf.time(Stage.POSE_INFERENCE) { runCatching { body?.detect(bmp) }.onFailure { log.error("pose: ${it.message}") }.getOrNull() }
            } else {
                null
            }
        perf.tick(Counter.MEDIAPIPE)
        tracking.observe(if (faceObs != null) 1 else 0, faceObs?.landmarks?.size ?: 0, now)

        val headPose = faceObs?.transform?.let { head.estimate(it) }
        var gazeEst: GazeEstimate? = null
        var pupils = emptyList<RefinedPupil>()
        var stabilized = emptyList<Vec2>()
        perf.time(Stage.EYE_PROCESSING) {
            if (faceObs != null) {
                gazeEst = gaze.estimate(faceObs, headPose)
                gazeEst?.let { blink.update(it.openness.mean, now) }
                pupils = refinePupils(bmp, faceObs)
                val ids = listOf(FaceMesh.IRIS_CENTER_A, FaceMesh.IRIS_CENTER_B)
                stabilized = ids.mapNotNull { id -> stabilizer.update(id, faceObs.pixel(id), now)?.position }
                ids.forEach { tracking.point("iris$it", faceObs.pixel(it)) }
            } else {
                listOf(FaceMesh.IRIS_CENTER_A, FaceMesh.IRIS_CENTER_B).forEach {
                    stabilizer.update(it, null, now)
                    tracking.point("iris$it", null)
                }
            }
        }
        frameCount++
        if (frameCount % METRIC_EVERY == 0L) {
            perf.time(Stage.OPENCV) {
                imageMetrics.measure(bmp)?.let {
                    sharpness = Availability.Available(it.sharpness)
                    luma = Availability.Available(it.meanLuma)
                    perf.tick(Counter.OPENCV)
                } ?: run {
                    sharpness = Availability.Unavailable("OpenCV nao carregou")
                    luma = sharpness
                }
            }
        }
        val mLines = perf.time(Stage.MEASUREMENT) { measurement.lines(faceObs, tracking.stability("iris${FaceMesh.IRIS_CENTER_A}")) }
        perf.tick(Counter.PROCESSING)
        perf.record(Stage.PIPELINE, (SystemClock.elapsedRealtimeNanos() - tStart) / MILLI)
        val lat = (SystemClock.elapsedRealtimeNanos() - sensorTs) / MILLI
        if (lat in 0.0..MAX_LATENCY_MS) perf.record(Stage.TOTAL_LATENCY, lat)

        val wall = SystemClock.elapsedRealtime()
        if (wall - lastSystemAt > SYSTEM_EVERY_MS) {
            systemStatus = probe.read()
            lastSystemAt = wall
        }
        if (wall - lastPerfAt > PERF_EVERY_MS) {
            lastPerf = perf.snapshot()
            lastPerfAt = wall
        }
        _state.value =
            DebugState(
                bmp, faceObs, poseObs, headPose, gazeEst, blink.eyesClosed, blink.blinkCount, pupils, stabilized,
                lastPerf, tracking.status(now), cameraDiagnostics(bmp, ctl), systemStatus, mLines,
                calibrationLinesFor(bmp, ctl), now,
            )
    }

    private fun calibrationLinesFor(
        bmp: Bitmap,
        ctl: Controls,
    ): List<DiagLine> {
        val f = calibration.value ?: return CalibrationDiagnostics.lines(null, bmp.width, bmp.height)
        if (f.quarterTurns != ctl.mountQuarterTurns) {
            return listOf(
                DiagLine(
                    "Calibracao",
                    "rotacao diferente",
                    Validity.UNAVAILABLE,
                    "calibrada com ${f.quarterTurns * QUARTER_DEG} graus, em uso ${ctl.mountQuarterTurns * QUARTER_DEG}: recalibrar",
                ),
            )
        }
        return CalibrationDiagnostics.lines(f.intrinsics, bmp.width, bmp.height, f.status)
    }

    private fun refinePupils(
        bmp: Bitmap,
        f: FaceObservation,
    ): List<RefinedPupil> =
        listOf(FaceMesh.IRIS_CENTER_A, FaceMesh.IRIS_CENTER_B).map { id ->
            val p = f.pixel(id)
            val half = PATCH_HALF
            val x0 = (p.x.toInt() - half).coerceIn(0, bmp.width - 2 * half)
            val y0 = (p.y.toInt() - half).coerceIn(0, bmp.height - 2 * half)
            if (bmp.width < 2 * half || bmp.height < 2 * half) return@map RefinedPupil(p, null, null)
            val px = IntArray(4 * half * half)
            bmp.getPixels(px, 0, 2 * half, x0, y0, 2 * half, 2 * half)
            val gray = IntArray(px.size) { i -> ((px[i] shr 16 and 0xFF) * 299 + (px[i] shr 8 and 0xFF) * 587 + (px[i] and 0xFF) * 114) / 1000 }
            val est = PupilRefiner.refine(GrayPatch(2 * half, 2 * half, gray), Vec2(p.x - x0, p.y - y0), SEARCH_RADIUS)
            RefinedPupil(p, est?.let { Vec2(it.center.x + x0, it.center.y + y0) }, est?.confidence)
        }

    private fun rotate(
        src: Bitmap,
        quarterTurns: Int,
    ): Bitmap {
        if (quarterTurns % 4 == 0) return src
        val m = Matrix().apply { postRotate(90f * quarterTurns) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, false)
    }

    private fun cameraDiagnostics(
        bmp: Bitmap,
        c: Controls,
    ): CameraDiagnostics {
        val cp = caps
        val cap = lastCapture.get()

        fun <T> res(key: CaptureResult.Key<T>): T? = cap?.get(key)
        val snap = lastPerf
        val usb = usbCameras.value
        val exposure = res(CaptureResult.SENSOR_EXPOSURE_TIME)?.let { "%.2f ms".format(it / 1e6) }
        val iso = res(CaptureResult.SENSOR_SENSITIVITY)
        val awb = res(CaptureResult.CONTROL_AWB_MODE)
        val af = res(CaptureResult.CONTROL_AF_STATE)

        fun <T> opt(
            v: T?,
            why: String,
        ): Availability<T> = if (v != null) Availability.Available(v) else Availability.Unavailable(why)
        return CameraDiagnostics(
            name = opt(cp?.name, "camera nao ligada"),
            connection = if (usb.isNotEmpty()) Availability.Available("USB UVC: ${usb.joinToString()}") else Availability.Available("camera do sistema (sem dispositivo USB de video detectado)"),
            nativeResolutions = opt(cp?.sizes?.takeIf { it.isNotEmpty() }, "Camera2 nao informou"),
            captureResolution = Availability.Available(Size(bmp.width, bmp.height)),
            processingResolution = Availability.Available(Size(bmp.width, bmp.height)),
            displayResolution = Availability.Unavailable("definida pela tela (ver canvas)"),
            configuredFps = c.fps?.let { Availability.Available(it.toDouble()) } ?: Availability.Unavailable("automatico (sem faixa fixa pedida)"),
            measuredCaptureFps = snap.fps.getValue(Counter.CAPTURE).takeIf { it > 0 }?.let { Availability.Available(it) } ?: Availability.Unavailable("sem callbacks de captura"),
            format = Availability.Available("RGBA_8888 (convertido do YUV_420_888 pelo CameraX)"),
            autofocus = opt(af?.let { "estado=${afState(it)}; modos=${cp?.afModes}" } ?: cp?.afModes?.let { "modos=$it (sem estado no resultado)" }, "Camera2 nao informou"),
            exposure = opt(exposure, "SENSOR_EXPOSURE_TIME ausente no resultado"),
            whiteBalance = opt(awb?.let { "modo=$it; lock disponivel=${cp?.awbLock}" }, "CONTROL_AWB_MODE ausente"),
            gain = opt(iso?.let { "ISO $it" }, "SENSOR_SENSITIVITY ausente"),
            orientation = opt(cp?.sensorOrientation?.let { "sensor=$it graus; nivel HW=${cp.level}; FOV=${cp.fovText ?: "indisponivel"}" }, "Camera2 nao informou"),
            appliedRotationDeg = Availability.Available(c.mountQuarterTurns * 90),
            digitalZoom = Availability.Available(1.0),
            cropArea = Availability.Available("0,0 ${bmp.width}x${bmp.height} (sem recorte na captura; recorte so na visualizacao)"),
            sharpness = sharpness,
            ambientLuma = luma,
            calibration = Availability.Unavailable("sem calibracao"),
        )
    }

    private fun afState(s: Int) =
        when (s) {
            0 -> "INACTIVE"
            1 -> "PASSIVE_SCAN"
            2 -> "PASSIVE_FOCUSED"
            3 -> "ACTIVE_SCAN"
            4 -> "FOCUSED_LOCKED"
            5 -> "NOT_FOCUSED_LOCKED"
            6 -> "PASSIVE_UNFOCUSED"
            else -> "$s"
        }

    fun shutdown() {
        provider?.unbindAll()
        executor.execute {
            runCatching {
                face?.close()
                body?.close()
            }
        }
    }

    private companion object {
        const val QUARTER_DEG = 90
        const val FACE_MODEL = "face_landmarker.task"
        const val POSE_MODEL = "pose_landmarker_full.task"
        const val NANOS = 1e9
        const val MILLI = 1e6
        const val MB = 1024.0 * 1024.0
        const val METRIC_EVERY = 5L
        const val SYSTEM_EVERY_MS = 1000L
        const val PERF_EVERY_MS = 250L
        const val MAX_LATENCY_MS = 5000.0
        const val PATCH_HALF = 40
        const val SEARCH_RADIUS = 14
    }
}
