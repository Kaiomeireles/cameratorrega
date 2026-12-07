package br.com.gavision.afericao.framing

import br.com.gavision.afericao.core.Vec2
import br.com.gavision.afericao.optical.FrontalOptics
import br.com.gavision.afericao.optical.FrontalPoints
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals

class ViewTransformTest {
    private val screens = listOf(1080 to 1920, 800 to 1280, 1200 to 1920, 720 to 1560, 2160 to 3840)
    private val captures = listOf(3840 to 2160, 1920 to 1080, 2160 to 3840, 1280 to 720)
    private val samples = listOf(Vec2(0.0, 0.0), Vec2(100.5, 200.25), Vec2(1000.0, 700.0), Vec2(640.0, 360.0))

    private fun allTransforms() =
        sequence {
            for ((cw, ch) in captures) for ((sw, sh) in screens) for (turns in 0..3) for (mirror in listOf(
                false,
                true,
            )) {
                val rw = if (turns % 2 == 0) cw else ch
                val rh = if (turns % 2 == 0) ch else cw
                val crops = listOf(null, CropRect(rw * 0.2, rh * 0.1, rw * 0.5, rh * 0.5))
                for (crop in crops) yield(ViewTransform(cw, ch, sw, sh, turns, mirror, crop))
            }
        }

    @Test
    fun screenAndCaptureRoundTripIsExact() {
        var n = 0
        for (t in allTransforms()) {
            for (p in samples) {
                val back = t.toCapture(t.toScreen(p))
                assertEquals(p.x, back.x, 1e-6)
                assertEquals(p.y, back.y, 1e-6)
            }
            n++
        }
        assertEquals(320, n)
    }

    @Test
    fun scaleIsIsotropicSoDistancesNeverStretch() {
        for (t in allTransforms()) {
            val a = Vec2(300.0, 200.0)
            val horizontal = t.toScreen(a + Vec2(100.0, 0.0)).distanceTo(t.toScreen(a))
            val vertical = t.toScreen(a + Vec2(0.0, 100.0)).distanceTo(t.toScreen(a))
            assertEquals(100 * t.scale, horizontal, 1e-6)
            assertEquals(100 * t.scale, vertical, 1e-6)
        }
    }

    @Test
    fun opticalMeasuresAreIdenticalForEveryViewConfiguration() {
        // Medida feita sobre pontos em coordenadas de captura; a visualizacao so e usada como ida e volta.
        val captureMm =
            FrontalPoints(
                Vec2(-32.0, -3.0),
                Vec2(32.0, -3.0),
                ellipse(-35.0),
                ellipse(35.0),
            )
        val reference = FrontalOptics.measure(captureMm)
        for (t in allTransforms()) {
            // mm -> px de captura (fator arbitrario fixo), tela, e de volta a captura
            fun viaScreen(p: Vec2) = t.toCapture(t.toScreen(p * PX_PER_MM)) * (1.0 / PX_PER_MM)
            val viaView =
                FrontalPoints(
                    viaScreen(captureMm.pupilImageLeft),
                    viaScreen(captureMm.pupilImageRight),
                    captureMm.lensContourImageLeft.map(::viaScreen),
                    captureMm.lensContourImageRight.map(::viaScreen),
                )
            val m = FrontalOptics.measure(viaView)
            assertEquals(reference.binocularPd, m.binocularPd, 1e-6)
            assertEquals(reference.patientRight.minBlankDiameter, m.patientRight.minBlankDiameter, 1e-6)
            assertEquals(reference.patientLeft.pupilHeight, m.patientLeft.pupilHeight, 1e-6)
        }
    }

    @Test
    fun portraitScreenFromLandscapeCameraCropsInsteadOfStretching() {
        val t = ViewTransform(3840, 2160, 1080, 1920, crop = CropRect(1000.0, 0.0, 2160 * 9.0 / 16, 2160.0))
        assertEquals(1920.0 / 2160, t.scale, 1e-12)
        assertEquals(1920.0 / 2160 / (1080.0 / 3840), t.digitalZoom(), 1e-9)
    }

    private fun ellipse(cx: Double) =
        (0 until 72).map {
            Vec2(cx + 26 * cos(it * Math.PI / 36), 20 * sin(it * Math.PI / 36))
        }

    private companion object {
        const val PX_PER_MM = 12.5
    }
}
