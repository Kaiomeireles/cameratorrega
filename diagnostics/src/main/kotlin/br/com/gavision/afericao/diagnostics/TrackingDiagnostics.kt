package br.com.gavision.afericao.diagnostics

import br.com.gavision.afericao.core.Vec2
import kotlin.math.sqrt

data class TrackingStatus(
    val facesNow: Int,
    val landmarksNow: Int,
    val losses: Int,
    /** Segundos desde que o rosto sumiu (0 se presente). */
    val currentLossSeconds: Double,
    /** Duracao da ultima perda ate a recuperacao (s); null se nunca recuperou. */
    val lastRecoverySeconds: Double?,
    val framesProcessed: Long,
)

/** Estabilidade de um ponto: variacao quadro a quadro (px) e desvio-padrao na janela. */
data class PointStability(val lastDeltaPx: Double, val rmsDeltaPx: Double)

/**
 * Perda e recuperacao do rastreamento, e variacao entre quadros dos pontos monitorados.
 * Nao inventa: contadores so mudam com observacoes reais.
 */
class TrackingDiagnostics(private val window: Int = 30) {
    private var present = false
    private var lostAt = 0.0
    private var losses = 0
    private var lastRecovery: Double? = null
    private var frames = 0L
    private var faces = 0
    private var landmarks = 0
    private val last = HashMap<String, Vec2>()
    private val deltas = HashMap<String, ArrayDeque<Double>>()

    fun observe(
        faceCount: Int,
        landmarkCount: Int,
        timeSeconds: Double,
    ) {
        frames++
        faces = faceCount
        landmarks = landmarkCount
        val now = faceCount > 0
        if (present && !now) {
            losses++
            lostAt = timeSeconds
        } else if (!present && now && losses > 0) {
            lastRecovery = timeSeconds - lostAt
        }
        present = now
    }

    fun point(
        name: String,
        p: Vec2?,
    ) {
        if (p == null) {
            last.remove(name)
            return
        }
        val prev = last[name]
        last[name] = p
        if (prev != null) {
            val q = deltas.getOrPut(name) { ArrayDeque() }
            q.addLast(p.distanceTo(prev))
            if (q.size > window) q.removeFirst()
        }
    }

    fun stability(name: String): PointStability? {
        val q = deltas[name]?.takeIf { it.isNotEmpty() } ?: return null
        return PointStability(q.last(), sqrt(q.sumOf { it * it } / q.size))
    }

    fun status(timeSeconds: Double) =
        TrackingStatus(
            faces,
            landmarks,
            losses,
            if (!present && losses > 0) timeSeconds - lostAt else 0.0,
            lastRecovery,
            frames,
        )

    fun reset() {
        present = false
        losses = 0
        lastRecovery = null
        frames = 0
        last.clear()
        deltas.clear()
    }
}
