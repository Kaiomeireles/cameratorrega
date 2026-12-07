@file:Suppress(
    "MagicNumber",
    "MaxLineLength",
    "LongMethod",
    "CyclomaticComplexMethod",
) // tabelas de indices da malha e linhas de texto de diagnostico

package br.com.gavision.afericao.diagnostics

/**
 * Exportacao de metricas tecnicas em JSON/CSV. So metricas: NUNCA imagens nem landmarks brutos de pessoas
 * (LGPD); o chamador decide onde gravar, localmente.
 */
object DiagnosticsExporter {
    fun json(
        meta: Map<String, String>,
        performance: PerformanceSnapshot,
        tracking: TrackingStatus,
        lines: List<DiagLine>,
    ): String =
        buildString {
            append("{\n")
            append(
                "  \"meta\": {",
            ).append(meta.entries.joinToString(", ") { "${q(it.key)}: ${q(it.value)}" }).append("},\n")
            append("  \"performance\": {\n")
            append("    \"fps\": {").append(
                performance.fps.entries.joinToString(", ") {
                    "${q(it.key.name)}: ${num(it.value)}"
                },
            ).append("},\n")
            append("    \"stages\": {")
                .append(
                    performance.stages.entries.joinToString(", ") {
                        "${q(
                            it.key.name,
                        )}: {\"last_ms\": ${num(
                            it.value.last,
                        )}, \"mean_ms\": ${num(
                            it.value.mean,
                        )}, \"p95_ms\": ${num(it.value.p95)}, \"n\": ${it.value.samples}}"
                    },
                ).append("},\n")
            append(
                "    \"captured\": ${performance.captured}, \"processed\": ${performance.processed}, \"dropped\": ${performance.dropped}\n  },\n",
            )
            append(
                "  \"tracking\": {\"faces\": ${tracking.facesNow}, \"landmarks\": ${tracking.landmarksNow}, \"losses\": ${tracking.losses}, ",
            )
            append("\"last_recovery_s\": ${tracking.lastRecoverySeconds?.let { num(it) } ?: "null"}},\n")
            append("  \"diagnostics\": [")
                .append(
                    lines.joinToString(",") {
                        "\n    {\"label\": ${q(
                            it.label,
                        )}, \"value\": ${q(it.value)}, \"validity\": ${q(it.validity.name)}, \"note\": ${q(it.note)}}"
                    },
                )
                .append("\n  ]\n}\n")
        }

    private const val CSV_HEADER = "label,value,validity,note"

    fun csvHeader() = CSV_HEADER

    fun csv(lines: List<DiagLine>): String =
        (
            listOf(csvHeader()) +
                lines.map {
                    listOf(it.label, it.value, it.validity.name, it.note).joinToString(",") { f -> csvField(f) }
                }
        ).joinToString("\n") + "\n"

    private fun num(d: Double) = if (d.isFinite()) "%.4f".format(java.util.Locale.ROOT, d) else "null"

    private fun q(s: String) =
        "\"" +
            s.flatMap { c ->
                when (c) {
                    '"' -> "\\\"".toList()
                    '\\' -> "\\\\".toList()
                    '\n' -> "\\n".toList()
                    '\t' -> "\\t".toList()
                    else -> if (c < ' ') "\\u%04x".format(c.code).toList() else listOf(c)
                }
            }.joinToString("") + "\""

    private fun csvField(s: String) =
        if (s.any {
                it == ',' || it == '"' || it == '\n'
            }
        ) {
            "\"" + s.replace("\"", "\"\"") + "\""
        } else {
            s
        }
}
