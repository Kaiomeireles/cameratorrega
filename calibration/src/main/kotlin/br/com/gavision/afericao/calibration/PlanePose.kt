package br.com.gavision.afericao.calibration

import br.com.gavision.afericao.core.Vec2
import br.com.gavision.afericao.core.Vec3

/**
 * Pose de um plano (alvo/gabarito) no referencial da camera: ponto = R * (X, Y, 0) + t, em mm.
 * Base de toda medida metrica: um pixel so vira milimetro ao ser projetado em um plano de pose conhecida.
 */
class PlanePose(val rotation: Mat3, val translation: Vec3) {
    val origin: Vec3 get() = translation
    val axisX: Vec3 get() = rotation.col(0)
    val axisY: Vec3 get() = rotation.col(1)
    val normal: Vec3 get() = rotation.col(2)

    /** Distancia da camera ao ponto de origem do plano ao longo do eixo optico (mm). */
    val depthMm: Double get() = translation.z

    fun toCamera(
        p: Vec2,
        offsetAlongNormalMm: Double = 0.0,
    ): Vec3 = origin + axisX * p.x + axisY * p.y + normal * offsetAlongNormalMm

    /**
     * Intersecta o raio do pixel com o plano deslocado [offsetAlongNormalMm] ao longo da normal
     * (para medir pontos que NAO estao no plano do alvo, ex.: pupilas atras do plano da armacao).
     * Retorna coordenadas (X, Y) no sistema do plano, em mm, ou null se o raio for paralelo/atras da camera.
     */
    fun intersect(
        ray: Vec3,
        offsetAlongNormalMm: Double = 0.0,
    ): Vec2? {
        val denom = normal.dot(ray)
        if (kotlin.math.abs(denom) < PARALLEL_EPS) return null
        val s = normal.dot(origin + normal * offsetAlongNormalMm) / denom
        if (s <= 0) return null
        val d = ray * s - origin - normal * offsetAlongNormalMm
        return Vec2(d.dot(axisX), d.dot(axisY))
    }

    /** Ponto 3D (camera) onde o raio cruza o plano deslocado. */
    fun intersect3d(
        ray: Vec3,
        offsetAlongNormalMm: Double = 0.0,
    ): Vec3? = intersect(ray, offsetAlongNormalMm)?.let { toCamera(it, offsetAlongNormalMm) }

    private companion object {
        const val PARALLEL_EPS = 1e-9
    }
}
