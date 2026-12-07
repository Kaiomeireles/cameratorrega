package br.com.gavision.afericao.calibration

import br.com.gavision.afericao.core.Vec2
import kotlin.math.abs

enum class CalibrationStatus(val label: String) {
    /** Passou nos criterios internos. NAO e validacao: falta medir um objeto de tamanho conhecido independente. */
    CONSISTENT("consistente, validacao independente pendente"),
    INSUFFICIENT("insuficiente"),
}

/** Limiares de aceitacao. SAO SUPOSICOES DE ENGENHARIA, nao valores medidos nesta camera. */
data class AssessmentPolicy(
    val minViews: Int = 12,
    val maxRmsPx: Double = 0.5,
    val minCoveredCells: Int = 7,
    val maxFocalMismatch: Double = 0.03,
    val maxPrincipalPointOffset: Double = 0.10,
)

class CalibrationAssessment(
    val status: CalibrationStatus,
    val coveredCells: Int,
    val problems: List<String>,
)

object CalibrationAssessor {
    private const val GRID = 3

    /** Quantas das 3x3 regioes da imagem receberam pelo menos um canto do tabuleiro. */
    fun coveredCells(
        views: List<List<Vec2>>,
        width: Int,
        height: Int,
    ): Int {
        val cells = HashSet<Int>()
        for (v in views) {
            for (p in v) {
                val cx = (p.x / width * GRID).toInt().coerceIn(0, GRID - 1)
                val cy = (p.y / height * GRID).toInt().coerceIn(0, GRID - 1)
                cells.add(cy * GRID + cx)
            }
        }
        return cells.size
    }

    fun assess(
        k: CameraIntrinsics,
        views: List<List<Vec2>>,
        policy: AssessmentPolicy = AssessmentPolicy(),
    ): CalibrationAssessment {
        val covered = coveredCells(views, k.width, k.height)
        val problems = ArrayList<String>()
        if (views.size < policy.minViews) problems += "poucas vistas: ${views.size} de ${policy.minViews}"
        if (!k.rmsReprojectionPx.isFinite() || k.rmsReprojectionPx > policy.maxRmsPx) {
            problems += "erro de reprojecao alto: %.3f px (maximo %.2f)".format(k.rmsReprojectionPx, policy.maxRmsPx)
        }
        if (covered < policy.minCoveredCells) {
            problems += "cobertura baixa da imagem: $covered de ${GRID * GRID} regioes"
        }
        if (abs(k.fx - k.fy) / k.fx > policy.maxFocalMismatch) {
            problems += "fx e fy muito diferentes (pixel nao quadrado?)"
        }
        val offset = maxOf(abs(k.cx - k.width / 2.0) / k.width, abs(k.cy - k.height / 2.0) / k.height)
        if (offset > policy.maxPrincipalPointOffset) {
            problems += "centro optico longe do centro da imagem"
        }
        val status = if (problems.isEmpty()) CalibrationStatus.CONSISTENT else CalibrationStatus.INSUFFICIENT
        return CalibrationAssessment(status, covered, problems)
    }
}
