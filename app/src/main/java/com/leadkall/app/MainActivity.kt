package com.leadkall.app

import android.Manifest
import android.content.Intent
import android.database.ContentObserver
import android.provider.CallLog
import android.os.Handler
import android.os.Looper
import android.content.pm.PackageManager
import android.os.Build
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.leadkall.app.data.ActivityEventEntity
import com.leadkall.app.data.CustomerEntity
import com.leadkall.app.data.DashboardStats
import com.leadkall.app.data.FollowUpTaskEntity
import com.leadkall.app.ui.LeadKallViewModel
import com.leadkall.app.engine.CallLogSyncWorker
import java.text.DateFormat
import java.util.Date

private val Ink = Color(0xFF17243A)
private val Muted = Color(0xFF778397)
private val Brand = Color(0xFF315FEA)
private val Canvas = Color(0xFFF5F7FB)
private val Green = Color(0xFF15966A)
private val Orange = Color(0xFFE58A32)

private data class Lead(
    val id: String,
    val name: String,
    val phone: String,
    val source: String,
    val status: String,
    val time: String,
    val initials: String
)

class MainActivity : ComponentActivity() {
    private var callLogObserver: ContentObserver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { LeadKallApp() }
    }

    override fun onStart() {
        super.onStart()
        if (checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED) {
            CallLogSyncWorker.ensureScheduled(this)
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    CallLogSyncWorker.enqueueNow(this@MainActivity)
                }
            }
            runCatching {
                contentResolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer)
                callLogObserver = observer
            }
            CallLogSyncWorker.enqueueNow(this)
        }
    }

    override fun onStop() {
        callLogObserver?.let { runCatching { contentResolver.unregisterContentObserver(it) } }
        callLogObserver = null
        super.onStop()
    }
}

@Composable
private fun LeadKallApp(viewModel: LeadKallViewModel = viewModel()) {
    val customerEntities by viewModel.customers.collectAsState()
    val events by viewModel.events.collectAsState()
    val pendingTasks by viewModel.pendingTasks.collectAsState()
    val stats by viewModel.stats.collectAsState()
    val leads = remember(customerEntities) { customerEntities.map { it.toLead() } }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddLead by remember { mutableStateOf(false) }
    var showTestCall by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var selectedLeadId by remember { mutableStateOf<String?>(null) }
    var feedback by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var callLogPermissionGranted by remember {
        mutableStateOf(context.checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED)
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    val callLogPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        callLogPermissionGranted = granted
        if (granted) {
            CallLogSyncWorker.enable(context)
            feedback = "Missed-call monitoring enabled. New missed calls will create leads and callback reminders."
            if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            feedback = "Call-log access was not granted. You can still add leads manually and use callback reminders."
        }
    }

    LaunchedEffect(feedback) {
        feedback?.let {
            snackbarHostState.showSnackbar(it)
            feedback = null
        }
    }

    val selectedLead = leads.firstOrNull { it.id == selectedLeadId }
    val selectedEvents = events.filter { it.customerId == selectedLeadId }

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
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column(
                    Modifier.fillMaxWidth().background(Color.White).statusBarsPadding()
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(Brand),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Bolt, null, tint = Color.White)
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text("LeadKall", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Text(
                                "EVERY CALL. EVERY LEAD. EVERY OPPORTUNITY.",
                                fontSize = 8.sp,
                                letterSpacing = .65.sp,
                                color = Muted
                            )
                        }
                        IconButton(onClick = { selectedTab = 3; selectedLeadId = null }) {
                            Icon(Icons.Default.Settings, "Settings", tint = Muted)
                        }
                    }
                    HorizontalDivider(color = Color(0xFFF0F2F6))
                }
            },
            bottomBar = {
                NavigationBar(containerColor = Color.White, tonalElevation = 8.dp) {
                    val navItems = listOf(
                        Triple("Home", Icons.Default.Home, 0),
                        Triple("Leads", Icons.Default.PeopleAlt, 1),
                        Triple("Activity", Icons.Default.Timeline, 2),
                        Triple("Settings", Icons.Default.Tune, 3)
                    )
                    navItems.forEach { (label, icon, index) ->
                        NavigationBarItem(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index; selectedLeadId = null },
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
                if (selectedTab == 1 && selectedLead == null) {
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
                    selectedLead != null -> LeadDetail(
                        lead = selectedLead,
                        events = selectedEvents,
                        onBack = { selectedLeadId = null },
                        onCall = {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + selectedLead.phone)))
                        },
                        onWhatsApp = {
                            val number = selectedLead.phone.filter(Char::isDigit)
                            val canonical = if (number.length == 10) "91" + number else number
                            val url = Uri.parse("https://wa.me/" + canonical)
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url)) }
                                .onFailure { feedback = "No app is available to open this WhatsApp chat." }
                        },
                        onStatusChange = { status -> viewModel.updateStatus(selectedLead.id, status) }
                    )
                    selectedTab == 0 -> Dashboard(
                        leads = leads,
                        stats = stats,
                        tasks = pendingTasks,
                        customerById = customerEntities.associateBy { it.id },
                        onViewLeads = { selectedTab = 1 },
                        onSelectLead = { selectedLeadId = it.id },
                        onTestCall = { showTestCall = true },
                        onCompleteTask = { viewModel.completeFollowUp(it) }
                    )
                    selectedTab == 1 -> LeadsScreen(
                        leads = leads,
                        search = search,
                        onSearch = { search = it },
                        onSelectLead = { selectedLeadId = it.id }
                    )
                    selectedTab == 2 -> ActivityScreen(
                        events = events,
                        customerById = customerEntities.associateBy { it.id },
                        onSelectCustomer = { selectedLeadId = it }
                    )
                    else -> SettingsScreen(
                        callLogPermissionGranted = callLogPermissionGranted,
                        onEnableCallDetection = {
                            callLogPermissionLauncher.launch(Manifest.permission.READ_CALL_LOG)
                        }
                    )
                }
            }
        }

        if (showAddLead) {
            AddLeadDialog(
                onDismiss = { showAddLead = false },
                onAdd = { name, phone ->
                    viewModel.addLead(name, phone) { error ->
                        feedback = error ?: "Customer saved to encrypted local storage."
                    }
                    showAddLead = false
                }
            )
        }

        if (showTestCall) {
            TestMissedCallDialog(
                onDismiss = { showTestCall = false },
                onRun = { phone ->
                    if (Build.VERSION.SDK_INT >= 33 &&
                        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    viewModel.simulateMissedCall(phone) { error ->
                        feedback = error ?: "Test event processed. Check the lead and follow-up queue."
                    }
                    showTestCall = false
                }
            )
        }
    }
}

@Composable
private fun Dashboard(
    leads: List<Lead>,
    stats: DashboardStats,
    tasks: List<FollowUpTaskEntity>,
    customerById: Map<String, CustomerEntity>,
    onViewLeads: () -> Unit,
    onSelectLead: (Lead) -> Unit,
    onTestCall: () -> Unit,
    onCompleteTask: (String) -> Unit
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(20.dp))
        Text("Your business pulse", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("Live figures from this device's records.", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "TODAY'S OVERVIEW",
                fontSize = 11.sp,
                letterSpacing = 1.sp,
                color = Muted,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Row(
                Modifier.clip(RoundedCornerShape(30.dp))
                    .background(Color(0xFFE7F7F0))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(Green))
                Spacer(Modifier.width(6.dp))
                Text("Local engine ready", color = Green, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("New leads", stats.newLeads.toString(), "Created today", Icons.Default.PersonAddAlt1, Brand, Modifier.weight(1f))
                MetricCard("Missed calls", stats.missedCalls.toString(), "Captured from Android call log", Icons.Default.CallMissed, Orange, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("Open follow-ups", stats.pendingFollowUps.toString(), "Still to complete", Icons.Default.Alarm, Color(0xFF7A5BE7), Modifier.weight(1f))
                MetricCard("Bookings", stats.bookings.toString(), "Marked today", Icons.Default.CalendarMonth, Green, Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(18.dp))
        Card(
            shape = RoundedCornerShape(17.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(Modifier.fillMaxWidth().padding(15.dp)) {
                Text("Test the automation brain", color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Run a clearly labelled test event to verify duplicate detection, activity history and follow-up scheduling. This does not read call logs or send messages.",
                    color = Muted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = onTestCall, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.PlayArrow, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Run test missed-call workflow")
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Recent leads", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
            TextButton(onClick = onViewLeads) { Text("View all", color = Brand) }
        }
        if (leads.isEmpty()) {
            EmptyCard("No leads yet", "Add a customer or run a test missed-call workflow to see the engine in action.")
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                leads.take(3).forEach { LeadRow(it) { onSelectLead(it) } }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Upcoming follow-ups", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(10.dp))
        if (tasks.isEmpty()) {
            EmptyCard("You're all caught up", "New follow-up reminders will appear here when the engine schedules them.")
        } else {
            tasks.take(5).forEach { task ->
                val customer = customerById[task.customerId]
                TaskCard(
                    title = task.title,
                    subtitle = (customer?.name ?: "Customer") + " · " + formatDateTime(task.dueAt),
                    tag = "Pending",
                    tint = Orange,
                    actionLabel = "Done",
                    onAction = { onCompleteTask(task.id) }
                )
                Spacer(Modifier.height(8.dp))
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(
            "Customer records, history and automation rules are stored on this device.",
            color = Muted,
            fontSize = 11.sp,
            lineHeight = 16.sp
        )
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun MetricCard(
    title: String,
    value: String,
    hint: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(32.dp).clip(RoundedCornerShape(10.dp))
                        .background(tint.copy(alpha = .11f)),
                    contentAlignment = Alignment.Center
                ) {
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
private fun LeadsScreen(
    leads: List<Lead>,
    search: String,
    onSearch: (String) -> Unit,
    onSelectLead: (Lead) -> Unit
) {
    val filtered = leads.filter {
        it.name.contains(search, true) || it.phone.contains(search, true)
    }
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
            trailingIcon = {
                if (search.isNotEmpty()) {
                    IconButton(onClick = { onSearch("") }) { Icon(Icons.Default.Close, null) }
                }
            },
            shape = RoundedCornerShape(14.dp),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = Color(0xFFE3E8F0),
                focusedBorderColor = Brand
            )
        )
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(filtered.size.toString() + " customers", color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text("Recently updated", color = Brand, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
        if (filtered.isEmpty()) {
            EmptyCard(
                if (search.isBlank()) "No customers saved" else "No matching customers",
                if (search.isBlank()) "Tap + to add your first customer." else "Try another name or phone number."
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 90.dp)) {
                items(filtered, key = { it.id }) { lead ->
                    LeadRow(lead) { onSelectLead(lead) }
                }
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
        "Booked", "Converted" -> Green
        "Interested" -> Brand
        "Follow-up" -> Orange
        "Lost" -> Color(0xFFB54747)
        else -> Color(0xFF718096)
    }
    Box(
        Modifier.clip(RoundedCornerShape(30.dp))
            .background(color.copy(alpha = .10f))
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(status, color = color, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun LeadDetail(
    lead: Lead,
    events: List<ActivityEventEntity>,
    onBack: () -> Unit,
    onCall: () -> Unit,
    onWhatsApp: () -> Unit,
    onStatusChange: (String) -> Unit
) {
    var statusMenuExpanded by remember { mutableStateOf(false) }
    val statuses = listOf("New", "Interested", "Follow-up", "Booked", "Converted", "Lost")

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) {
            Icon(Icons.Default.ArrowBack, null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text("Back to leads")
        }
        Spacer(Modifier.height(12.dp))
        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.size(64.dp).clip(CircleShape).background(Color(0xFFEAF0FF)), contentAlignment = Alignment.Center) {
                    Text(lead.initials, color = Brand, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
                Text(lead.name, color = Ink, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Text(lead.phone, color = Muted, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                Box {
                    TextButton(onClick = { statusMenuExpanded = true }) {
                        StatusPill(lead.status)
                        Icon(Icons.Default.ArrowDropDown, null, tint = Muted)
                    }
                    DropdownMenu(
                        expanded = statusMenuExpanded,
                        onDismissRequest = { statusMenuExpanded = false }
                    ) {
                        statuses.forEach { status ->
                            DropdownMenuItem(
                                text = { Text(status) },
                                onClick = {
                                    statusMenuExpanded = false
                                    onStatusChange(status)
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(onClick = onCall) {
                        Icon(Icons.Default.Call, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Call")
                    }
                    FilledTonalButton(onClick = onWhatsApp) {
                        Icon(Icons.Default.Chat, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Open WhatsApp")
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Customer history", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        if (events.isEmpty()) {
            EmptyCard("No activity recorded", "Future calls, enquiries and follow-ups will be added here.")
        } else {
            events.forEach { event ->
                TaskCard(
                    title = event.title,
                    subtitle = formatDateTime(event.occurredAt) + " · " + event.details,
                    tag = if (event.source == "TEST") "TEST" else event.source,
                    tint = if (event.type == "MISSED_CALL") Orange else Brand
                )
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun ActivityScreen(
    events: List<ActivityEventEntity>,
    customerById: Map<String, CustomerEntity>,
    onSelectCustomer: (String) -> Unit
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(20.dp))
        Text("Activity timeline", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Ink)
        Text("An append-only history of what happened.", fontSize = 13.sp, color = Muted)
        Spacer(Modifier.height(16.dp))
        if (events.isEmpty()) {
            EmptyCard("No activity yet", "Customer additions, missed calls and follow-up actions will appear here.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(events, key = { it.id }) { event ->
                    val customer = customerById[event.customerId]
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable {
                            if (customer != null) onSelectCustomer(customer.id)
                        },
                        shape = RoundedCornerShape(15.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(1.dp)
                    ) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(36.dp).clip(RoundedCornerShape(11.dp))
                                    .background(if (event.type == "MISSED_CALL") Orange.copy(alpha = .11f) else Brand.copy(alpha = .10f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (event.type == "MISSED_CALL") Icons.Default.CallMissed else Icons.Default.History,
                                    null,
                                    tint = if (event.type == "MISSED_CALL") Orange else Brand,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Spacer(Modifier.width(11.dp))
                            Column(Modifier.weight(1f)) {
                                Text(event.title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                Text(
                                    (customer?.name ?: "Customer") + " · " + event.details,
                                    color = Muted,
                                    fontSize = 10.sp
                                )
                                Text(formatDateTime(event.occurredAt), color = Muted, fontSize = 9.sp)
                            }
                            Text(
                                if (event.source == "TEST") "TEST" else event.source,
                                color = if (event.source == "TEST") Orange else Brand,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskCard(
    title: String,
    subtitle: String,
    tag: String,
    tint: Color,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Card(
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(1.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(tint.copy(alpha = .11f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.CheckCircleOutline, null, tint = tint, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                Spacer(Modifier.height(3.dp))
                Text(subtitle, color = Muted, fontSize = 10.sp, lineHeight = 14.sp)
            }
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 7.dp)) {
                    Text(actionLabel, color = Brand, fontSize = 11.sp)
                }
            } else {
                Text(tag, color = tint, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun EmptyCard(title: String, body: String) {
    Card(shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text(title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Spacer(Modifier.height(4.dp))
            Text(body, color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun SettingsScreen(
    callLogPermissionGranted: Boolean,
    onEnableCallDetection: () -> Unit
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        Spacer(Modifier.height(18.dp))
        Text("Settings", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("Manage your business workspace.", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(18.dp))
        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(16.dp)) {
                Text("BUSINESS PROFILE", color = Muted, fontSize = 10.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                SettingRow(Icons.Default.Storefront, "Business details", "Business name and contact")
                HorizontalDivider(color = Color(0xFFF0F2F6), modifier = Modifier.padding(vertical = 10.dp))
                SettingRow(Icons.Default.Schedule, "Working hours", "Configuration screen planned")
                HorizontalDivider(color = Color(0xFFF0F2F6), modifier = Modifier.padding(vertical = 10.dp))
                SettingRow(Icons.Default.Message, "Message templates", "Official WhatsApp connection not added")
            }
        }
        Spacer(Modifier.height(12.dp))
        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(16.dp)) {
                Text("CALL CAPTURE", color = Muted, fontSize = 10.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(
                    if (callLogPermissionGranted) "Call-log access is enabled. LeadKall checks for new missed calls while the app is open and with periodic background sync."
                    else "Enable call-log access to turn real missed calls into leads. Android and Google Play restrict this permission; some devices or Play-distributed builds may not allow it.",
                    color = Muted, fontSize = 11.sp, lineHeight = 16.sp
                )
                Spacer(Modifier.height(10.dp))
                if (callLogPermissionGranted) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, null, tint = Green)
                        Spacer(Modifier.width(8.dp))
                        Text("Missed-call monitoring enabled", color = Green, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    OutlinedButton(onClick = onEnableCallDetection, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.CallMissed, null)
                        Spacer(Modifier.width(7.dp))
                        Text("Enable missed-call detection")
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("LeadKall never sends an automatic WhatsApp or SMS message from a missed call. Use the callback reminder, or contact the customer only through a channel where the required consent and messaging rules are satisfied.", color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(16.dp)) {
                Text("DATA & SECURITY", color = Muted, fontSize = 10.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                SettingRow(Icons.Default.Lock, "Encrypted local database", "SQLCipher + Android Keystore key")
                HorizontalDivider(color = Color(0xFFF0F2F6), modifier = Modifier.padding(vertical = 10.dp))
                SettingRow(Icons.Default.CloudOff, "Network access", "No app internet permission in this build")
                HorizontalDivider(color = Color(0xFFF0F2F6), modifier = Modifier.padding(vertical = 10.dp))
                SettingRow(Icons.Default.Backup, "Backup & restore", "Encrypted customer-owned backup planned")
                HorizontalDivider(color = Color(0xFFF0F2F6), modifier = Modifier.padding(vertical = 10.dp))
                SettingRow(Icons.Default.Autorenew, "Automation rules", "Missed-call follow-up is enabled by default")
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("LeadKall · Version 0.3.0 · Local-first engine", color = Muted, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun SettingRow(icon: ImageVector, title: String, subtitle: String) {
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
                Text("The customer and activity record will be saved locally.", color = Muted, fontSize = 12.sp)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Customer name") }, singleLine = true)
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone number") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank() && phone.filter(Char::isDigit).length >= 7) onAdd(name.trim(), phone.trim()) },
                enabled = name.isNotBlank() && phone.filter(Char::isDigit).length >= 7
            ) { Text("Save customer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        shape = RoundedCornerShape(22.dp)
    )
}

@Composable
private fun TestMissedCallDialog(onDismiss: () -> Unit, onRun: (String) -> Unit) {
    var phone by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Test missed-call workflow", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(
                    "This creates a TEST event only. It will not inspect your call history or contact the number.",
                    color = Muted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Test phone number") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onRun(phone.trim()) },
                enabled = phone.filter(Char::isDigit).length >= 7
            ) { Text("Run test") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        shape = RoundedCornerShape(22.dp)
    )
}

private fun CustomerEntity.toLead(): Lead = Lead(
    id = id,
    name = name,
    phone = phone,
    source = source,
    status = status,
    time = relativeTime(updatedAt),
    initials = initials(name)
)

private fun initials(name: String): String =
    name.trim().split(Regex("\\s+")).take(2)
        .mapNotNull { it.firstOrNull()?.uppercase() }
        .joinToString("")
        .ifBlank { "LD" }

private fun relativeTime(timestamp: Long): String {
    val elapsed = (System.currentTimeMillis() - timestamp).coerceAtLeast(0L)
    return when {
        elapsed < 60_000L -> "Just now"
        elapsed < 3_600_000L -> (elapsed / 60_000L).toString() + " min ago"
        elapsed < 86_400_000L -> (elapsed / 3_600_000L).toString() + " hr ago"
        else -> DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(timestamp))
    }
}

private fun formatDateTime(timestamp: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(timestamp))
