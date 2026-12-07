package br.com.gavision.afericao.measurement

import br.com.gavision.afericao.calibration.CameraIntrinsics
import br.com.gavision.afericao.calibration.PlanePose
import br.com.gavision.afericao.core.MeasurementKind
import br.com.gavision.afericao.core.MeasurementResult
import br.com.gavision.afericao.core.RejectionReason
import br.com.gavision.afericao.core.Vec2
import br.com.gavision.afericao.optical.Convergence
import br.com.gavision.afericao.optical.FrontalMeasures
import br.com.gavision.afericao.optical.FrontalOptics
import br.com.gavision.afericao.optical.FrontalPoints

/** Pontos brutos em PIXELS DA CAPTURA ORIGINAL (nunca coordenadas de tela). */
data class FramePixels(
    val pupilImageLeft: Vec2,
    val pupilImageRight: Vec2,
    val lensContourImageLeft: List<Vec2>,
    val lensContourImageRight: List<Vec2>,
    val frameRollRadians: Double = 0.0,
)

/**
 * Motor da medida frontal: pixel -> (desdistorcao) -> raio -> plano de referencia (com deslocamento de profundidade
 * proprio de pupilas e armacao) -> mm -> geometria optica -> medidas com incerteza e veredito.
 */
class FrontalMeasurementEngine(
    private val intrinsics: CameraIntrinsics,
    private val referencePlane: PlanePose,
    private val policy: QualityPolicy = QualityPolicy(),
    private val cutAllowanceMm: Double = FrontalOptics.DEFAULT_CUT_ALLOWANCE_MM,
) {
    private val gate = QualityGate(intrinsics, policy)
    private val uncertainty = UncertaintyModel(intrinsics, policy)

    fun measure(
        px: FramePixels,
        c: CaptureConditions,
    ): List<MeasurementResult> {
        val points = toPlane(px, c) ?: return unreachable()
        val m = FrontalOptics.measure(points, cutAllowanceMm)
        val gateReasons = gate.check(c)
        return results(m, c, gateReasons)
    }

    private fun toPlane(
        px: FramePixels,
        c: CaptureConditions,
    ): FrontalPoints? {
        fun at(
            p: Vec2,
            offset: Double,
        ) = referencePlane.intersect(intrinsics.ray(p), offset)
        val pl = at(px.pupilImageLeft, c.pupilPlaneOffsetMm) ?: return null
        val pr = at(px.pupilImageRight, c.pupilPlaneOffsetMm) ?: return null
        val cl = px.lensContourImageLeft.map { at(it, c.framePlaneOffsetMm) ?: return null }
        val cr = px.lensContourImageRight.map { at(it, c.framePlaneOffsetMm) ?: return null }
        return FrontalPoints(pl, pr, cl, cr, px.frameRollRadians)
    }

    private fun unreachable() =
        MeasurementKind.entries.map {
            MeasurementResult(it, Double.NaN, unitOf(it), Double.NaN, listOf(RejectionReason.FACE_NOT_FOUND))
        }

    private fun results(
        m: FrontalMeasures,
        c: CaptureConditions,
        gateReasons: List<RejectionReason>,
    ): List<MeasurementResult> {
        fun r(
            kind: MeasurementKind,
            value: Double,
            source: Source,
            extra: Double = 0.0,
        ): MeasurementResult {
            val u = uncertainty.expandedMm(value, c, source, extra)
            val reasons = gateReasons.toMutableList()
            if (u > kind.toleranceMm) reasons += RejectionReason.UNCERTAINTY_TOO_HIGH
            return MeasurementResult(kind, value, MeasurementResult.Unit.MILLIMETER, u, reasons)
        }
        val fix = c.fixationDistanceMm
        val pd = if (fix != null) Convergence.nearToFarPd(m.binocularPd, fix) else m.binocularPd
        val pdConv =
            if (fix != null) {
                Convergence.uncertaintyMm(
                    m.binocularPd,
                    fix,
                    CONVERGENCE_RADIUS_SIGMA_MM,
                )
            } else {
                0.0
            }
        val monoFactor = if (fix != null) pd / m.binocularPd else 1.0
        val pupil = Source.PUPIL_PLANE
        val frame = Source.FRAME_PLANE
        val both = Source.BOTH
        val right = m.patientRight
        val left = m.patientLeft
        return listOf(
            r(MeasurementKind.PD_BINOCULAR, pd, pupil, pdConv),
            r(MeasurementKind.PD_MONO_RIGHT, m.patientRight.monocularPd * monoFactor, pupil, pdConv / 2),
            r(MeasurementKind.PD_MONO_LEFT, m.patientLeft.monocularPd * monoFactor, pupil, pdConv / 2),
            r(MeasurementKind.PUPIL_HEIGHT, (m.patientRight.pupilHeight + m.patientLeft.pupilHeight) / 2, both),
            r(MeasurementKind.FITTING_HEIGHT_RIGHT, m.patientRight.pupilHeight, both),
            r(MeasurementKind.FITTING_HEIGHT_LEFT, m.patientLeft.pupilHeight, Source.BOTH),
            r(MeasurementKind.FRAME_WIDTH, m.frameWidth, frame),
            r(MeasurementKind.FRAME_HEIGHT, m.frameHeight, frame),
            r(MeasurementKind.BRIDGE, m.bridgeDbl, frame),
            r(MeasurementKind.DIAGONAL_ED, maxOf(right.effectiveDiameter, left.effectiveDiameter), frame),
            r(MeasurementKind.MIN_BLANK_DIAMETER, maxOf(right.minBlankDiameter, left.minBlankDiameter), both),
            r(MeasurementKind.OPTICAL_DECENTRATION, maxOf(right.decentration, left.decentration), both),
            r(MeasurementKind.ASYMMETRY, m.pdAsymmetry, pupil),
        ) + profileOnly()
    }

    /** Medidas que uma captura frontal NAO consegue produzir: ficam rejeitadas, nunca estimadas. */
    private fun profileOnly() =
        listOf(
            MeasurementKind.VERTEX_DISTANCE,
            MeasurementKind.PANTOSCOPIC_ANGLE,
            MeasurementKind.FRAME_WRAP_ANGLE,
        ).map { MeasurementResult(it, Double.NaN, unitOf(it), Double.NaN, listOf(RejectionReason.VIEW_NOT_AVAILABLE)) }

    private fun unitOf(k: MeasurementKind) =
        if (k == MeasurementKind.PANTOSCOPIC_ANGLE || k == MeasurementKind.FRAME_WRAP_ANGLE) {
            MeasurementResult.Unit.DEGREE
        } else {
            MeasurementResult.Unit.MILLIMETER
        }

    private companion object {
        const val CONVERGENCE_RADIUS_SIGMA_MM = 1.5
    }
}
