package com.example.myapplication.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.lifecycle.lifecycleScope
import com.example.myapplication.sensor.CrashDetector
import com.example.myapplication.sensor.CrashStatus
import com.example.myapplication.sms.SmsHelper
import com.example.myapplication.supabase.AuthHelper
import com.example.myapplication.supabase.ReceiverAlert
import com.example.myapplication.supabase.SupabaseApi
import com.example.myapplication.supabase.SupabaseSession
import com.example.myapplication.utils.Constants
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private var accelerometer: Sensor? = null

    private var session: SupabaseSession? = null
    private val crashDetector = CrashDetector()

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var lastLocation: Location? = null
    private var lastLocationTimestampMillis = 0L
    private var speedKmh = 0f

    private var uiState by mutableStateOf(CrashDashboardUiState())
    private var loginState by mutableStateOf(LoginUiState())
    private var loggedIn by mutableStateOf(false)
    private var pendingCrash: PendingCrash? = null
    private var confirmationJob: Job? = null
    private var receiverPollJob: Job? = null
    private var alertRingtone: Ringtone? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        session = AuthHelper.currentSession(this)
        loggedIn = session != null
        session?.let { activeSession ->
            uiState = uiState.copy(
                userRole = activeSession.role,
                emtCode = activeSession.emtCode.ifBlank { uiState.emtCode },
                selectedTab = if (activeSession.role == "receiver") DashboardTab.ALERTS else DashboardTab.HOME
            )
        }
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        setContent {
            if (loggedIn) {
                CrashDashboardScreen(
                    state = uiState,
                    onManualSos = ::sendManualSos,
                    onImSafe = ::cancelPendingCrashAlert,
                    onSendNow = ::sendPendingCrashNow,
                    onContactInputChange = ::updateContactInput,
                    onAddContact = ::addEmergencyContact,
                    onRemoveContact = ::removeEmergencyContact,
                    onEmtLinkInputChange = ::updateEmtLinkInput,
                    onLinkEmt = ::linkEmtReceiver,
                    onToggleMonitoring = ::toggleMonitoring,
                    onGetLocation = ::requestLocationRefresh,
                    onSimulateCrash = ::simulateCrashDetection,
                    onTabSelected = ::selectTab,
                    onRefreshReceiverAlerts = ::refreshReceiverAlerts,
                    onAcknowledgeAlert = ::acknowledgeAlert,
                    onMarkOnTheWay = ::markAlertOnTheWay,
                    onResolveAlert = ::resolveAlert,
                    onOpenAlertMap = ::openAlertMap,
                    onCallRider = ::callRider,
                    onSignOut = ::signOut
                )
            } else {
                LoginScreen(
                    state = loginState,
                    onEmailChange = { loginState = loginState.copy(email = it) },
                    onPasswordChange = { loginState = loginState.copy(password = it) },
                    onDisplayNameChange = { loginState = loginState.copy(displayName = it) },
                    onRoleChange = { loginState = loginState.copy(role = it) },
                    onPhoneNumberChange = { loginState = loginState.copy(phoneNumber = it) },
                    onOrganizationChange = { loginState = loginState.copy(organization = it) },
                    onVehicleIdChange = { loginState = loginState.copy(vehicleId = it) },
                    onSubmit = ::submitAuth,
                    onToggleMode = ::toggleAuthMode
                )
            }
        }

        refreshEmergencyContacts()
        refreshEmtCode()

        ActivityCompat.requestPermissions(
            this,
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.SEND_SMS
            ),
            1
        )
    }

    override fun onResume() {
        super.onResume()
        if (!loggedIn) return
        uiState = uiState.copy(monitoring = true)
        if (session?.role != "receiver") {
            accelerometer?.also {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
            }
            startLocationUpdates()
        }
        startReceiverPolling()
    }

    override fun onPause() {
        super.onPause()
        uiState = uiState.copy(monitoring = false)
        sensorManager.unregisterListener(this)
        receiverPollJob?.cancel()
        stopAlarm()
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        if (ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) return

        val request = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY,
            Constants.CrashDetection.LOCATION_UPDATE_INTERVAL_MILLIS
        ).build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                for (location in result.locations) {
                    updateSpeed(location)
                    lastLocation = location
                    lastLocationTimestampMillis = location.time
                    uiState = uiState.copy(
                        speedKmh = speedKmh,
                        lastLocationText = location.toDisplayText()
                    )
                }
            }
        }

        fusedLocationClient.requestLocationUpdates(request, callback, mainLooper)
    }

    private fun updateSpeed(location: Location) {
        val previousLocation = lastLocation ?: return
        val previousTime = lastLocationTimestampMillis.takeIf { it > 0L } ?: previousLocation.time
        val elapsedSeconds = (location.time - previousTime) / 1000f
        if (elapsedSeconds <= 0f) return

        val calculatedSpeedKmh = previousLocation.distanceTo(location) / elapsedSeconds * 3.6f
        speedKmh =
            Constants.CrashDetection.SPEED_SMOOTHING_OLD_WEIGHT * speedKmh +
                Constants.CrashDetection.SPEED_SMOOTHING_NEW_WEIGHT * calculatedSpeedKmh
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!uiState.monitoring) return

        event?.let {
            val ax = it.values[0]
            val ay = it.values[1]
            val az = it.values[2]
            val currentTime = System.currentTimeMillis()

            val result = crashDetector.process(
                ax = ax,
                ay = ay,
                az = az,
                speedKmh = speedKmh,
                timestampMillis = currentTime
            )

            uiState = uiState.copy(
                ax = ax,
                ay = ay,
                az = az,
                speedKmh = speedKmh,
                isMoving = result.isMoving,
                rawAcceleration = result.rawAcceleration,
                filteredAcceleration = result.filteredAcceleration,
                status = result.status
            )

            if (result.status == CrashStatus.CONFIRMED && pendingCrash == null) {
                startCrashConfirmation(result.confirmedAcceleration, currentTime)
            }
        }
    }

    private fun startCrashConfirmation(acceleration: Float, timestampMillis: Long) {
        val loc = lastLocation
        pendingCrash = PendingCrash(
            lat = loc?.latitude ?: 0.0,
            lng = loc?.longitude ?: 0.0,
            speedKmh = speedKmh,
            acceleration = acceleration,
            timestampMillis = timestampMillis
        )

        confirmationJob?.cancel()
        confirmationJob = lifecycleScope.launch {
            for (secondsRemaining in 10 downTo 1) {
                uiState = uiState.copy(
                    confirmationVisible = true,
                    confirmationSecondsRemaining = secondsRemaining,
                    lastAlertText = "Crash detected. Waiting for rider response."
                )
                delay(1_000L)
            }
            sendPendingCrashNow()
        }
    }

    private fun cancelPendingCrashAlert() {
        confirmationJob?.cancel()
        pendingCrash = null
        crashDetector.reset()
        uiState = uiState.copy(
            status = CrashStatus.NORMAL,
            confirmationVisible = false,
            lastAlertText = "Alert cancelled by rider"
        )
    }

    private fun sendPendingCrashNow() {
        val crash = pendingCrash ?: return
        confirmationJob?.cancel()
        pendingCrash = null
        uiState = uiState.copy(
            confirmationVisible = false,
            lastAlertText = "Sending SOS alert"
        )
        sendCrashAlert(crash)
    }

    private fun sendManualSos() {
        val loc = lastLocation
        sendCrashAlert(
            PendingCrash(
                lat = loc?.latitude ?: 0.0,
                lng = loc?.longitude ?: 0.0,
                speedKmh = speedKmh,
                acceleration = uiState.filteredAcceleration,
                timestampMillis = System.currentTimeMillis()
            )
        )
    }

    private fun sendCrashAlert(crash: PendingCrash) {
        Log.d("CrashDetection", "Sending crash alert")

        val activeSession = session
        if (activeSession == null) {
            uiState = uiState.copy(lastAlertText = "Sign in before sending SOS")
            return
        }

        lifecycleScope.launch {
            try {
                val crashId = SupabaseApi.sendCrash(
                    session = activeSession,
                    lat = crash.lat,
                    lng = crash.lng,
                    speedKmh = crash.speedKmh,
                    acceleration = crash.acceleration
                )
                Log.d("CrashDetection", "Crash reported: $crashId")
                uiState = uiState.copy(lastAlertText = "SOS sent to Supabase")
            } catch (error: Exception) {
                Log.e("CrashDetection", "Supabase crash report failed", error)
                sendSmsFallback(crash)
            }
        }
    }

    private fun sendSmsFallback(crash: PendingCrash) {
        if (ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.SEND_SMS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            uiState = uiState.copy(lastAlertText = "SMS permission missing")
            return
        }

        val contacts = SmsHelper.getEmergencyContacts(this)
        if (contacts.isEmpty()) {
            uiState = uiState.copy(lastAlertText = "Supabase failed. No SMS contacts saved.")
            return
        }

        SmsHelper.sendCrashAlert(
            context = this,
            lat = crash.lat,
            lng = crash.lng,
            timestampMillis = crash.timestampMillis,
            phoneNumbers = contacts
        )
        uiState = uiState.copy(lastAlertText = "Supabase failed. SMS fallback attempted.")
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun Location.toDisplayText(): String =
        "Lat ${"%.5f".format(latitude)}, Lng ${"%.5f".format(longitude)}"

    private fun updateContactInput(value: String) {
        uiState = uiState.copy(contactInput = value)
    }

    private fun addEmergencyContact() {
        val contact = uiState.contactInput.trim()
        if (contact.isEmpty()) {
            uiState = uiState.copy(contactMessage = "Enter a phone number first")
            return
        }

        val contacts = (uiState.emergencyContacts + contact).distinct()
        SmsHelper.saveEmergencyContacts(this, contacts)
        uiState = uiState.copy(
            contactInput = "",
            emergencyContacts = contacts,
            contactMessage = "${contacts.size} emergency contact${if (contacts.size == 1) "" else "s"} saved"
        )
    }

    private fun removeEmergencyContact(contact: String) {
        val contacts = uiState.emergencyContacts.filterNot { it == contact }
        SmsHelper.saveEmergencyContacts(this, contacts)
        uiState = uiState.copy(
            emergencyContacts = contacts,
            contactMessage = if (contacts.isEmpty()) {
                "No emergency contacts saved"
            } else {
                "${contacts.size} emergency contact${if (contacts.size == 1) "" else "s"} saved"
            }
        )
    }

    private fun refreshEmergencyContacts() {
        val contacts = SmsHelper.getEmergencyContacts(this)
        uiState = uiState.copy(
            emergencyContacts = contacts,
            contactMessage = if (contacts.isEmpty()) {
                "No emergency contacts saved"
            } else {
                "${contacts.size} emergency contact${if (contacts.size == 1) "" else "s"} saved"
            }
        )
    }

    private fun toggleAuthMode() {
        loginState = loginState.copy(
            registering = !loginState.registering,
            message = if (loginState.registering) {
                "Sign in to save crash alerts in Supabase"
            } else {
                "Create an account for crash alert history"
            }
        )
    }

    private fun submitAuth() {
        val email = loginState.email.trim()
        val password = loginState.password
        val displayName = loginState.displayName.trim()

        if (email.isEmpty() || password.isEmpty() || (loginState.registering && displayName.isEmpty())) {
            loginState = loginState.copy(message = "Fill in all required fields")
            return
        }

        loginState = loginState.copy(loading = true, message = "Connecting to Supabase")

        lifecycleScope.launch {
            try {
                val newSession = if (loginState.registering) {
                    AuthHelper.register(
                        context = this@MainActivity,
                        email = email,
                        password = password,
                        displayName = displayName,
                        role = loginState.role,
                        phoneNumber = loginState.phoneNumber.trim(),
                        organization = loginState.organization.trim(),
                        vehicleId = loginState.vehicleId.trim()
                    )
                } else {
                    AuthHelper.login(
                        context = this@MainActivity,
                        email = email,
                        password = password
                    )
                }
                onAuthenticated(newSession)
            } catch (error: Exception) {
                onAuthFailed(error)
            }
        }
    }

    private fun onAuthenticated(newSession: SupabaseSession) {
        session = newSession
        loggedIn = true
        loginState = LoginUiState()
        uiState = uiState.copy(lastAlertText = "Signed in")
        uiState = uiState.copy(
            userRole = newSession.role,
            emtCode = newSession.emtCode.ifBlank { uiState.emtCode },
            selectedTab = if (newSession.role == "receiver") DashboardTab.ALERTS else DashboardTab.HOME
        )
        refreshEmergencyContacts()
        refreshEmtCode()
        if (newSession.role != "receiver") {
            accelerometer?.also {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
            }
            startLocationUpdates()
        } else {
            refreshReceiverAlerts()
        }
        startReceiverPolling()
    }

    private fun onAuthFailed(error: Exception) {
        loginState = loginState.copy(
            loading = false,
            message = error.localizedMessage ?: "Supabase sign in failed"
        )
    }

    private fun signOut() {
        AuthHelper.signOut(this)
        confirmationJob?.cancel()
        receiverPollJob?.cancel()
        stopAlarm()
        pendingCrash = null
        crashDetector.reset()
        sensorManager.unregisterListener(this)
        loggedIn = false
        loginState = LoginUiState(message = "Signed out")
        uiState = CrashDashboardUiState()
        session = null
    }

    private fun selectTab(tab: DashboardTab) {
        uiState = uiState.copy(selectedTab = tab)
    }

    private fun toggleMonitoring() {
        if (session?.role == "receiver") {
            uiState = uiState.copy(lastAlertText = "Receiver mode does not use ride monitoring")
            return
        }

        val shouldMonitor = !uiState.monitoring
        uiState = uiState.copy(monitoring = shouldMonitor)
        if (shouldMonitor) {
            accelerometer?.also {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
            }
            startLocationUpdates()
        } else {
            sensorManager.unregisterListener(this)
        }
    }

    private fun requestLocationRefresh() {
        uiState = uiState.copy(lastLocationText = "Acquiring GPS...")
        startLocationUpdates()
    }

    private fun simulateCrashDetection() {
        val now = System.currentTimeMillis()
        uiState = uiState.copy(
            status = CrashStatus.CONFIRMED,
            lastAlertText = "Crash confirmed"
        )
        startCrashConfirmation(
            acceleration = uiState.filteredAcceleration.coerceAtLeast(25f),
            timestampMillis = now
        )
    }

    private fun updateEmtLinkInput(value: String) {
        uiState = uiState.copy(emtLinkInput = value.uppercase())
    }

    private fun refreshEmtCode() {
        val activeSession = session ?: return
        lifecycleScope.launch {
            try {
                val code = SupabaseApi.getMyEmtCode(activeSession)
                uiState = uiState.copy(emtCode = code.ifBlank { "Unavailable" })
            } catch (error: Exception) {
                uiState = uiState.copy(emtCode = "Unavailable")
            }
        }
    }

    private fun refreshReceiverAlerts() {
        val activeSession = session ?: return
        lifecycleScope.launch {
            try {
                val previousPendingIds = uiState.receiverAlerts
                    .filter { it.responseStatus == "pending" }
                    .map { it.broadcastId }
                    .toSet()
                val alerts = SupabaseApi.getReceiverAlerts(activeSession)
                val pendingAlerts = alerts.filter { it.responseStatus == "pending" }
                val hasNewPending = pendingAlerts.any { it.broadcastId !in previousPendingIds }

                uiState = uiState.copy(
                    receiverAlerts = alerts,
                    receiverAlertMessage = if (alerts.isEmpty()) {
                        "No broadcasts received"
                    } else {
                        "${pendingAlerts.size} pending broadcast${if (pendingAlerts.size == 1) "" else "s"}"
                    }
                )

                if (pendingAlerts.isNotEmpty() && (hasNewPending || alertRingtone?.isPlaying != true)) {
                    startAlarm()
                } else if (pendingAlerts.isEmpty()) {
                    stopAlarm()
                }
            } catch (error: Exception) {
                uiState = uiState.copy(
                    receiverAlertMessage = error.localizedMessage ?: "Could not load broadcasts"
                )
            }
        }
    }

    private fun startReceiverPolling() {
        receiverPollJob?.cancel()
        if (session?.role != "receiver") return

        receiverPollJob = lifecycleScope.launch {
            while (true) {
                refreshReceiverAlerts()
                delay(15_000L)
            }
        }
    }

    private fun updateReceiverAlert(alert: ReceiverAlert, status: String) {
        val activeSession = session ?: return
        lifecycleScope.launch {
            try {
                SupabaseApi.updateBroadcastResponse(activeSession, alert.broadcastId, status)
                if (status in setOf("acknowledged", "on_the_way", "resolved")) {
                    stopAlarm()
                }
                refreshReceiverAlerts()
            } catch (error: Exception) {
                uiState = uiState.copy(
                    receiverAlertMessage = error.localizedMessage ?: "Could not update broadcast"
                )
            }
        }
    }

    private fun acknowledgeAlert(alert: ReceiverAlert) {
        updateReceiverAlert(alert, "acknowledged")
    }

    private fun markAlertOnTheWay(alert: ReceiverAlert) {
        updateReceiverAlert(alert, "on_the_way")
    }

    private fun resolveAlert(alert: ReceiverAlert) {
        updateReceiverAlert(alert, "resolved")
    }

    private fun openAlertMap(alert: ReceiverAlert) {
        val uri = Uri.parse("geo:${alert.lat},${alert.lng}?q=${alert.lat},${alert.lng}(Crash alert)")
        val intent = Intent(Intent.ACTION_VIEW, uri)
        runCatching {
            startActivity(intent)
        }.onFailure {
            uiState = uiState.copy(receiverAlertMessage = "No map app available")
        }
    }

    private fun callRider(alert: ReceiverAlert) {
        if (alert.riderPhone.isBlank()) {
            uiState = uiState.copy(receiverAlertMessage = "No rider phone number saved")
            return
        }

        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${alert.riderPhone}"))
        runCatching {
            startActivity(intent)
        }.onFailure {
            uiState = uiState.copy(receiverAlertMessage = "No dialer app available")
        }
    }

    private fun startAlarm() {
        if (alertRingtone?.isPlaying == true) return

        val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        alertRingtone = RingtoneManager.getRingtone(this, alarmUri)
        alertRingtone?.play()
    }

    private fun stopAlarm() {
        alertRingtone?.stop()
        alertRingtone = null
    }

    private fun linkEmtReceiver() {
        val activeSession = session
        val code = uiState.emtLinkInput.trim()

        if (activeSession == null) {
            uiState = uiState.copy(emtBroadcastMessage = "Sign in before linking EMT receivers")
            return
        }

        if (code.isEmpty()) {
            uiState = uiState.copy(emtBroadcastMessage = "Enter a receiver code first")
            return
        }

        uiState = uiState.copy(emtBroadcastMessage = "Linking receiver")
        lifecycleScope.launch {
            try {
                SupabaseApi.linkEmtByCode(activeSession, code)
                uiState = uiState.copy(
                    emtLinkInput = "",
                    emtBroadcastMessage = "Receiver linked. Future crashes will broadcast to this account."
                )
            } catch (error: Exception) {
                uiState = uiState.copy(
                    emtBroadcastMessage = error.localizedMessage ?: "Could not link receiver"
                )
            }
        }
    }
}

private data class PendingCrash(
    val lat: Double,
    val lng: Double,
    val speedKmh: Float,
    val acceleration: Float,
    val timestampMillis: Long
)
