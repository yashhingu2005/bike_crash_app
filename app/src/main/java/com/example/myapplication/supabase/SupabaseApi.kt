package com.example.myapplication.supabase

import com.example.myapplication.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object SupabaseApi {
    private val baseUrl = BuildConfig.SUPABASE_URL.trim().trimEnd('/')
    private val anonKey = BuildConfig.SUPABASE_ANON_KEY.trim()

    suspend fun signIn(email: String, password: String): SupabaseSession {
        val response = requestJson(
            path = "/auth/v1/token?grant_type=password",
            method = "POST",
            accessToken = anonKey,
            body = JSONObject()
                .put("email", email)
                .put("password", password)
        )

        return response.toSession(email)
    }

    suspend fun signUp(email: String, password: String, displayName: String): SupabaseSession {
        val response = requestJson(
            path = "/auth/v1/signup",
            method = "POST",
            accessToken = anonKey,
            body = JSONObject()
                .put("email", email)
                .put("password", password)
                .put("data", JSONObject().put("display_name", displayName))
        )

        return response.toSession(email)
    }

    suspend fun upsertProfile(
        session: SupabaseSession,
        displayName: String,
        role: String,
        phoneNumber: String,
        organization: String,
        vehicleId: String
    ) {
        requestJson(
            path = "/rest/v1/profiles?on_conflict=id",
            method = "POST",
            accessToken = session.accessToken,
            prefer = "resolution=merge-duplicates,return=minimal",
            body = JSONObject()
                .put("id", session.userId)
                .put("email", session.email)
                .put("display_name", displayName)
                .put("role", role)
                .put("phone_number", phoneNumber)
                .put("organization", organization)
                .put("vehicle_id", vehicleId)
        )
    }

    suspend fun getMyProfile(session: SupabaseSession): SupabaseSession? {
        val response = requestJsonArrayResult(
            path = "/rest/v1/rpc/get_my_profile",
            method = "POST",
            accessToken = session.accessToken,
            body = JSONObject(),
            prefer = "return=representation"
        )

        val profile = response.optJSONObject(0) ?: return null
        return session.copy(
            displayName = profile.optString("display_name"),
            role = profile.optString("role", "rider").ifBlank { "rider" },
            phoneNumber = profile.optString("phone_number"),
            organization = profile.optString("organization"),
            vehicleId = profile.optString("vehicle_id"),
            emtCode = profile.optString("emt_code")
        )
    }

    suspend fun sendCrash(
        session: SupabaseSession,
        lat: Double,
        lng: Double,
        speedKmh: Float,
        acceleration: Float
    ): String {
        val response = requestJsonArrayResult(
            path = "/rest/v1/crashes",
            method = "POST",
            accessToken = session.accessToken,
            prefer = "return=representation",
            body = JSONObject()
                .put("user_id", session.userId)
                .put("lat", lat)
                .put("lng", lng)
                .put("speed_kmh", speedKmh)
                .put("acceleration", acceleration)
                .put("status", "unacknowledged")
        )

        return response.optJSONObject(0)?.optString("id").orEmpty()
    }

    suspend fun getMyEmtCode(session: SupabaseSession): String =
        withContext(Dispatchers.IO) {
            requestText(
                path = "/rest/v1/rpc/get_my_emt_code",
                method = "POST",
                accessToken = session.accessToken,
                body = "{}",
                prefer = null
            ).trim().trim('"')
        }

    suspend fun linkEmtByCode(session: SupabaseSession, emtCode: String): String =
        withContext(Dispatchers.IO) {
            requestText(
                path = "/rest/v1/rpc/link_emt_by_code",
                method = "POST",
                accessToken = session.accessToken,
                body = JSONObject().put("target_emt_code", emtCode).toString(),
                prefer = null
            ).trim().trim('"')
        }

    suspend fun getReceiverAlerts(session: SupabaseSession): List<ReceiverAlert> {
        val response = requestJsonArrayResult(
            path = "/rest/v1/rpc/get_my_broadcasts",
            method = "POST",
            accessToken = session.accessToken,
            body = JSONObject(),
            prefer = "return=representation"
        )

        return response.toReceiverAlerts()
    }

    suspend fun updateBroadcastResponse(
        session: SupabaseSession,
        broadcastId: String,
        responseStatus: String,
        note: String = ""
    ) {
        requestJson(
            path = "/rest/v1/rpc/update_broadcast_response",
            method = "POST",
            accessToken = session.accessToken,
            prefer = "return=minimal",
            body = JSONObject()
                .put("target_broadcast_id", broadcastId)
                .put("target_response_status", responseStatus)
                .put("target_note", note)
        )
    }

    private suspend fun requestJson(
        path: String,
        method: String,
        accessToken: String,
        body: JSONObject,
        prefer: String? = null
    ): JSONObject = withContext(Dispatchers.IO) {
        val text = requestText(path, method, accessToken, body.toString(), prefer)
        if (text.isBlank()) JSONObject() else JSONObject(text)
    }

    private suspend fun requestJsonArrayResult(
        path: String,
        method: String,
        accessToken: String,
        body: JSONObject,
        prefer: String
    ): JSONArray = withContext(Dispatchers.IO) {
        val text = requestText(path, method, accessToken, body.toString(), prefer)
        if (text.isBlank()) JSONArray() else JSONArray(text)
    }

    private fun requestText(
        path: String,
        method: String,
        accessToken: String,
        body: String,
        prefer: String?
    ): String {
        ensureConfigured()

        val connection = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            doInput = true
            doOutput = true
            setRequestProperty("apikey", anonKey)
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "application/json")
            prefer?.let { setRequestProperty("Prefer", it) }
        }

        OutputStreamWriter(connection.outputStream).use { writer ->
            writer.write(body)
        }

        val statusCode = connection.responseCode
        val stream = if (statusCode in 200..299) {
            connection.inputStream
        } else {
            connection.errorStream
        }

        val responseText = stream?.bufferedReader()?.use(BufferedReader::readText).orEmpty()
        connection.disconnect()

        if (statusCode !in 200..299) {
            throw IllegalStateException(extractError(responseText, statusCode))
        }

        return responseText
    }

    private fun JSONObject.toSession(fallbackEmail: String): SupabaseSession {
        val accessToken = optString("access_token")
        val user = optJSONObject("user")
        val userId = user?.optString("id").orEmpty()
        val email = user?.optString("email").takeUnless { it.isNullOrBlank() } ?: fallbackEmail

        if (accessToken.isBlank()) {
            throw IllegalStateException("Account created. Confirm your email, then log in.")
        }
        if (userId.isBlank()) {
            throw IllegalStateException("Supabase returned no user id")
        }

        return SupabaseSession(
            userId = userId,
            email = email,
            accessToken = accessToken
        )
    }

    private fun JSONArray.toReceiverAlerts(): List<ReceiverAlert> {
        return (0 until length()).mapNotNull { index ->
            val item = optJSONObject(index) ?: return@mapNotNull null
            ReceiverAlert(
                broadcastId = item.optString("broadcast_id"),
                crashId = item.optString("crash_id"),
                riderId = item.optString("rider_id"),
                riderName = item.optString("rider_name"),
                riderEmail = item.optString("rider_email"),
                riderPhone = item.optString("rider_phone"),
                lat = item.optDouble("lat"),
                lng = item.optDouble("lng"),
                speedKmh = item.optDouble("speed_kmh").toFloat(),
                acceleration = item.optDouble("acceleration").toFloat(),
                crashStatus = item.optString("crash_status"),
                broadcastStatus = item.optString("broadcast_status"),
                responseStatus = item.optString("response_status"),
                createdAt = item.optString("created_at"),
                acknowledgedAt = item.optString("acknowledged_at")
            )
        }
    }

    private fun ensureConfigured() {
        if (baseUrl.isBlank() || anonKey.isBlank()) {
            throw IllegalStateException("Set SUPABASE_URL and SUPABASE_ANON_KEY in gradle.properties")
        }
    }

    private fun extractError(responseText: String, statusCode: Int): String {
        if (responseText.isBlank()) return "Supabase request failed with HTTP $statusCode"

        return runCatching {
            val json = JSONObject(responseText)
            json.optString("msg")
                .ifBlank { json.optString("message") }
                .ifBlank { responseText }
        }.getOrElse {
            responseText
        }
    }
}
