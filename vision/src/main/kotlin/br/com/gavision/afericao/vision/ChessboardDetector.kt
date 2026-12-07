package br.com.gavision.afericao.vision

import android.graphics.Bitmap
import br.com.gavision.afericao.calibration.BoardSpec
import br.com.gavision.afericao.core.Vec2
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.calib3d.Calib3d
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/**
 * Detecta os cantos internos do tabuleiro com o detector por setor do OpenCV (findChessboardCornersSB), que ja
 * entrega precisao sub-pixel. Tenta a grade configurada e a girada 90 graus (tabuleiro deitado numa tela em retrato).
 */
class ChessboardDetector(private val board: BoardSpec) {
    val ready: Boolean = OpenCVLoader.initLocal()

    /** [spec] e a grade na orientacao em que foi encontrada: os cantos seguem a ordem linha a linha dela. */
    class Detection(val corners: List<Vec2>, val spec: BoardSpec)

    fun detect(bitmap: Bitmap): Detection? {
        if (!ready) return null
        val rgba = Mat()
        val gray = Mat()
        try {
            Utils.bitmapToMat(bitmap, rgba)
            Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            for (spec in listOf(board, BoardSpec(board.rows, board.cols, board.squareMm))) {
                find(gray, spec)?.let { return Detection(it, spec) }
            }
            return null
        } finally {
            rgba.release()
            gray.release()
        }
    }

    private fun find(
        gray: Mat,
        spec: BoardSpec,
    ): List<Vec2>? {
        val pts = MatOfPoint2f()
        try {
            val flags = Calib3d.CALIB_CB_NORMALIZE_IMAGE or Calib3d.CALIB_CB_ACCURACY
            val found =
                Calib3d.findChessboardCornersSB(
                    gray,
                    Size(spec.cols.toDouble(), spec.rows.toDouble()),
                    pts,
                    flags,
                )
            if (!found) return null
            val arr = pts.toArray()
            // OpenCV conta o pixel pelo CENTRO ((0,0) = centro do 1o pixel); o resto do sistema (Android, Compose,
            // cx ~ largura/2) conta pela BORDA. +0,5 px unifica a convencao: sem isso ha 0,7 px de erro sistematico.
            return if (arr.size == spec.cornerCount) {
                arr.map {
                    Vec2(
                        it.x + CENTER_TO_EDGE,
                        it.y + CENTER_TO_EDGE,
                    )
                }
            } else {
                null
            }
        } finally {
            pts.release()
        }
    }

    private companion object {
        const val CENTER_TO_EDGE = 0.5
    }
}
