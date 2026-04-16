package com.example.myapplication

import android.app.Application
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sqrt

class MainViewModel(application: Application) : AndroidViewModel(application), SensorEventListener {

    private val sensorManager = application.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val fusedLocationClient = LocationServices.getFusedLocationProviderClient(application)

    // UI State
    var filteredAcc by mutableStateOf(9.8f)
    var isMonitoring by mutableStateOf(false)
    var crashDetected by mutableStateOf(false)
    var countdownValue by mutableStateOf(10)
    var sosSent by mutableStateOf(false)
    var userId by mutableStateOf(
        Settings.Secure.getString(
            application.contentResolver,
            Settings.Secure.ANDROID_ID
        ) ?: application.packageName
    )
    
    // Receiver State
    var connectedRiderId by mutableStateOf("")
    var incomingAlert by mutableStateOf(false)

    private var countdownJob: Job? = null

    fun startMonitoring() {
        isMonitoring = true
        accelerometer?.also {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    fun stopMonitoring() {
        isMonitoring = false
        sensorManager.unregisterListener(this)
    }

    fun triggerManualSos() {
        sendSos()
    }

    fun cancelCrashAlert() {
        crashDetected = false
        countdownJob?.cancel()
    }

    private fun sendSos() {
        sosSent = true
        crashDetected = false
        // Get location and report
        try {
            fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener { location ->
                    CrashReporter.reportCrash(
                        latitude = location?.latitude ?: 0.0,
                        longitude = location?.longitude ?: 0.0,
                        speedKmh = 0f,
                        userId = userId
                    )
                }
        } catch (e: SecurityException) {
            // Handle lack of permission
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!isMonitoring || crashDetected) return
        
        event?.let {
            val ax = it.values[0]
            val ay = it.values[1]
            val az = it.values[2]
            val rawAcc = sqrt(ax * ax + ay * ay + az * az)
            filteredAcc = 0.7f * filteredAcc + 0.3f * rawAcc

            if (filteredAcc > 15) { // Threshold for crash
                startCrashCountdown()
            }
        }
    }

    private fun startCrashCountdown() {
        crashDetected = true
        countdownValue = 10
        countdownJob = viewModelScope.launch {
            while (countdownValue > 0) {
                delay(1000)
                countdownValue--
            }
            sendSos()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onCleared() {
        super.onCleared()
        stopMonitoring()
    }
}
