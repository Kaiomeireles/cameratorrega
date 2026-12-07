package br.com.gavision.afericao.measurement

import br.com.gavision.afericao.core.MeasurementKind
import br.com.gavision.afericao.core.MeasurementResult
import br.com.gavision.afericao.core.RejectionReason
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Consolida varios quadros VALIDOS de uma mesma captura: mediana (robusta a outliers) e dispersao entre quadros
 * (incerteza tipo A). Combina com a incerteza tipo B media dos quadros. Quadros rejeitados nao entram.
 * Exige [minValidFrames]; senao a medida final e rejeitada (UNSTABLE).
 */
class CaptureAggregator(private val minValidFrames: Int = 10) {
    private val frames = HashMap<MeasurementKind, MutableList<MeasurementResult>>()
    private val lastRejections = HashMap<MeasurementKind, List<RejectionReason>>()

    fun add(results: List<MeasurementResult>) {
        for (r in results) {
            lastRejections[r.kind] = r.rejections
            if (r.validated && r.value.isFinite()) frames.getOrPut(r.kind) { ArrayList() }.add(r)
        }
    }

    fun reset() {
        frames.clear()
        lastRejections.clear()
    }

    fun validFrames(kind: MeasurementKind) = frames[kind]?.size ?: 0

    fun result(
        kind: MeasurementKind,
        coverageFactor: Double = 2.0,
    ): MeasurementResult {
        val list = frames[kind].orEmpty()
        val unit = list.firstOrNull()?.unit ?: MeasurementResult.Unit.MILLIMETER
        if (list.size < minValidFrames) {
            val why = lastRejections[kind]?.takeIf { it.isNotEmpty() } ?: listOf(RejectionReason.UNSTABLE)
            return MeasurementResult(kind, Double.NaN, unit, Double.NaN, why)
        }
        val values = list.map { it.value }.sorted()
        val mid = values.size / 2
        val median = if (values.size % 2 == 0) (values[mid] + values[mid - 1]) / 2 else values[mid]
        val mean = values.average()
        val sd = sqrt(values.sumOf { (it - mean) * (it - mean) } / (values.size - 1))
        val typeB = list.map { it.uncertainty / coverageFactor }.average()
        val expanded = coverageFactor * hypot(sd, typeB)
        val reasons = if (expanded > kind.toleranceMm) listOf(RejectionReason.UNCERTAINTY_TOO_HIGH) else emptyList()
        return MeasurementResult(kind, median, unit, expanded, reasons)
    }
}
