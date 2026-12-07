package br.com.gavision.afericao.framing

import br.com.gavision.afericao.core.Vec2

/** Janela de recorte em coordenadas da imagem ja rotacionada/espelhada. */
data class CropRect(val x: Double, val y: Double, val width: Double, val height: Double) {
    val centerX: Double get() = x + width / 2
    val centerY: Double get() = y + height / 2
}

/**
 * Pipeline de VISUALIZACAO: leva um pixel da captura original (calibrada) a um pixel de tela e volta.
 * Composicao: rotacao em quartos de volta -> espelhamento -> recorte -> escala UNIFORME com letterbox.
 *
 * Invariantes (testadas): a escala e a mesma em x e y (nunca estica); a transformacao e inversivel;
 * as medidas opticas usam SEMPRE [toCapture] e nunca coordenadas de tela.
 */
class ViewTransform(
    val captureWidth: Int,
    val captureHeight: Int,
    val screenWidth: Int,
    val screenHeight: Int,
    val quarterTurnsClockwise: Int = 0,
    val mirrorHorizontal: Boolean = false,
    crop: CropRect? = null,
) {
    /** Dimensoes da imagem depois de rotacionada. */
    val rotatedWidth: Int = if (quarterTurnsClockwise % 2 == 0) captureWidth else captureHeight
    val rotatedHeight: Int = if (quarterTurnsClockwise % 2 == 0) captureHeight else captureWidth
    val crop: CropRect = crop ?: CropRect(0.0, 0.0, rotatedWidth.toDouble(), rotatedHeight.toDouble())

    /** Pixels de tela por pixel de captura (mesmo valor nos dois eixos). */
    val scale: Double = minOf(screenWidth / this.crop.width, screenHeight / this.crop.height)

    /** Captura -> tela (para desenhar bitmaps com a MESMA matriz dos overlays). */
    val toScreenAffine: Affine get() = forward
    private val forward: Affine
    private val backward: Affine

    init {
        require(quarterTurnsClockwise in 0..MAX_TURN) { "rotacao deve ser 0..3 quartos de volta" }
        require(this.crop.width > 0 && this.crop.height > 0) { "recorte vazio" }
        val w = captureWidth.toDouble()
        val h = captureHeight.toDouble()
        val rotate =
            when (quarterTurnsClockwise) {
                0 -> Affine.IDENTITY
                1 -> Affine(0.0, -1.0, 1.0, 0.0, h, 0.0)
                2 -> Affine(-1.0, 0.0, 0.0, -1.0, w, h)
                else -> Affine(0.0, 1.0, -1.0, 0.0, 0.0, w)
            }
        val mirror =
            if (mirrorHorizontal) {
                Affine(
                    -1.0,
                    0.0,
                    0.0,
                    1.0,
                    rotatedWidth.toDouble(),
                    0.0,
                )
            } else {
                Affine.IDENTITY
            }
        val offX = (screenWidth - this.crop.width * scale) / 2
        val offY = (screenHeight - this.crop.height * scale) / 2
        val toScreen = Affine(scale, 0.0, 0.0, scale, offX - this.crop.x * scale, offY - this.crop.y * scale)
        forward = toScreen.after(mirror.after(rotate))
        backward = forward.inverse()
    }

    fun toScreen(capturePoint: Vec2): Vec2 = forward.apply(capturePoint)

    fun toCapture(screenPoint: Vec2): Vec2 = backward.apply(screenPoint)

    /** Zoom digital efetivo em relacao a imagem inteira cabendo na tela (1.0 = sem zoom). */
    fun digitalZoom(): Double {
        val full = minOf(screenWidth.toDouble() / rotatedWidth, screenHeight.toDouble() / rotatedHeight)
        return scale / full
    }

    private companion object {
        const val MAX_TURN = 3
    }
}
