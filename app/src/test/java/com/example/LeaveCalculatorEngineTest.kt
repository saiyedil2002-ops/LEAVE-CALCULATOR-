package com.example

import com.example.domain.CalcOperator
import com.example.domain.CalculationMode
import com.example.domain.HolidayItem
import com.example.domain.LeaveCalculationRequest
import com.example.domain.LeaveCalculatorEngine
import com.example.domain.LeaveDate
import com.example.domain.LeaveRulesConfig
import com.example.domain.LeaveType
import com.example.domain.SeedHolidays2027
import com.example.domain.StandardCalcState
import com.example.domain.StandardCalculatorEngine
import com.example.domain.Weekday
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LeaveCalculatorEngineTest {

    private val config = LeaveRulesConfig()
    private val holidays = SeedHolidays2027.defaultHolidays

    @Test
    fun clSaturdayDepartureStartsMondayAndSkipsSunGhUsesRh() {
        // 2027-03-20 is Saturday -> effective start moves to Monday 2027-03-22
        // 2027-03-22 Mon is RH (Holika Dahan) -> consumed as prefix RH (0 CL deducted, 1 RH left)
        // 2027-03-23 Tue is GH (Holi) -> skipped as prefix GH
        // 2027-03-24 Wed is effective start (1 CL)
        // 2027-03-25 Thu (2 CL)
        // 2027-03-26 Fri is GH (Good Friday) -> excluded
        // 2027-03-27 Sat (3 CL) -> ends Sat, Sun excluded -> joins Mon 2027-03-29
        val res = LeaveCalculatorEngine.calculate(
            request = LeaveCalculationRequest(
                leaveType = LeaveType.CL,
                requestedDays = 3,
                departureDate = LeaveDate(2027, 3, 20),
                previouslyUsedRh = 0,
                mode = CalculationMode.AUTO
            ),
            holidays = holidays,
            config = config
        )

        assertEquals(LeaveDate(2027, 3, 24), res.effectiveStartDate)
        assertEquals(LeaveDate(2027, 3, 27), res.leaveEndDate)
        assertEquals(LeaveDate(2027, 3, 29), res.joiningDate)
        assertEquals(3, res.actualDeductedDays)
        assertEquals(1, res.rhUsed)
        assertEquals(1, res.rhRemaining)
    }

    @Test
    fun clExhaustedRhQuotaDeductsThirdRhAsCl() {
        // Oct 6, 7, 8 2027 are three consecutive RH dates (Dussehra Saptami/Mahashtami/Mahanavmi)
        // Previously used RH = 1 -> only 1 RH remains!
        // Start Tue Oct 5 (1 CL), Oct 6 (RH used -> 0 left), Oct 7 (CL - exhausted), Oct 8 (CL - exhausted)
        val res = LeaveCalculatorEngine.calculate(
            request = LeaveCalculationRequest(
                leaveType = LeaveType.CL,
                requestedDays = 3,
                departureDate = LeaveDate(2027, 10, 4),
                previouslyUsedRh = 1,
                mode = CalculationMode.AUTO
            ),
            holidays = holidays,
            config = config
        )
        assertEquals(LeaveDate(2027, 10, 5), res.effectiveStartDate)
        assertEquals(LeaveDate(2027, 10, 8), res.leaveEndDate)
        assertEquals(1, res.rhUsed)
        assertEquals(0, res.rhRemaining)
        assertEquals(3, res.actualDeductedDays)
    }

    @Test
    fun elCountsSundaysGhRhInsideButExcludesBeforeAfterSundays() {
        // Departure Sat 2027-08-14 -> Sun Aug 15 excluded before EL starts!
        // EL starts Mon Aug 16 for 7 days -> Aug 16..Aug 22 (includes Sun Aug 22 counted as EL)
        // Ends Sun Aug 22 -> joins Mon Aug 23 (does not consume RH quota)
        val res = LeaveCalculatorEngine.calculate(
            request = LeaveCalculationRequest(
                leaveType = LeaveType.EL,
                requestedDays = 7,
                departureDate = LeaveDate(2027, 8, 14),
                previouslyUsedRh = 0,
                mode = CalculationMode.AUTO
            ),
            holidays = holidays,
            config = config
        )
        assertEquals(LeaveDate(2027, 8, 16), res.effectiveStartDate)
        assertEquals(LeaveDate(2027, 8, 22), res.leaveEndDate)
        assertEquals(LeaveDate(2027, 8, 23), res.joiningDate)
        assertEquals(7, res.actualDeductedDays)
        assertEquals(0, res.rhUsed)
        assertEquals(2, res.rhRemaining)
    }

    @Test
    fun joiningMovesToTuesdayWhenMondayIsGh() {
        // 2027-04-19 Monday is GH (Mahavir Jayanti)
        // Depart Fri Apr 16, 1 day CL -> Sat Apr 17 -> Sun excluded -> Mon Apr 19 GH deferred -> Tue Apr 20 joining!
        val res = LeaveCalculatorEngine.calculate(
            request = LeaveCalculationRequest(
                leaveType = LeaveType.CL,
                requestedDays = 1,
                departureDate = LeaveDate(2027, 4, 16),
                previouslyUsedRh = 0,
                mode = CalculationMode.AUTO
            ),
            holidays = holidays,
            config = config
        )
        assertEquals(LeaveDate(2027, 4, 17), res.leaveEndDate)
        assertEquals(LeaveDate(2027, 4, 20), res.joiningDate)
        assertEquals(Weekday.TUESDAY, res.joiningDate.dayOfWeek)
    }

    @Test
    fun leapYearAndGhRhOverlapHandledProperly() {
        assertTrue(LeaveDate.isLeapYear(2028))
        assertFalse(LeaveDate.isLeapYear(2027))
        assertEquals(29, LeaveDate.daysInMonth(2028, 2))
        val index = LeaveCalculatorEngine.buildHolidayIndex(holidays)
        val overlapApril = index[LeaveDate(2027, 4, 15)]!!
        assertTrue(overlapApril.hasOverlap)
        assertEquals("GH + RH", overlapApril.badgeLabel)

        val overlapAug = index[LeaveDate(2027, 8, 15)]!!
        assertTrue(overlapAug.hasOverlap)
        assertEquals(2, overlapAug.ghNames.size)
        assertEquals(1, overlapAug.rhNames.size)
    }

    @Test
    fun yearBoundaryResetsRhQuota() {
        val customHolidays = listOf(
            HolidayItem(id = "rh1", name = "Year End RH", date = "2027-12-31", type = "RH", year = 2027),
            HolidayItem(id = "rh2", name = "New Year RH", date = "2028-01-01", type = "RH", year = 2028)
        )
        val res = LeaveCalculatorEngine.calculate(
            request = LeaveCalculationRequest(
                leaveType = LeaveType.CL,
                requestedDays = 3,
                departureDate = LeaveDate(2027, 12, 29),
                previouslyUsedRh = 2, // 2027 exhausted!
                mode = CalculationMode.AUTO
            ),
            holidays = customHolidays,
            config = config
        )
        assertTrue(res.crossedYearBoundary)
        // Dec 30 = CL1, Dec 31 = CL2 (2027 quota exhausted), Jan 1 2028 = RH used (1 left), Jan 2 = Sun, Jan 3 = CL3
        assertEquals(1, res.rhUsed)
        assertEquals(1, res.rhRemaining)
        assertEquals(LeaveDate(2028, 1, 3), res.leaveEndDate)
    }

    @Test
    fun clWithAutoUseRhDisabledDeductsRhAsCl() {
        // 2027-10-06 Wed is RH; with clAutoUseRh=false it should count as CL and not consume quota
        val res = LeaveCalculatorEngine.calculate(
            request = LeaveCalculationRequest(
                leaveType = LeaveType.CL,
                requestedDays = 2,
                departureDate = LeaveDate(2027, 10, 4),
                previouslyUsedRh = 0,
                mode = CalculationMode.AUTO
            ),
            holidays = holidays,
            config = config.copy(clAutoUseRh = false)
        )
        assertEquals(LeaveDate(2027, 10, 5), res.effectiveStartDate)
        assertEquals(LeaveDate(2027, 10, 6), res.leaveEndDate)
        assertEquals(0, res.rhUsed)
        assertEquals(2, res.rhRemaining)
        assertEquals(2, res.actualDeductedDays)
    }

    @Test
    fun clManualModeAppliesOnlySelectedRhDatesAndManualStart() {
        // Oct 6, 7, 8 2027 are RH dates; select only Oct 7 manually and force start Oct 6
        val res = LeaveCalculatorEngine.calculate(
            request = LeaveCalculationRequest(
                leaveType = LeaveType.CL,
                requestedDays = 2,
                departureDate = LeaveDate(2027, 10, 5),
                previouslyUsedRh = 0,
                mode = CalculationMode.MANUAL,
                manualEffectiveStartDate = LeaveDate(2027, 10, 6),
                manualSelectedRhDates = setOf(LeaveDate(2027, 10, 7))
            ),
            holidays = holidays,
            config = config
        )
        assertEquals(LeaveDate(2027, 10, 6), res.effectiveStartDate)
        // Oct 6 = CL (1), Oct 7 = RH (0), Oct 8 = CL (2)
        assertEquals(LeaveDate(2027, 10, 8), res.leaveEndDate)
        assertEquals(1, res.rhUsed)
        assertEquals(1, res.rhRemaining)
        assertEquals(2, res.actualDeductedDays)
        assertEquals(3, res.availableRhInWindow.size)
    }

    @Test
    fun clOverlapGhRhExcludedByGhAndNotOfferedForManualRh() {
        // 2027-04-15 Thu is both GH and RH
        val res = LeaveCalculatorEngine.calculate(
            request = LeaveCalculationRequest(
                leaveType = LeaveType.CL,
                requestedDays = 2,
                departureDate = LeaveDate(2027, 4, 13),
                previouslyUsedRh = 0,
                mode = CalculationMode.MANUAL,
                manualEffectiveStartDate = LeaveDate(2027, 4, 14),
                manualSelectedRhDates = setOf(LeaveDate(2027, 4, 15))
            ),
            holidays = holidays,
            config = config
        )
        // Apr 14 = CL (1), Apr 15 = GH+RH excluded by GH (0 CL, 0 RH consumed), Apr 16 = CL (2)
        assertEquals(LeaveDate(2027, 4, 16), res.leaveEndDate)
        assertEquals(0, res.rhUsed)
        assertEquals(2, res.rhRemaining)
        assertEquals(1, res.ghCount)
        assertTrue(res.availableRhInWindow.none { it.parsedDate == LeaveDate(2027, 4, 15) })
    }

    @Test
    fun elOverlapAndRuleTogglesWorkAccurately() {
        // Depart Tue Apr 13, start Wed Apr 14 for 3 days: Apr 14 (1), Apr 15 GH+RH (2), Apr 16 (3)
        val defaultEl = LeaveCalculatorEngine.calculate(
            request = LeaveCalculationRequest(
                leaveType = LeaveType.EL,
                requestedDays = 3,
                departureDate = LeaveDate(2027, 4, 13),
                previouslyUsedRh = 0,
                mode = CalculationMode.AUTO
            ),
            holidays = holidays,
            config = config
        )
        assertEquals(LeaveDate(2027, 4, 16), defaultEl.leaveEndDate)
        assertEquals(3, defaultEl.actualDeductedDays)
        assertEquals(0, defaultEl.rhUsed)

        // When elGhCounts = false, Apr 15 is excluded
        val ghExcludedEl = LeaveCalculatorEngine.calculate(
            request = LeaveCalculationRequest(
                leaveType = LeaveType.EL,
                requestedDays = 3,
                departureDate = LeaveDate(2027, 4, 13),
                previouslyUsedRh = 0,
                mode = CalculationMode.AUTO
            ),
            holidays = holidays,
            config = config.copy(elGhCounts = false)
        )
        assertEquals(LeaveDate(2027, 4, 17), ghExcludedEl.leaveEndDate)
        assertTrue(ghExcludedEl.explanations.last().contains("GH excluded"))

        // When excludeSundayAfterEl = false and saturdayEndJoinsMonday = false, joining is Sunday Apr 18
        val sunJoinEl = LeaveCalculatorEngine.calculate(
            request = LeaveCalculationRequest(
                leaveType = LeaveType.EL,
                requestedDays = 4,
                departureDate = LeaveDate(2027, 4, 13),
                previouslyUsedRh = 0,
                mode = CalculationMode.AUTO
            ),
            holidays = holidays,
            config = config.copy(excludeSundayAfterEl = false, saturdayEndJoinsMonday = false)
        )
        assertEquals(LeaveDate(2027, 4, 17), sunJoinEl.leaveEndDate)
        assertEquals(LeaveDate(2027, 4, 18), sunJoinEl.joiningDate)
    }

    @Test
    fun joiningSkipsConsecutiveGhWhenJoinSkipAnyGhEnabled() {
        val custom = listOf(
            HolidayItem(id = "g1", name = "Mon GH", date = "2027-05-10", type = "GH", year = 2027),
            HolidayItem(id = "g2", name = "Tue GH", date = "2027-05-11", type = "GH", year = 2027)
        )
        val res = LeaveCalculatorEngine.calculate(
            request = LeaveCalculationRequest(
                leaveType = LeaveType.CL,
                requestedDays = 1,
                departureDate = LeaveDate(2027, 5, 7),
                previouslyUsedRh = 0,
                mode = CalculationMode.AUTO
            ),
            holidays = custom,
            config = config.copy(joinSkipAnyGh = true)
        )
        assertEquals(LeaveDate(2027, 5, 8), res.leaveEndDate)
        assertEquals(LeaveDate(2027, 5, 12), res.joiningDate)
    }

    @Test
    fun leapYearDateArithmeticCrossesFeb29() {
        val d = LeaveDate(2028, 2, 28)
        assertEquals(LeaveDate(2028, 2, 29), d.plusDays(1))
        assertEquals(LeaveDate(2028, 3, 1), d.plusDays(2))
        assertEquals(Weekday.TUESDAY, d.plusDays(1).dayOfWeek)
    }

    @Test(expected = IllegalArgumentException::class)
    fun previouslyUsedRhAboveQuotaThrows() {
        LeaveCalculatorEngine.calculate(
            request = LeaveCalculationRequest(
                leaveType = LeaveType.CL,
                requestedDays = 2,
                departureDate = LeaveDate(2027, 3, 1),
                previouslyUsedRh = 3,
                mode = CalculationMode.AUTO
            ),
            holidays = holidays,
            config = config.copy(rhAnnualQuota = 2)
        )
    }

    @Test
    fun standardCalculatorOperationsWork() {
        // Basic multiplication
        var s = StandardCalcState()
        s = StandardCalculatorEngine.inputDigit(s, "1")
        s = StandardCalculatorEngine.inputDigit(s, "2")
        s = StandardCalculatorEngine.inputOperator(s, CalcOperator.MULTIPLY)
        s = StandardCalculatorEngine.inputDigit(s, "5")
        s = StandardCalculatorEngine.evaluate(s)
        assertEquals("60", s.display)

        // Division by zero triggers error and recovers on next digit
        s = StandardCalculatorEngine.inputOperator(s, CalcOperator.DIVIDE)
        s = StandardCalculatorEngine.inputDigit(s, "0")
        s = StandardCalculatorEngine.evaluate(s)
        assertTrue(s.isError)
        s = StandardCalculatorEngine.inputDigit(s, "9")
        assertFalse(s.isError)
        assertEquals("9", s.display)

        // Exact decimal addition (0.1 + 0.2 = 0.3)
        s = StandardCalculatorEngine.clear()
        s = StandardCalculatorEngine.inputDigit(s, "0")
        s = StandardCalculatorEngine.inputDecimal(s)
        s = StandardCalculatorEngine.inputDigit(s, "1")
        s = StandardCalculatorEngine.inputOperator(s, CalcOperator.ADD)
        s = StandardCalculatorEngine.inputDigit(s, "0")
        s = StandardCalculatorEngine.inputDecimal(s)
        s = StandardCalculatorEngine.inputDigit(s, "2")
        s = StandardCalculatorEngine.evaluate(s)
        assertEquals("0.3", s.display)

        // Percentage with addition (200 + 10% = 220)
        s = StandardCalculatorEngine.clear()
        "200".forEach { s = StandardCalculatorEngine.inputDigit(s, it.toString()) }
        s = StandardCalculatorEngine.inputOperator(s, CalcOperator.ADD)
        "10".forEach { s = StandardCalculatorEngine.inputDigit(s, it.toString()) }
        s = StandardCalculatorEngine.applyPercent(s)
        assertEquals("20", s.display)
        s = StandardCalculatorEngine.evaluate(s)
        assertEquals("220", s.display)

        // Backspace & sign toggle
        s = StandardCalculatorEngine.clear()
        "45".forEach { s = StandardCalculatorEngine.inputDigit(s, it.toString()) }
        s = StandardCalculatorEngine.toggleSign(s)
        assertEquals("-45", s.display)
        s = StandardCalculatorEngine.deleteLast(s)
        assertEquals("-4", s.display)
        s = StandardCalculatorEngine.deleteLast(s)
        assertEquals("0", s.display)

        // Large multiplication uses scientific notation instead of silent digit truncation
        s = StandardCalculatorEngine.clear()
        "999999999999".forEach { s = StandardCalculatorEngine.inputDigit(s, it.toString()) }
        s = StandardCalculatorEngine.inputOperator(s, CalcOperator.MULTIPLY)
        "999999999999".forEach { s = StandardCalculatorEngine.inputDigit(s, it.toString()) }
        s = StandardCalculatorEngine.evaluate(s)
        assertTrue("Expected scientific notation for huge result, got ${s.display}", s.display.contains("E"))
    }
}
