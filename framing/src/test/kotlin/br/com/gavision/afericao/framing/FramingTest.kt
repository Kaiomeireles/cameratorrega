package br.com.gavision.afericao.framing

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FramingTest {
    private val aspect = 9.0 / 16

    private fun framer() = AdaptiveFramer(3840.0, 2160.0, aspect)

    @Test
    fun cropKeepsScreenAspectAndStaysInsideImage() {
        val f = framer()
        var x = 1000.0
        repeat(600) { i ->
            x = 1200.0 + 700 * kotlin.math.sin(i / 40.0)
            val c = f.update(FaceBox(x, 900.0, 420.0, 560.0), 1.0 / 30)
            assertEquals(aspect, c.width / c.height, 1e-9)
            assertTrue(
                c.x >= -1e-9 && c.y >= -1e-9 && c.x + c.width <= 3840.0 + 1e-9 && c.y + c.height <= 2160.0 + 1e-9,
            )
        }
    }

    @Test
    fun followsLateralMovementWithoutJumps() {
        val f = framer()
        repeat(120) { f.update(FaceBox(1500.0, 1000.0, 420.0, 560.0), 1.0 / 30) }
        val start = f.crop.centerX
        var maxStep = 0.0
        var prev = start
        repeat(150) {
            val c = f.update(FaceBox(2300.0, 1000.0, 420.0, 560.0), 1.0 / 30)
            maxStep = maxOf(maxStep, abs(c.centerX - prev))
            prev = c.centerX
        }
        assertTrue(f.crop.centerX > start + 500, "deveria acompanhar: ${f.crop.centerX}")
        assertTrue(maxStep < 60, "passo maximo por quadro $maxStep px")
    }

    @Test
    fun deadbandIgnoresSmallHeadTremor() {
        val f = framer()
        repeat(200) { f.update(FaceBox(1900.0, 1000.0, 420.0, 560.0), 1.0 / 30) }
        val settled = f.crop
        repeat(200) { i -> f.update(FaceBox(1900.0 + if (i % 2 == 0) 8 else -8, 1000.0, 420.0, 560.0), 1.0 / 30) }
        assertEquals(settled.centerX, f.crop.centerX, 3.0)
        assertEquals(settled.height, f.crop.height, 3.0)
    }

    @Test
    fun zoomIsBoundedAndFaceStaysInsideTheCrop() {
        val f = framer()
        repeat(900) { f.update(FaceBox(1900.0, 1000.0, 120.0, 160.0), 1.0 / 30) } // rosto minusculo
        assertTrue(f.crop.height >= 2160.0 / 2.0 - 1e-6, "zoom limitado a 2x")
        repeat(900) { f.update(FaceBox(1900.0, 1000.0, 700.0, 900.0), 1.0 / 30) }
        val c = f.crop
        assertTrue(
            c.x < 1900.0 - 350 && c.x + c.width > 1900.0 + 350 && c.y < 1000.0 - 450 && c.y + c.height > 1000.0 + 450,
        )
    }

    @Test
    fun scaleChangeIsRateLimited() {
        val f = framer()
        repeat(60) { f.update(FaceBox(1900.0, 1000.0, 120.0, 160.0), 1.0 / 30) }
        val before = f.crop.height
        f.update(FaceBox(1900.0, 1000.0, 800.0, 1000.0), 1.0 / 30)
        assertTrue(abs(f.crop.height / before - 1) <= 0.30 / 30 + 1e-9)
    }

    @Test
    fun guideReportsDirectionsFromUserPerspective() {
        val g = PositioningGuide()
        val ok = PoseAngles(0.0, 0.0, 0.0)

        fun eval(
            cx: Double,
            dist: Double = 500.0,
            pose: PoseAngles = ok,
            motion: Double = 0.0,
        ) = g.evaluate(FaceBox(cx, 540.0, 300.0, 400.0), 1080.0, 1920.0, dist, pose, motion)
        assertEquals(Guidance.READY, eval(540.0))
        assertEquals(Guidance.MOVE_LEFT, eval(200.0))
        assertEquals(Guidance.MOVE_RIGHT, eval(900.0))
        assertEquals(Guidance.TOO_CLOSE, eval(540.0, dist = 380.0))
        assertEquals(Guidance.TOO_FAR, eval(540.0, dist = 700.0))
        assertEquals(Guidance.TURN_FRONT, eval(540.0, pose = PoseAngles(9.0, 0.0, 0.0)))
        assertEquals(Guidance.HOLD_STILL, eval(540.0, motion = 80.0))
        assertEquals(Guidance.NO_FACE, g.evaluate(null, 1080.0, 1920.0, null, null, 0.0))
        assertEquals(Guidance.FACE_CUT, g.evaluate(FaceBox(100.0, 540.0, 300.0, 400.0), 1080.0, 1920.0, 500.0, ok, 0.0))
    }

    @Test
    fun irisBasedDistanceMatchesPinholeGeometry() {
        // iris 11,7 mm a 500 mm com f = 1450 px -> 33,93 px
        assertEquals(500.0, DistanceEstimator.fromIrisPx(1450 * 11.7 / 500, 1450.0), 1e-9)
    }

    @Test
    fun framerSurvivesFloatingPointRoundingOfTheWidestCrop() {
        // 1280x960 com canvas ~ 1000x806: rotatedWidth - w ficava -1e-13 e coerceIn lancava excecao.
        val f = AdaptiveFramer(1280.0, 960.0, 1000.0 / 806.0)
        f.update(FaceBox(640.0, 480.0, 300.0, 400.0), 0.033)
        assertTrue(f.crop.width > 0.0)
    }

    @Test
    fun mirroredFaceMakesTheFramerCropFollowTheMirroredImage() {
        // rosto no lado esquerdo da captura = lado DIREITO da imagem espelhada: o recorte deve ir para a direita
        val f = AdaptiveFramer(960.0, 1280.0, 0.625)
        val face = FaceBox(250.0, 640.0, 250.0, 330.0)
        repeat(300) { f.update(face.mirroredHorizontally(960.0), 0.033) }
        assertTrue(f.crop.centerX > 960.0 / 2, "recorte seguiu o lado errado: ${f.crop.centerX}")
        // o centro do recorte fica entre o centro da imagem e o rosto espelhado (710), sem sair da imagem
        assertTrue(f.crop.centerX in 600.0..710.0, "centro fora do esperado: ${f.crop.centerX}")
        assertTrue(f.crop.x >= 0.0 && f.crop.x + f.crop.width <= 960.0 + 1e-6)
    }
}
