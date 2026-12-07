package br.com.gavision.afericao.diagnostics

/** Etapas cronometradas do pipeline. */
enum class Stage(val label: String) {
    FACE_INFERENCE("Inferencia facial"),
    POSE_INFERENCE("Inferencia corporal"),
    EYE_PROCESSING("Processamento ocular"),
    MEASUREMENT("Calculo das afericoes"),
    CONVERT("Conversao do quadro"),
    OPENCV("Metricas de imagem (OpenCV)"),
    TOTAL_LATENCY("Latencia sensor->resultado"),
    PIPELINE("Tempo do pipeline (entrada->saida)"),
}

enum class Counter(val label: String) {
    CAPTURE("Captura (sensor)"),
    DELIVERED("Entregue ao pipeline"),
    PROCESSING("Pipeline completo"),
    MEDIAPIPE("MediaPipe"),
    OPENCV("OpenCV"),
    RENDER("Renderizacao"),
}

data class StageStats(val last: Double, val mean: Double, val p95: Double, val samples: Int)

data class PerformanceSnapshot(
    val fps: Map<Counter, Double>,
    val stages: Map<Stage, StageStats>,
    val captured: Long,
    val processed: Long,
    val dropped: Long,
)

/**
 * Telemetria de desempenho com custo minimo: janelas deslizantes pequenas, tudo sob um unico lock curto.
 * [enabled] = false torna TODAS as chamadas no-op (versao comercial). So mede o que for efetivamente registrado.
 * [nowNanos] injetavel para teste.
 */
class PerformanceMonitor(
    var enabled: Boolean = true,
    private val windowSeconds: Double = 2.0,
    private val sampleWindow: Int = 120,
    private val nowNanos: () -> Long = System::nanoTime,
) {
    private val lock = Any()
    private val stamps = Counter.entries.associateWith { ArrayDeque<Long>() }
    private val samples = Stage.entries.associateWith { ArrayDeque<Double>() }
    private var captured = 0L
    private var processed = 0L
    private var dropped = 0L

    fun tick(counter: Counter) {
        if (!enabled) return
        val now = nowNanos()
        synchronized(lock) {
            val q = stamps.getValue(counter)
            q.addLast(now)
            while (q.isNotEmpty() && (now - q.first()) / NANOS > windowSeconds) q.removeFirst()
            when (counter) {
                Counter.CAPTURE -> captured++
                Counter.PROCESSING -> processed++
                else -> Unit
            }
        }
    }

    fun dropFrame() {
        if (!enabled) return
        synchronized(lock) { dropped++ }
    }

    fun record(
        stage: Stage,
        millis: Double,
    ) {
        if (!enabled) return
        synchronized(lock) {
            val q = samples.getValue(stage)
            q.addLast(millis)
            if (q.size > sampleWindow) q.removeFirst()
        }
    }

    /** Cronometra [block] e registra em [stage]. */
    inline fun <T> time(
        stage: Stage,
        block: () -> T,
    ): T {
        if (!enabled) return block()
        val t0 = System.nanoTime()
        try {
            return block()
        } finally {
            record(stage, (System.nanoTime() - t0) / MILLI)
        }
    }

    fun snapshot(): PerformanceSnapshot =
        synchronized(lock) {
            val now = nowNanos()
            val fps =
                Counter.entries.associateWith { c ->
                    val q = stamps.getValue(c)
                    val recent = q.filter { (now - it) / NANOS <= windowSeconds }
                    if (recent.size < 2) 0.0 else (recent.size - 1) / ((recent.last() - recent.first()) / NANOS)
                }
            val stages =
                Stage.entries.filter { samples.getValue(it).isNotEmpty() }.associateWith { s ->
                    val v = samples.getValue(s).toList()
                    val sorted = v.sorted()
                    StageStats(v.last(), v.average(), sorted[((sorted.size - 1) * P95).toInt()], v.size)
                }
            PerformanceSnapshot(fps, stages, captured, processed, dropped)
        }

    fun reset() =
        synchronized(lock) {
            stamps.values.forEach { it.clear() }
            samples.values.forEach { it.clear() }
            captured = 0
            processed = 0
            dropped = 0
        }

    companion object {
        const val NANOS = 1e9
        const val MILLI = 1e6
        private const val P95 = 0.95
    }
}
