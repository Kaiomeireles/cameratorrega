package br.com.gavision.afericao.diagnostics

import br.com.gavision.afericao.tracking.FaceObservation
import br.com.gavision.afericao.tracking.HeadPose
import br.com.gavision.afericao.tracking.Landmark
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class GazeTest {
    private val w = 1000
    private val h = 1000

    /** Rosto sintetico: olhos em y=0,4; [irisShift] desloca as duas iris (+ = direita da IMAGEM). */
    private fun face(
        irisShift: Double = 0.0,
        irisDy: Double = 0.0,
        lidOpen: Double = 0.03,
    ): FaceObservation {
        val lm = MutableList(478) { Landmark(0.5, 0.5) }

        fun set(
            i: Int,
            x: Double,
            y: Double,
        ) {
            lm[i] = Landmark(x, y)
        }
        // olho esquerdo da imagem: cantos 33 (x=.30) e 133 (x=.42)
        set(33, 0.30, 0.40)
        set(133, 0.42, 0.40)
        set(160, 0.33, 0.40 - lidOpen)
        set(158, 0.39, 0.40 - lidOpen)
        set(153, 0.39, 0.40 + lidOpen)
        set(144, 0.33, 0.40 + lidOpen)
        set(159, 0.36, 0.40 - lidOpen)
        set(145, 0.36, 0.40 + lidOpen)
        set(468, 0.36 + irisShift, 0.40 + irisDy)
        // olho direito da imagem: cantos 362 (x=.58) e 263 (x=.70)
        set(362, 0.58, 0.40)
        set(263, 0.70, 0.40)
        set(385, 0.61, 0.40 - lidOpen)
        set(387, 0.67, 0.40 - lidOpen)
        set(373, 0.67, 0.40 + lidOpen)
        set(380, 0.61, 0.40 + lidOpen)
        set(386, 0.64, 0.40 - lidOpen)
        set(374, 0.64, 0.40 + lidOpen)
        set(473, 0.64 + irisShift, 0.40 + irisDy)
        return FaceObservation(lm, null, emptyMap(), w, h)
    }

    @Test
    fun centeredIrisIsCenter() {
        val g = assertNotNull(GazeEstimator().estimate(face(), HeadPose(0.0, 0.0, 0.0)))
        assertEquals(0.5, g.ratioHorizontalImageLeftEye, 1e-9)
        assertEquals(0.5, g.ratioHorizontalImageRightEye, 1e-9)
        assertEquals(AxisDirection.CENTER, g.eyesHorizontal)
        assertEquals(AxisDirection.CENTER, g.eyesVertical)
    }

    @Test
    fun irisToImageRightIsUserLeftWhenCameraFacesUser() {
        val g =
            assertNotNull(
                GazeEstimator(cameraFacesUser = true).estimate(face(irisShift = 0.04), HeadPose(0.0, 0.0, 0.0)),
            )
        // usuario olha para a ESQUERDA dele (yaw negativo), nos dois olhos, sem cancelamento
        assertTrue(g.eyeYawDeg < -10, "eyeYaw=${g.eyeYawDeg}")
        assertEquals(AxisDirection.NEGATIVE, g.eyesHorizontal)
        val g2 =
            assertNotNull(
                GazeEstimator(cameraFacesUser = true).estimate(face(irisShift = -0.04), HeadPose(0.0, 0.0, 0.0)),
            )
        assertEquals(AxisDirection.POSITIVE, g2.eyesHorizontal)
    }

    @Test
    fun verticalDirection() {
        val up = assertNotNull(GazeEstimator().estimate(face(irisDy = -0.012), HeadPose(0.0, 0.0, 0.0)))
        assertEquals(AxisDirection.POSITIVE, up.eyesVertical)
        val down = assertNotNull(GazeEstimator().estimate(face(irisDy = 0.012), HeadPose(0.0, 0.0, 0.0)))
        assertEquals(AxisDirection.NEGATIVE, down.eyesVertical)
    }

    @Test
    fun headTurnWithCenteredEyesIsNotConfusedWithEyeMovement() {
        // cabeca girada 20 graus, iris centrada no olho: olhos = centro, cabeca = positivo, combinado = 20
        val g = assertNotNull(GazeEstimator().estimate(face(), HeadPose(20.0, 0.0, 0.0)))
        assertEquals(AxisDirection.CENTER, g.eyesHorizontal)
        assertEquals(AxisDirection.POSITIVE, g.headHorizontal)
        assertEquals(20.0, g.combinedYawDeg!!, 1e-9)
        // cabeca girada +20 e olhos compensando (-20): olhando de frente para a camera
        // razao 0,5 + 20/(2*35) em cada olho -> olhos giram -20 graus (para a esquerda do usuario): compensam a cabeca
        val shift = (20.0 / (2 * GazeEstimator.EYE_YAW_HALF_RANGE_DEG)) * 0.12
        val comp = assertNotNull(GazeEstimator().estimate(face(irisShift = shift), HeadPose(20.0, 0.0, 0.0)))
        assertEquals(-20.0, comp.eyeYawDeg, 1e-6)
        assertEquals(0.0, comp.combinedYawDeg!!, 1e-6)
        assertTrue(comp.deviationFromCameraDeg!! < 1e-6)
    }

    @Test
    fun earAndBlinkDetector() {
        val open = assertNotNull(GazeEstimator().estimate(face(lidOpen = 0.03), null))
        val closed = assertNotNull(GazeEstimator().estimate(face(lidOpen = 0.002), null))
        assertTrue(
            open.openness.mean > 0.2 && closed.openness.mean < 0.16,
            "${open.openness.mean} ${closed.openness.mean}",
        )
        assertEquals(null, open.combinedYawDeg)
        val b = BlinkDetector()
        var t = 0.0

        fun feed(
            ear: Double,
            frames: Int,
        ) = repeat(frames) {
            b.update(ear, t)
            t += 1.0 / 30
        }
        feed(0.3, 10)
        feed(0.05, 4)
        feed(0.3, 10)
        assertEquals(1, b.blinkCount)
        feed(0.05, 40) // olhos fechados por >0,7 s: nao e piscada
        feed(0.3, 5)
        assertEquals(1, b.blinkCount)
    }
}
