package br.com.gavision.afericao.calibration

import br.com.gavision.afericao.core.LinearAlgebra
import br.com.gavision.afericao.core.Vec3

/**
 * Refinamento conjunto (Levenberg-Marquardt) de fx, fy, cx, cy, k1, k2 e das poses de todas as vistas,
 * minimizando o erro de reprojecao em pixels. Jacobiano numerico (diferencas centrais).
 */
internal class BundleRefiner(private val views: List<TargetView>) {
    fun refine(
        k0: CameraIntrinsics,
        poses0: List<PlanePose>,
    ): Pair<CameraIntrinsics, List<PlanePose>> {
        var state = State(pack(k0, poses0), LAMBDA_START, cost(residuals(pack(k0, poses0), k0)))
        repeat(MAX_ITERATIONS) {
            state = step(state, k0) ?: return unpack(state.x, k0)
        }
        return unpack(state.x, k0)
    }

    private class State(val x: DoubleArray, val lambda: Double, val cost: Double)

    /** Um passo LM; null quando nao ha mais melhora significativa. */
    private fun step(
        s: State,
        k0: CameraIntrinsics,
    ): State? {
        val r = residuals(s.x, k0)
        val j = jacobian(s.x, k0)
        val n = s.x.size
        val jtj = Array(n) { a -> DoubleArray(n) { b -> j.indices.sumOf { j[it][a] * j[it][b] } } }
        val jtr = DoubleArray(n) { a -> j.indices.sumOf { j[it][a] * r[it] } }
        var lambda = s.lambda
        repeat(MAX_DAMPING_TRIES) {
            val damped = Array(n) { i -> jtj[i].copyOf().also { it[i] *= 1 + lambda } }
            val delta = LinearAlgebra.solve(damped, DoubleArray(n) { -jtr[it] }) ?: return null
            val candidate = DoubleArray(n) { s.x[it] + delta[it] }
            val c = cost(residuals(candidate, k0))
            if (c < s.cost) {
                val significant = s.cost - c > CONVERGENCE_EPS * (1 + c)
                return if (significant) State(candidate, maxOf(lambda / LAMBDA_FACTOR, LAMBDA_MIN), c) else null
            }
            lambda *= LAMBDA_FACTOR
        }
        return null
    }

    private fun cost(r: DoubleArray) = r.sumOf { it * it }

    private fun pack(
        k: CameraIntrinsics,
        poses: List<PlanePose>,
    ): DoubleArray {
        val out = ArrayList<Double>(INTRINSIC_PARAMS + poses.size * POSE_PARAMS)
        out += listOf(k.fx, k.fy, k.cx, k.cy, k.k1, k.k2)
        for (p in poses) {
            val rv = Rodrigues.toVector(p.rotation)
            out += listOf(rv.x, rv.y, rv.z, p.translation.x, p.translation.y, p.translation.z)
        }
        return out.toDoubleArray()
    }

    private fun intrinsicsOf(
        x: DoubleArray,
        k0: CameraIntrinsics,
    ) = k0.copy(fx = x[0], fy = x[1], cx = x[2], cy = x[3], k1 = x[4], k2 = x[5])

    private fun poseOf(
        x: DoubleArray,
        i: Int,
    ): PlanePose {
        val o = INTRINSIC_PARAMS + i * POSE_PARAMS
        return PlanePose(
            Rodrigues.toMatrix(Vec3(x[o], x[o + 1], x[o + 2])),
            Vec3(x[o + T0], x[o + T0 + 1], x[o + T0 + 2]),
        )
    }

    private fun unpack(
        x: DoubleArray,
        k0: CameraIntrinsics,
    ) = intrinsicsOf(x, k0) to views.indices.map { poseOf(x, it) }

    private fun residuals(
        x: DoubleArray,
        k0: CameraIntrinsics,
    ): DoubleArray {
        val k = intrinsicsOf(x, k0)
        val out = ArrayList<Double>()
        for ((vi, v) in views.withIndex()) {
            val pose = poseOf(x, vi)
            for (i in v.target.indices) {
                val p = k.project(pose.toCamera(v.target[i]))
                out += p.x - v.image[i].x
                out += p.y - v.image[i].y
            }
        }
        return out.toDoubleArray()
    }

    private fun jacobian(
        x: DoubleArray,
        k0: CameraIntrinsics,
    ): Array<DoubleArray> {
        val m = residuals(x, k0).size
        val j = Array(m) { DoubleArray(x.size) }
        for (c in x.indices) {
            val h = maxOf(kotlin.math.abs(x[c]) * REL_STEP, ABS_STEP)
            val xp = x.copyOf().also { it[c] += h }
            val xm = x.copyOf().also { it[c] -= h }
            val rp = residuals(xp, k0)
            val rm = residuals(xm, k0)
            for (r in 0 until m) j[r][c] = (rp[r] - rm[r]) / (2 * h)
        }
        return j
    }

    private companion object {
        const val INTRINSIC_PARAMS = 6
        const val POSE_PARAMS = 6
        const val T0 = 3
        const val MAX_ITERATIONS = 60
        const val MAX_DAMPING_TRIES = 12
        const val LAMBDA_START = 1e-3
        const val LAMBDA_MIN = 1e-9
        const val LAMBDA_FACTOR = 10.0
        const val CONVERGENCE_EPS = 1e-12
        const val REL_STEP = 1e-6
        const val ABS_STEP = 1e-7
    }
}
