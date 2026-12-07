package br.com.gavision.afericao.testing

import br.com.gavision.afericao.calibration.CameraIntrinsics
import br.com.gavision.afericao.calibration.Mat3
import br.com.gavision.afericao.calibration.PlanePose
import br.com.gavision.afericao.core.MeasurementKind
import br.com.gavision.afericao.core.RejectionReason
import br.com.gavision.afericao.core.Vec3
import br.com.gavision.afericao.measurement.CaptureAggregator
import br.com.gavision.afericao.measurement.CaptureConditions
import br.com.gavision.afericao.measurement.FrontalMeasurementEngine
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Verificacao do motor com cenas sinteticas. NAO e validacao de precisao fisica. */
class MeasurementEngineTest {
    private val k4k = CameraIntrinsics(3840, 2160, 2900.0, 2900.0, 1920.0, 1080.0, -0.05, 0.01, rmsReprojectionPx = 0.3)
    private val identity = Mat3(doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0))
    private val plane = PlanePose(identity, Vec3(0.0, 0.0, 500.0))
    private val scene = SyntheticScene(k4k, plane)

    private fun conditions(
        yaw: Double = 0.0,
        jitter: Double = 0.3,
        depth: Double = 500.0,
    ) = CaptureConditions(
        planeDepthMm = depth,
        yawDeg = yaw,
        pitchDeg = 0.0,
        rollDeg = 0.0,
        jitterPx = jitter,
        detectionConfidence = 0.9,
        referenceVisible = true,
        pupilPlaneOffsetMm = 12.0,
        pupilPlaneOffsetSigmaMm = 1.5,
    )

    private fun engine(k: CameraIntrinsics = k4k) = FrontalMeasurementEngine(k, plane)

    @Test
    fun noiseFreeFrontalSceneRecoversGroundTruth() {
        val r = engine().measure(scene.render(0.0, 0.0, Random(1)), conditions())

        fun v(k: MeasurementKind) = r.first { it.kind == k }
        assertEquals(64.0, v(MeasurementKind.PD_BINOCULAR).value, 0.02)
        assertEquals(32.0, v(MeasurementKind.PD_MONO_RIGHT).value, 0.02)
        assertEquals(52.0 * 2 + 18.0, v(MeasurementKind.FRAME_WIDTH).value, 0.1)
        assertEquals(18.0, v(MeasurementKind.BRIDGE).value, 0.1)
        assertEquals(40.0, v(MeasurementKind.FRAME_HEIGHT).value, 0.05)
        assertTrue(v(MeasurementKind.PD_BINOCULAR).validated)
    }

    @Test
    fun profileMeasuresAreRejectedNotEstimatedFromFrontalCapture() {
        val r = engine().measure(scene.render(0.0, 0.0, Random(1)), conditions())
        for (k in listOf(
            MeasurementKind.VERTEX_DISTANCE,
            MeasurementKind.PANTOSCOPIC_ANGLE,
            MeasurementKind.FRAME_WRAP_ANGLE,
        )) {
            val m = r.first { it.kind == k }
            assertTrue(!m.validated)
            assertTrue(RejectionReason.VIEW_NOT_AVAILABLE in m.rejections)
        }
    }

    @Test
    fun gateRejectsBadCaptureConditions() {
        val e = engine()
        val px = scene.render(0.0, 0.0, Random(1))

        fun pd(c: CaptureConditions) = e.measure(px, c).first { it.kind == MeasurementKind.PD_BINOCULAR }
        assertTrue(RejectionReason.HEAD_YAW in pd(conditions(yaw = 9.0)).rejections)
        assertTrue(RejectionReason.UNSTABLE in pd(conditions(jitter = 2.0)).rejections)
        assertTrue(RejectionReason.DISTANCE_OUT_OF_RANGE in pd(conditions(depth = 900.0)).rejections)
        assertTrue(RejectionReason.REFERENCE_NOT_VISIBLE in pd(conditions().copy(referenceVisible = false)).rejections)
        val uncalibrated = FrontalMeasurementEngine(k4k.copy(rmsReprojectionPx = Double.NaN), plane)
        val m = uncalibrated.measure(px, conditions()).first { it.kind == MeasurementKind.PD_BINOCULAR }
        assertTrue(RejectionReason.NOT_CALIBRATED in m.rejections)
    }

    @Test
    fun lowResolutionIsRejectedAtTheSameDistance() {
        val k720 = k4k.scaledTo(1280, 720).copy(rmsReprojectionPx = 0.3)
        val e = FrontalMeasurementEngine(k720, plane)
        val m =
            e.measure(
                scene.render(0.0, 0.0, Random(1)),
                conditions(),
            ).first { it.kind == MeasurementKind.PD_BINOCULAR }
        assertTrue(RejectionReason.RESOLUTION_TOO_LOW in m.rejections)
    }

    /**
     * Cobertura: com ruido e giro de cabeca dentro do limite, o erro real deve ficar dentro da incerteza expandida
     * declarada na grande maioria das capturas (alvo >= 95 %).
     */
    @Test
    fun declaredUncertaintyCoversActualErrorUnderNoiseAndYaw() {
        val rnd = Random(2026)
        val e = engine()
        val truth =
            mapOf(
                MeasurementKind.PD_BINOCULAR to 64.0,
                MeasurementKind.FRAME_WIDTH to 122.0,
                MeasurementKind.BRIDGE to 18.0,
            )
        var covered = 0
        var total = 0
        repeat(400) {
            val yaw = rnd.nextDouble(-4.5, 4.5)
            val c = conditions(yaw = yaw)
            // profundidade REAL da pupila difere da assumida pelo motor (12 mm) com sigma = 1,5 mm
            val real = SyntheticScene(k4k, plane, pupilDepthMm = 12.0 + gaussian(rnd) * 1.5)
            val results = e.measure(real.render(yaw, 0.35, rnd), c)
            for ((kind, t) in truth) {
                val r = results.first { it.kind == kind }
                total++
                if (kotlin.math.abs(r.value - t) <= r.uncertainty) covered++
            }
        }
        val coverage = covered.toDouble() / total
        assertTrue(coverage >= 0.95, "cobertura ${"%.3f".format(coverage)}")
    }

    private fun gaussian(rnd: Random): Double {
        val u1 = 1.0 - rnd.nextDouble()
        return kotlin.math.sqrt(-2 * kotlin.math.ln(u1)) * kotlin.math.cos(2 * Math.PI * rnd.nextDouble())
    }

    @Test
    fun aggregatorMedianRejectsOutlierFramesAndNeedsEnoughFrames() {
        val rnd = Random(5)
        val e = engine()
        val agg = CaptureAggregator(minValidFrames = 10)
        repeat(9) { agg.add(e.measure(scene.render(0.0, 0.3, rnd), conditions())) }
        assertTrue(!agg.result(MeasurementKind.PD_BINOCULAR).validated)
        repeat(20) { agg.add(e.measure(scene.render(0.0, 0.3, rnd), conditions())) }
        val r = agg.result(MeasurementKind.PD_BINOCULAR)
        assertTrue(r.validated, r.rejections.toString())
        assertEquals(64.0, r.value, 0.15)
    }

    @Test
    fun agreementAndRepeatabilityStatistics() {
        val ref = listOf(60.0, 62.0, 64.0, 66.0)
        val rep = AgreementStatistics.compare(listOf(60.5, 62.5, 64.5, 66.5), ref, toleranceMm = 1.0)
        assertEquals(0.5, rep.biasMm, 1e-12)
        assertEquals(0.0, rep.sdDifferenceMm, 1e-12)
        assertEquals(1.0, rep.fractionWithinTolerance, 1e-12)
        val sd = AgreementStatistics.repeatabilitySd(listOf(listOf(60.0, 60.2, 59.8), listOf(64.0, 64.1, 63.9)))
        assertEquals(0.15811, sd, 1e-4)
    }
}
