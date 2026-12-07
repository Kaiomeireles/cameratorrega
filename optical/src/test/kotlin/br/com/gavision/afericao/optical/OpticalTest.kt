package br.com.gavision.afericao.optical

import br.com.gavision.afericao.core.Vec2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OpticalTest {
    /** Lente elipsoidal 52 x 40 mm centrada em (cx, cy). */
    private fun lens(
        cx: Double,
        cy: Double,
        a: Double = 52.0,
        b: Double = 40.0,
    ) = (0 until 72).map { Vec2(cx + a / 2 * cos(it * Math.PI / 36), cy + b / 2 * sin(it * Math.PI / 36)) }

    // DBL 18: centros em -35 e +35; PD 64 -> DNP 32/32
    private val pupils = Vec2(-32.0, -3.0) to Vec2(32.0, -3.0)

    private fun points(roll: Double = 0.0): FrontalPoints {
        fun rot(p: Vec2) = Vec2(p.x * cos(roll) - p.y * sin(roll), p.x * sin(roll) + p.y * cos(roll))
        return FrontalPoints(
            rot(pupils.first),
            rot(pupils.second),
            lens(-35.0, 0.0).map(::rot),
            lens(35.0, 0.0).map(::rot),
            roll,
        )
    }

    @Test
    fun frontalMeasuresMatchHandCalculation() {
        val m = FrontalOptics.measure(points())
        assertEquals(64.0, m.binocularPd, 0.01)
        assertEquals(32.0, m.patientRight.monocularPd, 0.01)
        assertEquals(32.0, m.patientLeft.monocularPd, 0.01)
        assertEquals(18.0, m.bridgeDbl, 0.5) // contorno discreto: 72 pontos, borda amostrada
        assertEquals(52.0, m.patientRight.lensWidthA, 0.05)
        assertEquals(40.0, m.patientRight.lensHeightB, 0.05)
        // boxing centrado em -35; pupila a 32 do meio; centro do boxing a 35 -> descentracao +3 (nasal)
        assertEquals(3.0, m.patientRight.decentration, 0.1)
        assertEquals(52.0, m.patientRight.effectiveDiameter, 0.1) // elipse: raio maior = 26
        assertEquals(52.0 + 6.0 + 2.0, m.patientRight.minBlankDiameter, 0.2)
        assertEquals(23.0, m.patientRight.pupilHeight, 0.1) // 20 + 3
        assertEquals(0.0, m.pdAsymmetry, 0.01)
    }

    @Test
    fun resultsDoNotDependOnInPlaneRoll() {
        val flat = FrontalOptics.measure(points(0.0))
        val tilted = FrontalOptics.measure(points(Math.toRadians(8.0)))
        assertEquals(flat.binocularPd, tilted.binocularPd, 1e-6)
        assertEquals(flat.patientRight.pupilHeight, tilted.patientRight.pupilHeight, 1e-6)
        assertEquals(flat.patientLeft.minBlankDiameter, tilted.patientLeft.minBlankDiameter, 1e-6)
    }

    @Test
    fun asymmetryIsDetected() {
        val p = points().copy(pupilImageLeft = Vec2(-30.0, -3.0))
        val m = FrontalOptics.measure(p)
        assertEquals(2.0, m.pdAsymmetry, 0.05)
    }

    @Test
    fun convergenceCorrectionIsRelevantAtCameraDistance() {
        val far = Convergence.nearToFarPd(62.0, 500.0)
        // 20 * sin(atan(31/510)) = 1.21 mm
        assertEquals(62.0 + 1.21, far, 0.02)
        assertTrue(Convergence.nearToFarPd(62.0, 6000.0) - 62.0 < 0.11)
    }

    @Test
    fun profileAngles() {
        // lente de 40 mm de altura, borda inferior 3.49 mm mais perto do rosto -> ~5 graus
        val top = Vec2(0.0, 0.0)
        val bottom = Vec2(-40 * kotlin.math.tan(Math.toRadians(5.0)), 40.0)
        assertEquals(5.0, ProfileOptics.pantoscopicAngleDegrees(top, bottom), 1e-9)
        assertEquals(12.0, ProfileOptics.vertexDistanceMm(Vec2(0.0, 5.0), Vec2(12.0, 5.2)), 1e-9)
        assertEquals(
            10.0,
            ProfileOptics.wrapAngleDegrees(
                Vec2(0.0, 0.0),
                Vec2(50 * cos(Math.toRadians(10.0)), 50 * sin(Math.toRadians(10.0))),
            ),
            1e-9,
        )
    }
}
