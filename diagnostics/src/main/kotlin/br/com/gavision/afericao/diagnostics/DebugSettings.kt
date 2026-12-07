package br.com.gavision.afericao.diagnostics

/** Modos de operacao. A infraestrutura de diagnostico existe em todos; so a apresentacao muda. */
enum class AppMode(val label: String, val implemented: Boolean) {
    DEBUG_VISION("Debug Vision", true),
    CALIBRATION("Calibration", false),
    PRODUCTION("Production", false),
}

/** Camadas graficas/informativas ligaveis individualmente (secao 15.7). */
enum class Layer(val label: String, val defaultOn: Boolean) {
    FACE_MESH("Face Mesh", false),
    FACE_POINTS("Pontos faciais (478)", true),
    LANDMARK_NUMBERS("Numeracao", false),
    FACE_CONTOURS("Contornos (rosto/olhos/iris/sobrancelhas)", true),
    BODY_SKELETON("Esqueleto corporal (33)", true),
    EYE_TRACKING("Rastreio ocular / pupilas", true),
    GAZE_VECTORS("Vetores de olhar", true),
    HEAD_AXES("Eixos 3D da cabeca", true),
    BOUNDING_BOXES("Bounding boxes", true),
    GRID("Grid", true),
    CENTER_LINES("Linhas centrais/pupilar/simetria", true),
    ROI("ROI e area de captura/recorte", true),
    CAMERA_INFO("Informacoes da camera", true),
    PERFORMANCE("Metricas de desempenho", true),
    MEASUREMENTS("Afericoes opticas", true),
    CALIBRATION_INFO("Calibracao", true),
    AUTO_FRAMING("Enquadramento automatico", false),
    STABILIZATION("Estabilizacao dos pontos", true),
    MIRROR("Espelhamento da imagem", true),
    ORIGINAL_IMAGE("Imagem original (sem recorte)", false),
}

/** Configuracoes de depuracao (imutavel). `enabled = false` desliga TODA a instrumentacao (versao comercial). */
data class DebugSettings(
    val enabled: Boolean = true,
    val mode: AppMode = AppMode.DEBUG_VISION,
    val layers: Set<Layer> = Layer.entries.filter { it.defaultOn }.toSet(),
) {
    fun isOn(layer: Layer) = enabled && layer in layers

    fun toggled(layer: Layer) = copy(layers = if (layer in layers) layers - layer else layers + layer)
}
