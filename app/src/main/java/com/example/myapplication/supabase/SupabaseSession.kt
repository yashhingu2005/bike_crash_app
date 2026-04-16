package com.example.myapplication.supabase

data class SupabaseSession(
    val userId: String,
    val email: String,
    val accessToken: String,
    val displayName: String = "",
    val role: String = "rider",
    val phoneNumber: String = "",
    val organization: String = "",
    val vehicleId: String = "",
    val emtCode: String = ""
)

data class ReceiverAlert(
    val broadcastId: String,
    val crashId: String,
    val riderId: String,
    val riderName: String,
    val riderEmail: String,
    val riderPhone: String,
    val lat: Double,
    val lng: Double,
    val speedKmh: Float,
    val acceleration: Float,
    val crashStatus: String,
    val broadcastStatus: String,
    val responseStatus: String,
    val createdAt: String,
    val acknowledgedAt: String
)
