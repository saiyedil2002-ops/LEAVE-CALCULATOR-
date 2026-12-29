package com.example.domain

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class HolidayType(val label: String, val fullLabel: String) {
    GH("GH", "Gazetted Holiday"),
    RH("RH", "Restricted Holiday");

    companion object {
        fun fromRaw(raw: String?): HolidayType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: RH
    }
}

@Keep
@IgnoreExtraProperties
data class HolidayItem(
    @DocumentId val id: String = "",
    val name: String = "",
    val date: String = "", // YYYY-MM-DD
    val type: String = HolidayType.GH.name,
    val year: Int = 2027,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val holidayType: HolidayType get() = HolidayType.fromRaw(type)
    val parsedDate: LeaveDate? get() = LeaveDate.parseIso(date)
}

enum class LeaveType(val code: String, val title: String) {
    CL("CL", "Casual Leave"),
    EL("EL", "Earned Leave")
}

enum class CalculationMode(val label: String) {
    AUTO("Automatic"),
    MANUAL("Manual")
}

@Keep
@IgnoreExtraProperties
data class LeaveRulesConfig(
    val rhAnnualQuota: Int = 2,
    val saturdayDepartureStartsMonday: Boolean = true,
    val defaultStartOffsetDays: Int = 1,
    val skipSundayOnClStart: Boolean = true,
    val skipGhOnClStart: Boolean = true,
    val skipRhOnClStart: Boolean = true,
    val clSundayNotDeducted: Boolean = true,
    val clGhNotDeducted: Boolean = true,
    val clAutoUseRh: Boolean = true,
    val elSundayCounts: Boolean = true,
    val excludeSundayBeforeEl: Boolean = true,
    val excludeSundayAfterEl: Boolean = true,
    val elGhCounts: Boolean = true,
    val elRhCounts: Boolean = true,
    val saturdayEndJoinsMonday: Boolean = true,
    val joinSkipSunday: Boolean = true,
    val joinSkipMondayGh: Boolean = true,
    val joinSkipAnyGh: Boolean = false,
    val welcomeMessage: String = "Accurate CL & EL leave calculations, official GH/RH holiday synchronization, day-by-day ledger, and print-ready reports.",
    val officialNote: String = "Lunar-dependent holiday dates (*) are subject to official notification. Always verify final leave orders with office records.",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminBackupItem(
    @DocumentId val id: String = "",
    val label: String = "",
    val holidayCount: Int = 0,
    val createdByEmail: String = "",
    val payloadJson: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class DayHolidayInfo(
    val ghNames: List<String> = emptyList(),
    val rhNames: List<String> = emptyList()
) {
    val hasGh: Boolean get() = ghNames.isNotEmpty()
    val hasRh: Boolean get() = rhNames.isNotEmpty()
    val hasOverlap: Boolean get() = hasGh && hasRh

    val badgeLabel: String
        get() = when {
            hasOverlap -> "GH + RH"
            hasGh -> "GH"
            hasRh -> "RH"
            else -> "—"
        }

    val combinedNames: String
        get() = buildList {
            if (hasGh) addAll(ghNames.map { "$it (GH)" })
            if (hasRh) addAll(rhNames.map { "$it (RH)" })
        }.joinToString(" • ")
}

data class LeaveCalculationRequest(
    val leaveType: LeaveType,
    val requestedDays: Int,
    val departureDate: LeaveDate,
    val previouslyUsedRh: Int,
    val mode: CalculationMode,
    val manualEffectiveStartDate: LeaveDate? = null,
    val manualSelectedRhDates: Set<LeaveDate> = emptySet()
)

enum class LedgerDayCategory {
    DEPARTURE,
    PREFIX_SKIP,
    LEAVE_DEDUCTED,
    SUNDAY_EXCLUDED,
    GH_EXCLUDED,
    RH_USED,
    SUFFIX_SKIP,
    JOINING
}

data class LedgerRow(
    val date: LeaveDate,
    val dayShort: String,
    val holidayTypeLabel: String,
    val holidayNames: String,
    val status: String,
    val leaveDeduction: Int,
    val runningBalance: Int,
    val category: LedgerDayCategory
)

data class LeaveCalculationResult(
    val departureDate: LeaveDate,
    val effectiveStartDate: LeaveDate,
    val leaveEndDate: LeaveDate,
    val joiningDate: LeaveDate,
    val leaveType: LeaveType,
    val mode: CalculationMode,
    val requestedDays: Int,
    val actualDeductedDays: Int,
    val totalCalendarDays: Int,
    val sundayCount: Int,
    val ghCount: Int,
    val rhUsed: Int,
    val rhRemaining: Int,
    val previouslyUsedRh: Int,
    val rhQuota: Int,
    val crossedYearBoundary: Boolean,
    val explanations: List<String>,
    val ledger: List<LedgerRow>,
    val availableRhInWindow: List<HolidayItem>
)

sealed interface SyncState {
    data object Idle : SyncState
    data object Syncing : SyncState
    data class Synced(val label: String) : SyncState
    data class Offline(val message: String) : SyncState
}
