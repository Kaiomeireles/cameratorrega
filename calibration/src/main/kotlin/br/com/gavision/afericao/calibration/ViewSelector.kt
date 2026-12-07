package br.com.gavision.afericao.calibration

import br.com.gavision.afericao.core.Vec2
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sqrt

enum class ViewVerdict(val message: String) {
    ACCEPTED("Vista registrada"),
    NOT_FOUND("Tabuleiro nao encontrado"),
    MOVING("Segure o tabuleiro parado"),
    TOO_SIMILAR("Mude a posicao ou a inclinacao do tabuleiro"),
}

data class SelectorConfig(
    /** Deslocamento medio maximo dos cantos entre duas deteccoes seguidas para considerar o tabuleiro parado (px). */
    val maxStillnessPx: Double = 1.0,
    val minCenterShift: Double = 0.08,
    val minScaleChange: Double = 0.12,
    val minTiltChange: Double = 0.08,
)

/**
 * Uma vista aceita, com a assinatura geometrica usada para exigir variedade.
 * [spec] e a grade como o detector a viu (pode estar girada 90 graus em relacao a configurada).
 */
class AcceptedView(val corners: List<Vec2>, val signature: Signature, val spec: BoardSpec)

class Signature(val cx: Double, val cy: Double, val scale: Double, val tiltX: Double, val tiltY: Double)

/**
 * Decide quais deteccoes do tabuleiro entram na calibracao. Zhang so identifica os intrinsecos se as vistas
 * variarem em posicao, distancia e inclinacao; vistas quase iguais so repetem a mesma equacao.
 */
class SelectorState(
    private val board: BoardSpec,
    private val width: Int,
    private val height: Int,
    private val config: SelectorConfig = SelectorConfig(),
) {
    private val accepted = ArrayList<AcceptedView>()
    private var previous: List<Vec2>? = null

    val views: List<AcceptedView> get() = accepted
    val count: Int get() = accepted.size

    fun reset() {
        accepted.clear()
        previous = null
    }

    fun offer(
        corners: List<Vec2>?,
        spec: BoardSpec = board,
    ): ViewVerdict {
        if (corners == null) {
            previous = null
            return ViewVerdict.NOT_FOUND
        }
        val prev = previous
        previous = corners
        if (corners.size != spec.cornerCount || !isStill(prev, corners)) return ViewVerdict.MOVING
        val sig = signatureOf(corners, spec)
        if (accepted.any { !isNovel(sig, it.signature) }) return ViewVerdict.TOO_SIMILAR
        accepted.add(AcceptedView(corners, sig, spec))
        previous = null
        return ViewVerdict.ACCEPTED
    }

    private fun isStill(
        prev: List<Vec2>?,
        now: List<Vec2>,
    ): Boolean = prev != null && prev.size == now.size && meanShift(prev, now) <= config.maxStillnessPx

    private fun meanShift(
        a: List<Vec2>,
        b: List<Vec2>,
    ): Double = a.indices.sumOf { hypot(a[it].x - b[it].x, a[it].y - b[it].y) } / a.size

    private fun isNovel(
        a: Signature,
        b: Signature,
    ): Boolean =
        hypot(a.cx - b.cx, a.cy - b.cy) >= config.minCenterShift ||
            abs(ln(a.scale / b.scale)) >= config.minScaleChange ||
            hypot(a.tiltX - b.tiltX, a.tiltY - b.tiltY) >= config.minTiltChange

    /** Cantos em ordem linha a linha: primeira linha = 0 until cols. */
    private fun signatureOf(
        c: List<Vec2>,
        spec: BoardSpec,
    ): Signature {
        val cols = spec.cols
        val rows = spec.rows
        val tl = c[0]
        val tr = c[cols - 1]
        val bl = c[(rows - 1) * cols]
        val br = c[c.size - 1]
        val top = dist(tl, tr)
        val bottom = dist(bl, br)
        val left = dist(tl, bl)
        val right = dist(tr, br)
        val area = abs((tr.x - tl.x) * (bl.y - tl.y) - (tr.y - tl.y) * (bl.x - tl.x))
        val diag = sqrt(width.toDouble() * height)
        return Signature(
            cx = c.sumOf { it.x } / c.size / width,
            cy = c.sumOf { it.y } / c.size / height,
            scale = sqrt(area) / diag,
            tiltX = ln(top / bottom),
            tiltY = ln(left / right),
        )
    }

    private fun dist(
        a: Vec2,
        b: Vec2,
    ) = hypot(a.x - b.x, a.y - b.y)
}
