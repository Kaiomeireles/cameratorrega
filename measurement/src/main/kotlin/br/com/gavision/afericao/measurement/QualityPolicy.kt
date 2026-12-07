package br.com.gavision.afericao.measurement

/**
 * Limites de aceitacao. Valores iniciais sao PREMISSAS de engenharia, a serem substituidos pelos obtidos
 * na validacao fisica (docs/TESTING.md). Nada aqui e resultado medido.
 */
data class QualityPolicy(
    val maxYawDeg: Double = 5.0,
    val maxPitchDeg: Double = 6.0,
    val maxRollDeg: Double = 8.0,
    val minPlaneDepthMm: Double = 400.0,
    val maxPlaneDepthMm: Double = 700.0,
    /** Resolucao espacial: mm de plano por pixel de captura. */
    val maxMmPerPixel: Double = 0.25,
    val maxJitterPx: Double = 0.8,
    val minDetectionConfidence: Double = 0.5,
    val maxCalibrationRmsPx: Double = 0.6,
    /** Ruido residual de localizacao de pontos (px), piso do detector; a medir em bancada. */
    val detectorSigmaFloorPx: Double = 0.35,
    /** Fator de abrangencia (k = 2 ~ 95 %). */
    val coverageFactor: Double = 2.0,
)

/** Condicoes do momento da captura, vindas do rastreamento, calibracao e do posicionamento. */
data class CaptureConditions(
    /** Distancia do plano de referencia a camera ao longo do eixo optico (mm). */
    val planeDepthMm: Double,
    val yawDeg: Double,
    val pitchDeg: Double,
    val rollDeg: Double,
    /** Maior jitter entre os pontos usados (px). */
    val jitterPx: Double,
    val detectionConfidence: Double,
    val referenceVisible: Boolean,
    /** Pupilas ficam este tanto ATRAS do plano de referencia (mm, > 0 = mais longe da camera) e a incerteza disso. */
    val pupilPlaneOffsetMm: Double,
    val pupilPlaneOffsetSigmaMm: Double,
    /** Plano da armacao em relacao ao plano de referencia e incerteza. */
    val framePlaneOffsetMm: Double = 0.0,
    val framePlaneOffsetSigmaMm: Double = 1.0,
    /** Incerteza relativa da escala (pose do alvo de referencia). */
    val scaleSigmaRelative: Double = 0.003,
    /** Distancia de fixacao pupila-camera (mm); null = olhar no infinito (sem correcao). */
    val fixationDistanceMm: Double? = null,
)
