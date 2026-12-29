package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.auth.onAdminGoogleSignInClicked
import com.example.auth.signOutAdmin
import com.example.domain.HolidayItem
import com.example.domain.HolidayType
import com.example.domain.LeaveCalculatorEngine
import com.example.domain.LeaveDate
import com.example.domain.LeaveRulesConfig
import com.example.domain.SyncState
import com.example.ui.AdminUiState
import com.example.ui.components.BsfEmblemLogo
import com.example.ui.components.BsfTopBar
import com.example.ui.components.HolidayBadge
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldSoft
import com.example.ui.theme.GreenRH
import com.example.ui.theme.GreenRHContainer
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.RedGH
import com.example.ui.theme.RedGHContainer
import com.google.firebase.auth.FirebaseUser

@Composable
fun AdminPanelScreen(
    currentUser: FirebaseUser?,
    isVerifiedAdmin: Boolean,
    holidays: List<HolidayItem>,
    settings: LeaveRulesConfig,
    syncState: SyncState,
    adminState: AdminUiState,
    onSaveHoliday: (HolidayItem, Boolean) -> Unit,
    onDeleteHoliday: (String) -> Unit,
    onSeed2027: () -> Unit,
    onSaveSettings: (LeaveRulesConfig) -> Unit,
    onCreateBackup: (String) -> Unit,
    onRestoreBackupJson: (String) -> Unit,
    onDeleteBackup: (String) -> Unit,
    onExportBackupJson: () -> String,
    onClearMessages: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var authLoading by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BsfTopBar(
            title = "Admin Panel",
            subtitle = if (isVerifiedAdmin) "Owner Verified • Cloud Write" else "Secure Owner Login",
            onBack = onBack,
            trailing = {
                if (currentUser != null) {
                    IconButton(
                        onClick = { signOutAdmin(credentialManager, scope) },
                        modifier = Modifier.testTag("admin_sign_out")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign out", tint = GoldAccent)
                    }
                }
            }
        )

        if (!isVerifiedAdmin) {
            // Unauthenticated or unauthorized user gate (real Google Sign-In via Credential Manager)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 480.dp)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.5.dp, GoldAccent),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        BsfEmblemLogo(size = 86.dp)
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(28.dp))
                        Text(
                            text = if (currentUser == null) "Owner Admin Access" else "Unauthorized Account",
                            style = MaterialTheme.typography.headlineMedium,
                            color = NavyPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (currentUser == null) {
                                "Public calculator and calendar tools remain completely free without login. Sign in with the verified owner Google account to manage official GH/RH holidays, rules, and backups."
                            } else {
                                "Signed in as ${currentUser.email ?: "unknown"}. Only the verified owner account can modify shared cloud data."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (authError != null) {
                            Surface(color = RedGHContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = authError ?: "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = RedGH,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        if (currentUser == null) {
                            Button(
                                onClick = {
                                    authError = null
                                    authLoading = true
                                    onAdminGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        onAuthSuccess = { authLoading = false },
                                        onAuthError = { msg ->
                                            authLoading = false
                                            authError = msg
                                        },
                                        onAuthCancelled = { authLoading = false }
                                    )
                                },
                                enabled = !authLoading,
                                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = GoldSoft),
                                border = BorderStroke(1.dp, GoldAccent),
                                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("admin_google_signin")
                            ) {
                                if (authLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = GoldSoft, strokeWidth = 2.dp)
                                } else {
                                    Text("Sign in with Google", style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = { signOutAdmin(credentialManager, scope) },
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("Sign Out & Switch Account", color = NavyPrimary)
                            }
                        }
                    }
                }
            }
            return@Column
        }

        // --- Verified Owner Admin Console ---
        var selectedTab by remember { mutableIntStateOf(0) }
        val tabs = listOf("Holidays", "Rules", "Backup", "System")

        if (adminState.isBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = GoldAccent, trackColor = NavyPrimary)
        }

        adminState.statusMessage?.let { msg ->
            Surface(
                color = GreenRHContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(msg, style = MaterialTheme.typography.bodyMedium, color = GreenRH, modifier = Modifier.weight(1f))
                    TextButton(onClick = onClearMessages) { Text("OK", color = GreenRH) }
                }
            }
        }
        adminState.errorMessage?.let { err ->
            Surface(
                color = RedGHContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(err, style = MaterialTheme.typography.bodyMedium, color = RedGH, modifier = Modifier.weight(1f))
                    TextButton(onClick = onClearMessages) { Text("Dismiss", color = RedGH) }
                }
            }
        }

        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = NavyPrimary
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(title, fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Medium) },
                    modifier = Modifier.testTag("admin_tab_${title.lowercase()}")
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (selectedTab) {
                0 -> AdminHolidaysTab(holidays, onSaveHoliday, onDeleteHoliday, onSeed2027)
                1 -> AdminRulesTab(settings, onSaveSettings)
                2 -> AdminBackupTab(
                    backups = adminState.backups,
                    onCreateBackup = onCreateBackup,
                    onRestoreJson = onRestoreBackupJson,
                    onDeleteBackup = onDeleteBackup,
                    onExportJson = onExportBackupJson
                )
                3 -> AdminSystemTab(currentUser, holidays, settings, syncState)
            }
        }
    }
}

@Composable
private fun AdminHolidaysTab(
    holidays: List<HolidayItem>,
    onSave: (HolidayItem, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    onSeed2027: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var editingHoliday by remember { mutableStateOf<HolidayItem?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = {
                isCreatingNew = true
                editingHoliday = HolidayItem(name = "", date = "2027-01-01", type = "GH", year = 2027)
            },
            contentPadding = PaddingValues(horizontal = 10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = GoldSoft),
            modifier = Modifier.weight(1f).testTag("admin_add_holiday")
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Add Holiday", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        OutlinedButton(
            onClick = onSeed2027,
            contentPadding = PaddingValues(horizontal = 10.dp),
            border = BorderStroke(1.dp, NavyPrimary),
            modifier = Modifier.weight(1f).testTag("admin_seed_2027")
        ) {
            Icon(Icons.Filled.CloudUpload, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Push 2027 List", color = NavyPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    OutlinedTextField(
        value = search,
        onValueChange = { search = it },
        label = { Text("Search name, date, GH/RH") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    val filtered = remember(holidays, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) holidays else holidays.filter {
            it.name.lowercase().contains(q) || it.date.contains(q) || it.type.lowercase().contains(q)
        }
    }

    Text("${filtered.size} holidays shown", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

    filtered.forEach { item ->
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.name, style = MaterialTheme.typography.titleMedium, color = NavyPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${item.date} • ${item.type}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HolidayBadge(item.type)
                IconButton(onClick = {
                    isCreatingNew = false
                    editingHoliday = item
                }) {
                    Icon(Icons.Filled.Edit, contentDescription = "Edit ${item.name}", tint = NavyPrimary)
                }
                IconButton(onClick = { onDelete(item.id) }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete ${item.name}", tint = RedGH)
                }
            }
        }
    }

    editingHoliday?.let { target ->
        HolidayEditorDialog(
            initial = target,
            isNew = isCreatingNew,
            onDismiss = { editingHoliday = null },
            onSave = { updated ->
                onSave(updated, isCreatingNew)
                editingHoliday = null
            }
        )
    }
}

@Composable
private fun HolidayEditorDialog(
    initial: HolidayItem,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (HolidayItem) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var date by remember { mutableStateOf(initial.date) }
    var type by remember { mutableStateOf(HolidayType.fromRaw(initial.type)) }
    var notes by remember { mutableStateOf(initial.notes) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add Official Holiday" else "Edit Holiday") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Holiday Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HolidayType.entries.forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.fullLabel) })
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())
                if (validationError != null) {
                    Text(validationError ?: "", color = RedGH, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val parsed = LeaveDate.parseIso(date)
                when {
                    name.trim().isEmpty() -> validationError = "Enter a holiday name."
                    parsed == null -> validationError = "Enter valid YYYY-MM-DD date."
                    else -> onSave(
                        initial.copy(
                            name = name.trim(),
                            date = parsed.toIsoString(),
                            type = type.name,
                            year = parsed.year,
                            notes = notes.trim()
                        )
                    )
                }
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AdminRulesTab(
    initial: LeaveRulesConfig,
    onSave: (LeaveRulesConfig) -> Unit
) {
    var draft by remember(initial) { mutableStateOf(initial) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Yearly RH Quota", style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconButton(onClick = { draft = draft.copy(rhAnnualQuota = (draft.rhAnnualQuota - 1).coerceAtLeast(0)) }) {
                    Icon(Icons.Filled.Remove, contentDescription = "Decrease RH quota")
                }
                Text("${draft.rhAnnualQuota}", style = MaterialTheme.typography.headlineMedium, color = GreenRH)
                IconButton(onClick = { draft = draft.copy(rhAnnualQuota = (draft.rhAnnualQuota + 1).coerceAtMost(10)) }) {
                    Icon(Icons.Filled.Add, contentDescription = "Increase RH quota")
                }
            }
            HorizontalDivider()
            Text("Departure & CL Rules", style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
            RuleToggle("Saturday departure starts Monday", draft.saturdayDepartureStartsMonday) { draft = draft.copy(saturdayDepartureStartsMonday = it) }
            RuleToggle("Skip prefix Sunday on CL start", draft.skipSundayOnClStart) { draft = draft.copy(skipSundayOnClStart = it) }
            RuleToggle("Skip prefix GH on CL start", draft.skipGhOnClStart) { draft = draft.copy(skipGhOnClStart = it) }
            RuleToggle("Skip prefix RH on CL start", draft.skipRhOnClStart) { draft = draft.copy(skipRhOnClStart = it) }
            RuleToggle("Sundays not deducted in CL", draft.clSundayNotDeducted) { draft = draft.copy(clSundayNotDeducted = it) }
            RuleToggle("GH not deducted in CL", draft.clGhNotDeducted) { draft = draft.copy(clGhNotDeducted = it) }
            RuleToggle("Auto-use RH quota during CL", draft.clAutoUseRh) { draft = draft.copy(clAutoUseRh = it) }
            HorizontalDivider()
            Text("EL Rules", style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
            RuleToggle("Sundays inside EL count as EL", draft.elSundayCounts) { draft = draft.copy(elSundayCounts = it) }
            RuleToggle("Exclude Sunday before EL starts", draft.excludeSundayBeforeEl) { draft = draft.copy(excludeSundayBeforeEl = it) }
            RuleToggle("Exclude Sunday after EL ends", draft.excludeSundayAfterEl) { draft = draft.copy(excludeSundayAfterEl = it) }
            RuleToggle("GH inside EL counts as EL", draft.elGhCounts) { draft = draft.copy(elGhCounts = it) }
            RuleToggle("RH inside EL counts as EL", draft.elRhCounts) { draft = draft.copy(elRhCounts = it) }
            HorizontalDivider()
            Text("Joining Rules", style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
            RuleToggle("Saturday end joins Monday", draft.saturdayEndJoinsMonday) { draft = draft.copy(saturdayEndJoinsMonday = it) }
            RuleToggle("Joining skips Sunday", draft.joinSkipSunday) { draft = draft.copy(joinSkipSunday = it) }
            RuleToggle("Monday GH shifts joining to Tuesday", draft.joinSkipMondayGh) { draft = draft.copy(joinSkipMondayGh = it) }
            RuleToggle("Any GH shifts joining day", draft.joinSkipAnyGh) { draft = draft.copy(joinSkipAnyGh = it) }
            HorizontalDivider()
            Text("App Messages", style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
            OutlinedTextField(
                value = draft.welcomeMessage,
                onValueChange = { draft = draft.copy(welcomeMessage = it.take(300)) },
                label = { Text("Home Welcome Message") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = draft.officialNote,
                onValueChange = { draft = draft.copy(officialNote = it.take(300)) },
                label = { Text("Report Footer Notice") },
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = { onSave(draft) },
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = GoldSoft),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("admin_save_rules")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Save & Sync Rules Globally")
            }
        }
    }
}

@Composable
private fun RuleToggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(end = 8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun AdminBackupTab(
    backups: List<com.example.domain.AdminBackupItem>,
    onCreateBackup: (String) -> Unit,
    onRestoreJson: (String) -> Unit,
    onDeleteBackup: (String) -> Unit,
    onExportJson: () -> String
) {
    val context = LocalContext.current
    var backupLabel by remember { mutableStateOf("Backup ${LeaveDate.today().toDisplayString()}") }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(onExportJson().toByteArray(Charsets.UTF_8)) }
            }.onSuccess {
                Toast.makeText(context, "JSON backup exported.", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Export failed.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.onSuccess { raw ->
                if (!raw.isNullOrBlank()) onRestoreJson(raw)
            }.onFailure {
                Toast.makeText(context, "Import failed.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Cloud Backup Snapshot", style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
            OutlinedTextField(
                value = backupLabel,
                onValueChange = { backupLabel = it },
                label = { Text("Snapshot Label") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = { onCreateBackup(backupLabel) },
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = GoldSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Backup, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Create Cloud Snapshot")
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { exportLauncher.launch("bsf_leave_backup_${LeaveDate.today().toIsoString()}.json") },
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export JSON", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import JSON", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }

    Text("Saved Cloud Snapshots (${backups.size})", style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
    backups.forEach { b ->
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(b.label, style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                    Text("${b.holidayCount} holidays • Owner Snapshot", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { onRestoreJson(b.payloadJson) }) {
                    Icon(Icons.Filled.Restore, contentDescription = "Restore snapshot", tint = GreenRH)
                }
                IconButton(onClick = { onDeleteBackup(b.id) }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete snapshot", tint = RedGH)
                }
            }
        }
    }
}

@Composable
private fun AdminSystemTab(
    currentUser: FirebaseUser?,
    holidays: List<HolidayItem>,
    settings: LeaveRulesConfig,
    syncState: SyncState
) {
    val context = LocalContext.current
    val ghCount = holidays.count { it.holidayType == HolidayType.GH }
    val rhCount = holidays.count { it.holidayType == HolidayType.RH }
    val overlapCount = LeaveCalculatorEngine.buildHolidayIndex(holidays).values.count { it.hasOverlap }
    val dbId = remember(context) { context.getString(R.string.firestore_database_id) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("System Information", style = MaterialTheme.typography.titleLarge, color = NavyPrimary)
            HorizontalDivider()
            SysRow("App Name", "BSF LEAVE CALCULATOR APP")
            SysRow("Author Credit", "CT/GD SAIYEDIL MOLLA")
            SysRow("Signed-in Admin", if (currentUser != null) "Verified Owner" else "—")
            SysRow("Access Policy", "Owner Account Only")
            SysRow("Sync Status", when (syncState) {
                is SyncState.Synced -> syncState.label
                is SyncState.Offline -> syncState.message
                SyncState.Syncing -> "Syncing…"
                SyncState.Idle -> "Ready"
            })
            SysRow("Cloud Database ID", dbId.take(28) + "…")
            SysRow("Total Holidays", "${holidays.size}")
            SysRow("GH / RH / Overlaps", "$ghCount GH • $rhCount RH • $overlapCount Overlap")
            SysRow("Annual RH Quota", "${settings.rhAnnualQuota} per year")
            SysRow("Security Mode", "Public Read / Verified Owner Write")
        }
    }
}

@Composable
private fun SysRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.45f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = NavyPrimary,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.55f)
        )
    }
}
