package br.com.gavision.afericao.diagnostics

/** Resolucao em px. */
data class Size(val width: Int, val height: Int) {
    override fun toString() = "${width}x$height"
}

/**
 * Painel tecnico da camera. Cada campo e [Availability]: so aparece o que o hardware/sistema informou ou o que foi
 * calculado; o resto e "indisponivel" com o motivo.
 */
data class CameraDiagnostics(
    val name: Availability<String>,
    val connection: Availability<String>,
    val nativeResolutions: Availability<List<Size>>,
    val captureResolution: Availability<Size>,
    val processingResolution: Availability<Size>,
    val displayResolution: Availability<Size>,
    val configuredFps: Availability<Double>,
    val measuredCaptureFps: Availability<Double>,
    val format: Availability<String>,
    val autofocus: Availability<String>,
    val exposure: Availability<String>,
    val whiteBalance: Availability<String>,
    val gain: Availability<String>,
    val orientation: Availability<String>,
    val appliedRotationDeg: Availability<Int>,
    val digitalZoom: Availability<Double>,
    val cropArea: Availability<String>,
    val sharpness: Availability<Double>,
    val ambientLuma: Availability<Double>,
    val calibration: Availability<String>,
) {
    fun lines(): List<DiagLine> =
        listOf(
            line("Camera", name) { it }, line("Conexao", connection) { it },
            line("Resolucoes nativas", nativeResolutions) { l -> l.joinToString(" ") },
            line("Captura efetiva", captureResolution) { it.toString() },
            line("Processamento", processingResolution) { it.toString() },
            line("Tela", displayResolution) { it.toString() },
            line("FPS configurado", configuredFps) { "%.1f".format(it) },
            line("FPS real de captura", measuredCaptureFps) { "%.1f".format(it) },
            line("Formato", format) { it }, line("Autofoco", autofocus) { it }, line("Exposicao", exposure) { it },
            line("Balanco de branco", whiteBalance) { it }, line("Ganho", gain) { it },
            line("Orientacao", orientation) { it }, line("Rotacao aplicada", appliedRotationDeg) { "$it graus" },
            line("Zoom digital", digitalZoom) { "%.2fx".format(it) }, line("Area de recorte", cropArea) { it },
            line("Nitidez (var. Laplaciano)", sharpness) { "%.1f".format(it) },
            line("Luminosidade (0-255)", ambientLuma) { "%.1f".format(it) }, line("Calibracao", calibration) { it },
        )

    private fun <T> line(
        label: String,
        a: Availability<T>,
        f: (T) -> String,
    ) = when (a) {
        is Availability.Available -> DiagLine(label, f(a.value), Validity.VALIDATED)
        is Availability.Unavailable -> DiagLine(label, "indisponivel", Validity.UNAVAILABLE, a.reason)
    }
}
