package br.com.gavision.afericao.tracking

import br.com.gavision.afericao.core.Vec2
import kotlin.math.sqrt

/** Ponto estabilizado com o quao instavel ele esta (jitter) e se e dado atual ou retido. */
data class StablePoint(val position: Vec2, val jitterPx: Double, val held: Boolean)

/**
 * Estabilizacao temporal por ponto (One Euro, em px de captura) e deteccao de instabilidade.
 * - Perda de deteccao: retem o ultimo valor por [holdSeconds], marcado como `held`;
 *   depois zera (nunca devolve dado velho).
 * - [jitterPx]: desvio-padrao do ruido residual (distancia ao valor filtrado) na janela recente.
 */
class LandmarkStabilizer(
    private val minCutoffHz: Double = 1.2,
    private val beta: Double = 0.03,
    private val holdSeconds: Double = 0.3,
    private val windowSize: Int = 15,
) {
    private class Track(minCutoff: Double, beta: Double) {
        val fx = OneEuroFilter(minCutoff, beta)
        val fy = OneEuroFilter(minCutoff, beta)
        val residuals = ArrayDeque<Double>()
        var last: Vec2? = null
        var lastSeen = 0.0
    }

    private val tracks = HashMap<Int, Track>()

    /** @param raw posicao bruta (px) ou null se o ponto nao foi detectado neste quadro */
    fun update(
        id: Int,
        raw: Vec2?,
        timeSeconds: Double,
    ): StablePoint? {
        val t = tracks.getOrPut(id) { Track(minCutoffHz, beta) }
        if (raw == null) return heldOrNull(t, timeSeconds)
        val filtered = Vec2(t.fx.filter(raw.x, timeSeconds), t.fy.filter(raw.y, timeSeconds))
        t.residuals.addLast(raw.distanceTo(filtered))
        if (t.residuals.size > windowSize) t.residuals.removeFirst()
        t.last = filtered
        t.lastSeen = timeSeconds
        val jitter = sqrt(t.residuals.sumOf { it * it } / t.residuals.size)
        return StablePoint(filtered, jitter, held = false)
    }

    private fun heldOrNull(
        t: Track,
        now: Double,
    ): StablePoint? {
        val last = t.last ?: return null
        if (now - t.lastSeen > holdSeconds) {
            t.fx.reset()
            t.fy.reset()
            t.residuals.clear()
            t.last = null
            return null
        }
        return StablePoint(last, Double.NaN, held = true)
    }

    fun reset() = tracks.clear()
}
