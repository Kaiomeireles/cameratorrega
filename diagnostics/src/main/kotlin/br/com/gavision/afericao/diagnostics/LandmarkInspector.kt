@file:Suppress(
    "MagicNumber",
    "MaxLineLength",
    "LongMethod",
    "CyclomaticComplexMethod",
) // tabelas de indices da malha e linhas de texto de diagnostico

package br.com.gavision.afericao.diagnostics

import br.com.gavision.afericao.core.Vec2
import br.com.gavision.afericao.tracking.FaceObservation
import br.com.gavision.afericao.tracking.PoseObservation

enum class LandmarkCategory(val label: String) {
    FACE_OVAL("Contorno facial"),
    EYE("Olho"),
    IRIS("Iris"),
    BROW("Sobrancelha"),
    NOSE("Nariz"),
    LIPS("Labios"),
    FACE_OTHER("Rosto"),
    BODY("Corpo"),
}

/** Classifica os 478 pontos da malha facial por regiao (usado para cor e inspecao). */
object FaceRegions {
    private val oval =
        setOf(10, 338, 297, 332, 284, 251, 389, 356, 454, 323, 361, 288, 397, 365, 379, 378, 400, 377, 152, 148, 176, 149, 150, 136, 172, 58, 132, 93, 234, 127, 162, 21, 54, 103, 67, 109)
    private val eyes =
        setOf(33, 7, 163, 144, 145, 153, 154, 155, 133, 173, 157, 158, 159, 160, 161, 246, 362, 382, 381, 380, 374, 373, 390, 249, 263, 466, 388, 387, 386, 385, 384, 398)
    private val brows =
        setOf(70, 63, 105, 66, 107, 55, 65, 52, 53, 46, 300, 293, 334, 296, 336, 285, 295, 282, 283, 276)
    private val nose =
        setOf(168, 6, 197, 195, 5, 4, 1, 2, 98, 327, 19, 94, 125, 141, 235, 236, 3, 51, 48, 115, 131, 134, 102, 49, 220, 305, 278, 331, 360, 363, 456, 455, 439, 456, 344, 279)
    private val lips =
        setOf(61, 146, 91, 181, 84, 17, 314, 405, 321, 375, 291, 185, 40, 39, 37, 0, 267, 269, 270, 409, 78, 95, 88, 178, 87, 14, 317, 402, 318, 324, 308, 415, 310, 311, 312, 13, 82, 81, 80, 191)
    private const val IRIS_FIRST = 468

    fun of(index: Int) =
        when {
            index >= IRIS_FIRST -> LandmarkCategory.IRIS
            index in eyes -> LandmarkCategory.EYE
            index in brows -> LandmarkCategory.BROW
            index in oval -> LandmarkCategory.FACE_OVAL
            index in lips -> LandmarkCategory.LIPS
            index in nose -> LandmarkCategory.NOSE
            else -> LandmarkCategory.FACE_OTHER
        }
}

data class InspectedLandmark(
    val source: String,
    val index: Int,
    val category: LandmarkCategory,
    val x: Double,
    val y: Double,
    val z: Double,
    val pixel: Vec2,
    val visibility: Double?,
    val presence: Double?,
)

/** Inspecao individual de landmarks: o ponto mais proximo de um toque, com tudo que o modelo informou. */
object LandmarkInspector {
    fun nearest(
        face: FaceObservation?,
        pose: PoseObservation?,
        at: Vec2,
        maxDistancePx: Double,
    ): InspectedLandmark? {
        var best: InspectedLandmark? = null
        var bestD = maxDistancePx
        face?.landmarks?.forEachIndexed { i, l ->
            val p = l.toPixels(face.imageWidth, face.imageHeight)
            val d = p.distanceTo(at)
            if (d <= bestD) {
                bestD = d
                best = InspectedLandmark("face", i, FaceRegions.of(i), l.x, l.y, l.z, p, null, null)
            }
        }
        pose?.landmarks?.forEachIndexed { i, l ->
            val p = Vec2(l.x * pose.imageWidth, l.y * pose.imageHeight)
            val d = p.distanceTo(at)
            if (d <= bestD) {
                bestD = d
                best = InspectedLandmark("pose", i, LandmarkCategory.BODY, l.x, l.y, l.z, p, l.visibility, l.presence)
            }
        }
        return best
    }
}
