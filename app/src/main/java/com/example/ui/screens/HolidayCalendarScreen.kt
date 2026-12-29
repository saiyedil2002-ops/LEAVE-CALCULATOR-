package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.DayHolidayInfo
import com.example.domain.HolidayItem
import com.example.domain.HolidayType
import com.example.domain.LeaveCalculatorEngine
import com.example.domain.LeaveDate
import com.example.domain.Weekday
import com.example.ui.components.BsfTopBar
import com.example.ui.components.FooterCreditBar
import com.example.ui.components.HolidayBadge
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldSoft
import com.example.ui.theme.GreenRH
import com.example.ui.theme.GreenRHContainer
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.RedGH
import com.example.ui.theme.RedGHContainer

private enum class CalendarFilter(val label: String) {
    ALL("All"),
    GH("GH Only"),
    RH("RH Only")
}

@Composable
fun HolidayCalendarScreen(
    holidays: List<HolidayItem>,
    onRefreshSync: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var year by remember { mutableIntStateOf(2027) }
    var month by remember { mutableIntStateOf(1) }
    var filter by remember { mutableStateOf(CalendarFilter.ALL) }
    var selectedDate by remember { mutableStateOf<LeaveDate?>(LeaveDate(2027, 1, 26)) }

    val filteredHolidays = remember(holidays, filter) {
        when (filter) {
            CalendarFilter.ALL -> holidays
            CalendarFilter.GH -> holidays.filter { it.holidayType == HolidayType.GH }
            CalendarFilter.RH -> holidays.filter { it.holidayType == HolidayType.RH }
        }
    }

    val holidayIndex = remember(filteredHolidays) {
        LeaveCalculatorEngine.buildHolidayIndex(filteredHolidays)
    }

    val monthHolidays = remember(filteredHolidays, year, month) {
        filteredHolidays
            .filter { it.parsedDate?.year == year && it.parsedDate?.month == month }
            .sortedWith(compareBy({ it.date }, { it.type }, { it.name }))
    }

    val firstOfMonth = LeaveDate(year, month, 1)
    val daysInMonth = LeaveDate.daysInMonth(year, month)
    val startOffset = when (firstOfMonth.dayOfWeek) {
        Weekday.SUNDAY -> 0
        Weekday.MONDAY -> 1
        Weekday.TUESDAY -> 2
        Weekday.WEDNESDAY -> 3
        Weekday.THURSDAY -> 4
        Weekday.FRIDAY -> 5
        Weekday.SATURDAY -> 6
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BsfTopBar(
            title = "Holiday Calendar",
            subtitle = "GH (Red) • RH (Green) • Overlap",
            onBack = onBack,
            trailing = {
                IconButton(
                    onClick = onRefreshSync,
                    modifier = Modifier.testTag("calendar_sync_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Sync holidays", tint = GoldAccent)
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Year Selector + GH/RH Legend Filters
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalendarFilter.entries.forEach { option ->
                        FilterChip(
                            selected = filter == option,
                            onClick = { filter = option },
                            label = { Text(option.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = when (option) {
                                    CalendarFilter.GH -> RedGH
                                    CalendarFilter.RH -> GreenRH
                                    CalendarFilter.ALL -> NavyPrimary
                                },
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("filter_${option.name.lowercase()}")
                        )
                    }
                }
            }

            // Month & Year Navigation Bar
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    // Year Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { year = (year - 1).coerceAtLeast(2020) },
                            modifier = Modifier.testTag("year_prev")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous Year", tint = NavyPrimary)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = year.toString(),
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                                color = NavyPrimary
                            )
                            if (year != 2027) {
                                Surface(
                                    color = GoldSoft,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.clickable { year = 2027 }
                                ) {
                                    Text(
                                        text = "2027",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = NavyPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = { year = (year + 1).coerceAtMost(2050) },
                            modifier = Modifier.testTag("year_next")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next Year", tint = NavyPrimary)
                        }
                    }

                    // Month Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(NavyPrimary, RoundedCornerShape(10.dp))
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (month == 1) {
                                    month = 12
                                    year = (year - 1).coerceAtLeast(2020)
                                } else month--
                            },
                            modifier = Modifier.testTag("month_prev")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous Month", tint = GoldAccent)
                        }
                        Text(
                            text = "${LeaveDate.monthFullName(month).uppercase()} $year",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = GoldSoft
                        )
                        IconButton(
                            onClick = {
                                if (month == 12) {
                                    month = 1
                                    year = (year + 1).coerceAtMost(2050)
                                } else month++
                            },
                            modifier = Modifier.testTag("month_next")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next Month", tint = GoldAccent)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Weekday Header
                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT").forEachIndexed { idx, day ->
                            Text(
                                text = day,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (idx == 0) RedGH else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))

                    // 6-row Grid
                    val totalCells = ((startOffset + daysInMonth + 6) / 7) * 7
                    for (row in 0 until totalCells / 7) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            for (col in 0 until 7) {
                                val cellIndex = row * 7 + col
                                val dayNum = cellIndex - startOffset + 1
                                if (dayNum in 1..daysInMonth) {
                                    val date = LeaveDate(year, month, dayNum)
                                    val info = holidayIndex[date] ?: DayHolidayInfo()
                                    val isSelected = selectedDate == date
                                    CalendarDayCell(
                                        date = date,
                                        info = info,
                                        isSelected = isSelected,
                                        onClick = { selectedDate = date },
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    Box(modifier = Modifier.weight(1f).aspectRatio(0.95f))
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    // Color Legend
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        LegendDot(RedGH, "GH (Red)")
                        LegendDot(GreenRH, "RH (Green)")
                        LegendDot(Color.White, "Normal", hasBorder = true)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(Brush.horizontalGradient(listOf(RedGH, GreenRH)))
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("GH + RH", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // Selected Date Detail Card
            selectedDate?.let { sel ->
                val fullInfo = remember(holidays, sel) {
                    LeaveCalculatorEngine.buildHolidayIndex(holidays)[sel] ?: DayHolidayInfo()
                }
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, GoldAccent)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${sel.toDisplayString()} (${sel.dayOfWeek.fullName})",
                                style = MaterialTheme.typography.titleMedium,
                                color = NavyPrimary
                            )
                            if (fullInfo.hasGh || fullInfo.hasRh) {
                                HolidayBadge(fullInfo.badgeLabel)
                            }
                        }
                        if (fullInfo.hasGh || fullInfo.hasRh) {
                            fullInfo.ghNames.forEach {
                                Text("• [GH] $it", style = MaterialTheme.typography.bodyMedium, color = RedGH, fontWeight = FontWeight.Medium)
                            }
                            fullInfo.rhNames.forEach {
                                Text("• [RH] $it", style = MaterialTheme.typography.bodyMedium, color = GreenRH, fontWeight = FontWeight.Medium)
                            }
                        } else {
                            Text(
                                text = if (sel.isSunday) "Sunday (Weekly Off — excluded in CL, counted in EL)" else "Normal Working Day",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Month Holiday List
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(NavyPrimary)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${LeaveDate.monthFullName(month)} $year Holidays",
                            style = MaterialTheme.typography.titleMedium,
                            color = GoldSoft
                        )
                        Text(
                            text = "${monthHolidays.size} item(s)",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    if (monthHolidays.isEmpty()) {
                        Text(
                            text = "No matching holidays recorded for this month.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        monthHolidays.forEachIndexed { idx, h ->
                            val d = h.parsedDate
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { if (d != null) selectedDate = d }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                    Text(
                                        text = h.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = NavyPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (d != null) "${d.toDisplayString()} (${d.dayOfWeek.shortLabel})" else h.date,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (h.notes.isNotBlank()) {
                                        Text(
                                            text = h.notes,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                HolidayBadge(h.type)
                            }
                            if (idx < monthHolidays.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }

            FooterCreditBar()
        }
    }
}

@Composable
private fun CalendarDayCell(
    date: LeaveDate,
    info: DayHolidayInfo,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgModifier = when {
        info.hasOverlap -> Modifier.background(
            Brush.linearGradient(listOf(RedGHContainer, GreenRHContainer)),
            RoundedCornerShape(8.dp)
        )
        info.hasGh -> Modifier.background(RedGHContainer, RoundedCornerShape(8.dp))
        info.hasRh -> Modifier.background(GreenRHContainer, RoundedCornerShape(8.dp))
        else -> Modifier.background(Color.White, RoundedCornerShape(8.dp))
    }

    val textColor = when {
        info.hasGh -> RedGH
        info.hasRh -> GreenRH
        date.isSunday -> RedGH
        else -> NavyPrimary
    }

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .aspectRatio(0.92f)
            .clip(RoundedCornerShape(8.dp))
            .then(bgModifier)
            .border(
                width = if (isSelected) 2.dp else 0.7.dp,
                color = if (isSelected) GoldAccent else Color(0xFFDCD3BC),
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(2.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(
                text = date.day.toString(),
                fontSize = 13.sp,
                fontFamily = JetBrainsMono,
                fontWeight = if (info.hasGh || info.hasRh || date.isSunday) FontWeight.Bold else FontWeight.Medium,
                color = textColor
            )
            when {
                info.hasOverlap -> Text(
                    "GH+RH",
                    fontSize = 6.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = NavyPrimary,
                    maxLines = 1
                )
                info.hasGh -> Text("GH", fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = RedGH)
                info.hasRh -> Text("RH", fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = GreenRH)
                else -> Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String, hasBorder: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(color)
                .then(if (hasBorder) Modifier.border(1.dp, Color.Gray, CircleShape) else Modifier)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}
