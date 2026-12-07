package br.com.gavision.afericao.calibration

import br.com.gavision.afericao.core.Vec2
import br.com.gavision.afericao.core.Vec3
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Verificacao MATEMATICA com cena sintetica. Prova que o algoritmo recupera parametros conhecidos;
 * NAO prova a precisao com a camera real (ver docs/TESTING.md).
 */
class IntrinsicCalibratorTest {
    private val truth = CameraIntrinsics(1920, 1080, 1450.0, 1455.0, 962.0, 538.0, k1 = -0.12, k2 = 0.03)
    private val board = (0 until 6).flatMap { j -> (0 until 9).map { i -> Vec2(i * 25.0, j * 25.0) } }

    private fun rot(
        rx: Double,
        ry: Double,
        rz: Double,
    ): Mat3 {
        val ax = Mat3(doubleArrayOf(1.0, 0.0, 0.0, 0.0, cos(rx), -sin(rx), 0.0, sin(rx), cos(rx)))
        val ay = Mat3(doubleArrayOf(cos(ry), 0.0, sin(ry), 0.0, 1.0, 0.0, -sin(ry), 0.0, cos(ry)))
        val az = Mat3(doubleArrayOf(cos(rz), -sin(rz), 0.0, sin(rz), cos(rz), 0.0, 0.0, 0.0, 1.0))
        return az * ay * ax
    }

    private fun view(
        pose: PlanePose,
        noisePx: Double,
        rnd: Random,
    ) = TargetView(
        board,
        board.map {
            val noise = Vec2(rnd.nextDouble(-1.0, 1.0) * noisePx, rnd.nextDouble(-1.0, 1.0) * noisePx)
            truth.project(pose.toCamera(it)) + noise
        },
    )

    private val poses =
        listOf(
            PlanePose(rot(0.3, -0.2, 0.1), Vec3(-100.0, -60.0, 450.0)),
            PlanePose(rot(-0.35, 0.25, -0.1), Vec3(-90.0, -50.0, 520.0)),
            PlanePose(rot(0.1, 0.4, 0.3), Vec3(-120.0, -70.0, 480.0)),
            PlanePose(rot(-0.2, -0.35, -0.25), Vec3(-80.0, -40.0, 600.0)),
            PlanePose(rot(0.45, 0.1, 0.0), Vec3(-110.0, -55.0, 550.0)),
            PlanePose(rot(0.0, 0.0, 0.4), Vec3(-100.0, -60.0, 500.0)),
        )

    @Test
    fun recoversIntrinsicsFromSyntheticViews() {
        val rnd = Random(42)
        val out = IntrinsicCalibrator(1920, 1080).calibrate(poses.map { view(it, 0.15, rnd) })
        assertIs<CalibrationOutcome.Success>(out)
        val k = out.intrinsics
        assertEquals(truth.fx, k.fx, truth.fx * 0.01)
        assertEquals(truth.fy, k.fy, truth.fy * 0.01)
        assertEquals(truth.cx, k.cx, 5.0)
        assertEquals(truth.cy, k.cy, 5.0)
        assertEquals(truth.k1, k.k1, 0.03)
        assertTrue(k.rmsReprojectionPx < 0.5, "rms=${k.rmsReprojectionPx}")
    }

    @Test
    fun metricMeasurementOnReferencePlaneIsExact() {
        val pose = poses[0]
        val a = truth.project(pose.toCamera(Vec2(10.0, 20.0)))
        val b = truth.project(pose.toCamera(Vec2(95.6, 20.0)))
        val pa = assertNotNull(pose.intersect(truth.ray(a)))
        val pb = assertNotNull(pose.intersect(truth.ray(b)))
        assertEquals(85.6, pa.distanceTo(pb), 1e-6)
    }

    @Test
    fun ignoringDepthOffsetCausesTheExpectedScaleError() {
        // Ponto 12 mm atras do plano de referencia (ex.: pupila vs armacao), camera a ~500 mm: erro ~ 12/500 = 2,4 %
        val pose = PlanePose(rot(0.0, 0.0, 0.0), Vec3(-100.0, -60.0, 500.0))
        val p1 = pose.toCamera(Vec2(50.0, 60.0), 12.0)
        val p2 = pose.toCamera(Vec2(112.0, 60.0), 12.0)
        val naive =
            assertNotNull(pose.intersect(truth.ray(truth.project(p1)))).distanceTo(
                assertNotNull(pose.intersect(truth.ray(truth.project(p2)))),
            )
        val corrected =
            assertNotNull(pose.intersect(truth.ray(truth.project(p1)), 12.0)).distanceTo(
                assertNotNull(pose.intersect(truth.ray(truth.project(p2)), 12.0)),
            )
        assertEquals(62.0, corrected, 1e-6)
        assertTrue(naive < 62.0 - 1.0, "sem correcao de profundidade o erro passa de 1 mm: $naive")
    }

    @Test
    fun rejectsTooFewViews() {
        val out = IntrinsicCalibrator(1920, 1080).calibrate(poses.take(2).map { view(it, 0.0, Random(1)) })
        assertIs<CalibrationOutcome.Failure>(out)
    }
}
