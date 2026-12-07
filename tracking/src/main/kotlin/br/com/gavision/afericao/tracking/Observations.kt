package br.com.gavision.afericao.tracking

/**
 * Saida do rastreador facial, independente de MediaPipe (o adaptador Android converte para estes tipos).
 * [landmarks] normalizados (0..1) no referencial da imagem entregue ao modelo.
 * [transform] = matriz 4x4 de transformacao facial (16 valores, ordem de coluna do MediaPipe), se houver.
 */
class FaceObservation(
    val landmarks: List<Landmark>,
    val transform: FloatArray?,
    val blendshapes: Map<String, Float>,
    val imageWidth: Int,
    val imageHeight: Int,
) {
    fun pixel(index: Int) = landmarks[index].toPixels(imageWidth, imageHeight)
}

class PoseLandmark(val x: Double, val y: Double, val z: Double, val visibility: Double?, val presence: Double?)

class PoseObservation(
    val landmarks: List<PoseLandmark>,
    val imageWidth: Int,
    val imageHeight: Int,
) {
    companion object {
        const val LANDMARK_COUNT = 33
    }
}
