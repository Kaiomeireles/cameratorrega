package br.com.gavision.afericao.tracking

import br.com.gavision.afericao.core.Vec2

/** Landmark normalizado (0..1) como entregue pelo MediaPipe; z na mesma escala de x. */
data class Landmark(val x: Double, val y: Double, val z: Double = 0.0) {
    fun toPixels(
        width: Int,
        height: Int,
    ) = Vec2(x * width, y * height)
}

/**
 * Indices da malha facial de 478 pontos do MediaPipe Face Landmarker (topologia canonica).
 * "Esquerda/direita" aqui = lado da IMAGEM sem espelhar; a atribuicao ao olho do paciente e feita por posicao x.
 * PENDENTE: conferir cada indice contra a malha real no tablet (docs/TESTING.md).
 */
object FaceMesh {
    const val LANDMARK_COUNT = 478
    const val IRIS_CENTER_A = 468
    const val IRIS_CENTER_B = 473
    const val EYE_OUTER_IMAGE_LEFT = 33
    const val EYE_INNER_IMAGE_LEFT = 133
    const val EYE_INNER_IMAGE_RIGHT = 362
    const val EYE_OUTER_IMAGE_RIGHT = 263
    const val NOSE_BRIDGE = 6
    const val NOSE_TIP = 1
    const val FOREHEAD_TOP = 10
    const val CHIN = 152
    const val FACE_SIDE_A = 234
    const val FACE_SIDE_B = 454

    /** Pontos que alimentam as medidas e portanto sao estabilizados individualmente. */
    val KEY_POINTS =
        listOf(
            IRIS_CENTER_A, IRIS_CENTER_B, EYE_OUTER_IMAGE_LEFT, EYE_INNER_IMAGE_LEFT,
            EYE_INNER_IMAGE_RIGHT, EYE_OUTER_IMAGE_RIGHT, NOSE_BRIDGE, NOSE_TIP, FOREHEAD_TOP, CHIN,
            FACE_SIDE_A, FACE_SIDE_B,
        )
}
