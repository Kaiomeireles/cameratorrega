package br.com.gavision.afericao.tracking

import br.com.gavision.afericao.core.Vec2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrackingTest {
    @Test
    fun oneEuroRemovesRestingJitterButFollowsMotion() {
        val rnd = Random(7)
        val f = OneEuroFilter(minCutoffHz = 1.0, beta = 0.05)
        var t = 0.0
        var rawErr = 0.0
        var filtErr = 0.0
        repeat(300) {
            t += 1.0 / 30
            val noisy = 500.0 + rnd.nextDouble(-1.5, 1.5)
            val out = f.filter(noisy, t)
            if (it > 60) {
                rawErr += kotlin.math.abs(noisy - 500.0)
                filtErr += kotlin.math.abs(out - 500.0)
            }
        }
        assertTrue(filtErr < rawErr * 0.5, "filtrado $filtErr vs bruto $rawErr")
        // movimento real: rampa de 300 px/s deve ser seguida com atraso pequeno
        val g = OneEuroFilter(minCutoffHz = 1.0, beta = 0.05)
        var pos = 0.0
        var last = 0.0
        t = 0.0
        repeat(90) {
            t += 1.0 / 30
            pos += 10.0
            last = g.filter(pos, t)
        }
        assertTrue(pos - last < 25.0, "atraso ${pos - last} px")
    }

    @Test
    fun stabilizerHoldsThenDropsStaleData() {
        val s = LandmarkStabilizer(holdSeconds = 0.3)
        repeat(10) { s.update(FaceMesh.IRIS_CENTER_A, Vec2(100.0, 100.0), it / 30.0) }
        val held = assertNotNull(s.update(FaceMesh.IRIS_CENTER_A, null, 10 / 30.0))
        assertTrue(held.held)
        assertNull(s.update(FaceMesh.IRIS_CENTER_A, null, 1.0))
    }

    @Test
    fun headPoseRoundTrip() {
        val yaw = Math.toRadians(12.0)
        val pitch = Math.toRadians(-7.0)
        val roll = Math.toRadians(4.0)
        val (cy, sy) = cos(yaw) to sin(yaw)
        val (cx, sx) = cos(pitch) to sin(pitch)
        val (cz, sz) = cos(roll) to sin(roll)
        val r =
            doubleArrayOf(
                cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx,
                sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx,
                -sy, cy * sx, cy * cx,
            )
        val p = HeadPose.fromRotation(r)
        assertEquals(12.0, p.yawDeg, 1e-9)
        assertEquals(-7.0, p.pitchDeg, 1e-9)
        assertEquals(4.0, p.rollDeg, 1e-9)
    }

    /** Disco escuro (pupila) numa iris media e esclera clara, com brilho saturado: o centro verdadeiro e conhecido. */
    private fun eye(
        cx: Double,
        cy: Double,
        glare: Boolean,
    ): GrayPatch {
        val w = 48
        val h = 48
        val d =
            IntArray(w * h) { i ->
                val x = i % w + 0.5
                val y = i / w + 0.5
                val r = hypot(x - cx, y - cy)
                var v =
                    when {
                        r < 5.0 -> 20
                        r < 10.0 -> 90
                        else -> 200
                    }
                if (glare && hypot(x - (cx + 2.5), y - (cy - 3.0)) < 1.6) v = 255
                v
            }
        return GrayPatch(w, h, d)
    }

    @Test
    fun pupilRefinerFindsSubPixelCenterWithGlare() {
        for ((cx, cy) in listOf(24.3 to 23.7, 20.6 to 26.2, 27.0 to 22.4)) {
            val est = assertNotNull(PupilRefiner.refine(eye(cx, cy, glare = true), Vec2(24.0, 24.0), 7))
            val err = hypot(est.center.x - (cx - 0.5), est.center.y - (cy - 0.5))
            assertTrue(err < 0.6, "erro ${"%.2f".format(err)} px para ($cx,$cy)")
            assertTrue(est.confidence > 0.3, "confianca ${est.confidence} err $err")
        }
    }

    @Test
    fun pupilRefinerIsLessConfidentOnNoiseAndRejectsFlatPatches() {
        val rnd = Random(3)
        val noise = GrayPatch(48, 48, IntArray(48 * 48) { 100 + rnd.nextInt(40) })
        val real = assertNotNull(PupilRefiner.refine(eye(24.0, 24.0, glare = true), Vec2(24.0, 24.0), 7))
        val fake = PupilRefiner.refine(noise, Vec2(24.0, 24.0), 7)
        assertTrue(fake == null || fake.confidence < real.confidence)
        assertNull(PupilRefiner.refine(GrayPatch(48, 48, IntArray(48 * 48) { 128 }), Vec2(24.0, 24.0), 7))
    }
}
