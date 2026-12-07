package br.com.gavision.afericao.calibration

import br.com.gavision.afericao.core.Vec2
import br.com.gavision.afericao.core.Vec3
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CalibrationWorkflowTest {
    private val board = BoardSpec(9, 6, 25.0)
    private val truth = CameraIntrinsics(960, 1280, 1000.0, 1002.0, 480.0, 640.0, k1 = -0.1, k2 = 0.02)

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

    private fun corners(pose: PlanePose) = board.targetPoints().map { truth.project(pose.toCamera(it)) }

    private val poses =
        listOf(
            PlanePose(rot(0.3, -0.2, 0.1), Vec3(-100.0, -60.0, 450.0)),
            PlanePose(rot(-0.35, 0.25, -0.1), Vec3(-60.0, -90.0, 520.0)),
            PlanePose(rot(0.1, 0.4, 0.3), Vec3(-140.0, -50.0, 480.0)),
            PlanePose(rot(-0.2, -0.35, -0.25), Vec3(-30.0, -40.0, 600.0)),
            PlanePose(rot(0.45, 0.1, 0.0), Vec3(-110.0, -120.0, 550.0)),
            PlanePose(rot(0.0, 0.0, 0.4), Vec3(-100.0, 10.0, 500.0)),
        )

    @Test
    fun boardTargetPointsAreRowMajorInMillimetres() {
        val p = board.targetPoints()
        assertEquals(54, p.size)
        assertEquals(Vec2(0.0, 0.0), p[0])
        assertEquals(Vec2(200.0, 0.0), p[8])
        assertEquals(Vec2(0.0, 25.0), p[9])
        assertEquals(Vec2(200.0, 125.0), p.last())
    }

    @Test
    fun squareBoardIsRejectedBecauseOfRotationAmbiguity() {
        assertTrue(runCatching { BoardSpec(7, 7, 25.0) }.isFailure)
    }

    @Test
    fun selectorRequiresStillnessThenNovelty() {
        val sel = SelectorState(board, 960, 1280)
        val a = corners(poses[0])
        assertEquals(ViewVerdict.NOT_FOUND, sel.offer(null))
        assertEquals(ViewVerdict.MOVING, sel.offer(a)) // primeira deteccao: ainda nao da para saber se esta parado
        assertEquals(ViewVerdict.ACCEPTED, sel.offer(a))
        // mesma vista de novo: parada, mas nao traz informacao nova
        sel.offer(a)
        assertEquals(ViewVerdict.TOO_SIMILAR, sel.offer(a))
        // outra pose bem diferente
        val b = corners(poses[1])
        sel.offer(b)
        assertEquals(ViewVerdict.ACCEPTED, sel.offer(b))
        assertEquals(2, sel.count)
    }

    @Test
    fun movingBoardIsNotAccepted() {
        val sel = SelectorState(board, 960, 1280)
        val a = corners(poses[0])
        sel.offer(a)
        assertEquals(ViewVerdict.MOVING, sel.offer(a.map { Vec2(it.x + 6.0, it.y) }))
    }

    @Test
    fun calibrationFromSelectedViewsRecoversTruthAndIsAssessedHonestly() {
        val views = poses.map { corners(it) }
        val out = IntrinsicCalibrator(960, 1280).calibrate(views.map { TargetView(board.targetPoints(), it) })
        assertIs<CalibrationOutcome.Success>(out)
        assertEquals(truth.fx, out.intrinsics.fx, truth.fx * 0.01)
        // so 6 vistas: abaixo do minimo de 12, entao NAO pode ser dada como consistente
        val a = CalibrationAssessor.assess(out.intrinsics, views)
        assertEquals(CalibrationStatus.INSUFFICIENT, a.status)
        assertTrue(a.problems.any { it.startsWith("poucas vistas") })
        // relaxando so o minimo de vistas e de cobertura, os demais criterios passam
        val relaxed =
            CalibrationAssessor.assess(
                out.intrinsics,
                views,
                AssessmentPolicy(minViews = 6, minCoveredCells = 3),
            )
        assertEquals(CalibrationStatus.CONSISTENT, relaxed.status)
    }

    @Test
    fun suspiciousIntrinsicsAreFlagged() {
        val bad = truth.copy(fx = 1000.0, fy = 1200.0, cx = 100.0, rmsReprojectionPx = 2.0)
        val a =
            CalibrationAssessor.assess(
                bad,
                listOf(corners(poses[0])),
                AssessmentPolicy(minViews = 1, minCoveredCells = 1),
            )
        assertEquals(CalibrationStatus.INSUFFICIENT, a.status)
        assertTrue(a.problems.size >= 3, a.problems.toString())
    }

    @Test
    fun calibrationFileRoundTripsAndRejectsCorruption() {
        val f =
            CalibrationFile(
                truth.copy(rmsReprojectionPx = 0.31),
                1,
                board,
                14,
                CalibrationStatus.CONSISTENT,
                "2026-12-07T16:00:00",
                "Pixel x",
            )
        val back = assertNotNull(CalibrationFile.fromJson(f.toJson()))
        assertEquals(f.intrinsics, back.intrinsics)
        assertEquals(f.board, back.board)
        assertEquals(f.quarterTurns, back.quarterTurns)
        assertEquals(f.status, back.status)
        assertNull(CalibrationFile.fromJson("{\"format\":1}"))
        assertNull(CalibrationFile.fromJson(f.toJson().replace("\"fx\"", "\"fz\"")))
    }

    /** 15 vistas: centro do tabuleiro percorrendo uma grade 3x3 da imagem, com distancia e inclinacao variadas. */
    private fun variedViews(rnd: kotlin.random.Random): List<List<Vec2>> =
        (0 until 15).map { k ->
            val u = listOf(0.22, 0.5, 0.78)[k % 3] * truth.width
            val v = listOf(0.18, 0.5, 0.82)[(k / 3) % 3] * truth.height
            val z = 600.0 + 40.0 * (k % 4)
            val r = rot(0.35 * sin(1.7 * k), 0.4 * cos(2.3 * k), 0.3 * sin(0.9 * k))
            val centre = Vec3(100.0, 62.5, 0.0)
            val rc = r * centre
            val t = Vec3((u - truth.cx) / truth.fx * z - rc.x, (v - truth.cy) / truth.fy * z - rc.y, z - rc.z)
            corners(PlanePose(r, t)).map { Vec2(it.x + rnd.nextDouble(-0.2, 0.2), it.y + rnd.nextDouble(-0.2, 0.2)) }
        }

    @Test
    fun fifteenVariedViewsPassTheDefaultPolicyEndToEnd() {
        val views = variedViews(kotlin.random.Random(7))
        val sel = SelectorState(board, truth.width, truth.height)
        for (v in views) {
            sel.offer(v)
            assertEquals(ViewVerdict.ACCEPTED, sel.offer(v), "vista variada deveria ser aceita")
        }
        assertEquals(15, sel.count)
        val out =
            IntrinsicCalibrator(truth.width, truth.height).calibrate(
                sel.views.map {
                    TargetView(it.spec.targetPoints(), it.corners)
                },
            )
        assertIs<CalibrationOutcome.Success>(out)
        assertEquals(truth.fx, out.intrinsics.fx, truth.fx * 0.01)
        assertEquals(truth.cx, out.intrinsics.cx, 5.0)
        val a = CalibrationAssessor.assess(out.intrinsics, views)
        assertEquals(CalibrationStatus.CONSISTENT, a.status, a.problems.toString())
    }
}
