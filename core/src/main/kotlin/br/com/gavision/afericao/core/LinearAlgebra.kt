package br.com.gavision.afericao.core

import kotlin.math.abs

/** Algebra linear minima, sem dependencias, suficiente para homografia e calibracao. */
object LinearAlgebra {
    private const val SINGULAR_EPS = 1e-12

    /**
     * Resolve A x = b por eliminacao de Gauss com pivoteamento parcial.
     * @return solucao, ou null se a matriz for (quase) singular.
     */
    fun solve(
        a: Array<DoubleArray>,
        b: DoubleArray,
    ): DoubleArray? {
        val n = b.size
        val m = Array(n) { i -> a[i].copyOf(n + 1).also { it[n] = b[i] } }
        for (col in 0 until n) {
            var pivot = col
            for (r in col + 1 until n) if (abs(m[r][col]) > abs(m[pivot][col])) pivot = r
            if (abs(m[pivot][col]) < SINGULAR_EPS) return null
            m[col] = m[pivot].also { m[pivot] = m[col] }
            for (r in col + 1 until n) {
                val f = m[r][col] / m[col][col]
                for (c in col..n) m[r][c] -= f * m[col][c]
            }
        }
        val x = DoubleArray(n)
        for (i in n - 1 downTo 0) {
            var s = m[i][n]
            for (j in i + 1 until n) s -= m[i][j] * x[j]
            x[i] = s / m[i][i]
        }
        return x
    }

    /** Minimos quadrados via equacoes normais (A^T A) x = A^T b. */
    fun leastSquares(
        a: Array<DoubleArray>,
        b: DoubleArray,
    ): DoubleArray? {
        val n = a[0].size
        val ata = Array(n) { i -> DoubleArray(n) { j -> a.indices.sumOf { a[it][i] * a[it][j] } } }
        val atb = DoubleArray(n) { i -> a.indices.sumOf { a[it][i] * b[it] } }
        return solve(ata, atb)
    }
}
