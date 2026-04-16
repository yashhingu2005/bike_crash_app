package com.example.myapplication.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.sensor.CrashStatus
import com.example.myapplication.supabase.ReceiverAlert

private val Background = Color(0xFF0F0F10)
private val Panel = Color(0xFF1A1A1C)
private val PanelAlt = Color(0xFF222225)
private val Border = Color(0xFF2D2D30)
private val TextPrimary = Color(0xFFFFFFFF)
private val TextMuted = Color(0xFF666666)
private val TextSoft = Color(0xFFBBBBBB)
private val Accent = Color(0xFFE05A47)
private val Danger = Color(0xFFC0392B)
private val Safe = Color(0xFF52C752)
private val Warning = Color(0xFFE8742A)
private val Blue = Color(0xFF5A9CF5)

enum class DashboardTab {
    HOME,
    LIVE,
    CONTACTS,
    ALERTS
}

data class CrashDashboardUiState(
    val ax: Float = 0f,
    val ay: Float = 0f,
    val az: Float = 0f,
    val speedKmh: Float = 0f,
    val isMoving: Boolean = false,
    val rawAcceleration: Float = 0f,
    val filteredAcceleration: Float = 9.8f,
    val status: CrashStatus = CrashStatus.NORMAL,
    val lastLocationText: String = "Acquiring GPS...",
    val lastAlertText: String = "No alerts sent",
    val monitoring: Boolean = true,
    val confirmationVisible: Boolean = false,
    val confirmationSecondsRemaining: Int = 10,
    val contactInput: String = "",
    val emergencyContacts: List<String> = emptyList(),
    val contactMessage: String = "No emergency contacts saved",
    val emtCode: String = "Loading",
    val emtLinkInput: String = "",
    val emtBroadcastMessage: String = "No EMT receivers linked",
    val userRole: String = "rider",
    val receiverAlerts: List<ReceiverAlert> = emptyList(),
    val receiverAlertMessage: String = "No broadcasts received",
    val selectedTab: DashboardTab = DashboardTab.HOME
)

@Composable
fun CrashDashboardScreen(
    state: CrashDashboardUiState,
    onManualSos: () -> Unit,
    onImSafe: () -> Unit,
    onSendNow: () -> Unit,
    onContactInputChange: (String) -> Unit,
    onAddContact: () -> Unit,
    onRemoveContact: (String) -> Unit,
    onEmtLinkInputChange: (String) -> Unit,
    onLinkEmt: () -> Unit,
    onToggleMonitoring: () -> Unit,
    onGetLocation: () -> Unit,
    onSimulateCrash: () -> Unit,
    onTabSelected: (DashboardTab) -> Unit,
    onRefreshReceiverAlerts: () -> Unit,
    onAcknowledgeAlert: (ReceiverAlert) -> Unit,
    onMarkOnTheWay: (ReceiverAlert) -> Unit,
    onResolveAlert: (ReceiverAlert) -> Unit,
    onOpenAlertMap: (ReceiverAlert) -> Unit,
    onCallRider: (ReceiverAlert) -> Unit,
    onSignOut: () -> Unit
) {
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = Background) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    ScreenHeader(state)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        when (state.selectedTab) {
                            DashboardTab.HOME -> HomeScreen(
                                state = state,
                                onManualSos = onManualSos,
                                onToggleMonitoring = onToggleMonitoring,
                                onGetLocation = onGetLocation,
                                onSimulateCrash = onSimulateCrash
                            )
                            DashboardTab.LIVE -> LiveScreen(state)
                            DashboardTab.CONTACTS -> ContactsScreen(
                                state = state,
                                onContactInputChange = onContactInputChange,
                                onAddContact = onAddContact,
                                onRemoveContact = onRemoveContact,
                                onEmtLinkInputChange = onEmtLinkInputChange,
                                onLinkEmt = onLinkEmt
                            )
                            DashboardTab.ALERTS -> ReceiverAlertsScreen(
                                state = state,
                                onRefreshReceiverAlerts = onRefreshReceiverAlerts,
                                onAcknowledgeAlert = onAcknowledgeAlert,
                                onMarkOnTheWay = onMarkOnTheWay,
                                onResolveAlert = onResolveAlert,
                                onOpenAlertMap = onOpenAlertMap,
                                onCallRider = onCallRider
                            )
                        }
                    }
                    BottomNav(
                        selectedTab = state.selectedTab,
                        onTabSelected = onTabSelected,
                        onSignOut = onSignOut
                    )
                }

                if (state.confirmationVisible) {
                    CrashConfirmationDialog(
                        secondsRemaining = state.confirmationSecondsRemaining,
                        onImSafe = onImSafe,
                        onSendNow = onSendNow
                    )
                }
            }
        }
    }
}

@Composable
private fun ScreenHeader(state: CrashDashboardUiState) {
    val label = when (state.selectedTab) {
        DashboardTab.HOME -> "Home · Crash dashboard"
        DashboardTab.LIVE -> "Live · Sensor data"
        DashboardTab.CONTACTS -> "Contacts & Alerts"
        DashboardTab.ALERTS -> "Receiver · Broadcasts"
    }

    Text(
        text = label,
        color = TextMuted,
        fontSize = 12.sp,
        modifier = Modifier.padding(start = 14.dp, top = 10.dp, end = 14.dp, bottom = 4.dp)
    )
}

@Composable
private fun HomeScreen(
    state: CrashDashboardUiState,
    onManualSos: () -> Unit,
    onToggleMonitoring: () -> Unit,
    onGetLocation: () -> Unit,
    onSimulateCrash: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Hey, ${if (state.userRole == "receiver") "receiver" else "rider"}", color = TextMuted, fontSize = 12.sp)
            OutlinedButton(
                onClick = onToggleMonitoring,
                shape = RoundedCornerShape(20.dp)
            ) {
                Text(
                    text = if (state.monitoring) "Monitoring on" else "Monitoring paused",
                    color = if (state.monitoring) Safe else TextMuted,
                    fontSize = 11.sp
                )
            }
        }

        StatusCard(state)
        if (state.userRole == "receiver") {
            ReceiverSummaryCard(state)
        }
        LocationCard(state, onGetLocation)
        if (state.userRole == "rider") {
            Button(
                onClick = onManualSos,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6B1212))
            ) {
                Text("Send SOS now", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onSimulateCrash,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Simulate crash detection", color = TextMuted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ReceiverSummaryCard(state: CrashDashboardUiState) {
    val pendingCount = state.receiverAlerts.count { it.responseStatus == "pending" }
    PanelBlock {
        Text("Receiver mode", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Spacer(modifier = Modifier.height(6.dp))
        Text("$pendingCount pending broadcast${if (pendingCount == 1) "" else "s"}", color = if (pendingCount > 0) Accent else Safe, fontSize = 13.sp)
        Spacer(modifier = Modifier.height(4.dp))
        Text(state.receiverAlertMessage, color = TextMuted, fontSize = 12.sp)
    }
}

@Composable
private fun StatusCard(state: CrashDashboardUiState) {
    val statusColor = when (state.status) {
        CrashStatus.NORMAL -> Safe
        CrashStatus.IMPACT_DETECTED,
        CrashStatus.VERIFYING -> Warning
        CrashStatus.CONFIRMED -> Accent
        CrashStatus.COOLDOWN -> Color(0xFFC7C752)
    }

    val cardColor = when (state.status) {
        CrashStatus.NORMAL -> Color(0xFF1A2E1A)
        CrashStatus.IMPACT_DETECTED,
        CrashStatus.VERIFYING,
        CrashStatus.CONFIRMED -> Color(0xFF2D1010)
        CrashStatus.COOLDOWN -> Color(0xFF2A2A10)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = cardColor,
        shape = RoundedCornerShape(8.dp),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("CRASH STATUS", color = TextMuted, fontSize = 10.sp, letterSpacing = 1.5.sp)
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = state.status.name.replace('_', ' '),
                color = statusColor,
                fontSize = 30.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(state.lastAlertText, color = TextMuted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun LocationCard(state: CrashDashboardUiState, onGetLocation: () -> Unit) {
    PanelBlock {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(state.lastLocationText, color = TextMuted, fontSize = 12.sp, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = onGetLocation, shape = RoundedCornerShape(8.dp)) {
                Text("Get location", color = Accent, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun LiveScreen(state: CrashDashboardUiState) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("LIVE RIDE DATA", color = TextMuted, fontSize = 10.sp, letterSpacing = 1.5.sp)
        PanelBlock(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("SPEED", color = TextMuted, fontSize = 10.sp, letterSpacing = 1.5.sp)
            Text("${state.speedKmh.format0()} km/h", color = TextPrimary, fontSize = 42.sp, fontWeight = FontWeight.Medium)
            Surface(color = Color(0xFF1A3A1A), shape = RoundedCornerShape(20.dp)) {
                Text(
                    text = if (state.isMoving) "MOVING" else "STOPPED",
                    color = if (state.isMoving) Safe else TextMuted,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            SensorMetric("RAW ACCEL", "${state.rawAcceleration.format2()} g", Modifier.weight(1f))
            SensorMetric("FILTERED", "${state.filteredAcceleration.format2()} g", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            AxisMetric("Ax", state.ax.format2(), Modifier.weight(1f))
            AxisMetric("Ay", state.ay.format2(), Modifier.weight(1f))
            AxisMetric("Az", state.az.format2(), Modifier.weight(1f))
        }
        Text("Live · updates from phone sensors", color = Color(0xFF444444), fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun ContactsScreen(
    state: CrashDashboardUiState,
    onContactInputChange: (String) -> Unit,
    onAddContact: () -> Unit,
    onRemoveContact: (String) -> Unit,
    onEmtLinkInputChange: (String) -> Unit,
    onLinkEmt: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("CONTACTS & ALERTS", color = TextMuted, fontSize = 10.sp, letterSpacing = 1.5.sp)
        EmergencyContactsPanel(state, onContactInputChange, onAddContact, onRemoveContact)
        EmtBroadcastPanel(state, onEmtLinkInputChange, onLinkEmt)
    }
}

@Composable
private fun ReceiverAlertsScreen(
    state: CrashDashboardUiState,
    onRefreshReceiverAlerts: () -> Unit,
    onAcknowledgeAlert: (ReceiverAlert) -> Unit,
    onMarkOnTheWay: (ReceiverAlert) -> Unit,
    onResolveAlert: (ReceiverAlert) -> Unit,
    onOpenAlertMap: (ReceiverAlert) -> Unit,
    onCallRider: (ReceiverAlert) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("INCOMING BROADCASTS", color = TextMuted, fontSize = 10.sp, letterSpacing = 1.5.sp)
            OutlinedButton(onClick = onRefreshReceiverAlerts, shape = RoundedCornerShape(8.dp)) {
                Text("Refresh", color = Accent, fontSize = 11.sp)
            }
        }
        Text(state.receiverAlertMessage, color = TextMuted, fontSize = 12.sp)
        if (state.receiverAlerts.isEmpty()) {
            PanelBlock {
                Text("No crash broadcasts yet", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Spacer(modifier = Modifier.height(6.dp))
                Text("Linked riders will appear here when they send SOS.", color = TextMuted, fontSize = 12.sp)
            }
        }
        state.receiverAlerts.forEach { alert ->
            ReceiverAlertCard(
                alert = alert,
                onAcknowledgeAlert = onAcknowledgeAlert,
                onMarkOnTheWay = onMarkOnTheWay,
                onResolveAlert = onResolveAlert,
                onOpenAlertMap = onOpenAlertMap,
                onCallRider = onCallRider
            )
        }
    }
}

@Composable
private fun ReceiverAlertCard(
    alert: ReceiverAlert,
    onAcknowledgeAlert: (ReceiverAlert) -> Unit,
    onMarkOnTheWay: (ReceiverAlert) -> Unit,
    onResolveAlert: (ReceiverAlert) -> Unit,
    onOpenAlertMap: (ReceiverAlert) -> Unit,
    onCallRider: (ReceiverAlert) -> Unit
) {
    val statusColor = when (alert.responseStatus) {
        "resolved" -> Safe
        "on_the_way" -> Blue
        "acknowledged" -> Warning
        else -> Accent
    }

    PanelBlock {
        Text("CRASH ALERT", color = Accent, fontSize = 10.sp, letterSpacing = 1.5.sp)
        Spacer(modifier = Modifier.height(6.dp))
        Text(alert.riderName.ifBlank { alert.riderEmail.ifBlank { "Linked rider" } }, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Spacer(modifier = Modifier.height(4.dp))
        Text("Status: ${alert.responseStatus.replace('_', ' ')}", color = statusColor, fontSize = 13.sp)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Speed ${alert.speedKmh.format0()} km/h · Accel ${alert.acceleration.format2()} g", color = TextSoft, fontSize = 12.sp)
        Text("Lat ${alert.lat.format5()}, Lng ${alert.lng.format5()}", color = TextMuted, fontSize = 12.sp)
        Text("Time ${alert.createdAt}", color = TextMuted, fontSize = 11.sp)
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = { onAcknowledgeAlert(alert) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2D1010))) {
                Text("Acknowledge", color = TextPrimary, fontSize = 11.sp)
            }
            Button(onClick = { onMarkOnTheWay(alert) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F1F3F))) {
                Text("On the way", color = Blue, fontSize = 11.sp)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { onOpenAlertMap(alert) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp)) {
                Text("Open map", color = Accent, fontSize = 11.sp)
            }
            OutlinedButton(onClick = { onCallRider(alert) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp)) {
                Text("Call rider", color = Safe, fontSize = 11.sp)
            }
            OutlinedButton(onClick = { onResolveAlert(alert) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp)) {
                Text("Resolved", color = TextMuted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun EmergencyContactsPanel(
    state: CrashDashboardUiState,
    onContactInputChange: (String) -> Unit,
    onAddContact: () -> Unit,
    onRemoveContact: (String) -> Unit
) {
    PanelBlock {
        Text("Emergency contacts · SMS fallback", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Spacer(modifier = Modifier.height(8.dp))
        Text(state.contactMessage, color = TextMuted, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = state.contactInput,
                onValueChange = onContactInputChange,
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("Phone number") },
                shape = RoundedCornerShape(8.dp)
            )
            Button(onClick = onAddContact, shape = RoundedCornerShape(8.dp), colors = ButtonDefaults.buttonColors(containerColor = Danger)) {
                Text("Add")
            }
        }
        state.emergencyContacts.forEach { contact ->
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PanelAlt, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(contact, color = TextSoft, fontSize = 12.sp)
                OutlinedButton(onClick = { onRemoveContact(contact) }, shape = RoundedCornerShape(8.dp)) {
                    Text("Remove", color = Danger, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun EmtBroadcastPanel(
    state: CrashDashboardUiState,
    onEmtLinkInputChange: (String) -> Unit,
    onLinkEmt: () -> Unit
) {
    PanelBlock {
        Text("EMT broadcast · Supabase link", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Spacer(modifier = Modifier.height(10.dp))
        Surface(color = Background, shape = RoundedCornerShape(8.dp)) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("YOUR RECEIVER CODE", color = TextMuted, fontSize = 10.sp, letterSpacing = 1.sp)
                Text(state.emtCode, color = Accent, fontSize = 20.sp, fontWeight = FontWeight.Medium, letterSpacing = 3.sp)
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(state.emtBroadcastMessage, color = TextMuted, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = state.emtLinkInput,
                onValueChange = onEmtLinkInputChange,
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("Receiver code") },
                shape = RoundedCornerShape(8.dp)
            )
            Button(onClick = onLinkEmt, shape = RoundedCornerShape(8.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F1F3F))) {
                Text("Link", color = Blue)
            }
        }
    }
}

@Composable
private fun BottomNav(
    selectedTab: DashboardTab,
    onTabSelected: (DashboardTab) -> Unit,
    onSignOut: () -> Unit
) {
    Surface(color = Color(0xFF111113), tonalElevation = 2.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavButton("Home", selectedTab == DashboardTab.HOME) { onTabSelected(DashboardTab.HOME) }
            NavButton("Live", selectedTab == DashboardTab.LIVE) { onTabSelected(DashboardTab.LIVE) }
            NavButton("Contacts", selectedTab == DashboardTab.CONTACTS) { onTabSelected(DashboardTab.CONTACTS) }
            NavButton("Alerts", selectedTab == DashboardTab.ALERTS) { onTabSelected(DashboardTab.ALERTS) }
            NavButton("Sign out", false, onSignOut)
        }
    }
}

@Composable
private fun NavButton(label: String, selected: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, shape = RoundedCornerShape(8.dp)) {
        Text(label, color = if (selected) Accent else TextMuted, fontSize = 10.sp)
    }
}

@Composable
private fun SensorMetric(label: String, value: String, modifier: Modifier = Modifier) {
    PanelBlock(modifier = modifier) {
        Text(label, color = TextMuted, fontSize = 10.sp, letterSpacing = 1.sp)
        Spacer(modifier = Modifier.height(5.dp))
        Text(value, color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun AxisMetric(label: String, value: String, modifier: Modifier = Modifier) {
    PanelBlock(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = TextMuted, fontSize = 10.sp)
        Spacer(modifier = Modifier.height(4.dp))
        Text(value, color = Blue, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun PanelBlock(
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Panel,
        shape = RoundedCornerShape(8.dp),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = horizontalAlignment,
            content = content
        )
    }
}

@Composable
private fun CrashConfirmationDialog(
    secondsRemaining: Int,
    onImSafe: () -> Unit,
    onSendNow: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {},
        shape = RoundedCornerShape(8.dp),
        containerColor = Panel,
        title = { Text("Are you safe?", color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("SOS sends automatically in", color = TextMuted, fontSize = 12.sp)
                Text(secondsRemaining.toString(), color = Accent, fontSize = 40.sp, fontWeight = FontWeight.Medium)
            }
        },
        confirmButton = {
            Button(
                onClick = onImSafe,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F2010))
            ) {
                Text("I'm safe", color = Safe)
            }
        },
        dismissButton = {
            Button(
                onClick = onSendNow,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6B1212))
            ) {
                Text("Send SOS", color = TextPrimary)
            }
        }
    )
}

private fun Float.format0(): String = "%.0f".format(this)

private fun Float.format2(): String = "%.2f".format(this)

private fun Double.format5(): String = "%.5f".format(this)
