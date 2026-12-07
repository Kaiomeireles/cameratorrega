package br.com.gavision.afericao.calibration

import br.com.gavision.afericao.core.LinearAlgebra
import br.com.gavision.afericao.core.Vec2
import br.com.gavision.afericao.core.Vec3
import kotlin.math.sqrt

/** Uma vista do alvo plano: cantos no alvo (mm) e suas deteccoes na imagem (px). */
class TargetView(val target: List<Vec2>, val image: List<Vec2>)

sealed interface CalibrationOutcome {
    data class Success(val intrinsics: CameraIntrinsics, val poses: List<PlanePose>) : CalibrationOutcome

    data class Failure(val reason: String) : CalibrationOutcome
}

/**
 * Calibracao intrinseca por alvo plano (Zhang, 2000): forma fechada para fx, fy, cx, cy a partir de >= 3 vistas
 * e k1, k2 lineares como inicializacao, seguida de refinamento conjunto Levenberg-Marquardt (BundleRefiner).
 * Assume skew = 0. Mede o RMS de reprojecao real. NAO substitui validacao com alvo independente.
 */
class IntrinsicCalibrator(private val width: Int, private val height: Int) {
    fun calibrate(views: List<TargetView>): CalibrationOutcome {
        if (views.size < MIN_VIEWS) {
            return CalibrationOutcome.Failure(
                "minimo de $MIN_VIEWS vistas, recebidas ${views.size}",
            )
        }
        var k1 = 0.0
        var k2 = 0.0
        var result: CameraIntrinsics? = null
        var poses: List<PlanePose> = emptyList()
        repeat(OUTER_ITERATIONS) {
            val k = result
            val pts = views.map { v -> if (k == null) v.image else v.image.map { undistortPixel(it, k) } }
            val hs =
                views.indices.map {
                    Homography.estimate(views[it].target, pts[it]) ?: return fail("homografia degenerada")
                }
            val base = closedForm(hs) ?: return fail("sistema de intrinsecos singular (vistas pouco variadas)")
            val withK = base.copy(k1 = k1, k2 = k2)
            poses = hs.map { poseFromHomography(it, withK.matrix) ?: return fail("pose invalida") }
            val dist = estimateRadial(views, withK, poses) ?: return fail("distorcao nao estimavel")
            k1 = dist.first
            k2 = dist.second
            result = withK.copy(k1 = k1, k2 = k2)
        }
        val (refinedK, refinedPoses) = BundleRefiner(views).refine(checkNotNull(result), poses)
        val rms = reprojectionRms(views, refinedK, refinedPoses)
        return CalibrationOutcome.Success(refinedK.copy(rmsReprojectionPx = rms), refinedPoses)
    }

    private fun fail(msg: String) = CalibrationOutcome.Failure(msg)

    private fun undistortPixel(
        p: Vec2,
        k: CameraIntrinsics,
    ): Vec2 {
        val n = k.undistortToNormalized(p)
        return Vec2(k.fx * n.x + k.cx, k.fy * n.y + k.cy)
    }

    private fun closedForm(hs: List<Homography>): CameraIntrinsics? {
        val rows = ArrayList<DoubleArray>()
        val rhs = ArrayList<Double>()
        for (h in hs) {
            val h1 = h.h.col(0)
            val h2 = h.h.col(1)
            val v12 = v(h1, h2)
            val d = v(h1, h1).zip(v(h2, h2)) { a, b -> a - b }
            for (r in listOf(v12, d.toDoubleArray())) {
                rows += r.copyOf(B_UNKNOWNS)
                rhs += -r[B_UNKNOWNS]
            }
        }
        val b = LinearAlgebra.leastSquares(rows.toTypedArray(), rhs.toDoubleArray()) ?: return null
        val (b11, b12, b22, b13, b23) = b.toList()
        val b33 = 1.0
        val den = b11 * b22 - b12 * b12
        if (kotlin.math.abs(den) < EPS || kotlin.math.abs(b11) < EPS) return null
        val v0 = (b12 * b13 - b11 * b23) / den
        val lambda = b33 - (b13 * b13 + v0 * (b12 * b13 - b11 * b23)) / b11
        val alphaSq = lambda / b11
        val betaSq = lambda * b11 / den
        if (alphaSq <= 0 || betaSq <= 0) return null
        val alpha = sqrt(alphaSq)
        val beta = sqrt(betaSq)
        val gamma = -b12 * alphaSq * beta / lambda
        val u0 = gamma * v0 / beta - b13 * alphaSq / lambda
        return CameraIntrinsics(width, height, alpha, beta, u0, v0)
    }

    private fun v(
        a: Vec3,
        b: Vec3,
    ) = doubleArrayOf(
        a.x * b.x,
        a.x * b.y + a.y * b.x,
        a.y * b.y,
        a.z * b.x + a.x * b.z,
        a.z * b.y + a.y * b.z,
        a.z * b.z,
    )

    private fun estimateRadial(
        views: List<TargetView>,
        k: CameraIntrinsics,
        poses: List<PlanePose>,
    ): Pair<Double, Double>? {
        val rows = ArrayList<DoubleArray>()
        val rhs = ArrayList<Double>()
        for ((vi, view) in views.withIndex()) {
            val pose = poses[vi]
            for (i in view.target.indices) {
                val c = pose.toCamera(view.target[i])
                val x = c.x / c.z
                val y = c.y / c.z
                val r2 = x * x + y * y
                val ideal = Vec2(k.fx * x + k.cx, k.fy * y + k.cy)
                val obs = view.image[i]
                rows += doubleArrayOf((ideal.x - k.cx) * r2, (ideal.x - k.cx) * r2 * r2)
                rhs += obs.x - ideal.x
                rows += doubleArrayOf((ideal.y - k.cy) * r2, (ideal.y - k.cy) * r2 * r2)
                rhs += obs.y - ideal.y
            }
        }
        val s = LinearAlgebra.leastSquares(rows.toTypedArray(), rhs.toDoubleArray()) ?: return null
        return s[0] to s[1]
    }

    private fun reprojectionRms(
        views: List<TargetView>,
        k: CameraIntrinsics,
        poses: List<PlanePose>,
    ): Double {
        var sum = 0.0
        var n = 0
        for ((vi, view) in views.withIndex()) {
            for (i in view.target.indices) {
                val e = k.project(poses[vi].toCamera(view.target[i])).distanceTo(view.image[i])
                sum += e * e
                n++
            }
        }
        return sqrt(sum / n)
    }

    companion object {
        private const val MIN_VIEWS = 3
        private const val OUTER_ITERATIONS = 5
        private const val B_UNKNOWNS = 5
        private const val EPS = 1e-15

        /** Pose do plano a partir de H e K (R ortonormalizada por Gram-Schmidt). */
        fun poseFromHomography(
            h: Homography,
            k: Mat3,
        ): PlanePose? {
            val kInv = k.inverse() ?: return null
            val h1 = kInv * h.h.col(0)
            val h2 = kInv * h.h.col(1)
            val h3 = kInv * h.h.col(2)
            val lambda = 1.0 / h1.norm()
            var r1 = h1 * lambda
            val r2raw = h2 * lambda
            var t = h3 * lambda
            if (t.z < 0) {
                r1 = r1 * -1.0
                t = t * -1.0
                return buildPose(r1, r2raw * -1.0, t)
            }
            return buildPose(r1, r2raw, t)
        }

        private fun buildPose(
            r1: Vec3,
            r2: Vec3,
            t: Vec3,
        ): PlanePose {
            val a = r1.normalized()
            val b = (r2 - a * a.dot(r2)).normalized()
            return PlanePose(Mat3.fromColumns(a, b, a.cross(b)), t)
        }
    }
}
