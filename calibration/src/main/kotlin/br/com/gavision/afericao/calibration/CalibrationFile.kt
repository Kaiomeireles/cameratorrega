package br.com.gavision.afericao.calibration

/**
 * Calibracao persistida. Vale SO para a resolucao e a rotacao em que foi feita ([width] x [height] depois de
 * [quarterTurns] quartos de volta aplicados ao quadro bruto). Outra resolucao ou outra rotacao exige recalibrar.
 */
data class CalibrationFile(
    val intrinsics: CameraIntrinsics,
    val quarterTurns: Int,
    val board: BoardSpec,
    val viewCount: Int,
    val status: CalibrationStatus,
    val createdAt: String,
    val device: String,
) {
    fun toJson(): String =
        buildString {
            append("{\n")
            append("  \"format\": 1,\n")
            append("  \"status\": \"${status.name}\",\n")
            append("  \"created_at\": \"$createdAt\",\n")
            append("  \"device\": \"${device.replace("\"", "'")}\",\n")
            append("  \"quarter_turns\": $quarterTurns,\n")
            append(
                "  \"board\": {\"cols\": ${board.cols}, \"rows\": ${board.rows}, \"square_mm\": ${board.squareMm}},\n",
            )
            append("  \"views\": $viewCount,\n")
            with(intrinsics) {
                append("  \"intrinsics\": {\"width\": $width, \"height\": $height, \"fx\": $fx, \"fy\": $fy, ")
                append("\"cx\": $cx, \"cy\": $cy, \"k1\": $k1, \"k2\": $k2, \"p1\": $p1, \"p2\": $p2, ")
                append("\"rms_px\": $rmsReprojectionPx}\n")
            }
            append("}\n")
        }

    companion object {
        private fun number(
            json: String,
            key: String,
        ): Double? =
            Regex("\"$key\"\\s*:\\s*(-?[0-9.eE+-]+|NaN)").find(json)?.groupValues?.get(1)?.let {
                if (it == "NaN") Double.NaN else it.toDoubleOrNull()
            }

        private fun text(
            json: String,
            key: String,
        ): String? = Regex("\"$key\"\\s*:\\s*\"([^\"]*)\"").find(json)?.groupValues?.get(1)

        /** Devolve null se o arquivo estiver incompleto ou corrompido: nunca inventa valores. */
        fun fromJson(json: String): CalibrationFile? = runCatching { parse(json) }.getOrNull()

        private fun parse(json: String): CalibrationFile {
            fun n(key: String) = checkNotNull(number(json, key)) { "campo ausente: $key" }

            fun t(key: String) = checkNotNull(text(json, key)) { "campo ausente: $key" }
            val k =
                CameraIntrinsics(
                    width = n("width").toInt(),
                    height = n("height").toInt(),
                    fx = n("fx"),
                    fy = n("fy"),
                    cx = n("cx"),
                    cy = n("cy"),
                    k1 = n("k1"),
                    k2 = n("k2"),
                    p1 = n("p1"),
                    p2 = n("p2"),
                    rmsReprojectionPx = n("rms_px"),
                )
            val status =
                checkNotNull(CalibrationStatus.entries.firstOrNull { it.name == t("status") }) { "status invalido" }
            return CalibrationFile(
                k,
                n("quarter_turns").toInt(),
                BoardSpec(n("cols").toInt(), n("rows").toInt(), n("square_mm")),
                n("views").toInt(),
                status,
                t("created_at"),
                t("device"),
            )
        }
    }
}
