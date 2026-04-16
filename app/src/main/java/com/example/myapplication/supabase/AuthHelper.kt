package com.example.myapplication.supabase

import android.content.Context

object AuthHelper {
    fun currentSession(context: Context): SupabaseSession? =
        SupabaseSessionStore.get(context)

    suspend fun login(context: Context, email: String, password: String): SupabaseSession {
        val authSession = SupabaseApi.signIn(email, password)
        val profileSession = SupabaseApi.getMyProfile(authSession) ?: authSession
        SupabaseSessionStore.save(context, profileSession)
        return profileSession
    }

    suspend fun register(
        context: Context,
        email: String,
        password: String,
        displayName: String,
        role: String,
        phoneNumber: String,
        organization: String,
        vehicleId: String
    ): SupabaseSession {
        val authSession = SupabaseApi.signUp(email, password, displayName)
        SupabaseApi.upsertProfile(
            session = authSession,
            displayName = displayName,
            role = role,
            phoneNumber = phoneNumber,
            organization = organization,
            vehicleId = vehicleId
        )
        val profileSession = SupabaseApi.getMyProfile(authSession) ?: authSession.copy(
            displayName = displayName,
            role = role,
            phoneNumber = phoneNumber,
            organization = organization,
            vehicleId = vehicleId
        )
        SupabaseSessionStore.save(context, profileSession)
        return profileSession
    }

    fun signOut(context: Context) {
        SupabaseSessionStore.clear(context)
    }
}
