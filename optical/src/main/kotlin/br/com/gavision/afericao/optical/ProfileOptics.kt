package br.com.gavision.afericao.optical

import br.com.gavision.afericao.core.Vec2
import kotlin.math.abs
import kotlin.math.atan2

/**
 * Medidas que exigem vista LATERAL ou SUPERIOR. Coordenadas em mm no plano da vista:
 * x = para a frente do paciente (afastando-se do rosto), y = para baixo. Camera lateral nivelada (gravidade = y).
 */
object ProfileOptics {
    /**
     * Angulo pantoscopico: inclinacao do plano da lente em relacao a vertical. Positivo quando a borda inferior
     * esta mais proxima do rosto que a superior (convencao usual de armacao).
     */
    fun pantoscopicAngleDegrees(
        lensTop: Vec2,
        lensBottom: Vec2,
    ): Double {
        val dy = lensBottom.y - lensTop.y
        require(abs(dy) > 0.0) { "pontos da lente na mesma altura" }
        val dx = lensBottom.x - lensTop.x // negativo = borda inferior mais perto do rosto
        return Math.toDegrees(atan2(-dx, dy))
    }

    /** Distancia vertice: da face posterior da lente ao apice corneano, na altura do olhar primario. */
    fun vertexDistanceMm(
        corneaApex: Vec2,
        lensBackAtSameHeight: Vec2,
    ): Double {
        require(abs(corneaApex.y - lensBackAtSameHeight.y) < SAME_HEIGHT_TOLERANCE_MM) {
            "apice da cornea e lente devem estar na mesma altura"
        }
        return lensBackAtSameHeight.x - corneaApex.x
    }

    /**
     * Angulo de curvatura (wrap) a partir da vista superior: angulo entre a corda da lente (borda nasal -> temporal)
     * e a linha frontal que une as duas bordas nasais.
     * Coordenadas: x ao longo da face (direita do paciente), y para frente.
     */
    fun wrapAngleDegrees(
        lensNasalEdge: Vec2,
        lensTemporalEdge: Vec2,
    ): Double {
        val d = lensTemporalEdge - lensNasalEdge
        return abs(Math.toDegrees(atan2(d.y, abs(d.x))))
    }

    private const val SAME_HEIGHT_TOLERANCE_MM = 1.0
}
