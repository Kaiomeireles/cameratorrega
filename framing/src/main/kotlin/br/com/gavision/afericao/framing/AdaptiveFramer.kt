package br.com.gavision.afericao.framing

import kotlin.math.abs
import kotlin.math.exp

/** Retangulo do rosto (com armacao, se visivel) em coordenadas da imagem rotacionada. */
data class FaceBox(val centerX: Double, val centerY: Double, val width: Double, val height: Double) {
    /** O recorte do [ViewTransform] vive na imagem JA espelhada; a caixa do rosto vem sem espelho. */
    fun mirroredHorizontally(imageWidth: Double) = copy(centerX = imageWidth - centerX)
}

data class FramingConfig(
    /** Altura do rosto / altura do recorte desejada. */
    val targetFaceFraction: Double = 0.34,
    /** Posicao vertical do centro do rosto dentro do recorte (0 = topo). */
    val faceVerticalPosition: Double = 0.45,
    /** Zoom digital maximo (recorte nunca menor que 1/maxZoom da imagem). Limita perda de resolucao. */
    val maxDigitalZoom: Double = 2.0,
    /** Zona morta: mudancas menores que esta fracao do recorte sao ignoradas (sem tremor). */
    val deadbandFraction: Double = 0.05,
    /** Constante de tempo do suavizador (s). */
    val smoothingSeconds: Double = 0.45,
    /** Variacao relativa maxima de escala por segundo. */
    val maxScaleChangePerSecond: Double = 0.30,
    /** Margem minima em volta do rosto dentro do recorte (fracao do rosto). */
    val safeMarginFraction: Double = 0.35,
    /** Tempo sem rosto antes de voltar ao enquadramento amplo (s). */
    val lostFaceHoldSeconds: Double = 2.0,
)

/**
 * Enquadramento digital adaptativo: gera a janela de recorte (MESMA proporcao da tela) que acompanha o rosto
 * com suavidade. E um ajuste DIGITAL da visualizacao; nao move a camera e nao altera as coordenadas de captura.
 */
class AdaptiveFramer(
    private val rotatedWidth: Double,
    private val rotatedHeight: Double,
    private val screenAspect: Double,
    private val config: FramingConfig = FramingConfig(),
) {
    private var current: CropRect = widest()
    private var secondsWithoutFace = 0.0

    val crop: CropRect get() = current

    private fun widest(): CropRect {
        val h = minOf(rotatedHeight, rotatedWidth / screenAspect)
        val w = h * screenAspect
        return clamp(CropRect((rotatedWidth - w) / 2, (rotatedHeight - h) / 2, w, h))
    }

    fun update(
        face: FaceBox?,
        dtSeconds: Double,
    ): CropRect {
        require(dtSeconds > 0) { "dt deve ser positivo" }
        val goal =
            if (face != null) {
                secondsWithoutFace = 0.0
                desiredFor(face)
            } else {
                secondsWithoutFace += dtSeconds
                if (secondsWithoutFace > config.lostFaceHoldSeconds) widest() else current
            }
        current = step(goal, dtSeconds)
        return current
    }

    private fun desiredFor(face: FaceBox): CropRect {
        val maxH = minOf(rotatedHeight, rotatedWidth / screenAspect)
        val minH = maxH / config.maxDigitalZoom
        val fromFraction = face.height / config.targetFaceFraction
        val fromMargin = maxOf(face.height, face.width / screenAspect) * (1 + 2 * config.safeMarginFraction)
        val h = maxOf(fromFraction, fromMargin).coerceIn(minH, maxH)
        val w = h * screenAspect
        val top = face.centerY - config.faceVerticalPosition * h
        return clamp(CropRect(face.centerX - w / 2, top, w, h))
    }

    private fun step(
        goal: CropRect,
        dt: Double,
    ): CropRect {
        val dead = config.deadbandFraction
        val posX = if (abs(goal.centerX - current.centerX) < dead * current.width) current.centerX else goal.centerX
        val posY = if (abs(goal.centerY - current.centerY) < dead * current.height) current.centerY else goal.centerY
        val sizeGoal = if (abs(goal.height / current.height - 1) < dead) current.height else goal.height

        val alpha = 1 - exp(-dt / config.smoothingSeconds)
        val maxRel = config.maxScaleChangePerSecond * dt
        val h =
            (current.height + (sizeGoal - current.height) * alpha)
                .coerceIn(current.height * (1 - maxRel), current.height * (1 + maxRel))
        val w = h * screenAspect
        val cx = current.centerX + (posX - current.centerX) * alpha
        val cy = current.centerY + (posY - current.centerY) * alpha
        return clamp(CropRect(cx - w / 2, cy - h / 2, w, h))
    }

    /** Mantem o recorte dentro da imagem sem alterar sua proporcao. */
    private fun clamp(r: CropRect): CropRect {
        val h = minOf(r.height, rotatedHeight, rotatedWidth / screenAspect)
        val w = h * screenAspect
        val x = r.centerX.minus(w / 2).coerceIn(0.0, (rotatedWidth - w).coerceAtLeast(0.0))
        val y = r.centerY.minus(h / 2).coerceIn(0.0, (rotatedHeight - h).coerceAtLeast(0.0))
        return CropRect(x, y, w, h)
    }
}
