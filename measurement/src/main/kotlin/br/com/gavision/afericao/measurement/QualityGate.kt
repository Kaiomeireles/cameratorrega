package br.com.gavision.afericao.measurement

import br.com.gavision.afericao.calibration.CameraIntrinsics
import br.com.gavision.afericao.core.RejectionReason
import kotlin.math.abs

/** Portao de qualidade de captura: lista TODOS os motivos que impedem validar medidas deste quadro. */
class QualityGate(private val intrinsics: CameraIntrinsics, private val policy: QualityPolicy) {
    fun check(c: CaptureConditions): List<RejectionReason> =
        buildList {
            if (!intrinsics.rmsReprojectionPx.isFinite()) {
                add(RejectionReason.NOT_CALIBRATED)
            } else if (intrinsics.rmsReprojectionPx > policy.maxCalibrationRmsPx) {
                add(RejectionReason.CALIBRATION_ERROR_TOO_HIGH)
            }
            if (!c.referenceVisible) add(RejectionReason.REFERENCE_NOT_VISIBLE)
            if (abs(c.yawDeg) > policy.maxYawDeg) add(RejectionReason.HEAD_YAW)
            if (abs(c.pitchDeg) > policy.maxPitchDeg) add(RejectionReason.HEAD_PITCH)
            if (abs(c.rollDeg) > policy.maxRollDeg) add(RejectionReason.HEAD_ROLL)
            if (c.planeDepthMm !in policy.minPlaneDepthMm..policy.maxPlaneDepthMm) {
                add(
                    RejectionReason.DISTANCE_OUT_OF_RANGE,
                )
            }
            if (c.planeDepthMm / intrinsics.fx > policy.maxMmPerPixel) add(RejectionReason.RESOLUTION_TOO_LOW)
            if (c.jitterPx > policy.maxJitterPx) add(RejectionReason.UNSTABLE)
            if (c.detectionConfidence < policy.minDetectionConfidence) add(RejectionReason.LOW_CONFIDENCE)
        }
}
