package br.com.gavision.afericao.testing

import br.com.gavision.afericao.calibration.CameraIntrinsics
import br.com.gavision.afericao.calibration.PlanePose
import br.com.gavision.afericao.core.Vec2
import br.com.gavision.afericao.core.Vec3
import br.com.gavision.afericao.measurement.FramePixels
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Cena sintetica com verdade-terreno: armacao no plano de referencia, pupilas [pupilDepthMm] atras dele.
 * Serve para verificar a MATEMATICA do motor (inclusive efeito de giro da cabeca e ruido), nunca para
 * afirmar precisao com a camera real.
 */
@Suppress("MagicNumber") // parametros de cena de teste com valores tipicos de rosto adulto
class SyntheticScene(
    val intrinsics: CameraIntrinsics,
    val plane: PlanePose,
    val pdMm: Double = 64.0,
    val lensWidthMm: Double = 52.0,
    val lensHeightMm: Double = 40.0,
    val dblMm: Double = 18.0,
    val pupilYMm: Double = -3.0,
    val pupilDepthMm: Double = 12.0,
) {
    val boxCenterOffsetMm get() = (lensWidthMm + dblMm) / 2

    /**
     * @param yawDeg giro da cabeca em torno do eixo vertical pela ponte nasal
     * @param noisePx ruido uniforme +-noisePx nas deteccoes
     */
    fun render(
        yawDeg: Double,
        noisePx: Double,
        rnd: Random,
    ): FramePixels {
        val yaw = Math.toRadians(yawDeg)

        fun px(
            x: Double,
            y: Double,
            depth: Double,
        ): Vec2 {
            // rotacao em torno de y no plano de referencia, centro na ponte (x=0, depth=0)
            val rx = x * cos(yaw) + depth * sin(yaw)
            val rz = -x * sin(yaw) + depth * cos(yaw)
            val p = plane.toCamera(Vec2(rx, y), rz)
            val noise = Vec2(rnd.nextDouble(-1.0, 1.0) * noisePx, rnd.nextDouble(-1.0, 1.0) * noisePx)
            return intrinsics.project(Vec3(p.x, p.y, p.z)) + noise
        }

        fun contour(cx: Double) =
            (0 until CONTOUR_POINTS).map {
                val a = it * 2 * Math.PI / CONTOUR_POINTS
                px(cx + lensWidthMm / 2 * cos(a), lensHeightMm / 2 * sin(a), 0.0)
            }
        return FramePixels(
            pupilImageLeft = px(-pdMm / 2, pupilYMm, pupilDepthMm),
            pupilImageRight = px(pdMm / 2, pupilYMm, pupilDepthMm),
            lensContourImageLeft = contour(-boxCenterOffsetMm),
            lensContourImageRight = contour(boxCenterOffsetMm),
        )
    }

    private companion object {
        const val CONTOUR_POINTS = 90
    }
}
