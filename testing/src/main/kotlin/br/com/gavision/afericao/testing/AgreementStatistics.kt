package br.com.gavision.afericao.testing

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Concordancia entre o instrumento sob teste e o de referencia (pupilometro/paquimetro calibrado),
 * metodo de Bland & Altman (1986).
 * Usar com medidas FISICAS pareadas; com dados sinteticos so verifica o codigo, nao a precisao do sistema.
 */
data class AgreementReport(
    val n: Int,
    val biasMm: Double,
    val sdDifferenceMm: Double,
    val limitsOfAgreementLowerMm: Double,
    val limitsOfAgreementUpperMm: Double,
    val maxAbsErrorMm: Double,
    val meanAbsErrorMm: Double,
    /** Fracao de pares com |erro| <= tolerancia. */
    val fractionWithinTolerance: Double,
)

object AgreementStatistics {
    private const val LOA_Z = 1.96

    fun compare(
        measured: List<Double>,
        reference: List<Double>,
        toleranceMm: Double,
    ): AgreementReport {
        require(measured.size == reference.size && measured.size >= 2) { "pares insuficientes" }
        val diffs = measured.indices.map { measured[it] - reference[it] }
        val bias = diffs.average()
        val sd = sqrt(diffs.sumOf { (it - bias) * (it - bias) } / (diffs.size - 1))
        return AgreementReport(
            n = diffs.size,
            biasMm = bias,
            sdDifferenceMm = sd,
            limitsOfAgreementLowerMm = bias - LOA_Z * sd,
            limitsOfAgreementUpperMm = bias + LOA_Z * sd,
            maxAbsErrorMm = diffs.maxOf { abs(it) },
            meanAbsErrorMm = diffs.map { abs(it) }.average(),
            fractionWithinTolerance = diffs.count { abs(it) <= toleranceMm }.toDouble() / diffs.size,
        )
    }

    /** Repetibilidade: desvio-padrao de medidas repetidas do MESMO sujeito (coeficiente = 2,77 * Sw). */
    fun repeatabilitySd(repeats: List<List<Double>>): Double {
        val ss =
            repeats.sumOf { r ->
                val m = r.average()
                r.sumOf { (it - m) * (it - m) }
            }
        val df = repeats.sumOf { it.size - 1 }
        return sqrt(ss / df)
    }

    fun repeatabilityCoefficient(sd: Double) = REPEATABILITY_FACTOR * sd

    private const val REPEATABILITY_FACTOR = 2.77
}
