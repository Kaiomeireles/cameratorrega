@file:Suppress(
    "MagicNumber",
    "MaxLineLength",
    "LongMethod",
    "CyclomaticComplexMethod",
) // tabelas de indices da malha e linhas de texto de diagnostico

package br.com.gavision.afericao.diagnostics

import br.com.gavision.afericao.calibration.CameraIntrinsics
import br.com.gavision.afericao.tracking.FaceMesh
import br.com.gavision.afericao.tracking.FaceObservation

/**
 * Valores intermediarios do calculo de afericoes, com o status honesto de cada um.
 * Sem calibracao, NADA em mm e validado: a escala por iris media (11,7 mm +-~5 %) e so EXPERIMENTAL.
 */
class MeasurementDiagnostics(private val intrinsics: () -> CameraIntrinsics?) {
    fun lines(
        face: FaceObservation?,
        stabilityPx: PointStability?,
    ): List<DiagLine> {
        if (face == null || face.landmarks.size < FaceMesh.LANDMARK_COUNT) {
            return listOf(DiagLine("Afericoes", "sem rosto", Validity.UNAVAILABLE))
        }
        val pupilA = face.pixel(FaceMesh.IRIS_CENTER_A)
        val pupilB = face.pixel(FaceMesh.IRIS_CENTER_B)
        val left = if (pupilA.x < pupilB.x) pupilA else pupilB
        val right = if (pupilA.x < pupilB.x) pupilB else pupilA
        val dpPx = left.distanceTo(right)
        val bridge = face.pixel(FaceMesh.NOSE_BRIDGE)
        val irisPx = irisDiameterPx(face)
        val k = intrinsics()
        val calibrated = k != null && k.rmsReprojectionPx.isFinite()
        val out = ArrayList<DiagLine>()
        out += DiagLine("Distancia entre pupilas (px)", "%.1f".format(dpPx), Validity.VALIDATED, "pixels da captura original")
        out +=
            DiagLine(
                "DNP imagem-esq (px)",
                "%.1f".format(
                    bridge.x.let {
                        kotlin.math.abs(it - left.x)
                    },
                ),
                Validity.VALIDATED, "ponte (pt 6) -> pupila",
            )
        out += DiagLine("DNP imagem-dir (px)", "%.1f".format(kotlin.math.abs(right.x - bridge.x)), Validity.VALIDATED)
        out +=
            DiagLine(
                "Diametro da iris (px)",
                irisPx?.let {
                    "%.1f".format(it)
                } ?: "n/d",
                if (irisPx != null) Validity.VALIDATED else Validity.UNAVAILABLE,
            )
        if (irisPx != null) {
            val mmPerPx = IRIS_MM / irisPx
            out += DiagLine("mm/px (por iris media)", "%.4f".format(mmPerPx), Validity.EXPERIMENTAL, "iris 11,7 mm +-5 %: so no plano da iris")
            out += DiagLine("DP binocular", "%.1f mm".format(dpPx * mmPerPx), Validity.EXPERIMENTAL, "NAO e afericao validada")
            out += DiagLine("DNP dir/esq", "%.1f / %.1f mm".format(kotlin.math.abs(right.x - bridge.x) * mmPerPx, kotlin.math.abs(bridge.x - left.x) * mmPerPx), Validity.EXPERIMENTAL)
        }
        if (calibrated) {
            out += DiagLine("Correcao de distorcao", "k1=%.4f k2=%.4f".format(k.k1, k.k2), Validity.VALIDATED)
            out += DiagLine("Erro de reprojecao", "%.3f px".format(k.rmsReprojectionPx), Validity.VALIDATED)
        } else {
            for (n in listOf(
                "Correcao de distorcao",
                "Erro de reprojecao",
                "Correcao de perspectiva",
                "Referencia dimensional",
                "Distancia usuario-camera",
            )) {
                out += DiagLine(n, "indisponivel", Validity.UNAVAILABLE, "sem calibracao / sem referencia fisica")
            }
        }
        out += DiagLine("Altura de montagem", "indisponivel", Validity.UNAVAILABLE, "exige deteccao da armacao")
        out +=
            DiagLine(
                "Variacao entre quadros (pupila)",
                stabilityPx?.let { "ult %.2f px / rms %.2f px".format(it.lastDeltaPx, it.rmsDeltaPx) } ?: "coletando",
                if (stabilityPx != null) Validity.VALIDATED else Validity.UNAVAILABLE,
            )
        out += DiagLine("Incerteza expandida", "indisponivel", Validity.UNAVAILABLE, "so com calibracao + referencia (UncertaintyModel)")
        return out
    }

    private fun irisDiameterPx(face: FaceObservation): Double? {
        fun d(
            a: Int,
            b: Int,
        ) = face.pixel(a).distanceTo(face.pixel(b))
        val ds = listOf(d(469, 471), d(470, 472), d(474, 476), d(475, 477)).filter { it > 0 }
        return if (ds.isEmpty()) null else ds.average()
    }

    private companion object {
        const val IRIS_MM = 11.7
    }
}
