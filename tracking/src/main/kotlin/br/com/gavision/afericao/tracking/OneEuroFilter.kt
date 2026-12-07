package br.com.gavision.afericao.tracking

import kotlin.math.PI
import kotlin.math.abs

/**
 * Filtro One Euro (Casiez, Roussel, Vogel; CHI 2012): suaviza forte quando parado (tira o tremor) e quase nada
 * quando ha movimento real (sem atraso). [minCutoffHz] controla o tremor em repouso; [beta] a reatividade.
 */
class OneEuroFilter(
    private val minCutoffHz: Double = 1.0,
    private val beta: Double = 0.02,
    private val derivativeCutoffHz: Double = 1.0,
) {
    private var lastValue: Double? = null
    private var lastDerivative = 0.0
    private var lastTime = 0.0

    fun reset() {
        lastValue = null
    }

    /** @param timeSeconds instante da amostra, estritamente crescente. */
    fun filter(
        value: Double,
        timeSeconds: Double,
    ): Double {
        val prev = lastValue
        if (prev == null) {
            lastValue = value
            lastTime = timeSeconds
            lastDerivative = 0.0
            return value
        }
        val dt = timeSeconds - lastTime
        if (dt <= 0.0) return prev
        val rawDerivative = (value - prev) / dt
        lastDerivative += alpha(derivativeCutoffHz, dt) * (rawDerivative - lastDerivative)
        val cutoff = minCutoffHz + beta * abs(lastDerivative)
        val out = prev + alpha(cutoff, dt) * (value - prev)
        lastValue = out
        lastTime = timeSeconds
        return out
    }

    private fun alpha(
        cutoffHz: Double,
        dt: Double,
    ): Double {
        val tau = 1.0 / (2 * PI * cutoffHz)
        return 1.0 / (1.0 + tau / dt)
    }
}
