package br.com.gavision.afericao.core

import kotlin.math.sqrt

/** Ponto/vetor 2D. Unidade definida pelo contexto (pixels ou milimetros). */
data class Vec2(val x: Double, val y: Double) {
    operator fun plus(o: Vec2) = Vec2(x + o.x, y + o.y)

    operator fun minus(o: Vec2) = Vec2(x - o.x, y - o.y)

    operator fun times(k: Double) = Vec2(x * k, y * k)

    fun dot(o: Vec2) = x * o.x + y * o.y

    fun norm() = sqrt(x * x + y * y)

    fun distanceTo(o: Vec2) = (this - o).norm()

    fun midpoint(o: Vec2) = Vec2((x + o.x) / 2, (y + o.y) / 2)
}

/** Ponto/vetor 3D no referencial da camera (X direita, Y baixo, Z a frente), em milimetros. */
data class Vec3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)

    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)

    operator fun times(k: Double) = Vec3(x * k, y * k, z * k)

    fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z

    fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)

    fun norm() = sqrt(dot(this))

    fun distanceTo(o: Vec3) = (this - o).norm()

    fun normalized(): Vec3 {
        val n = norm()
        require(n > 0.0) { "vetor nulo nao pode ser normalizado" }
        return this * (1.0 / n)
    }
}
