@file:Suppress(
    "MagicNumber",
    "MaxLineLength",
    "LongMethod",
    "CyclomaticComplexMethod",
) // tabelas de indices da malha e linhas de texto de diagnostico

package br.com.gavision.afericao.diagnostics

import br.com.gavision.afericao.calibration.CameraIntrinsics

object CalibrationDiagnostics {
    fun lines(
        k: CameraIntrinsics?,
        captureWidth: Int,
        captureHeight: Int,
    ): List<DiagLine> {
        if (k == null) {
            return listOf(
                DiagLine("Calibracao", "nao calibrada", Validity.UNAVAILABLE, "nenhum arquivo de calibracao carregado"),
            )
        }
        val mismatch = k.width != captureWidth || k.height != captureHeight
        return listOf(
            DiagLine(
                "Resolucao calibrada",
                "${k.width}x${k.height}",
                if (mismatch) Validity.UNAVAILABLE else Validity.VALIDATED,
                if (mismatch) "difere da captura atual: recalibrar" else "",
            ),
            DiagLine("fx / fy (px)", "%.1f / %.1f".format(k.fx, k.fy), Validity.VALIDATED),
            DiagLine("cx / cy (px)", "%.1f / %.1f".format(k.cx, k.cy), Validity.VALIDATED),
            DiagLine("Distorcao k1 k2 p1 p2", "%.4f %.4f %.4f %.4f".format(k.k1, k.k2, k.p1, k.p2), Validity.VALIDATED),
            DiagLine(
                "Campo de visao horizontal",
                "%.1f graus".format(k.horizontalFovDegrees()),
                Validity.VALIDATED,
                "derivado de fx",
            ),
            DiagLine(
                "RMS de reprojecao",
                if (k.rmsReprojectionPx.isFinite()) "%.3f px".format(k.rmsReprojectionPx) else "n/d",
                if (k.rmsReprojectionPx.isFinite()) Validity.VALIDATED else Validity.UNAVAILABLE,
            ),
        )
    }
}
