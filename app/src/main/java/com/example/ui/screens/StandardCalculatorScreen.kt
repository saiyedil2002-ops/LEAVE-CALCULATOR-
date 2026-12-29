package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.CalcOperator
import com.example.domain.StandardCalcState
import com.example.ui.components.BsfTopBar
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldSoft
import com.example.ui.theme.GreenRH
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyLight
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.RedGH

@Composable
fun StandardCalculatorScreen(
    state: StandardCalcState,
    onDigit: (String) -> Unit,
    onDecimal: () -> Unit,
    onClear: () -> Unit,
    onDelete: () -> Unit,
    onToggleSign: () -> Unit,
    onPercent: () -> Unit,
    onOperator: (CalcOperator) -> Unit,
    onEquals: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BsfTopBar(
            title = "Standard Calculator",
            subtitle = "Arithmetic & Percentages",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 500.dp)
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Readout Display Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = NavyPrimary),
                border = BorderStroke(1.5.dp, GoldAccent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = state.expression.ifBlank { " " },
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                        color = GoldSoft.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = state.display,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = when {
                            state.display.length > 14 -> 24.sp
                            state.display.length > 10 -> 30.sp
                            else -> 44.sp
                        },
                        color = if (state.isError) Color(0xFFFCA5A5) else Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                        modifier = Modifier.testTag("calc_display")
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Touch-friendly 5x4 Keypad
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CalcKey("AC", RedGH, Color.White, Modifier.weight(1f), "calc_clear", onClear)
                    CalcKeyIcon(Icons.AutoMirrored.Filled.Backspace, "Delete", NavyLight, Color.White, Modifier.weight(1f), "calc_delete", onDelete)
                    CalcKey("%", GoldSoft, NavyDeep, Modifier.weight(1f), "calc_percent", onPercent)
                    CalcKey("÷", GoldAccent, NavyDeep, Modifier.weight(1f), "calc_divide") { onOperator(CalcOperator.DIVIDE) }
                }
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CalcKey("7", MaterialTheme.colorScheme.surface, NavyPrimary, Modifier.weight(1f), "calc_7") { onDigit("7") }
                    CalcKey("8", MaterialTheme.colorScheme.surface, NavyPrimary, Modifier.weight(1f), "calc_8") { onDigit("8") }
                    CalcKey("9", MaterialTheme.colorScheme.surface, NavyPrimary, Modifier.weight(1f), "calc_9") { onDigit("9") }
                    CalcKey("×", GoldAccent, NavyDeep, Modifier.weight(1f), "calc_multiply") { onOperator(CalcOperator.MULTIPLY) }
                }
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CalcKey("4", MaterialTheme.colorScheme.surface, NavyPrimary, Modifier.weight(1f), "calc_4") { onDigit("4") }
                    CalcKey("5", MaterialTheme.colorScheme.surface, NavyPrimary, Modifier.weight(1f), "calc_5") { onDigit("5") }
                    CalcKey("6", MaterialTheme.colorScheme.surface, NavyPrimary, Modifier.weight(1f), "calc_6") { onDigit("6") }
                    CalcKey("−", GoldAccent, NavyDeep, Modifier.weight(1f), "calc_subtract") { onOperator(CalcOperator.SUBTRACT) }
                }
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CalcKey("1", MaterialTheme.colorScheme.surface, NavyPrimary, Modifier.weight(1f), "calc_1") { onDigit("1") }
                    CalcKey("2", MaterialTheme.colorScheme.surface, NavyPrimary, Modifier.weight(1f), "calc_2") { onDigit("2") }
                    CalcKey("3", MaterialTheme.colorScheme.surface, NavyPrimary, Modifier.weight(1f), "calc_3") { onDigit("3") }
                    CalcKey("+", GoldAccent, NavyDeep, Modifier.weight(1f), "calc_add") { onOperator(CalcOperator.ADD) }
                }
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CalcKey("±", MaterialTheme.colorScheme.surfaceVariant, NavyPrimary, Modifier.weight(1f), "calc_sign", onToggleSign)
                    CalcKey("0", MaterialTheme.colorScheme.surface, NavyPrimary, Modifier.weight(1f), "calc_0") { onDigit("0") }
                    CalcKey(".", MaterialTheme.colorScheme.surface, NavyPrimary, Modifier.weight(1f), "calc_decimal", onDecimal)
                    CalcKey("=", GreenRH, Color.White, Modifier.weight(1f), "calc_equals", onEquals)
                }
            }
        }
    }
}

@Composable
private fun CalcKey(
    label: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxSize()
            .testTag(testTag)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                color = contentColor
            )
        }
    }
}

@Composable
private fun CalcKeyIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDesc: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxSize()
            .testTag(testTag)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(imageVector = icon, contentDescription = contentDesc, tint = contentColor)
        }
    }
}
