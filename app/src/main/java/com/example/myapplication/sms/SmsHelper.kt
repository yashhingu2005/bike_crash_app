package com.example.myapplication.sms

import android.content.Context
import android.os.Build
import android.telephony.SmsManager
import com.example.myapplication.utils.Constants
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object SmsHelper {
    fun getEmergencyContacts(context: Context): List<String> {
        val preferences = context.getSharedPreferences(
            Constants.Sms.PREFERENCES_NAME,
            Context.MODE_PRIVATE
        )

        return preferences.getString(Constants.Sms.CONTACTS_KEY, null)
            ?.split(Constants.Sms.CONTACT_SEPARATOR)
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
    }

    fun saveEmergencyContacts(context: Context, phoneNumbers: List<String>) {
        val normalizedContacts = phoneNumbers
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(Constants.Sms.CONTACT_SEPARATOR)

        context.getSharedPreferences(Constants.Sms.PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(Constants.Sms.CONTACTS_KEY, normalizedContacts)
            .apply()
    }

    fun buildCrashAlertMessage(
        lat: Double,
        lng: Double,
        timestampMillis: Long = System.currentTimeMillis()
    ): String {
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestampMillis))
        return """
            ${Constants.Sms.CRASH_ALERT_TITLE}
            Lat: $lat
            Lng: $lng
            Time: $time
        """.trimIndent()
    }

    fun sendCrashAlert(
        context: Context,
        lat: Double,
        lng: Double,
        timestampMillis: Long = System.currentTimeMillis(),
        phoneNumbers: List<String> = getEmergencyContacts(context)
    ) {
        if (phoneNumbers.isEmpty()) return

        val message = buildCrashAlertMessage(lat, lng, timestampMillis)
        val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }

        phoneNumbers.forEach { phoneNumber ->
            smsManager.sendTextMessage(phoneNumber, null, message, null, null)
        }
    }
}
