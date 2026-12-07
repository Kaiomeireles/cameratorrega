package br.com.gavision.afericao.optical

import br.com.gavision.afericao.core.Vec2

/**
 * Retangulo de boxing (ISO 8624) de uma lente, em mm, no sistema alinhado a armacao
 * (x para a direita da imagem, y para baixo).
 */
data class BoxingRect(val left: Double, val top: Double, val right: Double, val bottom: Double) {
    val width: Double get() = right - left
    val height: Double get() = bottom - top
    val center: Vec2 get() = Vec2((left + right) / 2, (top + bottom) / 2)

    companion object {
        fun of(points: List<Vec2>): BoxingRect {
            require(points.size >= 3) { "contorno com menos de 3 pontos" }
            return BoxingRect(
                points.minOf { it.x },
                points.minOf { it.y },
                points.maxOf { it.x },
                points.maxOf { it.y },
            )
        }
    }
}

/**
 * Entrada frontal ja em mm no plano de medida (PlanePose + correcao de profundidade).
 * "ImageLeft" = lado esquerdo da IMAGEM = olho DIREITO do paciente.
 * [frameRollRadians] = giro da armacao em relacao aos eixos do plano (do detector de armacao).
 */
data class FrontalPoints(
    val pupilImageLeft: Vec2,
    val pupilImageRight: Vec2,
    val lensContourImageLeft: List<Vec2>,
    val lensContourImageRight: List<Vec2>,
    val frameRollRadians: Double = 0.0,
)

/** Medidas de uma lente/olho. Descentracao > 0: pupila mais proxima do nariz que o centro do boxing. */
data class EyeMeasures(
    val monocularPd: Double,
    val pupilHeight: Double,
    val lensWidthA: Double,
    val lensHeightB: Double,
    val effectiveDiameter: Double,
    val decentration: Double,
    val minBlankDiameter: Double,
)

data class FrontalMeasures(
    val patientRight: EyeMeasures,
    val patientLeft: EyeMeasures,
    val binocularPd: Double,
    val bridgeDbl: Double,
    val frameWidth: Double,
    val frameHeight: Double,
    val pdAsymmetry: Double,
    val heightAsymmetry: Double,
)
