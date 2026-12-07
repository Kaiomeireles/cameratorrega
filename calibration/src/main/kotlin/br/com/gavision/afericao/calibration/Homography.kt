package br.com.gavision.afericao.calibration

import br.com.gavision.afericao.core.LinearAlgebra
import br.com.gavision.afericao.core.Vec2
import br.com.gavision.afericao.core.Vec3
import kotlin.math.sqrt

/** Homografia H tal que pixel ~ H * (X, Y, 1) para pontos de um plano. */
class Homography(val h: Mat3) {
    fun map(p: Vec2): Vec2 {
        val v = h * Vec3(p.x, p.y, 1.0)
        return Vec2(v.x / v.z, v.y / v.z)
    }

    companion object {
        private const val MIN_POINTS = 4
        private const val H_SCALE = 1.0

        /** DLT normalizado (Hartley). Retorna null se degenerado (pontos colineares, poucos pontos). */
        fun estimate(
            plane: List<Vec2>,
            image: List<Vec2>,
        ): Homography? {
            require(plane.size == image.size) { "listas de pontos com tamanhos diferentes" }
            if (plane.size < MIN_POINTS) return null
            val tp = normalization(plane)
            val ti = normalization(image)
            val rows = ArrayList<DoubleArray>()
            val rhs = ArrayList<Double>()
            for (i in plane.indices) {
                val p = tp.apply(plane[i])
                val q = ti.apply(image[i])
                rows += doubleArrayOf(p.x, p.y, 1.0, 0.0, 0.0, 0.0, -q.x * p.x, -q.x * p.y)
                rhs += q.x
                rows += doubleArrayOf(0.0, 0.0, 0.0, p.x, p.y, 1.0, -q.y * p.x, -q.y * p.y)
                rhs += q.y
            }
            val s = LinearAlgebra.leastSquares(rows.toTypedArray(), rhs.toDoubleArray()) ?: return null
            val hn = Mat3(s + H_SCALE)
            val h = ti.inverse() * hn * tp.matrix
            return Homography(h)
        }

        private class Norm(val cx: Double, val cy: Double, val s: Double) {
            val matrix = Mat3(doubleArrayOf(s, 0.0, -s * cx, 0.0, s, -s * cy, 0.0, 0.0, 1.0))

            fun apply(p: Vec2) = Vec2((p.x - cx) * s, (p.y - cy) * s)

            fun inverse() = checkNotNull(matrix.inverse())
        }

        private fun normalization(pts: List<Vec2>): Norm {
            val cx = pts.sumOf { it.x } / pts.size
            val cy = pts.sumOf { it.y } / pts.size
            val meanDist = pts.sumOf { sqrt((it.x - cx) * (it.x - cx) + (it.y - cy) * (it.y - cy)) } / pts.size
            return Norm(cx, cy, if (meanDist > 0) sqrt(2.0) / meanDist else 1.0)
        }
    }
}
