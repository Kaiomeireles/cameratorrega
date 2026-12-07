package br.com.gavision.afericao.diagnostics

import br.com.gavision.afericao.core.Vec2
import br.com.gavision.afericao.tracking.FaceMesh
import br.com.gavision.afericao.tracking.FaceObservation
import br.com.gavision.afericao.tracking.HeadPose
import kotlin.math.abs
import kotlin.math.hypot

/** Direcao em eixo unico, SEMPRE do ponto de vista do USUARIO (independe de espelhamento da imagem exibida). */
enum class AxisDirection { NEGATIVE, CENTER, POSITIVE }

/**
 * Estimativa de olhar. Tudo aqui e ESTIMATIVA NAO CALIBRADA: nao ha calibracao ocular validada.
 * Angulos em graus, na perspectiva do usuario: yaw + = para a direita do usuario, pitch + = para cima.
 */
data class GazeEstimate(
    /** Razao iris/olho 0..1 (0,5 = centro) por olho, no eixo horizontal da IMAGEM. */
    val ratioHorizontalImageLeftEye: Double,
    val ratioHorizontalImageRightEye: Double,
    val ratioVerticalImageLeftEye: Double,
    val ratioVerticalImageRightEye: Double,
    /** Rotacao dos olhos DENTRO da cabeca (estimativa). */
    val eyeYawDeg: Double,
    val eyePitchDeg: Double,
    /** Olhar combinado = cabeca + olhos (estimativa); null se a pose da cabeca nao existe. */
    val combinedYawDeg: Double?,
    val combinedPitchDeg: Double?,
    val eyesHorizontal: AxisDirection,
    val eyesVertical: AxisDirection,
    val headHorizontal: AxisDirection?,
    val headVertical: AxisDirection?,
    val openness: EyeOpenness,
    /** Desvio angular entre o olhar combinado e o eixo da camera. */
    val deviationFromCameraDeg: Double?,
)

data class EyeOpenness(val earImageLeftEye: Double, val earImageRightEye: Double) {
    val mean: Double get() = (earImageLeftEye + earImageRightEye) / 2
}

/**
 * Olhar a partir de landmarks: posicao da iris dentro do contorno de cada olho (razao), convertida em angulo por um
 * ganho anatomico FIXO e nao calibrado ([EYE_YAW_HALF_RANGE_DEG]). Distingue olhos de cabeca: a razao da iris e medida
 * no referencial do olho (cantos), logo nao muda quando so a cabeca gira.
 *
 * @param cameraFacesUser true quando a camera olha para o usuario (esquerda da IMAGEM = direita do usuario).
 */
class GazeEstimator(
    private val cameraFacesUser: Boolean = true,
    private val thresholds: GazeThresholds = GazeThresholds(),
) {
    fun estimate(
        face: FaceObservation,
        head: HeadPose?,
    ): GazeEstimate? {
        if (face.landmarks.size < FaceMesh.LANDMARK_COUNT) return null
        val left = eye(face, EyeGeometry.IMAGE_LEFT)
        val right = eye(face, EyeGeometry.IMAGE_RIGHT)
        // razao horizontal media no eixo da imagem: > 0,5 = iris deslocada para a direita da IMAGEM
        val hImage = (left.h + right.h) / 2
        val vImage = (left.v + right.v) / 2
        val imageYaw = (hImage - CENTER) * 2 * EYE_YAW_HALF_RANGE_DEG
        // camera de frente: direita da imagem = esquerda do usuario
        val eyeYaw = if (cameraFacesUser) -imageYaw else imageYaw
        val eyePitch = -(vImage - CENTER) * 2 * EYE_PITCH_HALF_RANGE_DEG // iris mais alta (v<0,5) = olhando para cima
        val combinedYaw = head?.let { it.yawDeg + eyeYaw }
        val combinedPitch = head?.let { it.pitchDeg + eyePitch }
        val deviation = if (combinedYaw != null && combinedPitch != null) hypot(combinedYaw, combinedPitch) else null
        return GazeEstimate(
            left.h, right.h, left.v, right.v, eyeYaw, eyePitch, combinedYaw, combinedPitch,
            axis(eyeYaw, thresholds.eyeYawDeg), axis(eyePitch, thresholds.eyePitchDeg),
            head?.let { axis(it.yawDeg, thresholds.headDeg) }, head?.let { axis(it.pitchDeg, thresholds.headDeg) },
            EyeOpenness(left.ear, right.ear), deviation,
        )
    }

    private fun axis(
        deg: Double,
        threshold: Double,
    ) = when {
        deg > threshold -> AxisDirection.POSITIVE
        deg < -threshold -> AxisDirection.NEGATIVE
        else -> AxisDirection.CENTER
    }

    private class EyeResult(val h: Double, val v: Double, val ear: Double)

    private fun eye(
        face: FaceObservation,
        g: EyeGeometry,
    ): EyeResult {
        // do canto ESQUERDO ao DIREITO da imagem nos dois olhos: razao > 0,5 = iris a direita da imagem
        val left = face.pixel(g.cornerImageLeft)
        val right = face.pixel(g.cornerImageRight)
        val iris = face.pixel(g.irisCenter)
        val axis = right - left
        val width = axis.norm()
        if (width <= 0.0) return EyeResult(CENTER, CENTER, 0.0)
        val u = axis * (1 / width)
        val h = (iris - left).dot(u) / width
        val perp = Vec2(-u.y, u.x) // perpendicular ao eixo do olho, apontando para baixo
        val upper = face.pixel(g.upperLid)
        val lower = face.pixel(g.lowerLid)
        val span = (lower - upper).dot(perp)
        val v = if (abs(span) < MIN_SPAN) CENTER else (iris - upper).dot(perp) / span
        return EyeResult(h, v, ear(face, g))
    }

    @Suppress("MagicNumber") // p1..p6 do EAR
    private fun ear(
        face: FaceObservation,
        g: EyeGeometry,
    ): Double {
        val p = g.earPoints.map { face.pixel(it) }
        val horizontal = p[0].distanceTo(p[3])
        return if (horizontal > 0) (p[1].distanceTo(p[5]) + p[2].distanceTo(p[4])) / (2 * horizontal) else 0.0
    }

    /** Indices da malha por olho (lado da IMAGEM). EAR usa a ordem p1..p6 de Soukupova & Cech (2016). */
    @Suppress("MagicNumber") // indices da malha facial do MediaPipe
    private enum class EyeGeometry(
        val cornerImageLeft: Int,
        val cornerImageRight: Int,
        val irisCenter: Int,
        val upperLid: Int,
        val lowerLid: Int,
        val earPoints: IntArray,
    ) {
        IMAGE_LEFT(33, 133, 468, 159, 145, intArrayOf(33, 160, 158, 133, 153, 144)),
        IMAGE_RIGHT(362, 263, 473, 386, 374, intArrayOf(362, 385, 387, 263, 373, 380)),
    }

    companion object {
        const val CENTER = 0.5

        /** Ganhos anatomicos fixos (NAO calibrados): meia amplitude de rotacao ocular para a razao ir de 0,5 a 1. */
        const val EYE_YAW_HALF_RANGE_DEG = 35.0
        const val EYE_PITCH_HALF_RANGE_DEG = 25.0
        private const val MIN_SPAN = 1e-3
    }
}

data class GazeThresholds(val eyeYawDeg: Double = 7.0, val eyePitchDeg: Double = 7.0, val headDeg: Double = 8.0)
