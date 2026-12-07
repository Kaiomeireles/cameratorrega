package br.com.gavision.afericao.framing

import br.com.gavision.afericao.core.Vec2

/** Transformacao afim 2D: x' = a*x + b*y + e ; y' = c*x + d*y + f. */
data class Affine(
    val a: Double,
    val b: Double,
    val c: Double,
    val d: Double,
    val e: Double,
    val f: Double,
) {
    fun apply(p: Vec2) = Vec2(a * p.x + b * p.y + e, c * p.x + d * p.y + f)

    /** this aplicada DEPOIS de [first]. */
    fun after(first: Affine) =
        Affine(
            a * first.a + b * first.c,
            a * first.b + b * first.d,
            c * first.a + d * first.c,
            c * first.b + d * first.d,
            a * first.e + b * first.f + e,
            c * first.e + d * first.f + f,
        )

    val determinant: Double get() = a * d - b * c

    fun inverse(): Affine {
        val det = determinant
        require(kotlin.math.abs(det) > 0.0) { "transformacao singular" }
        val ia = d / det
        val ib = -b / det
        val ic = -c / det
        val id = a / det
        return Affine(ia, ib, ic, id, -(ia * e + ib * f), -(ic * e + id * f))
    }

    companion object {
        val IDENTITY = Affine(1.0, 0.0, 0.0, 1.0, 0.0, 0.0)
    }
}
