package com.example.myapplication.supabase

import android.content.Context

object SupabaseSessionStore {
    private const val PREFERENCES_NAME = "supabase_session"
    private const val USER_ID_KEY = "user_id"
    private const val EMAIL_KEY = "email"
    private const val ACCESS_TOKEN_KEY = "access_token"
    private const val DISPLAY_NAME_KEY = "display_name"
    private const val ROLE_KEY = "role"
    private const val PHONE_KEY = "phone_number"
    private const val ORGANIZATION_KEY = "organization"
    private const val VEHICLE_ID_KEY = "vehicle_id"
    private const val EMT_CODE_KEY = "emt_code"

    fun get(context: Context): SupabaseSession? {
        val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        val userId = preferences.getString(USER_ID_KEY, null)
        val email = preferences.getString(EMAIL_KEY, null)
        val accessToken = preferences.getString(ACCESS_TOKEN_KEY, null)

        if (userId.isNullOrBlank() || email.isNullOrBlank() || accessToken.isNullOrBlank()) {
            return null
        }

        return SupabaseSession(
            userId = userId,
            email = email,
            accessToken = accessToken,
            displayName = preferences.getString(DISPLAY_NAME_KEY, "").orEmpty(),
            role = preferences.getString(ROLE_KEY, "rider").orEmpty().ifBlank { "rider" },
            phoneNumber = preferences.getString(PHONE_KEY, "").orEmpty(),
            organization = preferences.getString(ORGANIZATION_KEY, "").orEmpty(),
            vehicleId = preferences.getString(VEHICLE_ID_KEY, "").orEmpty(),
            emtCode = preferences.getString(EMT_CODE_KEY, "").orEmpty()
        )
    }

    fun save(context: Context, session: SupabaseSession) {
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(USER_ID_KEY, session.userId)
            .putString(EMAIL_KEY, session.email)
            .putString(ACCESS_TOKEN_KEY, session.accessToken)
            .putString(DISPLAY_NAME_KEY, session.displayName)
            .putString(ROLE_KEY, session.role)
            .putString(PHONE_KEY, session.phoneNumber)
            .putString(ORGANIZATION_KEY, session.organization)
            .putString(VEHICLE_ID_KEY, session.vehicleId)
            .putString(EMT_CODE_KEY, session.emtCode)
            .apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }
}
