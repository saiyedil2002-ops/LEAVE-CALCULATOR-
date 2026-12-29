package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.SyncState
import com.example.ui.AppScreen
import com.example.ui.components.BsfEmblemLogo
import com.example.ui.components.FooterCreditBar
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldSoft
import com.example.ui.theme.GreenRH
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyLight
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.RedGH

@Composable
fun HomeScreen(
    welcomeMessage: String,
    syncState: SyncState,
    holidayCount: Int,
    rhQuota: Int,
    onNavigate: (AppScreen) -> Unit,
    onRefreshSync: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // --- 1. Large Centered BSF Logo + 2. App Title + 3. Welcome Message ---
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(NavyDeep, NavyPrimary, NavyLight)
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 28.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 560.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                BsfEmblemLogo(
                    size = 132.dp,
                    modifier = Modifier.testTag("home_bsf_logo")
                )
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = stringResource(R.string.app_full_title),
                    style = MaterialTheme.typography.displaySmall,
                    color = GoldSoft,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(
                            Brush.horizontalGradient(listOf(GoldAccent.copy(alpha = 0.2f), GoldAccent, GoldAccent.copy(alpha = 0.2f)))
                        )
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = welcomeMessage,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(14.dp))
                SyncStatusPill(
                    syncState = syncState,
                    holidayCount = holidayCount,
                    rhQuota = rhQuota,
                    onClick = onRefreshSync
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(
                    Brush.horizontalGradient(listOf(NavyDeep, GoldAccent, GoldSoft, GoldAccent, NavyDeep))
                )
        )

        // --- Navigation Cards in Exact Required Order ---
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 4. Leave Calculator
            HomeActionCard(
                title = stringResource(R.string.menu_leave_calculator),
                subtitle = stringResource(R.string.menu_leave_calculator_sub),
                badge = "CL • EL",
                badgeColor = NavyPrimary,
                accentColor = GoldAccent,
                icon = Icons.Filled.EventAvailable,
                testTag = "nav_leave_calculator",
                onClick = { onNavigate(AppScreen.LEAVE_CALCULATOR) }
            )

            // 5. Holiday Calendar
            HomeActionCard(
                title = stringResource(R.string.menu_holiday_calendar),
                subtitle = stringResource(R.string.menu_holiday_calendar_sub),
                badge = "$holidayCount Dates",
                badgeColor = RedGH,
                accentColor = RedGH,
                icon = Icons.Filled.CalendarMonth,
                testTag = "nav_holiday_calendar",
                onClick = { onNavigate(AppScreen.HOLIDAY_CALENDAR) }
            )

            // 6. Standard Calculator
            HomeActionCard(
                title = stringResource(R.string.menu_standard_calculator),
                subtitle = stringResource(R.string.menu_standard_calculator_sub),
                badge = "+ − × ÷ %",
                badgeColor = GreenRH,
                accentColor = GreenRH,
                icon = Icons.Filled.Calculate,
                testTag = "nav_standard_calculator",
                onClick = { onNavigate(AppScreen.STANDARD_CALCULATOR) }
            )

            // AI Leave Assistant (Gemini via Firebase AI Logic)
            HomeActionCard(
                title = stringResource(R.string.menu_ai_assistant),
                subtitle = stringResource(R.string.menu_ai_assistant_sub),
                badge = "GEMINI AI",
                badgeColor = NavyPrimary,
                accentColor = GoldAccent,
                icon = Icons.Filled.AutoAwesome,
                testTag = "nav_ai_assistant",
                onClick = { onNavigate(AppScreen.AI_ASSISTANT) }
            )

            // 7. Admin Login
            HomeActionCard(
                title = stringResource(R.string.menu_admin_login),
                subtitle = stringResource(R.string.menu_admin_login_sub),
                badge = "OWNER ONLY",
                badgeColor = NavyLight,
                accentColor = GoldAccent,
                icon = Icons.Filled.AdminPanelSettings,
                testTag = "nav_admin_login",
                onClick = { onNavigate(AppScreen.ADMIN_PANEL) }
            )

            Spacer(modifier = Modifier.height(6.dp))
            FooterCreditBar()
        }
    }
}

@Composable
private fun SyncStatusPill(
    syncState: SyncState,
    holidayCount: Int,
    rhQuota: Int,
    onClick: () -> Unit
) {
    val (icon, text, tint) = when (syncState) {
        is SyncState.Synced -> Triple(Icons.Outlined.CloudDone, "Synced • $holidayCount Holidays • RH Quota: $rhQuota", GoldSoft)
        SyncState.Syncing -> Triple(Icons.Outlined.Sync, "Syncing calendar…", GoldAccent)
        is SyncState.Offline -> Triple(Icons.Outlined.CloudOff, "Offline Cache • $holidayCount Holidays • RH: $rhQuota", GoldSoft)
        SyncState.Idle -> Triple(Icons.Outlined.CloudDone, "$holidayCount Official Holidays • RH Quota: $rhQuota", GoldSoft)
    }
    Surface(
        color = NavyDeep.copy(alpha = 0.55f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.5f)),
        modifier = Modifier
            .testTag("sync_status_pill")
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = "Calendar sync status",
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = tint
            )
        }
    }
}

@Composable
private fun HomeActionCard(
    title: String,
    subtitle: String,
    badge: String,
    badgeColor: Color,
    accentColor: Color,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.14f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (accentColor == GoldAccent) NavyPrimary else accentColor,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                TitleBadgeRow(
                    title = title,
                    badge = badge,
                    badgeColor = badgeColor
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open $title",
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TitleBadgeRow(
    title: String,
    badge: String,
    badgeColor: Color
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Surface(
            color = badgeColor.copy(alpha = 0.12f),
            shape = RoundedCornerShape(6.dp)
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = badgeColor,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}
