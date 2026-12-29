package com.example.domain

/**
 * Pure, deterministic, configurable CL/EL leave calculation engine.
 * Handles GH/RH overlaps, annual shared RH quota across calendar-year rollovers,
 * leap years, departure/effective-start rules, and joining date computation.
 */
object LeaveCalculatorEngine {

    fun buildHolidayIndex(holidays: List<HolidayItem>): Map<LeaveDate, DayHolidayInfo> {
        val grouped = mutableMapOf<LeaveDate, Pair<MutableList<String>, MutableList<String>>>()
        for (h in holidays) {
            val d = h.parsedDate ?: continue
            val pair = grouped.getOrPut(d) { mutableListOf<String>() to mutableListOf() }
            if (h.holidayType == HolidayType.GH) {
                pair.first.add(h.name)
            } else {
                pair.second.add(h.name)
            }
        }
        return grouped.mapValues { (_, pair) ->
            DayHolidayInfo(ghNames = pair.first.toList(), rhNames = pair.second.toList())
        }
    }

    fun calculate(
        request: LeaveCalculationRequest,
        holidays: List<HolidayItem>,
        config: LeaveRulesConfig
    ): LeaveCalculationResult {
        require(request.requestedDays in 1..365) { "Leave days must be between 1 and 365." }
        require(request.previouslyUsedRh in 0..config.rhAnnualQuota) {
            "Previously used RH must be between 0 and ${config.rhAnnualQuota}."
        }
        if (request.mode == CalculationMode.MANUAL && request.manualEffectiveStartDate != null) {
            require(request.manualEffectiveStartDate >= request.departureDate) {
                "Manual effective start date cannot be before departure date."
            }
        }

        val holidayMap = buildHolidayIndex(holidays)
        val explanations = mutableListOf<String>()
        val ledger = mutableListOf<LedgerRow>()

        val departure = request.departureDate
        val depInfo = holidayMap[departure] ?: DayHolidayInfo()
        ledger.add(
            LedgerRow(
                date = departure,
                dayShort = departure.dayOfWeek.shortLabel,
                holidayTypeLabel = depInfo.badgeLabel,
                holidayNames = depInfo.combinedNames,
                status = "Departure Date",
                leaveDeduction = 0,
                runningBalance = request.requestedDays,
                category = LedgerDayCategory.DEPARTURE
            )
        )

        // RH quota tracking per calendar year (departure year starts with previouslyUsedRh consumed)
        val rhUsedByYear = mutableMapOf<Int, Int>()
        rhUsedByYear[departure.year] = request.previouslyUsedRh

        fun rhRemainingForYear(year: Int): Int {
            val used = rhUsedByYear[year] ?: 0
            return (config.rhAnnualQuota - used).coerceAtLeast(0)
        }

        fun consumeRhForYear(year: Int) {
            rhUsedByYear[year] = (rhUsedByYear[year] ?: 0) + 1
        }

        var totalRhUsedInCalculation = 0
        val availableRhInWindow = mutableListOf<HolidayItem>()
        val seenRhDates = mutableSetOf<LeaveDate>()

        // --- 1. Determine Effective Start Date (Departure Rules) ---
        var cursor: LeaveDate
        if (request.mode == CalculationMode.MANUAL && request.manualEffectiveStartDate != null) {
            cursor = request.manualEffectiveStartDate
            explanations.add(
                "Manual mode: Effective leave start date set directly to ${cursor.toDisplayString()} (${cursor.dayOfWeek.fullName})."
            )
        } else {
            if (departure.isSaturday && config.saturdayDepartureStartsMonday) {
                val skippedSun = departure.plusDays(1)
                val sunInfo = holidayMap[skippedSun] ?: DayHolidayInfo()
                ledger.add(
                    LedgerRow(
                        date = skippedSun,
                        dayShort = skippedSun.dayOfWeek.shortLabel,
                        holidayTypeLabel = sunInfo.badgeLabel,
                        holidayNames = sunInfo.combinedNames,
                        status = "Sunday (Prefix Excluded)",
                        leaveDeduction = 0,
                        runningBalance = request.requestedDays,
                        category = LedgerDayCategory.PREFIX_SKIP
                    )
                )
                cursor = departure.plusDays(2)
                explanations.add(
                    "Departure is Saturday (${departure.toDisplayString()}); effective leave count moves to Monday (${cursor.toDisplayString()}) skipping Sunday."
                )
            } else {
                cursor = departure.plusDays(config.defaultStartOffsetDays)
                val offsetNote = when (config.defaultStartOffsetDays) {
                    0 -> "same day as departure"
                    1 -> "day after departure"
                    else -> "${config.defaultStartOffsetDays} days after departure"
                }
                explanations.add(
                    "Initial candidate start date is ${cursor.toDisplayString()} ($offsetNote)."
                )
            }

            // Skip applicable prefix Sundays, GH, and (for CL when quota available) RH
            var prefixGuard = 0
            while (prefixGuard < 30) {
                prefixGuard++
                val info = holidayMap[cursor] ?: DayHolidayInfo()
                val shouldSkipSun = if (request.leaveType == LeaveType.CL) {
                    cursor.isSunday && config.skipSundayOnClStart
                } else {
                    cursor.isSunday && config.excludeSundayBeforeEl
                }
                val shouldSkipGh = request.leaveType == LeaveType.CL && info.hasGh && config.skipGhOnClStart
                val shouldSkipRhPrefix = request.leaveType == LeaveType.CL &&
                    !cursor.isSunday && !info.hasGh && info.hasRh &&
                    config.skipRhOnClStart && config.clAutoUseRh &&
                    rhRemainingForYear(cursor.year) > 0

                when {
                    shouldSkipSun -> {
                        ledger.add(
                            LedgerRow(
                                date = cursor,
                                dayShort = cursor.dayOfWeek.shortLabel,
                                holidayTypeLabel = info.badgeLabel,
                                holidayNames = info.combinedNames,
                                status = if (request.leaveType == LeaveType.EL) "Sunday Before EL (Excluded)" else "Sunday (Prefix Excluded)",
                                leaveDeduction = 0,
                                runningBalance = request.requestedDays,
                                category = LedgerDayCategory.PREFIX_SKIP
                            )
                        )
                        explanations.add("Skipped prefix Sunday ${cursor.toDisplayString()} before effective start.")
                        cursor = cursor.plusDays(1)
                    }

                    shouldSkipGh -> {
                        ledger.add(
                            LedgerRow(
                                date = cursor,
                                dayShort = cursor.dayOfWeek.shortLabel,
                                holidayTypeLabel = info.badgeLabel,
                                holidayNames = info.combinedNames,
                                status = "GH (Prefix Excluded)",
                                leaveDeduction = 0,
                                runningBalance = request.requestedDays,
                                category = LedgerDayCategory.PREFIX_SKIP
                            )
                        )
                        explanations.add("Skipped prefix GH (${info.ghNames.joinToString()}) on ${cursor.toDisplayString()}.")
                        cursor = cursor.plusDays(1)
                    }

                    shouldSkipRhPrefix -> {
                        consumeRhForYear(cursor.year)
                        totalRhUsedInCalculation++
                        seenRhDates.add(cursor)
                        holidays.filter { it.parsedDate == cursor && it.holidayType == HolidayType.RH }
                            .forEach { availableRhInWindow.add(it) }
                        ledger.add(
                            LedgerRow(
                                date = cursor,
                                dayShort = cursor.dayOfWeek.shortLabel,
                                holidayTypeLabel = info.badgeLabel,
                                holidayNames = info.combinedNames,
                                status = "RH Used (Prefix)",
                                leaveDeduction = 0,
                                runningBalance = request.requestedDays,
                                category = LedgerDayCategory.RH_USED
                            )
                        )
                        explanations.add(
                            "Applied RH quota for prefix RH (${info.rhNames.joinToString()}) on ${cursor.toDisplayString()} (0 CL deducted; ${rhRemainingForYear(cursor.year)} RH left in ${cursor.year})."
                        )
                        cursor = cursor.plusDays(1)
                    }

                    else -> break
                }
            }
        }

        val effectiveStart = cursor
        explanations.add(
            "Effective ${request.leaveType.code} start date: ${effectiveStart.toDisplayString()} (${effectiveStart.dayOfWeek.fullName})."
        )

        // --- 2. Core Day-by-Day Leave Deduction Loop ---
        var remainingToDeduct = request.requestedDays
        var actualDeducted = 0
        var sundayCount = 0
        var ghCount = 0
        var current = effectiveStart
        var leaveEnd = effectiveStart
        var crossedYearBoundary = false
        var safetyIterations = 0

        while (remainingToDeduct > 0 && safetyIterations < 1000) {
            safetyIterations++
            if (current.year != departure.year && !crossedYearBoundary) {
                crossedYearBoundary = true
                explanations.add(
                    "Year changed to ${current.year}: RH annual quota resets to ${config.rhAnnualQuota} for ${current.year}."
                )
            }

            val info = holidayMap[current] ?: DayHolidayInfo()
            if (current.isSunday) sundayCount++
            if (info.hasGh) ghCount++
            val isRhEligibleForCl = request.leaveType == LeaveType.CL &&
                info.hasRh &&
                !(current.isSunday && config.clSundayNotDeducted) &&
                !(info.hasGh && config.clGhNotDeducted)
            if (isRhEligibleForCl && seenRhDates.add(current)) {
                holidays.filter { it.parsedDate == current && it.holidayType == HolidayType.RH }
                    .forEach { availableRhInWindow.add(it) }
            }

            val row: LedgerRow = if (request.leaveType == LeaveType.CL) {
                evaluateClDay(
                    date = current,
                    info = info,
                    config = config,
                    request = request,
                    rhRemaining = rhRemainingForYear(current.year),
                    currentBalance = remainingToDeduct,
                    onConsumeRh = {
                        consumeRhForYear(current.year)
                        totalRhUsedInCalculation++
                    }
                )
            } else {
                evaluateElDay(
                    date = current,
                    info = info,
                    config = config,
                    currentBalance = remainingToDeduct
                )
            }

            if (row.leaveDeduction > 0) {
                remainingToDeduct -= row.leaveDeduction
                actualDeducted += row.leaveDeduction
            }
            ledger.add(row)
            leaveEnd = current
            current = current.plusDays(1)
        }

        // --- 3. Joining Date Rules ---
        var joiningCandidate = leaveEnd.plusDays(1)
        var joinGuard = 0
        if (leaveEnd.isSaturday && config.saturdayEndJoinsMonday) {
            val nextSun = leaveEnd.plusDays(1)
            val sunInfo = holidayMap[nextSun] ?: DayHolidayInfo()
            ledger.add(
                LedgerRow(
                    date = nextSun,
                    dayShort = nextSun.dayOfWeek.shortLabel,
                    holidayTypeLabel = sunInfo.badgeLabel,
                    holidayNames = sunInfo.combinedNames,
                    status = if (request.leaveType == LeaveType.EL) "Sunday After EL (Excluded)" else "Sunday (Suffix Excluded)",
                    leaveDeduction = 0,
                    runningBalance = 0,
                    category = LedgerDayCategory.SUFFIX_SKIP
                )
            )
            explanations.add("Leave ends Saturday (${leaveEnd.toDisplayString()}); Sunday excluded so normal joining moves to Monday.")
            joiningCandidate = nextSun.plusDays(1)
        }

        while (joinGuard < 30) {
            joinGuard++
            val info = holidayMap[joiningCandidate] ?: DayHolidayInfo()
            val skipSun = joiningCandidate.isSunday && if (request.leaveType == LeaveType.EL) {
                config.excludeSundayAfterEl
            } else {
                config.joinSkipSunday
            }
            val skipGh = info.hasGh &&
                ((joiningCandidate.dayOfWeek == Weekday.MONDAY && config.joinSkipMondayGh) || config.joinSkipAnyGh)

            when {
                skipSun -> {
                    ledger.add(
                        LedgerRow(
                            date = joiningCandidate,
                            dayShort = joiningCandidate.dayOfWeek.shortLabel,
                            holidayTypeLabel = info.badgeLabel,
                            holidayNames = info.combinedNames,
                            status = if (request.leaveType == LeaveType.EL) "Sunday After EL (Excluded)" else "Sunday (Suffix Excluded)",
                            leaveDeduction = 0,
                            runningBalance = 0,
                            category = LedgerDayCategory.SUFFIX_SKIP
                        )
                    )
                    explanations.add("Sunday immediately after leave (${joiningCandidate.toDisplayString()}) excluded; joining shifted to next day.")
                    joiningCandidate = joiningCandidate.plusDays(1)
                }

                skipGh -> {
                    ledger.add(
                        LedgerRow(
                            date = joiningCandidate,
                            dayShort = joiningCandidate.dayOfWeek.shortLabel,
                            holidayTypeLabel = info.badgeLabel,
                            holidayNames = info.combinedNames,
                            status = "GH (Joining Deferred)",
                            leaveDeduction = 0,
                            runningBalance = 0,
                            category = LedgerDayCategory.SUFFIX_SKIP
                        )
                    )
                    explanations.add(
                        "Joining date ${joiningCandidate.toDisplayString()} (${joiningCandidate.dayOfWeek.fullName}) is GH (${info.ghNames.joinToString()}); joining deferred to next day."
                    )
                    joiningCandidate = joiningCandidate.plusDays(1)
                }

                else -> break
            }
        }

        val joiningInfo = holidayMap[joiningCandidate] ?: DayHolidayInfo()
        ledger.add(
            LedgerRow(
                date = joiningCandidate,
                dayShort = joiningCandidate.dayOfWeek.shortLabel,
                holidayTypeLabel = joiningInfo.badgeLabel,
                holidayNames = joiningInfo.combinedNames,
                status = "Joining (Morning)",
                leaveDeduction = 0,
                runningBalance = 0,
                category = LedgerDayCategory.JOINING
            )
        )
        explanations.add("Final joining date: ${joiningCandidate.toDisplayString()} (${joiningCandidate.dayOfWeek.fullName}) morning.")

        val totalCalendarDays = (effectiveStart.daysUntil(leaveEnd) + 1L).toInt().coerceAtLeast(1)
        val endYearRhRemaining = rhRemainingForYear(leaveEnd.year)

        if (request.leaveType == LeaveType.CL) {
            explanations.add(
                "CL summary: $actualDeducted deducted, $sundayCount Sunday(s), $ghCount GH day(s), $totalRhUsedInCalculation RH used, $endYearRhRemaining RH remaining for ${leaveEnd.year}."
            )
        } else {
            val counted = buildList {
                if (config.elSundayCounts) add("Sundays")
                if (config.elGhCounts) add("GH")
                if (config.elRhCounts) add("RH")
            }
            val excluded = buildList {
                if (!config.elSundayCounts) add("Sundays")
                if (!config.elGhCounts) add("GH")
                if (!config.elRhCounts) add("RH")
            }
            val ruleSummary = buildString {
                if (counted.isNotEmpty()) append("${counted.joinToString(", ")} inside EL count as EL")
                if (excluded.isNotEmpty()) {
                    if (isNotEmpty()) append("; ")
                    append("${excluded.joinToString(", ")} excluded")
                }
            }.ifBlank { "Standard day deduction applied" }
            explanations.add(
                "EL summary: $ruleSummary ($actualDeducted deducted). EL does not automatically consume RH quota ($endYearRhRemaining RH remaining for ${leaveEnd.year})."
            )
        }

        return LeaveCalculationResult(
            departureDate = departure,
            effectiveStartDate = effectiveStart,
            leaveEndDate = leaveEnd,
            joiningDate = joiningCandidate,
            leaveType = request.leaveType,
            mode = request.mode,
            requestedDays = request.requestedDays,
            actualDeductedDays = actualDeducted,
            totalCalendarDays = totalCalendarDays,
            sundayCount = sundayCount,
            ghCount = ghCount,
            rhUsed = totalRhUsedInCalculation,
            rhRemaining = endYearRhRemaining,
            previouslyUsedRh = request.previouslyUsedRh,
            rhQuota = config.rhAnnualQuota,
            crossedYearBoundary = crossedYearBoundary,
            explanations = explanations,
            ledger = ledger,
            availableRhInWindow = availableRhInWindow.sortedBy { it.date }
        )
    }

    private fun evaluateClDay(
        date: LeaveDate,
        info: DayHolidayInfo,
        config: LeaveRulesConfig,
        request: LeaveCalculationRequest,
        rhRemaining: Int,
        currentBalance: Int,
        onConsumeRh: () -> Unit
    ): LedgerRow {
        return when {
            date.isSunday && config.clSundayNotDeducted -> LedgerRow(
                date = date,
                dayShort = date.dayOfWeek.shortLabel,
                holidayTypeLabel = info.badgeLabel,
                holidayNames = info.combinedNames,
                status = "Sunday (Not Deducted)",
                leaveDeduction = 0,
                runningBalance = currentBalance,
                category = LedgerDayCategory.SUNDAY_EXCLUDED
            )

            info.hasGh && config.clGhNotDeducted -> LedgerRow(
                date = date,
                dayShort = date.dayOfWeek.shortLabel,
                holidayTypeLabel = info.badgeLabel,
                holidayNames = info.combinedNames,
                status = if (info.hasOverlap) "GH+RH (GH Excluded)" else "GH (Not Deducted)",
                leaveDeduction = 0,
                runningBalance = currentBalance,
                category = LedgerDayCategory.GH_EXCLUDED
            )

            info.hasRh -> {
                val useRh = when (request.mode) {
                    CalculationMode.AUTO -> config.clAutoUseRh && rhRemaining > 0
                    CalculationMode.MANUAL -> request.manualSelectedRhDates.contains(date) && rhRemaining > 0
                }
                if (useRh) {
                    onConsumeRh()
                    LedgerRow(
                        date = date,
                        dayShort = date.dayOfWeek.shortLabel,
                        holidayTypeLabel = info.badgeLabel,
                        holidayNames = info.combinedNames,
                        status = if (request.mode == CalculationMode.MANUAL) "RH Used (Selected)" else "RH Used (Auto)",
                        leaveDeduction = 0,
                        runningBalance = currentBalance,
                        category = LedgerDayCategory.RH_USED
                    )
                } else {
                    val reason = if (rhRemaining <= 0) "CL (RH Quota Exhausted)" else "CL (RH Skipped)"
                    LedgerRow(
                        date = date,
                        dayShort = date.dayOfWeek.shortLabel,
                        holidayTypeLabel = info.badgeLabel,
                        holidayNames = info.combinedNames,
                        status = reason,
                        leaveDeduction = 1,
                        runningBalance = currentBalance - 1,
                        category = LedgerDayCategory.LEAVE_DEDUCTED
                    )
                }
            }

            else -> LedgerRow(
                date = date,
                dayShort = date.dayOfWeek.shortLabel,
                holidayTypeLabel = "—",
                holidayNames = "",
                status = "CL Deducted",
                leaveDeduction = 1,
                runningBalance = currentBalance - 1,
                category = LedgerDayCategory.LEAVE_DEDUCTED
            )
        }
    }

    private fun evaluateElDay(
        date: LeaveDate,
        info: DayHolidayInfo,
        config: LeaveRulesConfig,
        currentBalance: Int
    ): LedgerRow {
        return when {
            date.isSunday && !config.elSundayCounts -> LedgerRow(
                date = date,
                dayShort = date.dayOfWeek.shortLabel,
                holidayTypeLabel = info.badgeLabel,
                holidayNames = info.combinedNames,
                status = "Sunday (Excluded)",
                leaveDeduction = 0,
                runningBalance = currentBalance,
                category = LedgerDayCategory.SUNDAY_EXCLUDED
            )

            info.hasGh && !config.elGhCounts -> LedgerRow(
                date = date,
                dayShort = date.dayOfWeek.shortLabel,
                holidayTypeLabel = info.badgeLabel,
                holidayNames = info.combinedNames,
                status = "GH (Excluded)",
                leaveDeduction = 0,
                runningBalance = currentBalance,
                category = LedgerDayCategory.GH_EXCLUDED
            )

            info.hasRh && !config.elRhCounts -> LedgerRow(
                date = date,
                dayShort = date.dayOfWeek.shortLabel,
                holidayTypeLabel = info.badgeLabel,
                holidayNames = info.combinedNames,
                status = "RH (Excluded)",
                leaveDeduction = 0,
                runningBalance = currentBalance,
                category = LedgerDayCategory.RH_USED
            )

            else -> {
                val statusLabel = when {
                    date.isSunday && info.hasGh -> "EL (Sun + GH)"
                    date.isSunday && info.hasRh -> "EL (Sun + RH)"
                    info.hasOverlap -> "EL (GH + RH)"
                    date.isSunday -> "EL (Sunday)"
                    info.hasGh -> "EL (GH)"
                    info.hasRh -> "EL (RH)"
                    else -> "EL Deducted"
                }
                LedgerRow(
                    date = date,
                    dayShort = date.dayOfWeek.shortLabel,
                    holidayTypeLabel = info.badgeLabel,
                    holidayNames = info.combinedNames,
                    status = statusLabel,
                    leaveDeduction = 1,
                    runningBalance = currentBalance - 1,
                    category = LedgerDayCategory.LEAVE_DEDUCTED
                )
            }
        }
    }
}
