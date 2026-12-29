package com.example.ai

import android.util.Log
import com.example.domain.HolidayItem
import com.example.domain.LeaveCalculationResult
import com.example.domain.LeaveRulesConfig
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "LeaveAssistantRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AssistantMessage(
    val id: String,
    val isUser: Boolean,
    val text: String
)

sealed interface AssistantUiState {
    data object Idle : AssistantUiState
    data object Loading : AssistantUiState
    data class Streaming(val partialText: String) : AssistantUiState
    data class Error(val message: String) : AssistantUiState
}

/**
 * Gemini assistant backed exclusively by Firebase AI Logic (`Firebase.ai`) and App Check.
 * Routes through gemini-4-hydrogen (ThinkingLevel.LOW) with automatic transient failover
 * to gemini-3.5-flash-lite (ThinkingLevel.MINIMAL).
 */
class LeaveAssistantRepository {

    private fun buildSystemPrompt(): Content = content {
        text(
            """
            You are the helpful, accurate Leave Planning Assistant inside the BSF LEAVE CALCULATOR APP.
            Help users understand CL (Casual Leave), EL (Earned Leave), GH (Gazetted Holidays),
            RH (Restricted Holidays), departure rules, joining date shifts, GH/RH overlaps, and how
            to plan leave efficiently using the provided holiday calendar and rule configuration.
            Keep answers concise, well-structured, practical, and easy to read on a mobile screen.
            IMPORTANT: Never mention any battalion number, battalion name, or specific unit name.
            Always remind users that final leave sanction and lunar-dependent dates (*) must be
            verified against official orders.
            """.trimIndent()
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = buildSystemPrompt(),
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW keeps latency low.
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun streamReply(
        userPrompt: String,
        history: List<AssistantMessage>,
        holidays: List<HolidayItem>,
        rules: LeaveRulesConfig,
        latestCalculation: LeaveCalculationResult?,
        onDelta: (String) -> Unit
    ): String {
        val contextSummary = buildContextBlock(holidays, rules, latestCalculation)
        val fullPrompt = "$contextSummary\n\nUser Question: $userPrompt"

        val chatHistory = history
            .takeLast(10)
            .map { msg ->
                content(role = if (msg.isUser) "user" else "model") {
                    text(msg.text)
                }
            }

        return runWithFallback { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(fullPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onDelta(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    private fun buildContextBlock(
        holidays: List<HolidayItem>,
        rules: LeaveRulesConfig,
        latest: LeaveCalculationResult?
    ): String = buildString {
        appendLine("Current Active Rules:")
        appendLine("- Annual RH quota: ${rules.rhAnnualQuota} (shared between CL & EL)")
        appendLine("- Saturday departure starts Monday: ${rules.saturdayDepartureStartsMonday}")
        appendLine("- CL: Sundays excluded=${rules.clSundayNotDeducted}, GH excluded=${rules.clGhNotDeducted}, Auto-use RH=${rules.clAutoUseRh}")
        appendLine("- EL: Sundays count=${rules.elSundayCounts}, Exclude Sunday before=${rules.excludeSundayBeforeEl}, Exclude Sunday after=${rules.excludeSundayAfterEl}, GH counts=${rules.elGhCounts}, RH counts=${rules.elRhCounts}")
        appendLine("- Joining: Saturday end joins Monday=${rules.saturdayEndJoinsMonday}, Monday GH joins Tuesday=${rules.joinSkipMondayGh}")

        if (latest != null) {
            appendLine("\nLatest Leave Calculation:")
            appendLine("- Type: ${latest.leaveType.code} (${latest.mode.label})")
            appendLine("- Departure: ${latest.departureDate.toDisplayString()} (${latest.departureDate.dayOfWeek.fullName})")
            appendLine("- Effective Start: ${latest.effectiveStartDate.toDisplayString()}")
            appendLine("- Leave End: ${latest.leaveEndDate.toDisplayString()}")
            appendLine("- Joining Date: ${latest.joiningDate.toDisplayString()} (${latest.joiningDate.dayOfWeek.fullName})")
            appendLine("- Requested: ${latest.requestedDays}, Deducted: ${latest.actualDeductedDays}, Calendar Days: ${latest.totalCalendarDays}")
            appendLine("- Sundays: ${latest.sundayCount}, GH: ${latest.ghCount}, RH Used: ${latest.rhUsed}, RH Remaining: ${latest.rhRemaining}")
        }

        if (holidays.isNotEmpty()) {
            appendLine("\nActive Holiday Calendar (${holidays.size} entries):")
            holidays.take(60).forEach { h ->
                appendLine("- ${h.date} [${h.type}] ${h.name}")
            }
        }
    }
}
