package br.com.gavision.afericao.diagnostics

/**
 * Piscadas a partir do EAR (Eye Aspect Ratio). Histerese: fecha abaixo de [closeBelow], reabre acima de [openAbove].
 * Piscada = fechamento entre [minBlinkSeconds] e [maxBlinkSeconds]; mais longo = olhos fechados (nao e piscada).
 */
class BlinkDetector(
    private val closeBelow: Double = 0.16,
    private val openAbove: Double = 0.20,
    private val minBlinkSeconds: Double = 0.05,
    private val maxBlinkSeconds: Double = 0.7,
) {
    var eyesClosed = false
        private set
    var blinkCount = 0
        private set
    var lastBlinkSeconds: Double? = null
        private set
    private var closedSince = 0.0

    /** @return true se este quadro terminou uma piscada. */
    fun update(
        ear: Double,
        timeSeconds: Double,
    ): Boolean {
        if (!eyesClosed && ear < closeBelow) {
            eyesClosed = true
            closedSince = timeSeconds
        } else if (eyesClosed && ear > openAbove) {
            eyesClosed = false
            val d = timeSeconds - closedSince
            if (d in minBlinkSeconds..maxBlinkSeconds) {
                blinkCount++
                lastBlinkSeconds = timeSeconds
                return true
            }
        }
        return false
    }

    val closedForSeconds: (Double) -> Double get() = { now -> if (eyesClosed) now - closedSince else 0.0 }
}
