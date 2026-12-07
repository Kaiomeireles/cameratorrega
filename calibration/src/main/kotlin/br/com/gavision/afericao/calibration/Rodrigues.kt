package br.com.gavision.afericao.calibration

import br.com.gavision.afericao.core.Vec3
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin

/** Conversao vetor de rotacao (eixo*angulo) <-> matriz de rotacao. */
object Rodrigues {
    private const val SMALL_ANGLE = 1e-9

    fun toMatrix(r: Vec3): Mat3 {
        val theta = r.norm()
        if (theta < SMALL_ANGLE) return Mat3(doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0))
        val k = r * (1.0 / theta)
        val c = cos(theta)
        val s = sin(theta)
        val v = 1 - c
        return Mat3(
            doubleArrayOf(
                c + k.x * k.x * v, k.x * k.y * v - k.z * s, k.x * k.z * v + k.y * s,
                k.y * k.x * v + k.z * s, c + k.y * k.y * v, k.y * k.z * v - k.x * s,
                k.z * k.x * v - k.y * s, k.z * k.y * v + k.x * s, c + k.z * k.z * v,
            ),
        )
    }

    fun toVector(r: Mat3): Vec3 {
        val cosT = ((r[0, 0] + r[1, 1] + r[2, 2]) - 1) / 2
        val theta = acos(cosT.coerceIn(-1.0, 1.0))
        if (theta < SMALL_ANGLE) return Vec3(0.0, 0.0, 0.0)
        val axis = Vec3(r[2, 1] - r[1, 2], r[0, 2] - r[2, 0], r[1, 0] - r[0, 1])
        return axis.normalized() * theta
    }
}
