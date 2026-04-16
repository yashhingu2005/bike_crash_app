package com.example.myapplication.sensor

import com.example.myapplication.utils.Constants
import kotlin.math.abs
import kotlin.math.sqrt

class CrashDetector {
    private var filteredAcc = 9.8f
    private var previousAcc = 9.8f
    private var spikeTimeMillis = 0L
    private var spikeAcceleration = 0f
    private var waitingForConfirmation = false
    private var crashSent = false
    private var cooldownStartedMillis = 0L

    fun process(
        ax: Float,
        ay: Float,
        az: Float,
        speedKmh: Float,
        timestampMillis: Long = System.currentTimeMillis()
    ): CrashDetectionResult {
        val rawAcc = sqrt(ax * ax + ay * ay + az * az)
        filteredAcc =
            Constants.CrashDetection.ACCELERATION_SMOOTHING_OLD_WEIGHT * filteredAcc +
                Constants.CrashDetection.ACCELERATION_SMOOTHING_NEW_WEIGHT * rawAcc

        val accelerationDelta = abs(filteredAcc - previousAcc)
        previousAcc = filteredAcc

        if (crashSent && timestampMillis - cooldownStartedMillis < Constants.CrashDetection.COOLDOWN_MILLIS) {
            return CrashDetectionResult(
                rawAcceleration = rawAcc,
                filteredAcceleration = filteredAcc,
                isMoving = speedKmh > Constants.CrashDetection.MOVING_SPEED_KMH,
                status = CrashStatus.COOLDOWN
            )
        }

        if (crashSent && timestampMillis - cooldownStartedMillis >= Constants.CrashDetection.COOLDOWN_MILLIS) {
            crashSent = false
        }

        val impactDetected = filteredAcc > Constants.CrashDetection.IMPACT_ACCELERATION_THRESHOLD
        val speedValid = speedKmh > Constants.CrashDetection.MIN_CRASH_SPEED_KMH

        if (!waitingForConfirmation && impactDetected && speedValid) {
            waitingForConfirmation = true
            spikeTimeMillis = timestampMillis
            spikeAcceleration = filteredAcc
            return CrashDetectionResult(
                rawAcceleration = rawAcc,
                filteredAcceleration = filteredAcc,
                isMoving = true,
                status = CrashStatus.IMPACT_DETECTED
            )
        }

        if (waitingForConfirmation) {
            val delayPassed =
                timestampMillis - spikeTimeMillis >= Constants.CrashDetection.CONFIRMATION_DELAY_MILLIS
            val tiltDetected = abs(az) < Constants.CrashDetection.TILT_Z_THRESHOLD
            val stillnessDetected =
                accelerationDelta < Constants.CrashDetection.STILLNESS_DELTA_THRESHOLD

            if (delayPassed && tiltDetected && stillnessDetected) {
                waitingForConfirmation = false
                crashSent = true
                cooldownStartedMillis = timestampMillis
                return CrashDetectionResult(
                    rawAcceleration = rawAcc,
                    filteredAcceleration = filteredAcc,
                    isMoving = speedKmh > Constants.CrashDetection.MOVING_SPEED_KMH,
                    status = CrashStatus.CONFIRMED,
                    confirmedAcceleration = spikeAcceleration
                )
            }

            return CrashDetectionResult(
                rawAcceleration = rawAcc,
                filteredAcceleration = filteredAcc,
                isMoving = speedKmh > Constants.CrashDetection.MOVING_SPEED_KMH,
                status = CrashStatus.VERIFYING
            )
        }

        return CrashDetectionResult(
            rawAcceleration = rawAcc,
            filteredAcceleration = filteredAcc,
            isMoving = speedKmh > Constants.CrashDetection.MOVING_SPEED_KMH,
            status = CrashStatus.NORMAL
        )
    }

    fun reset() {
        waitingForConfirmation = false
        crashSent = false
        spikeTimeMillis = 0L
        spikeAcceleration = 0f
    }
}

data class CrashDetectionResult(
    val rawAcceleration: Float,
    val filteredAcceleration: Float,
    val isMoving: Boolean,
    val status: CrashStatus,
    val confirmedAcceleration: Float = filteredAcceleration
)

enum class CrashStatus {
    NORMAL,
    IMPACT_DETECTED,
    VERIFYING,
    CONFIRMED,
    COOLDOWN
}
