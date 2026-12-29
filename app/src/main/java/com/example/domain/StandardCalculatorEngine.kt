package com.example.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

enum class CalcOperator(val symbol: String) {
    ADD("+"),
    SUBTRACT("−"),
    MULTIPLY("×"),
    DIVIDE("÷")
}

data class StandardCalcState(
    val display: String = "0",
    val expression: String = "",
    val accumulator: BigDecimal? = null,
    val pendingOperator: CalcOperator? = null,
    val resetDisplayOnNextDigit: Boolean = false,
    val isError: Boolean = false
)

object StandardCalculatorEngine {
    private val HUNDRED = BigDecimal(100)
    private val MC = MathContext(12, RoundingMode.HALF_UP)

    fun inputDigit(state: StandardCalcState, digit: String): StandardCalcState {
        if (state.isError) return StandardCalcState(display = digit)
        val current = if (state.resetDisplayOnNextDigit || state.display == "0") digit else state.display + digit
        return state.copy(display = current.take(15), resetDisplayOnNextDigit = false)
    }

    fun inputDecimal(state: StandardCalcState): StandardCalcState {
        if (state.isError) return StandardCalcState(display = "0.")
        if (state.resetDisplayOnNextDigit) return state.copy(display = "0.", resetDisplayOnNextDigit = false)
        if (state.display.contains(".")) return state
        return state.copy(display = state.display + ".")
    }

    fun clear(): StandardCalcState = StandardCalcState()

    fun deleteLast(state: StandardCalcState): StandardCalcState {
        if (state.isError) return clear()
        if (state.resetDisplayOnNextDigit) return state
        val trimmed = state.display.dropLast(1)
        return state.copy(display = if (trimmed.isEmpty() || trimmed == "-") "0" else trimmed)
    }

    fun toggleSign(state: StandardCalcState): StandardCalcState {
        if (state.isError || state.display == "0") return state
        val next = if (state.display.startsWith("-")) state.display.drop(1) else "-${state.display}"
        return state.copy(display = next)
    }

    fun applyPercent(state: StandardCalcState): StandardCalcState {
        if (state.isError) return state
        val value = parseDisplay(state.display) ?: return state
        val percent = if (state.accumulator != null && (state.pendingOperator == CalcOperator.ADD || state.pendingOperator == CalcOperator.SUBTRACT)) {
            state.accumulator.multiply(value, MC).divide(HUNDRED, MC)
        } else {
            value.divide(HUNDRED, MC)
        }
        return state.copy(display = formatDecimal(percent), resetDisplayOnNextDigit = true)
    }

    fun inputOperator(state: StandardCalcState, op: CalcOperator): StandardCalcState {
        if (state.isError) return state
        val currentValue = parseDisplay(state.display) ?: return state
        if (state.accumulator != null && state.pendingOperator != null && !state.resetDisplayOnNextDigit) {
            val result = compute(state.accumulator, currentValue, state.pendingOperator)
                ?: return StandardCalcState(display = "Cannot ÷ 0", isError = true)
            val formatted = formatDecimal(result)
            return StandardCalcState(
                display = formatted,
                expression = "$formatted ${op.symbol}",
                accumulator = result,
                pendingOperator = op,
                resetDisplayOnNextDigit = true
            )
        }
        val formattedAcc = formatDecimal(currentValue)
        return state.copy(
            expression = "$formattedAcc ${op.symbol}",
            accumulator = currentValue,
            pendingOperator = op,
            resetDisplayOnNextDigit = true
        )
    }

    fun evaluate(state: StandardCalcState): StandardCalcState {
        if (state.isError) return clear()
        val acc = state.accumulator ?: return state
        val op = state.pendingOperator ?: return state
        val right = parseDisplay(state.display) ?: return state
        val result = compute(acc, right, op)
            ?: return StandardCalcState(display = "Cannot ÷ 0", isError = true)
        val formatted = formatDecimal(result)
        return StandardCalcState(
            display = formatted,
            expression = "${formatDecimal(acc)} ${op.symbol} ${formatDecimal(right)} =",
            accumulator = null,
            pendingOperator = null,
            resetDisplayOnNextDigit = true
        )
    }

    private fun compute(a: BigDecimal, b: BigDecimal, op: CalcOperator): BigDecimal? = when (op) {
        CalcOperator.ADD -> a.add(b, MC)
        CalcOperator.SUBTRACT -> a.subtract(b, MC)
        CalcOperator.MULTIPLY -> a.multiply(b, MC)
        CalcOperator.DIVIDE -> if (b.compareTo(BigDecimal.ZERO) == 0) null else a.divide(b, MC)
    }

    private fun parseDisplay(raw: String): BigDecimal? =
        runCatching { BigDecimal(raw) }.getOrNull()

    private fun formatDecimal(value: BigDecimal): String {
        if (value.compareTo(BigDecimal.ZERO) == 0) return "0"
        val stripped = value.stripTrailingZeros()
        val plain = stripped.toPlainString()
        return if (plain.length <= 16) {
            plain
        } else {
            value.round(MathContext(8, RoundingMode.HALF_UP)).stripTrailingZeros().toString()
        }
    }
}
