package br.com.gavision.afericao.optical

import kotlin.math.atan
import kotlin.math.sin

/**
 * Converte a DP medida com fixacao a distancia finita (o paciente olha a camera) para DP de longe.
 * Modelo: cada olho gira em torno do centro de rotacao, a [PUPIL_TO_ROTATION_CENTER_MM] atras da pupila;
 * ao convergir, a pupila se desloca nasalmente r*sin(theta). Parametros anatomicos medios (incerteza propria).
 */
object Convergence {
    const val PUPIL_TO_ROTATION_CENTER_MM = 10.0
    const val ROTATION_CENTER_TO_APEX_MM = 13.5

    /** Aproximacao da distancia entre o centro de rotacao e a camera, a partir da distancia ao plano da pupila. */
    fun nearToFarPd(
        measuredPdMm: Double,
        fixationDistanceToPupilPlaneMm: Double,
    ): Double {
        val l = fixationDistanceToPupilPlaneMm + PUPIL_TO_ROTATION_CENTER_MM
        val theta = atan((measuredPdMm / 2) / l)
        return measuredPdMm + 2 * PUPIL_TO_ROTATION_CENTER_MM * sin(theta)
    }

    /** Incerteza propagada (mm) para variacao de +-[radiusUncertaintyMm] no raio pupila-centro de rotacao. */
    fun uncertaintyMm(
        measuredPdMm: Double,
        fixationDistanceToPupilPlaneMm: Double,
        radiusUncertaintyMm: Double,
    ): Double {
        val l = fixationDistanceToPupilPlaneMm + PUPIL_TO_ROTATION_CENTER_MM
        return 2 * radiusUncertaintyMm * sin(atan((measuredPdMm / 2) / l))
    }
}
