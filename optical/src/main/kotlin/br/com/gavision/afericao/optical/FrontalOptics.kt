package br.com.gavision.afericao.optical

import br.com.gavision.afericao.core.Vec2
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Geometria frontal em mm, em um referencial ALINHADO A ARMACAO: pontos sao girados por -roll, de modo que
 * o resultado nao depende de a cabeca/armacao estar inclinada no plano da imagem.
 * Formulas em MEASUREMENTS.md.
 */
object FrontalOptics {
    /** Folga de corte/bisel somada ao diametro minimo (pratica de laboratorio; ajustavel). */
    const val DEFAULT_CUT_ALLOWANCE_MM = 2.0

    fun measure(
        p: FrontalPoints,
        cutAllowanceMm: Double = DEFAULT_CUT_ALLOWANCE_MM,
    ): FrontalMeasures {
        val rotate = rotation(-p.frameRollRadians)
        val contourL = p.lensContourImageLeft.map(rotate)
        val contourR = p.lensContourImageRight.map(rotate)
        val pupilL = rotate(p.pupilImageLeft)
        val pupilR = rotate(p.pupilImageRight)
        val boxL = BoxingRect.of(contourL)
        val boxR = BoxingRect.of(contourR)
        require(boxL.center.x < boxR.center.x) { "lentes invertidas ou sobrepostas" }
        val midline = (boxL.right + boxR.left) / 2

        // Olho direito do paciente = lente a esquerda da imagem; o nariz fica a direita dela.
        val right = eye(midline - pupilL.x, midline - boxL.center.x, pupilL.y, boxL, contourL, cutAllowanceMm)
        val left = eye(pupilR.x - midline, boxR.center.x - midline, pupilR.y, boxR, contourR, cutAllowanceMm)
        return FrontalMeasures(
            patientRight = right,
            patientLeft = left,
            binocularPd = pupilR.x - pupilL.x,
            bridgeDbl = boxR.left - boxL.right,
            frameWidth = boxR.right - boxL.left,
            frameHeight = maxOf(boxL.height, boxR.height),
            pdAsymmetry = abs(right.monocularPd - left.monocularPd),
            heightAsymmetry = abs(right.pupilHeight - left.pupilHeight),
        )
    }

    private fun eye(
        monoPd: Double,
        boxCenterToMidline: Double,
        pupilY: Double,
        box: BoxingRect,
        contour: List<Vec2>,
        allowance: Double,
    ): EyeMeasures {
        val decentration = boxCenterToMidline - monoPd
        val ed = 2 * contour.maxOf { it.distanceTo(box.center) }
        return EyeMeasures(
            monocularPd = monoPd,
            pupilHeight = box.bottom - pupilY,
            lensWidthA = box.width,
            lensHeightB = box.height,
            effectiveDiameter = ed,
            decentration = decentration,
            minBlankDiameter = ed + 2 * abs(decentration) + allowance,
        )
    }

    private fun rotation(angle: Double): (Vec2) -> Vec2 {
        val c = cos(angle)
        val s = sin(angle)
        return { Vec2(it.x * c - it.y * s, it.x * s + it.y * c) }
    }
}
