package br.com.gavision.afericao.core

/** Por que uma medida nao foi validada. Cada motivo orienta uma acao ao operador. */
enum class RejectionReason(val operatorHint: String) {
    NOT_CALIBRATED("Calibracao ausente ou expirada"),
    CALIBRATION_ERROR_TOO_HIGH("Erro de calibracao acima do limite; refazer calibracao"),
    FACE_NOT_FOUND("Rosto nao detectado"),
    HEAD_YAW("Vire o rosto de frente para a camera"),
    HEAD_PITCH("Mantenha a cabeca na vertical (sem olhar para cima/baixo)"),
    HEAD_ROLL("Nivele a cabeca (sem inclinar para o lado)"),
    DISTANCE_OUT_OF_RANGE("Ajuste a distancia ate a camera"),
    RESOLUTION_TOO_LOW("Resolucao insuficiente na regiao medida; aproxime-se"),
    UNSTABLE("Imagem instavel; mantenha-se parado"),
    LOW_CONFIDENCE("Deteccao com baixa confianca"),
    UNCERTAINTY_TOO_HIGH("Incerteza da medida acima da tolerancia"),
    REFERENCE_NOT_VISIBLE("Referencia dimensional nao visivel"),
    VIEW_NOT_AVAILABLE("Medida exige captura complementar (perfil)"),
}

/**
 * Resultado de uma medida. Nunca expoe valor sem a incerteza e o veredito de validade.
 * [valueMm] so deve ser usado quando [validated] for true.
 */
data class MeasurementResult(
    val kind: MeasurementKind,
    val value: Double,
    val unit: Unit,
    /** Incerteza expandida (~95%) na mesma unidade de [value]. */
    val uncertainty: Double,
    val rejections: List<RejectionReason> = emptyList(),
) {
    enum class Unit { MILLIMETER, DEGREE }

    val validated: Boolean get() = rejections.isEmpty()
}

/** Catalogo das medidas do projeto e do que cada uma exige de fato. */
enum class MeasurementKind(val requirement: Requirement, val toleranceMm: Double) {
    PD_BINOCULAR(Requirement.FRONTAL_WITH_DEPTH_CORRECTION, 1.0),
    PD_MONO_RIGHT(Requirement.FRONTAL_WITH_DEPTH_CORRECTION, 1.0),
    PD_MONO_LEFT(Requirement.FRONTAL_WITH_DEPTH_CORRECTION, 1.0),
    PUPIL_HEIGHT(Requirement.FRONTAL_WITH_FRAME, 1.0),
    FITTING_HEIGHT_RIGHT(Requirement.FRONTAL_WITH_FRAME, 1.0),
    FITTING_HEIGHT_LEFT(Requirement.FRONTAL_WITH_FRAME, 1.0),
    FRAME_WIDTH(Requirement.FRONTAL_WITH_FRAME, 1.0),
    FRAME_HEIGHT(Requirement.FRONTAL_WITH_FRAME, 1.0),
    BRIDGE(Requirement.FRONTAL_WITH_FRAME, 0.5),
    DIAGONAL_ED(Requirement.FRONTAL_WITH_FRAME, 1.0),
    MIN_BLANK_DIAMETER(Requirement.FRONTAL_WITH_FRAME, 1.0),
    OPTICAL_DECENTRATION(Requirement.FRONTAL_WITH_FRAME, 0.5),
    ASYMMETRY(Requirement.FRONTAL_WITH_DEPTH_CORRECTION, 0.5),
    VERTEX_DISTANCE(Requirement.PROFILE_VIEW, 1.0),
    PANTOSCOPIC_ANGLE(Requirement.PROFILE_VIEW, 1.0),
    FRAME_WRAP_ANGLE(Requirement.PROFILE_VIEW, 1.0),
}

enum class Requirement(val description: String) {
    FRONTAL_WITH_DEPTH_CORRECTION(
        "Captura frontal; plano de referencia deslocado ate o plano pupilar (ou distancia pupila-armacao conhecida)",
    ),
    FRONTAL_WITH_FRAME("Captura frontal com armacao e referencia dimensional fixada no plano da armacao"),
    PROFILE_VIEW("Captura lateral (perfil) com escala no plano sagital; uma camera frontal nao mede"),
}
