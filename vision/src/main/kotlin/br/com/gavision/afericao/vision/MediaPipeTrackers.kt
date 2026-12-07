package br.com.gavision.afericao.vision

import android.content.Context
import android.graphics.Bitmap
import br.com.gavision.afericao.tracking.FaceObservation
import br.com.gavision.afericao.tracking.Landmark
import br.com.gavision.afericao.tracking.PoseLandmark
import br.com.gavision.afericao.tracking.PoseObservation
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import java.io.Closeable

/** Backend de inferencia pedido; o que de fato esta ativo e [activeBackend] (pode cair para CPU). */
enum class Backend { CPU, GPU }

private fun baseOptions(
    asset: String,
    backend: Backend,
) = BaseOptions.builder()
    .setModelAssetPath(asset)
    .setDelegate(if (backend == Backend.GPU) Delegate.GPU else Delegate.CPU)
    .build()

/** Timestamps estritamente crescentes (exigencia do modo VIDEO). */
private class Clock {
    private var last = -1L

    fun next(): Long {
        val now = android.os.SystemClock.uptimeMillis()
        last = if (now > last) now else last + 1
        return last
    }
}

/** Face Landmarker: 478 pontos + matriz de transformacao + blendshapes. Chamar sempre da mesma thread. */
class FaceTracker(context: Context, asset: String, backend: Backend) : Closeable {
    private val clock = Clock()
    private val landmarker: FaceLandmarker =
        FaceLandmarker.createFromOptions(
            context,
            FaceLandmarker.FaceLandmarkerOptions.builder()
                .setBaseOptions(baseOptions(asset, backend))
                .setRunningMode(RunningMode.VIDEO)
                .setNumFaces(1)
                .setOutputFaceBlendshapes(true)
                .setOutputFacialTransformationMatrixes(true)
                .build(),
        )
    val activeBackend = backend

    fun detect(bitmap: Bitmap): FaceObservation? {
        val result = landmarker.detectForVideo(BitmapImageBuilder(bitmap).build(), clock.next())
        val face = result.faceLandmarks().firstOrNull() ?: return null
        val matrix = result.facialTransformationMatrixes().orElse(null)?.firstOrNull()
        val shapes =
            result.faceBlendshapes().orElse(null)?.firstOrNull()
                ?.associate { it.categoryName() to it.score() }.orEmpty()
        return FaceObservation(
            face.map { Landmark(it.x().toDouble(), it.y().toDouble(), it.z().toDouble()) },
            matrix,
            shapes,
            bitmap.width,
            bitmap.height,
        )
    }

    override fun close() = landmarker.close()
}

/** Pose Landmarker: 33 pontos com visibilidade e presenca. */
class BodyTracker(context: Context, asset: String, backend: Backend) : Closeable {
    private val clock = Clock()
    private val landmarker: PoseLandmarker =
        PoseLandmarker.createFromOptions(
            context,
            PoseLandmarker.PoseLandmarkerOptions.builder()
                .setBaseOptions(baseOptions(asset, backend))
                .setRunningMode(RunningMode.VIDEO)
                .setNumPoses(1)
                .build(),
        )
    val activeBackend = backend

    fun detect(bitmap: Bitmap): PoseObservation? {
        val result = landmarker.detectForVideo(BitmapImageBuilder(bitmap).build(), clock.next())
        val pose = result.landmarks().firstOrNull() ?: return null
        return PoseObservation(
            pose.map {
                PoseLandmark(
                    it.x().toDouble(),
                    it.y().toDouble(),
                    it.z().toDouble(),
                    it.visibility().orElse(null)?.toDouble(),
                    it.presence().orElse(null)?.toDouble(),
                )
            },
            bitmap.width,
            bitmap.height,
        )
    }

    override fun close() = landmarker.close()
}

/** Conexoes de desenho entregues pelo proprio MediaPipe (malha, contornos, esqueleto). */
object Connectors {
    private fun pairs(c: Iterable<com.google.mediapipe.tasks.components.containers.Connection>) =
        c.map { it.start() to it.end() }

    val tesselation by lazy { pairs(FaceLandmarker.FACE_LANDMARKS_TESSELATION) }
    val faceOval by lazy { pairs(FaceLandmarker.FACE_LANDMARKS_FACE_OVAL) }
    val eyes by lazy { pairs(FaceLandmarker.FACE_LANDMARKS_LEFT_EYE) + pairs(FaceLandmarker.FACE_LANDMARKS_RIGHT_EYE) }
    val irises by lazy {
        pairs(FaceLandmarker.FACE_LANDMARKS_LEFT_IRIS) + pairs(FaceLandmarker.FACE_LANDMARKS_RIGHT_IRIS)
    }
    val brows by lazy {
        pairs(FaceLandmarker.FACE_LANDMARKS_LEFT_EYE_BROW) + pairs(FaceLandmarker.FACE_LANDMARKS_RIGHT_EYE_BROW)
    }
    val lips by lazy { pairs(FaceLandmarker.FACE_LANDMARKS_LIPS) }
    val skeleton by lazy { pairs(PoseLandmarker.POSE_LANDMARKS) }
}
