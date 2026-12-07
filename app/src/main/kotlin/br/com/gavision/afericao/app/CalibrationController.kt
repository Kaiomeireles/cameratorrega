package br.com.gavision.afericao.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import br.com.gavision.afericao.calibration.BoardSpec
import br.com.gavision.afericao.calibration.CalibrationAssessor
import br.com.gavision.afericao.calibration.CalibrationFile
import br.com.gavision.afericao.calibration.CalibrationOutcome
import br.com.gavision.afericao.calibration.CalibrationStatus
import br.com.gavision.afericao.calibration.IntrinsicCalibrator
import br.com.gavision.afericao.calibration.SelectorState
import br.com.gavision.afericao.calibration.TargetView
import br.com.gavision.afericao.calibration.ViewVerdict
import br.com.gavision.afericao.core.Vec2
import br.com.gavision.afericao.diagnostics.CalibrationDiagnostics
import br.com.gavision.afericao.diagnostics.DiagLine
import br.com.gavision.afericao.diagnostics.Validity
import br.com.gavision.afericao.vision.ChessboardDetector
import java.io.File
import java.time.LocalDateTime
import kotlin.math.hypot

/** Vistas pedidas. Zhang precisa de 3, mas ruido e distorcao pedem muito mais. */
const val TARGET_VIEWS = 15

/** Resultado de um calculo: linhas para a tela e o arquivo (so existe se o calculo convergiu). */
class CalibrationResult(val lines: List<DiagLine>, val status: CalibrationStatus?, val problems: List<String>, val saved: Boolean)

/** Corners da ultima deteccao, para a sobreposicao: na orientacao em que o detector os viu. */
class LiveDetection(val corners: List<Vec2>, val spec: BoardSpec)

/**
 * Coleta vistas do tabuleiro a partir dos quadros do motor, calcula a calibracao e a grava.
 * Roda a deteccao fora da thread de UI e a ~3 Hz: precisa de tabuleiro PARADO de qualquer forma.
 */
class CalibrationController(private val engine: DebugEngine, private val context: Context) {
    var spec by mutableStateOf(BoardSpec())
        private set
    var message by mutableStateOf("Mostre o tabuleiro a camera")
        private set
    var count by mutableStateOf(0)
        private set
    var covered by mutableStateOf(0)
        private set
    var live by mutableStateOf<LiveDetection?>(null)
        private set
    var result by mutableStateOf<CalibrationResult?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var selfTest by mutableStateOf<String?>(null)
        private set
    var imageW by mutableStateOf(0)
        private set
    var imageH by mutableStateOf(0)
        private set

    private var selector: SelectorState? = null
    private var detector = ChessboardDetector(spec)
    private val file get() = File(context.filesDir, FILE_NAME)

    fun changeSpec(new: BoardSpec) {
        spec = new
        detector = ChessboardDetector(new)
        restart()
    }

    fun restart() {
        selector = null
        count = 0
        covered = 0
        live = null
        result = null
        message = "Mostre o tabuleiro a camera"
    }

    /** Uma rodada da malha de coleta. Chamada em Dispatchers.Default. */
    fun step() {
        val bmp = engine.state.value?.bitmap ?: return
        if (result != null || busy) return
        if (selector == null || imageW != bmp.width || imageH != bmp.height) {
            imageW = bmp.width
            imageH = bmp.height
            selector = SelectorState(spec, bmp.width, bmp.height)
            count = 0
        }
        val sel = selector ?: return
        val det = detector.detect(bmp)
        live = det?.let { LiveDetection(it.corners, it.spec) }
        val verdict = sel.offer(det?.corners, det?.spec ?: spec)
        count = sel.count
        covered = CalibrationAssessor.coveredCells(sel.views.map { it.corners }, bmp.width, bmp.height)
        message = if (count >= TARGET_VIEWS && verdict != ViewVerdict.ACCEPTED) "Pronto: calcule a calibracao" else verdict.message
    }

    fun calibrate() {
        val sel = selector ?: return
        if (sel.count < MIN_TO_CALIBRATE) return
        busy = true
        val views = sel.views
        val out = IntrinsicCalibrator(imageW, imageH).calibrate(views.map { TargetView(it.spec.targetPoints(), it.corners) })
        result =
            when (out) {
                is CalibrationOutcome.Failure -> CalibrationResult(emptyList(), null, listOf(out.reason), false)
                is CalibrationOutcome.Success -> finish(out, views.map { it.corners })
            }
        busy = false
    }

    private fun finish(
        out: CalibrationOutcome.Success,
        corners: List<List<Vec2>>,
    ): CalibrationResult {
        val a = CalibrationAssessor.assess(out.intrinsics, corners)
        val f =
            CalibrationFile(
                out.intrinsics,
                engine.controls.value.mountQuarterTurns,
                spec,
                corners.size,
                a.status,
                LocalDateTime.now().withNano(0).toString(),
                android.os.Build.MODEL,
            )
        // So grava calibracao que passou nos criterios: uma ruim nunca substitui uma boa em silencio.
        val save = a.status == CalibrationStatus.CONSISTENT
        if (save) {
            file.writeText(f.toJson())
            engine.loadCalibration()
        }
        val lines =
            CalibrationDiagnostics.lines(out.intrinsics, imageW, imageH, a.status) +
                DiagLine("Vistas usadas", "${corners.size}", Validity.VALIDATED) +
                DiagLine("Cobertura da imagem", "${a.coveredCells} de 9 regioes", Validity.VALIDATED)
        return CalibrationResult(lines, a.status, a.problems, save)
    }

    /**
     * Autoteste do detector: desenha um tabuleiro sintetico em perspectiva, detecta e compara com a posicao
     * conhecida de cada canto. Prova que OpenCV, ordem dos cantos e orientacao estao certos neste aparelho.
     */
    fun runSelfTest() {
        val s = 60f
        val src = Bitmap.createBitmap(((spec.cols + 2) * s).toInt(), ((spec.rows + 2) * s).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(src)
        c.drawColor(Color.WHITE)
        val paint = Paint().apply { color = Color.BLACK }
        for (j in 0..spec.rows) {
            for (i in 0..spec.cols) {
                if ((i + j) % 2 == 0) c.drawRect(s + i * s, s + j * s, s + (i + 1) * s, s + (j + 1) * s, paint)
            }
        }
        val w = 960
        val h = 1280
        val scene = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val sc = Canvas(scene)
        sc.drawColor(Color.rgb(150, 150, 150))
        val m = Matrix()
        val srcPts = floatArrayOf(0f, 0f, src.width.toFloat(), 0f, src.width.toFloat(), src.height.toFloat(), 0f, src.height.toFloat())
        val dstPts = floatArrayOf(110f, 330f, 840f, 290f, 880f, 900f, 90f, 840f)
        m.setPolyToPoly(srcPts, 0, dstPts, 0, 4)
        sc.drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
        val expected =
            (0 until spec.rows).flatMap { j -> (0 until spec.cols).map { i -> floatArrayOf(s + (i + 1) * s, s + (j + 1) * s) } }
        val flat = FloatArray(expected.size * 2) { expected[it / 2][it % 2] }
        m.mapPoints(flat)
        val det = detector.detect(scene)
        selfTest =
            if (det == null) {
                "AUTOTESTE FALHOU: tabuleiro sintetico nao detectado"
            } else {
                // a ordem dos cantos pode vir girada 180 graus; vale a melhor das duas
                fun err(rev: Boolean): Double {
                    val d = if (rev) det.corners.reversed() else det.corners
                    return d.indices.sumOf { hypot(d[it].x - flat[2 * it], d[it].y - flat[2 * it + 1]) } / d.size
                }
                val e = minOf(err(false), err(true))
                val ok = e < SELFTEST_MAX_ERR_PX && det.spec == spec
                "AUTOTESTE ${if (ok) "OK" else "FALHOU"}: ${det.corners.size} cantos, erro medio %.2f px, grade ${det.spec.cols}x${det.spec.rows}".format(e)
            }
    }

    private companion object {
        const val FILE_NAME = "calibration.json"
        const val MIN_TO_CALIBRATE = 8
        const val SELFTEST_MAX_ERR_PX = 1.0
    }
}
