package br.com.gavision.afericao.measurement

import br.com.gavision.afericao.calibration.CameraIntrinsics
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sqrt

/** Quais fontes de erro afetam uma medida. */
enum class Source { PUPIL_PLANE, FRAME_PLANE, BOTH }

/**
 * Orcamento de incerteza (GUM simplificado, soma quadratica). Componentes, em mm:
 *  1. localizacao de pontos: sigma_px * (mm/px) * sqrt(2)  (distancia entre dois pontos)
 *  2. residuo de calibracao: rms de reprojecao * (mm/px)
 *  3. escala do plano de referencia: valor * sigma_relativo
 *  4. profundidade do plano da medida: valor * sigma_offset / Z
 *  5. giro lateral da cabeca (yaw): valor * (1 - cos(yaw)) tratado como incerteza (vies limitado)
 *  6. (DP com fixacao proxima) incerteza do modelo de convergencia
 * Retorna incerteza EXPANDIDA (k * u_c).
 */
class UncertaintyModel(private val intrinsics: CameraIntrinsics, private val policy: QualityPolicy) {
    fun mmPerPixel(planeDepthMm: Double) = planeDepthMm / intrinsics.fx

    fun expandedMm(
        valueMm: Double,
        c: CaptureConditions,
        source: Source,
        convergenceMm: Double = 0.0,
    ): Double {
        val mmPx = mmPerPixel(c.planeDepthMm)
        val sigmaPx = hypot(maxOf(c.jitterPx, 0.0), policy.detectorSigmaFloorPx)
        val loc = sigmaPx * mmPx * sqrt(2.0)
        val calib = (intrinsics.rmsReprojectionPx.takeIf { it.isFinite() } ?: 0.0) * mmPx
        val scale = valueMm * c.scaleSigmaRelative
        val offsetSigma =
            when (source) {
                Source.PUPIL_PLANE -> c.pupilPlaneOffsetSigmaMm
                Source.FRAME_PLANE -> c.framePlaneOffsetSigmaMm
                Source.BOTH -> maxOf(c.pupilPlaneOffsetSigmaMm, c.framePlaneOffsetSigmaMm)
            }
        val depth = valueMm * offsetSigma / c.planeDepthMm
        val yaw = valueMm * (1 - cos(Math.toRadians(c.yawDeg)))
        val sumSq = listOf(loc, calib, scale, depth, yaw, convergenceMm).sumOf { it * it }
        return policy.coverageFactor * sqrt(sumSq)
    }
}
