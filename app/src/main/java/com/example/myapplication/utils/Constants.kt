package com.example.myapplication.utils

object Constants {
    object CrashDetection {
        const val IMPACT_ACCELERATION_THRESHOLD = 25f
        const val MIN_CRASH_SPEED_KMH = 15f
        const val MOVING_SPEED_KMH = 5f
        const val TILT_Z_THRESHOLD = 5f
        const val STILLNESS_DELTA_THRESHOLD = 0.3f
        const val CONFIRMATION_DELAY_MILLIS = 4_000L
        const val COOLDOWN_MILLIS = 30_000L
        const val ACCELERATION_SMOOTHING_OLD_WEIGHT = 0.7f
        const val ACCELERATION_SMOOTHING_NEW_WEIGHT = 0.3f
        const val SPEED_SMOOTHING_OLD_WEIGHT = 0.8f
        const val SPEED_SMOOTHING_NEW_WEIGHT = 0.2f
        const val LOCATION_UPDATE_INTERVAL_MILLIS = 2_000L
    }

    object Sms {
        const val CRASH_ALERT_TITLE = "CRASH ALERT!"
        const val PREFERENCES_NAME = "emergency_contacts"
        const val CONTACTS_KEY = "phone_numbers"
        const val CONTACT_SEPARATOR = ","
    }
}
