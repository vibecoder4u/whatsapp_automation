package com.leadkall.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF17243A)
private val Muted = Color(0xFF778397)
private val Brand = Color(0xFF315FEA)
private val Canvas = Color(0xFFF5F7FB)
private val Green = Color(0xFF15966A)
private val Orange = Color(0xFFE58A32)

data class Lead(
    val name: String,
    val phone: String,
    val source: String,
    val status: String,
    val time: String,
    val initials: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { LeadKallApp() }
    }
}

@Composable
private fun LeadKallApp() {
    val leads = remember {
        mutableStateListOf(
            Lead("Aarav Sharma", "+91 98765 43210", "Missed call", "New", "2 min ago", "AS"),
            Lead("Priya Verma", "+91 91234 56780", "WhatsApp", "Interested", "18 min ago", "PV"),
            Lead("Rohan Mehta", "+91 99887 76655", "Website enquiry", "Follow-up", "1 hour ago", "RM"),
            Lead("Neha Gupta", "+91 90909 12345", "Missed call", "Booked", "Yesterday", "NG"),
            Lead("Kabir Singh", "+91 98111 22334", "Referral", "New", "Yesterday", "KS")
        )
    }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddLead by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var selectedLead by remember { mutableStateOf<Lead?>(null) }

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Brand,
            onPrimary = Color.White,
            background = Canvas,
            surface = Color.White,
            onSurface = Ink,
            secondary = Green
        )
    ) {
        Scaffold(
            containerColor = Canvas,
            topBar = {
                Column(
                    Modifier.fillMaxWidth().background(Color.White)
                        .statusBarsPadding()
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(Brand),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.bolt, null, tint = Color.White)
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text("LeadKall", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Text("BUSINESS GROWTH, ON AUTOPILOT", fontSize = 9.sp, letterSpacing = 1.1.sp, color = Muted)
                        }
                        IconButton(onClick = { selectedTab = 3 }) {
                            Icon(Icons.Default.Settings, "Settings", tint = Muted)
                        }
                        Box {
                            IconButton(onClick = { }) {
                                Icon(Icons.Default.NotificationsNone, "Notifications", tint = Ink)
                            }
                            Box(Modifier.padding(top = 8.dp, end = 8.dp).size(8.dp).clip(CircleShape).background(Orange))
                        }
                    }
                    HorizontalDivider(color = Color(0xFFF0F2F6))
                }
            },
            bottomBar = {
                NavigationBar(containerColor = Color.White, tonalElevation = 8.dp) {
                    val items = listOf(
                        Triple("Home", Icons.Default.Home, 0),
                        Triple("Leads", Icons.Default.PeopleAlt, 1),
                        Triple("Activity", Icons.Default.Timeline, 2),
                        Triple("Settings", Icons.Default.Tune, 3)
                    )
                    items.forEach { (label, icon, index) ->
                        NavigationBarItem(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index; selectedLead = null },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Brand,
                                selectedTextColor = Brand,
                                indicatorColor = Color(0xFFEAF0FF),
                                unselectedIconColor = Muted,
                                unselectedTextColor = Muted
                            )
                        )
                    }
                }
            },
            floatingActionButton = {
                if (selectedTab == 1) {
                    FloatingActionButton(
                        onClick = { showAddLead = true },
                        containerColor = Brand,
                        contentColor = Color.White
                    ) { Icon(Icons.Default.Add, "Add lead") }
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when {
                    selectedLead != null -> LeadDetail(selectedLead!!, onBack = { selectedLead = null })
                    selectedTab == 0 -> Dashboard(
                        leads = leads,
                        onViewLeads = { selectedTab = 1 },
                        onSelectLead = { selectedLead = it }
                    )
                    selectedTab == 1 -> LeadsScreen(
                        leads = leads,
                        search = search,
                        onSearch = { search = it },
                        onSelectLead = { selectedLead = it }
                    )
                    selectedTab == 2 -> ActivityScreen(leads)
                    else -> SettingsScreen()
                }
            }
        }
        if (showAddLead) {
            AddLeadDialog(
                onDismiss = { showAddLead = false },
                onAdd = { name, phone ->
                    leads.add(0, Lead(name, phone, "Added manually", "New", "Just now", initials(name)))
                    showAddLead = false
                }
            )
        }
    }
}

@Composable
private fun Dashboard(leads: List<Lead>, onViewLeads: () -> Unit, onSelectLead: (Lead) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(20.dp))
        Text("Good morning 👋", color = Muted, fontSize = 14.sp)
        Text("Here’s your business pulse.", color = Ink, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("TODAY'S OVERVIEW", fontSize = 11.sp, letterSpacing = 1.sp, color = Muted, fontWeight = FontWeight.SemiBold)
            }
            Row(
                Modifier.clip(RoundedCornerShape(30.dp)).background(Color(0xFFE7F7F0)).padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(Green))
                Spacer(Modifier.width(6.dp))
                Text("On track", color = Green, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("New leads", "12", "+3 today", Icons.Default.PersonAddAlt1, Brand, Modifier.weight(1f))
                MetricCard("Calls missed", "08", "5 recovered", Icons.Default.CallMissed, Orange, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("Replies sent", "10", "2 awaiting reply", Icons.Default.Send, Color(0xFF7A5BE7), Modifier.weight(1f))
                MetricCard("Bookings", "04", "This week", Icons.Default.CalendarMonth, Green, Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(22.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Recent leads", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
            TextButton(onClick = onViewLeads) { Text("View all", color = Brand) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            leads.take(3).forEach { LeadRow(it, onClick = { onSelectLead(it) }) }
        }
        Spacer(Modifier.height(22.dp))
        Text("Your next steps", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(10.dp))
        TaskCard("Follow up with Rohan Mehta", "Today · 4:30 PM", "Call back", Orange)
        Spacer(Modifier.height(9.dp))
        TaskCard("Confirm Priya’s appointment", "Tomorrow · 10:00 AM", "Appointment", Brand)
        Spacer(Modifier.height(20.dp))
        Text("LeadKall keeps your customer history and follow-ups organised on this device.", color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun MetricCard(title: String, value: String, hint: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = .11f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.weight(1f))
                Icon(Icons.Default.MoreHoriz, null, tint = Color(0xFFB4BDCA))
            }
            Spacer(Modifier.height(13.dp))
            Text(value, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            Spacer(Modifier.height(4.dp))
            Text(hint, fontSize = 10.sp, color = Muted)
        }
    }
}

@Composable
private fun LeadsScreen(leads: List<Lead>, search: String, onSearch: (String) -> Unit, onSelectLead: (Lead) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(20.dp))
        Text("Your customers", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Ink)
        Text("Every enquiry, in one organised place.", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = search,
            onValueChange = onSearch,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search name or phone", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = Muted) },
            trailingIcon = { if (search.isNotEmpty()) IconButton(onClick = { onSearch("") }) { Icon(Icons.Default.Close, null) } },
            shape = RoundedCornerShape(14.dp),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = Color(0xFFE3E8F0),
                focusedBorderColor = Brand
            )
        )
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${leads.size} customers", color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text("Recently updated", color = Brand, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 90.dp)) {
            items(leads.filter { it.name.contains(search, true) || it.phone.contains(search, true) }) { lead ->
                LeadRow(lead) { onSelectLead(lead) }
            }
        }
    }
}

@Composable
private fun LeadRow(lead: Lead, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(1.dp)
    ) {
        Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(43.dp).clip(CircleShape).background(Color(0xFFEAF0FF)), contentAlignment = Alignment.Center) {
                Text(lead.initials, color = Brand, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(lead.name, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Spacer(Modifier.height(3.dp))
                Text(lead.phone, color = Muted, fontSize = 11.sp)
                Spacer(Modifier.height(5.dp))
                Text(lead.source, color = Muted, fontSize = 10.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                StatusPill(lead.status)
                Spacer(Modifier.height(7.dp))
                Text(lead.time, color = Muted, fontSize = 9.sp)
            }
        }
    }
}

@Composable
private fun StatusPill(status: String) {
    val color = when (status) {
        "Booked" -> Green
        "Interested" -> Brand
        "Follow-up" -> Orange
        else -> Color(0xFF718096)
    }
    Box(Modifier.clip(RoundedCornerShape(30.dp)).background(color.copy(alpha = .10f)).padding(horizontal = 9.dp, vertical = 5.dp)) {
        Text(status, color = color, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun LeadDetail(lead: Lead, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) {
            Icon(Icons.Default.ArrowBack, null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text("Back to leads")
        }
        Spacer(Modifier.height(12.dp))
        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(64.dp).clip(CircleShape).background(Color(0xFFEAF0FF)), contentAlignment = Alignment.Center) {
                    Text(lead.initials, color = Brand, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
                Text(lead.name, color = Ink, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Text(lead.phone, color = Muted, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                StatusPill(lead.status)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(onClick = { }) { Icon(Icons.Default.Call, null); Spacer(Modifier.width(6.dp)); Text("Call") }
                    FilledTonalButton(onClick = { }) { Icon(Icons.Default.Chat, null); Spacer(Modifier.width(6.dp)); Text("Message") }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Customer activity", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        TaskCard("Lead created · ${lead.source}", lead.time, "Enquiry", Brand)
        Spacer(Modifier.height(8.dp))
        TaskCard("Customer profile added", "Contact details saved", "Profile", Green)
        Spacer(Modifier.height(18.dp))
        Text("Next step", color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Spacer(Modifier.height(8.dp))
        TaskCard("Plan a follow-up", "Add a reminder to keep the conversation moving.", "Reminder", Orange)
    }
}

@Composable
private fun ActivityScreen(leads: List<Lead>) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        Spacer(Modifier.height(18.dp))
        Text("Activity timeline", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Ink)
        Text("A clear history of what happened with each enquiry.", fontSize = 13.sp, color = Muted)
        Spacer(Modifier.height(18.dp))
        TaskCard("New missed call received", "Aarav Sharma · 2 min ago", "Call event", Orange)
        Spacer(Modifier.height(9.dp))
        TaskCard("Lead added to your list", "Priya Verma · 18 min ago", "New lead", Brand)
        Spacer(Modifier.height(9.dp))
        TaskCard("Follow-up scheduled", "Rohan Mehta · Today, 4:30 PM", "Reminder", Green)
        Spacer(Modifier.height(9.dp))
        TaskCard("Appointment marked as booked", "Neha Gupta · Yesterday", "Booking", Green)
        Spacer(Modifier.height(20.dp))
        Text("Recent customer records", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        leads.take(4).forEach { LeadRow(it) { } ; Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun TaskCard(title: String, subtitle: String, tag: String, tint: Color) {
    Card(shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(1.dp)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(tint.copy(alpha = .11f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.CheckCircleOutline, null, tint = tint, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                Spacer(Modifier.height(3.dp))
                Text(subtitle, color = Muted, fontSize = 10.sp)
            }
            Text(tag, color = tint, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SettingsScreen() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        Spacer(Modifier.height(18.dp))
        Text("Settings", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("Manage your business workspace.", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(18.dp))
        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(16.dp)) {
                Text("BUSINESS PROFILE", color = Muted, fontSize = 10.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                SettingRow(Icons.Default.Storefront, "Business details", "Name, category and contact")
                HorizontalDivider(color = Color(0xFFF0F2F6), modifier = Modifier.padding(vertical = 10.dp))
                SettingRow(Icons.Default.Schedule, "Working hours", "Set availability and holidays")
                HorizontalDivider(color = Color(0xFFF0F2F6), modifier = Modifier.padding(vertical = 10.dp))
                SettingRow(Icons.Default.Message, "Message templates", "Review customer replies")
            }
        }
        Spacer(Modifier.height(12.dp))
        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(16.dp)) {
                Text("DATA & AUTOMATION", color = Muted, fontSize = 10.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                SettingRow(Icons.Default.Security, "Privacy & security", "Your customer data stays on this device")
                HorizontalDivider(color = Color(0xFFF0F2F6), modifier = Modifier.padding(vertical = 10.dp))
                SettingRow(Icons.Default.CloudUpload, "Backup & restore", "Configure encrypted backup")
                HorizontalDivider(color = Color(0xFFF0F2F6), modifier = Modifier.padding(vertical = 10.dp))
                SettingRow(Icons.Default.Autorenew, "Automation settings", "Follow-ups and notifications")
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("LeadKall · Version 0.1.0", color = Muted, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun SettingRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Brand, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(subtitle, color = Muted, fontSize = 10.sp)
        }
        Icon(Icons.Default.ChevronRight, null, tint = Muted)
    }
}

@Composable
private fun AddLeadDialog(onDismiss: () -> Unit, onAdd: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a customer", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Save a new enquiry to your lead list.", color = Muted, fontSize = 12.sp)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Customer name") }, singleLine = true)
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone number") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = { if (name.isNotBlank() && phone.isNotBlank()) onAdd(name.trim(), phone.trim()) }, enabled = name.isNotBlank() && phone.isNotBlank()) {
                Text("Save customer")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        shape = RoundedCornerShape(22.dp)
    )
}

private fun initials(name: String): String =
    name.trim().split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull()?.uppercase() }.joinToString("").ifBlank { "LD" }
