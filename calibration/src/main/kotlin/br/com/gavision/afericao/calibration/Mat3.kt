package br.com.gavision.afericao.calibration

import br.com.gavision.afericao.core.Vec3
import kotlin.math.abs

/** Matriz 3x3 imutavel (linha-principal). */
class Mat3(val m: DoubleArray) {
    init {
        require(m.size == SIZE) { "Mat3 exige 9 elementos" }
    }

    operator fun get(
        r: Int,
        c: Int,
    ) = m[r * COLS + c]

    operator fun times(o: Mat3) =
        Mat3(DoubleArray(SIZE) { i -> (0 until COLS).sumOf { k -> this[i / COLS, k] * o[k, i % COLS] } })

    operator fun times(v: Vec3) =
        Vec3(
            this[0, 0] * v.x + this[0, 1] * v.y + this[0, 2] * v.z,
            this[1, 0] * v.x + this[1, 1] * v.y + this[1, 2] * v.z,
            this[2, 0] * v.x + this[2, 1] * v.y + this[2, 2] * v.z,
        )

    fun col(c: Int) = Vec3(this[0, c], this[1, c], this[2, c])

    fun transpose() = Mat3(DoubleArray(SIZE) { i -> this[i % COLS, i / COLS] })

    fun determinant() =
        this[0, 0] * (this[1, 1] * this[2, 2] - this[1, 2] * this[2, 1]) -
            this[0, 1] * (this[1, 0] * this[2, 2] - this[1, 2] * this[2, 0]) +
            this[0, 2] * (this[1, 0] * this[2, 1] - this[1, 1] * this[2, 0])

    /** @return inversa, ou null se singular. */
    fun inverse(): Mat3? {
        val d = determinant()
        if (abs(d) < SINGULAR_EPS) return null

        fun c(
            r: Int,
            cc: Int,
        ): Double {
            val rows = (0..2).filter { it != r }
            val cols = (0..2).filter { it != cc }
            val minor =
                this[rows[0], cols[0]] * this[rows[1], cols[1]] -
                    this[rows[0], cols[1]] * this[rows[1], cols[0]]
            return if ((r + cc) % 2 == 0) minor else -minor
        }
        return Mat3(DoubleArray(SIZE) { i -> c(i % COLS, i / COLS) / d })
    }

    companion object {
        private const val SIZE = 9
        private const val COLS = 3
        private const val SINGULAR_EPS = 1e-14

        fun fromColumns(
            a: Vec3,
            b: Vec3,
            c: Vec3,
        ) = Mat3(doubleArrayOf(a.x, b.x, c.x, a.y, b.y, c.y, a.z, b.z, c.z))
    }
}
