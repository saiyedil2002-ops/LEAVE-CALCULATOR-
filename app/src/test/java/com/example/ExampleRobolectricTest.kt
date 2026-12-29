package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.BsfDatabase
import com.example.data.local.SettingsEntity
import com.example.data.remote.BsfRepository
import com.example.domain.CalculationMode
import com.example.domain.HolidayItem
import com.example.domain.LeaveCalculationRequest
import com.example.domain.LeaveCalculatorEngine
import com.example.domain.LeaveDate
import com.example.domain.LeaveRulesConfig
import com.example.domain.LeaveType
import com.example.domain.SeedHolidays2027
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app branding and strings contain no battalion or unit info`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        val fullTitle = context.getString(R.string.app_full_title)
        val credit = context.getString(R.string.app_credit)
        val freeBadge = context.getString(R.string.free_access_badge)

        assertEquals("BSF Leave Calc", appName)
        assertEquals("BSF LEAVE CALCULATOR APP", fullTitle)
        assertEquals("Created by CT/GD SAIYEDIL MOLLA", credit)
        assertTrue(freeBadge.contains("FREE", ignoreCase = true))
        assertFalse(fullTitle.contains("battalion", ignoreCase = true))
        assertFalse(context.getString(R.string.app_welcome).contains("battalion", ignoreCase = true))
        assertFalse(context.getString(R.string.app_welcome).contains("bn", ignoreCase = true))
    }

    @Test
    fun `backup json export and parse round trip works and validates dates`() {
        val customSettings = LeaveRulesConfig(
            rhAnnualQuota = 3,
            clAutoUseRh = false,
            elGhCounts = false,
            joinSkipAnyGh = true,
            welcomeMessage = "Custom Welcome",
            officialNote = "Custom Note"
        )
        val sampleHolidays = listOf(
            HolidayItem(id = "h1", name = "Test GH", date = "2027-01-26", type = "GH", year = 2027, notes = "National"),
            HolidayItem(id = "h2", name = "Test RH", date = "2027-03-22", type = "RH", year = 2027, notes = "")
        )
        val json = BsfRepository.exportBackupJson(sampleHolidays, customSettings)
        val parsed = BsfRepository.parseBackupJson(json)

        assertEquals(2, parsed.holidays.size)
        assertEquals("Test GH", parsed.holidays[0].name)
        assertEquals(3, parsed.settings.rhAnnualQuota)
        assertFalse(parsed.settings.clAutoUseRh)
        assertFalse(parsed.settings.elGhCounts)
        assertTrue(parsed.settings.joinSkipAnyGh)
        assertEquals("Custom Welcome", parsed.settings.welcomeMessage)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `backup json rejects invalid holiday date`() {
        val badJson = """
            {
              "version": 1,
              "holidays": [
                {"id": "bad", "name": "Bad Date", "date": "2027-02-30", "type": "GH", "year": 2027}
              ]
            }
        """.trimIndent()
        BsfRepository.parseBackupJson(badJson)
    }

    @Test
    fun `room settingsDao count prevents overwriting cached admin rules`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, BsfDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.settingsDao()
            assertEquals(0, dao.count())

            val custom = LeaveRulesConfig(rhAnnualQuota = 4, welcomeMessage = "Synced Rules")
            dao.upsert(SettingsEntity.fromDomain(custom))
            assertEquals(1, dao.count())

            // Simulate ensureLocalSeed guard
            if (dao.count() == 0) {
                dao.upsert(SettingsEntity.fromDomain(LeaveRulesConfig()))
            }
            val loaded = dao.observeSettings().first()?.toDomain()
            assertEquals(4, loaded?.rhAnnualQuota)
            assertEquals("Synced Rules", loaded?.welcomeMessage)
        } finally {
            db.close()
        }
    }

    @Test
    fun `pdf report assets and multi-page ledger data are valid`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val logo = android.graphics.BitmapFactory.decodeResource(context.resources, R.drawable.img_bsf_crest)
        assertTrue("Expected BSF crest bitmap to decode", logo != null && logo.width > 0 && logo.height > 0)
        logo?.recycle()

        val result = LeaveCalculatorEngine.calculate(
            request = LeaveCalculationRequest(
                leaveType = LeaveType.CL,
                requestedDays = 40,
                departureDate = LeaveDate(2027, 3, 19),
                previouslyUsedRh = 0,
                mode = CalculationMode.AUTO
            ),
            holidays = SeedHolidays2027.defaultHolidays,
            config = LeaveRulesConfig()
        )
        assertTrue("Expected multi-page ledger (> 40 entries)", result.ledger.size > 40)
        assertEquals(0, result.ledger.last().runningBalance)
        assertEquals(40, result.actualDeductedDays)
        assertTrue(result.explanations.isNotEmpty())
        assertEquals(17, SeedHolidays2027.defaultHolidays.count { it.type == "GH" })
        assertEquals(31, SeedHolidays2027.defaultHolidays.count { it.type == "RH" })
    }
}
