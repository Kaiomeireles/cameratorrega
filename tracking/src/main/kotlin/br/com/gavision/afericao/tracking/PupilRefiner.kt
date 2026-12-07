package br.com.gavision.afericao.tracking

import br.com.gavision.afericao.core.Vec2
import kotlin.math.hypot
import kotlin.math.sqrt

/** Recorte em tons de cinza (0..255), linha-principal. Ex.: janela em torno da iris vinda do MediaPipe. */
class GrayPatch(val width: Int, val height: Int, val data: IntArray) {
    init {
        require(data.size == width * height) { "tamanho incompativel" }
    }

    operator fun get(
        x: Int,
        y: Int,
    ) = data[y * width + x]
}

data class PupilEstimate(
    /** Centro em coordenadas do recorte, com precisao sub-pixel. */
    val center: Vec2,
    /** 0..1: quao dominante e o maximo do objetivo frente a media (confianca da localizacao). */
    val confidence: Double,
)

/**
 * Refinador proprio do centro da pupila/iris: objetivo de gradientes de Timm & Barth (2011) — o centro maximiza o
 * alinhamento entre vetores deslocamento e gradientes da imagem — ponderado por escuridao; gradientes de pixels
 * saturados (reflexo/brilho em lentes) sao ignorados. Refinamento sub-pixel por parabola.
 * O ponto do MediaPipe serve de chute inicial/limite de busca; nao e tratado como medida.
 */
object PupilRefiner {
    private const val GRADIENT_PERCENTILE_K = 0.3
    private const val SATURATION = 245

    /** @param searchRadiusPx raio em volta de [seed] onde o centro pode estar. */
    fun refine(
        patch: GrayPatch,
        seed: Vec2,
        searchRadiusPx: Int,
    ): PupilEstimate? {
        val w = patch.width
        val h = patch.height
        if (w < MIN_SIZE || h < MIN_SIZE) return null
        val grads = significantGradients(patch)
        if (grads.isEmpty()) return null
        val x0 = (seed.x.toInt() - searchRadiusPx).coerceAtLeast(1)
        val x1 = (seed.x.toInt() + searchRadiusPx).coerceAtMost(w - 2)
        val y0 = (seed.y.toInt() - searchRadiusPx).coerceAtLeast(1)
        val y1 = (seed.y.toInt() + searchRadiusPx).coerceAtMost(h - 2)
        if (x1 <= x0 || y1 <= y0) return null
        val gw = x1 - x0 + 1
        val gh = y1 - y0 + 1
        val score = Array(gh) { DoubleArray(gw) }
        var best = -1.0
        var bx = 0
        var by = 0
        var sum = 0.0
        for (cy in y0..y1) for (cx in x0..x1) {
            val s = objective(patch, grads, cx, cy)
            score[cy - y0][cx - x0] = s
            sum += s
            if (s > best) {
                best = s
                bx = cx
                by = cy
            }
        }
        if (best <= 0.0) return null
        val sub =
            Vec2(
                bx + parabola(score, bx - x0, by - y0, horizontal = true),
                by + parabola(score, bx - x0, by - y0, horizontal = false),
            )
        val mean = sum / (gw * gh)
        return PupilEstimate(sub, (1 - mean / best).coerceIn(0.0, 1.0))
    }

    private class Grad(val x: Int, val y: Int, val gx: Double, val gy: Double)

    private fun significantGradients(p: GrayPatch): List<Grad> {
        val all = ArrayList<Grad>()
        val mags = ArrayList<Double>()
        for (y in 1 until p.height - 1) for (x in 1 until p.width - 1) {
            if (p[x, y] >= SATURATION) continue
            val gx = (p[x + 1, y] - p[x - 1, y]) / 2.0
            val gy = (p[x, y + 1] - p[x, y - 1]) / 2.0
            val m = hypot(gx, gy)
            all += Grad(x, y, gx, gy)
            mags += m
        }
        if (all.isEmpty()) return emptyList()
        val mean = mags.average()
        val std = sqrt(mags.sumOf { (it - mean) * (it - mean) } / mags.size)
        val threshold = GRADIENT_PERCENTILE_K * std + mean
        return all.indices.filter { mags[it] > threshold }.map {
            val g = all[it]
            Grad(g.x, g.y, g.gx / mags[it], g.gy / mags[it])
        }
    }

    private fun objective(
        p: GrayPatch,
        grads: List<Grad>,
        cx: Int,
        cy: Int,
    ): Double {
        var total = 0.0
        for (g in grads) {
            val dx = (g.x - cx).toDouble()
            val dy = (g.y - cy).toDouble()
            val len = hypot(dx, dy)
            if (len == 0.0) continue
            val dot = (dx * g.gx + dy * g.gy) / len
            if (dot > 0) total += dot * dot
        }
        val darkness = (MAX_GRAY - p[cx, cy]).toDouble()
        return total * darkness
    }

    private fun parabola(
        score: Array<DoubleArray>,
        ix: Int,
        iy: Int,
        horizontal: Boolean,
    ): Double {
        val (a, b, c) =
            if (horizontal) {
                if (ix <= 0 || ix >= score[0].size - 1) return 0.0
                Triple(score[iy][ix - 1], score[iy][ix], score[iy][ix + 1])
            } else {
                if (iy <= 0 || iy >= score.size - 1) return 0.0
                Triple(score[iy - 1][ix], score[iy][ix], score[iy + 1][ix])
            }
        val den = a - 2 * b + c
        return if (den == 0.0) 0.0 else (HALF * (a - c) / den).coerceIn(-HALF, HALF)
    }

    private const val MIN_SIZE = 5
    private const val HALF = 0.5
    private const val MAX_GRAY = 255
}
