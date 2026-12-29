package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.CalculationMode
import com.example.domain.LeaveCalculationResult
import com.example.domain.LeaveDate
import com.example.domain.LeaveRulesConfig
import com.example.domain.LeaveType
import com.example.domain.LedgerDayCategory
import com.example.report.LeavePdfGenerator
import com.example.ui.LeaveFormState
import com.example.ui.components.BsfTopBar
import com.example.ui.components.FooterCreditBar
import com.example.ui.components.HolidayBadge
import com.example.ui.components.LeaveDatePickerButton
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldSoft
import com.example.ui.theme.GreenRH
import com.example.ui.theme.GreenRHContainer
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.RedGH
import com.example.ui.theme.RedGHContainer
import com.example.ui.theme.SundayTint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LeaveCalculatorScreen(
    form: LeaveFormState,
    config: LeaveRulesConfig,
    onLeaveTypeChange: (LeaveType) -> Unit,
    onDaysInputChange: (String) -> Unit,
    onStepDays: (Int) -> Unit,
    onDepartureDateChange: (LeaveDate) -> Unit,
    onStepPrevRh: (Int) -> Unit,
    onModeChange: (CalculationMode) -> Unit,
    onManualStartChange: (LeaveDate) -> Unit,
    onToggleManualRh: (LeaveDate) -> Unit,
    onCalculate: () -> Unit,
    onAskAiExplain: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val res = form.result ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            LeavePdfGenerator.writePdf(context, res, config.officialNote, out)
                        } ?: error("Cannot open output file")
                    }.isSuccess
                }
                Toast.makeText(
                    context,
                    if (ok) "PDF report saved successfully." else "Failed to save PDF report.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BsfTopBar(
            title = "Leave Calculator",
            subtitle = "CL / EL • RH Quota: ${config.rhAnnualQuota}/yr",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // --- Inputs Card ---
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Leave Type Toggle
                    Text(
                        text = "Leave Type",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LeaveTypeOption(
                            title = stringResource(R.string.leave_type_cl),
                            subtitle = "Sun & GH excluded",
                            selected = form.leaveType == LeaveType.CL,
                            onClick = { onLeaveTypeChange(LeaveType.CL) },
                            testTag = "select_leave_cl",
                            modifier = Modifier.weight(1f)
                        )
                        LeaveTypeOption(
                            title = stringResource(R.string.leave_type_el),
                            subtitle = "Sun, GH, RH counted",
                            selected = form.leaveType == LeaveType.EL,
                            onClick = { onLeaveTypeChange(LeaveType.EL) },
                            testTag = "select_leave_el",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Leave Days Input with Steppers
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { onStepDays(-1) },
                            modifier = Modifier
                                .testTag("days_decrement")
                                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = "Decrease leave days", tint = NavyPrimary)
                        }
                        OutlinedTextField(
                            value = form.daysInput,
                            onValueChange = onDaysInputChange,
                            label = { Text("Number of Leave Days") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("leave_days_input")
                        )
                        IconButton(
                            onClick = { onStepDays(1) },
                            modifier = Modifier
                                .testTag("days_increment")
                                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Increase leave days", tint = NavyPrimary)
                        }
                    }

                    // Departure Date Picker
                    LeaveDatePickerButton(
                        label = "Departure Date",
                        selectedDate = form.departureDate,
                        onDateSelected = onDepartureDateChange,
                        testTag = "departure_date_picker"
                    )

                    // Previously Used RH Quota Stepper
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Previously Used RH (${form.departureDate.year})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = NavyPrimary
                                )
                                Text(
                                    text = "Shared annual quota: ${config.rhAnnualQuota} • Remaining: ${(config.rhAnnualQuota - form.previouslyUsedRh).coerceAtLeast(0)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onStepPrevRh(-1) },
                                    modifier = Modifier.testTag("rh_prev_decrement")
                                ) {
                                    Icon(Icons.Filled.Remove, contentDescription = "Decrease used RH", tint = NavyPrimary)
                                }
                                Text(
                                    text = form.previouslyUsedRh.toString(),
                                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMono),
                                    color = GreenRH,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )
                                IconButton(
                                    onClick = { onStepPrevRh(1) },
                                    modifier = Modifier.testTag("rh_prev_increment")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = "Increase used RH", tint = NavyPrimary)
                                }
                            }
                        }
                    }

                    // Calculation Mode Toggle
                    Text(
                        text = "Calculation Mode",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CalculationMode.entries.forEach { mode ->
                            val selected = form.mode == mode
                            FilterChip(
                                selected = selected,
                                onClick = { onModeChange(mode) },
                                label = { Text(mode.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NavyPrimary,
                                    selectedLabelColor = GoldSoft
                                ),
                                modifier = Modifier.testTag("mode_${mode.name.lowercase()}")
                            )
                        }
                    }

                    AnimatedVisibility(visible = form.mode == CalculationMode.MANUAL) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            LeaveDatePickerButton(
                                label = "Manual Effective Start Date",
                                selectedDate = form.manualEffectiveStartDate,
                                onDateSelected = onManualStartChange,
                                testTag = "manual_start_picker"
                            )
                            Text(
                                text = "In Manual mode for CL, calculate once and toggle eligible RH dates below to choose which RH uses your quota.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (form.errorMessage != null) {
                        Surface(
                            color = RedGHContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = form.errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = RedGH,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    // Prominent CALCULATE Button
                    Button(
                        onClick = onCalculate,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NavyPrimary,
                            contentColor = GoldSoft
                        ),
                        border = BorderStroke(1.5.dp, GoldAccent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("calculate_button")
                    ) {
                        Icon(Icons.Filled.Calculate, contentDescription = null)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.action_calculate),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }

            // --- Results Section ---
            form.result?.let { result ->
                // Manual Mode RH Selector if applicable
                if (result.leaveType == LeaveType.CL && result.mode == CalculationMode.MANUAL && result.availableRhInWindow.isNotEmpty()) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = GreenRHContainer.copy(alpha = 0.55f)),
                        border = BorderStroke(1.dp, GreenRH.copy(alpha = 0.4f))
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Select RH Dates to Apply (Quota: ${result.rhQuota - result.previouslyUsedRh})",
                                style = MaterialTheme.typography.titleMedium,
                                color = GreenRH
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                result.availableRhInWindow.forEach { rh ->
                                    val d = rh.parsedDate ?: return@forEach
                                    val picked = form.manualSelectedRhDates.contains(d)
                                    FilterChip(
                                        selected = picked,
                                        onClick = { onToggleManualRh(d) },
                                        label = { Text("${d.toShortDisplay()} • ${rh.name.take(18)}") }
                                    )
                                }
                            }
                        }
                    }
                }

                ResultSummaryCard(result)

                // PDF & Print Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = {
                            val name = "BSF_Leave_${result.leaveType.code}_${result.departureDate.toIsoString()}.pdf"
                            savePdfLauncher.launch(name)
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RedGH,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("download_pdf_button")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_download_pdf),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            LeavePdfGenerator.printReport(context, result, config.officialNote)
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        border = BorderStroke(1.5.dp, NavyPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("print_report_button")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_print),
                            color = NavyPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedButton(
                    onClick = onAskAiExplain,
                    border = BorderStroke(1.5.dp, GoldAccent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("ask_ai_explain_button")
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Explain & Optimize with Gemini AI", color = NavyPrimary)
                }

                ExplanationsCard(result)
                DayByDayLedgerCard(result)
            }

            FooterCreditBar()
        }
    }
}

@Composable
private fun LeaveTypeOption(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) NavyPrimary else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) GoldAccent else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .testTag(testTag)
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selected) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = GoldAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (selected) GoldSoft else NavyPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ResultSummaryCard(r: LeaveCalculationResult) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, GoldAccent),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calculation_result_card")
    ) {
        Column {
            // Navy highlight banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NavyPrimary)
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "FINAL JOINING DATE",
                            style = MaterialTheme.typography.labelSmall,
                            color = GoldAccent
                        )
                        Text(
                            text = r.joiningDate.toDisplayString(),
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${r.joiningDate.dayOfWeek.fullName} Morning",
                            style = MaterialTheme.typography.bodyMedium,
                            color = GoldSoft
                        )
                    }
                    Surface(
                        color = GoldAccent,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = r.leaveType.code,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = NavyDeep
                            )
                            Text(
                                text = "${r.actualDeductedDays} DEDUCTED",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = NavyDeep
                            )
                        }
                    }
                }
            }

            // Key Date & Count Metrics
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricRow(
                    "Departure Date" to r.departureDate.toDisplayString(),
                    "Effective Start" to r.effectiveStartDate.toDisplayString(),
                    "Leave End Date" to r.leaveEndDate.toDisplayString()
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                MetricRow(
                    "Requested Days" to "${r.requestedDays}",
                    "Actual Deducted" to "${r.actualDeductedDays}",
                    "Total Calendar" to "${r.totalCalendarDays}"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                MetricRow(
                    "Sundays" to "${r.sundayCount}",
                    "GH Count" to "${r.ghCount}",
                    "RH Used / Left" to "${r.rhUsed} / ${r.rhRemaining}"
                )
                if (r.crossedYearBoundary) {
                    Surface(
                        color = GoldSoft.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Note: Leave crosses calendar year boundary (${r.departureDate.year} → ${r.leaveEndDate.year}). RH quota reset applied automatically for ${r.leaveEndDate.year}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = NavyPrimary,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricRow(
    a: Pair<String, String>,
    b: Pair<String, String>,
    c: Pair<String, String>
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(a, b, c).forEach { (label, value) ->
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = when {
                        label.contains("GH") -> RedGH
                        label.contains("RH") -> GreenRH
                        else -> NavyPrimary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ExplanationsCard(result: LeaveCalculationResult) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Info, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Calculation Breakdown", style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
            }
            result.explanations.forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("•", color = GoldAccent, fontWeight = FontWeight.Bold)
                    Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
private fun DayByDayLedgerCard(result: LeaveCalculationResult) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NavyPrimary)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Day-by-Day Ledger",
                    style = MaterialTheme.typography.titleMedium,
                    color = GoldSoft
                )
                Text(
                    text = "${result.ledger.size} entries",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.8f)
                )
            }

            Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                // Header Row
                Row(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("DATE", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.width(92.dp))
                    Text("DAY", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.width(42.dp))
                    Text("HOLIDAY", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.width(74.dp))
                    Text("STATUS", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.width(168.dp))
                    Text("DEDUCT", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.width(56.dp))
                    Text("BALANCE", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.width(66.dp))
                }

                result.ledger.forEachIndexed { idx, row ->
                    val rowBg = when (row.category) {
                        LedgerDayCategory.DEPARTURE, LedgerDayCategory.JOINING -> GoldSoft.copy(alpha = 0.35f)
                        LedgerDayCategory.GH_EXCLUDED -> RedGHContainer.copy(alpha = 0.65f)
                        LedgerDayCategory.RH_USED -> GreenRHContainer.copy(alpha = 0.7f)
                        LedgerDayCategory.SUNDAY_EXCLUDED -> SundayTint
                        else -> if (idx % 2 == 0) Color.White else MaterialTheme.colorScheme.background.copy(alpha = 0.5f)
                    }
                    Row(
                        modifier = Modifier
                            .background(rowBg)
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = row.date.toDisplayString(),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = NavyPrimary,
                            modifier = Modifier.width(92.dp)
                        )
                        Text(
                            text = row.dayShort,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (row.dayShort == "Sun") RedGH else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.width(42.dp)
                        )
                        Box(modifier = Modifier.width(74.dp)) {
                            if (row.holidayTypeLabel == "—") {
                                Text("—", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                HolidayBadge(row.holidayTypeLabel)
                            }
                        }
                        Column(modifier = Modifier.width(168.dp).padding(end = 6.dp)) {
                            Text(
                                text = row.status,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = NavyPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (row.holidayNames.isNotBlank()) {
                                Text(
                                    text = row.holidayNames,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Text(
                            text = if (row.leaveDeduction > 0) "-${row.leaveDeduction}" else "0",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                            color = if (row.leaveDeduction > 0) RedGH else GreenRH,
                            modifier = Modifier.width(56.dp)
                        )
                        Text(
                            text = "${row.runningBalance}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                            color = NavyPrimary,
                            modifier = Modifier.width(66.dp)
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                }
            }
        }
    }
}
