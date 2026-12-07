package br.com.gavision.afericao.calibration

import br.com.gavision.afericao.core.Vec2
import br.com.gavision.afericao.core.Vec3

/**
 * Modelo pinhole com distorcao radial (k1, k2) e tangencial (p1, p2), Brown-Conrady.
 * Valido para UMA resolucao ([width] x [height]); mudar a resolucao exige [scaledTo] ou nova calibracao.
 * [rmsReprojectionPx] e o erro medido na calibracao e alimenta o portao de qualidade.
 */
data class CameraIntrinsics(
    val width: Int,
    val height: Int,
    val fx: Double,
    val fy: Double,
    val cx: Double,
    val cy: Double,
    val k1: Double = 0.0,
    val k2: Double = 0.0,
    val p1: Double = 0.0,
    val p2: Double = 0.0,
    val rmsReprojectionPx: Double = Double.NaN,
) {
    val matrix: Mat3 get() = Mat3(doubleArrayOf(fx, 0.0, cx, 0.0, fy, cy, 0.0, 0.0, 1.0))

    /** Aplica a distorcao a um ponto normalizado (x/z, y/z) e devolve pixel. */
    fun project(normalized: Vec2): Vec2 {
        val r2 = normalized.x * normalized.x + normalized.y * normalized.y
        val radial = 1 + k1 * r2 + k2 * r2 * r2
        val x = normalized.x
        val y = normalized.y
        val xd = x * radial + 2 * p1 * x * y + p2 * (r2 + 2 * x * x)
        val yd = y * radial + p1 * (r2 + 2 * y * y) + 2 * p2 * x * y
        return Vec2(fx * xd + cx, fy * yd + cy)
    }

    fun project(p: Vec3): Vec2 = project(Vec2(p.x / p.z, p.y / p.z))

    /** Pixel distorcido -> coordenada normalizada sem distorcao (iterativo, converge em poucas voltas). */
    fun undistortToNormalized(pixel: Vec2): Vec2 {
        val xd = (pixel.x - cx) / fx
        val yd = (pixel.y - cy) / fy
        var x = xd
        var y = yd
        repeat(UNDISTORT_ITERATIONS) {
            val r2 = x * x + y * y
            val radial = 1 + k1 * r2 + k2 * r2 * r2
            val dx = 2 * p1 * x * y + p2 * (r2 + 2 * x * x)
            val dy = p1 * (r2 + 2 * y * y) + 2 * p2 * x * y
            x = (xd - dx) / radial
            y = (yd - dy) / radial
        }
        return Vec2(x, y)
    }

    fun ray(pixel: Vec2): Vec3 = undistortToNormalized(pixel).let { Vec3(it.x, it.y, 1.0) }

    /** Escala a calibracao para outra resolucao do MESMO sensor/recorte (nao serve se houver crop). */
    fun scaledTo(
        newWidth: Int,
        newHeight: Int,
    ): CameraIntrinsics {
        val sx = newWidth.toDouble() / width
        val sy = newHeight.toDouble() / height
        return copy(width = newWidth, height = newHeight, fx = fx * sx, fy = fy * sy, cx = cx * sx, cy = cy * sy)
    }

    /** Campo de visao horizontal em graus, derivado de fx (sem distorcao). */
    fun horizontalFovDegrees(): Double = Math.toDegrees(2 * kotlin.math.atan(width / (2 * fx)))

    private companion object {
        const val UNDISTORT_ITERATIONS = 20
    }
}
