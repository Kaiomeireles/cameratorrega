package br.com.gavision.afericao.diagnostics

import br.com.gavision.afericao.tracking.HeadPose
import kotlin.math.sqrt

/**
 * Pose da cabeca a partir da matriz 4x4 de transformacao facial do MediaPipe (referencial: x direita, y cima, z para o
 * observador). Remove a escala por coluna e extrai Euler (HeadPose.fromRotation). Os sinais de cada eixo dependem da
 * convencao e sao ajustaveis por [HeadPoseConvention] ate serem confirmados contra captura real.
 */
data class HeadPoseConvention(val yawSign: Double = 1.0, val pitchSign: Double = 1.0, val rollSign: Double = 1.0)

class HeadPoseEstimator(private val convention: HeadPoseConvention = HeadPoseConvention()) {
    /** @param m 16 valores em ordem de COLUNA (m[col*4 + row]). */
    fun estimate(m: FloatArray): HeadPose? {
        if (m.size != MATRIX_SIZE) return null
        val cols =
            (0 until COLS).map {
                    c ->
                doubleArrayOf(m[c * STRIDE].toDouble(), m[c * STRIDE + 1].toDouble(), m[c * STRIDE + 2].toDouble())
            }
        val norms = cols.map { sqrt(it[0] * it[0] + it[1] * it[1] + it[2] * it[2]) }
        if (norms.any { it < MIN_NORM }) return null
        val n = cols.mapIndexed { i, c -> doubleArrayOf(c[0] / norms[i], c[1] / norms[i], c[2] / norms[i]) }
        // linha-principal r[row*3+col]
        val r = DoubleArray(ROT_SIZE) { idx -> n[idx % COLS][idx / COLS] }
        val p = HeadPose.fromRotation(r)
        return HeadPose(
            p.yawDeg * convention.yawSign,
            p.pitchDeg * convention.pitchSign,
            p.rollDeg * convention.rollSign,
        )
    }

    private companion object {
        const val MATRIX_SIZE = 16
        const val ROT_SIZE = 9
        const val COLS = 3
        const val STRIDE = 4
        const val MIN_NORM = 1e-6
    }
}
