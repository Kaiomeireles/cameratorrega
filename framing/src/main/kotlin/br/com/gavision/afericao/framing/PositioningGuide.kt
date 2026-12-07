package br.com.gavision.afericao.framing

import kotlin.math.abs

/** Orientacoes ao usuario, em ordem de prioridade. Cada uma tem causa tecnica mensuravel. */
enum class Guidance(val message: String) {
    NO_FACE("Posicione-se em frente a torre"),
    TOO_CLOSE("Afaste-se um pouco"),
    TOO_FAR("Aproxime-se um pouco"),
    MOVE_LEFT("Mova-se para a sua esquerda"),
    MOVE_RIGHT("Mova-se para a sua direita"),
    FACE_CUT("Rosto cortado: centralize-se"),
    TURN_FRONT("Olhe de frente para a camera"),
    LEVEL_HEAD("Nivele a cabeca"),
    CHIN_LEVEL("Mantenha o queixo nivelado"),
    HOLD_STILL("Fique parado"),
    READY("Posicao ideal"),
}

data class PoseAngles(val yawDeg: Double, val pitchDeg: Double, val rollDeg: Double)

data class GuideConfig(
    val idealDistanceMm: Double = 500.0,
    val distanceToleranceMm: Double = 60.0,
    val centerToleranceFraction: Double = 0.12,
    val maxYawDeg: Double = 4.0,
    val maxPitchDeg: Double = 5.0,
    val maxRollDeg: Double = 3.0,
    val maxMotionPxPerSecond: Double = 25.0,
)

/** Distancia por guiamento (NAO e medida): diametro medio da iris humana ~11,7 mm (+-0,5), Z = f * D / d. */
object DistanceEstimator {
    const val MEAN_IRIS_DIAMETER_MM = 11.7

    fun fromIrisPx(
        irisDiameterPx: Double,
        focalPx: Double,
    ): Double = focalPx * MEAN_IRIS_DIAMETER_MM / irisDiameterPx
}

class PositioningGuide(private val config: GuideConfig = GuideConfig()) {
    /**
     * Rosto no lado esquerdo da imagem (sem espelho) = pessoa a direita da torre -> orientar para a SUA esquerda.
     * @param face rosto em coordenadas da imagem rotacionada (null = ausente)
     * @param distanceMm distancia estimada (guiamento) ou null
     * @param motionPxPerSecond velocidade do rosto na imagem
     */
    fun evaluate(
        face: FaceBox?,
        imageWidth: Double,
        imageHeight: Double,
        distanceMm: Double?,
        pose: PoseAngles?,
        motionPxPerSecond: Double,
    ): Guidance {
        if (face == null) return Guidance.NO_FACE
        return placement(face, imageWidth, imageHeight, distanceMm)
            ?: pose?.let(::poseIssue)
            ?: if (motionPxPerSecond > config.maxMotionPxPerSecond) Guidance.HOLD_STILL else Guidance.READY
    }

    private fun placement(
        face: FaceBox,
        imageWidth: Double,
        imageHeight: Double,
        distanceMm: Double?,
    ): Guidance? {
        val cut =
            face.centerX - face.width / 2 < 0 || face.centerX + face.width / 2 > imageWidth ||
                face.centerY - face.height / 2 < 0 || face.centerY + face.height / 2 > imageHeight
        val offset = (face.centerX - imageWidth / 2) / imageWidth
        val near = config.idealDistanceMm - config.distanceToleranceMm
        val far = config.idealDistanceMm + config.distanceToleranceMm
        return when {
            cut -> Guidance.FACE_CUT
            distanceMm != null && distanceMm < near -> Guidance.TOO_CLOSE
            distanceMm != null && distanceMm > far -> Guidance.TOO_FAR
            offset < -config.centerToleranceFraction -> Guidance.MOVE_LEFT
            offset > config.centerToleranceFraction -> Guidance.MOVE_RIGHT
            else -> null
        }
    }

    private fun poseIssue(pose: PoseAngles): Guidance? =
        when {
            abs(pose.yawDeg) > config.maxYawDeg -> Guidance.TURN_FRONT
            abs(pose.pitchDeg) > config.maxPitchDeg -> Guidance.CHIN_LEVEL
            abs(pose.rollDeg) > config.maxRollDeg -> Guidance.LEVEL_HEAD
            else -> null
        }
}
