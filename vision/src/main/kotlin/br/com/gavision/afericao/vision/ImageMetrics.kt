package br.com.gavision.afericao.vision

import android.graphics.Bitmap
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/** Metricas de imagem por OpenCV, medidas sobre uma versao reduzida para custo baixo e previsivel. */
class ImageMetrics {
    val ready: Boolean = OpenCVLoader.initLocal()

    data class Result(val sharpness: Double, val meanLuma: Double)

    /**
     * Nitidez = variancia do Laplaciano; luminosidade = media do cinza (0..255).
     * Retorna null se OpenCV nao carregou.
     */
    fun measure(
        bitmap: Bitmap,
        targetWidth: Int = DEFAULT_WIDTH,
    ): Result? {
        if (!ready) return null
        val rgba = Mat()
        val small = Mat()
        val gray = Mat()
        val lap = Mat()
        try {
            Utils.bitmapToMat(bitmap, rgba)
            val scale = targetWidth.toDouble() / rgba.cols()
            Imgproc.resize(rgba, small, Size(targetWidth.toDouble(), rgba.rows() * scale))
            Imgproc.cvtColor(small, gray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.Laplacian(gray, lap, CvType.CV_64F)
            val mean = MatOfDouble()
            val std = MatOfDouble()
            Core.meanStdDev(lap, mean, std)
            val s = std.toArray()[0]
            return Result(s * s, Core.mean(gray).`val`[0])
        } finally {
            rgba.release()
            small.release()
            gray.release()
            lap.release()
        }
    }

    private companion object {
        const val DEFAULT_WIDTH = 480
    }
}
