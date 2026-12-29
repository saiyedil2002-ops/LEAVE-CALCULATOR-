package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.domain.HolidayItem
import com.example.domain.LeaveRulesConfig
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "holidays")
data class HolidayEntity(
    @PrimaryKey val id: String,
    val name: String,
    val date: String,
    val type: String,
    val year: Int,
    val notes: String
) {
    fun toDomain(): HolidayItem = HolidayItem(
        id = id,
        name = name,
        date = date,
        type = type,
        year = year,
        notes = notes
    )

    companion object {
        fun fromDomain(item: HolidayItem): HolidayEntity = HolidayEntity(
            id = item.id,
            name = item.name,
            date = item.date,
            type = item.type,
            year = item.year,
            notes = item.notes
        )
    }
}

@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val id: String = "global",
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
    val welcomeMessage: String,
    val officialNote: String
) {
    fun toDomain(): LeaveRulesConfig = LeaveRulesConfig(
        rhAnnualQuota = rhAnnualQuota,
        saturdayDepartureStartsMonday = saturdayDepartureStartsMonday,
        defaultStartOffsetDays = defaultStartOffsetDays,
        skipSundayOnClStart = skipSundayOnClStart,
        skipGhOnClStart = skipGhOnClStart,
        skipRhOnClStart = skipRhOnClStart,
        clSundayNotDeducted = clSundayNotDeducted,
        clGhNotDeducted = clGhNotDeducted,
        clAutoUseRh = clAutoUseRh,
        elSundayCounts = elSundayCounts,
        excludeSundayBeforeEl = excludeSundayBeforeEl,
        excludeSundayAfterEl = excludeSundayAfterEl,
        elGhCounts = elGhCounts,
        elRhCounts = elRhCounts,
        saturdayEndJoinsMonday = saturdayEndJoinsMonday,
        joinSkipSunday = joinSkipSunday,
        joinSkipMondayGh = joinSkipMondayGh,
        joinSkipAnyGh = joinSkipAnyGh,
        welcomeMessage = welcomeMessage,
        officialNote = officialNote
    )

    companion object {
        fun fromDomain(cfg: LeaveRulesConfig): SettingsEntity = SettingsEntity(
            id = "global",
            rhAnnualQuota = cfg.rhAnnualQuota,
            saturdayDepartureStartsMonday = cfg.saturdayDepartureStartsMonday,
            defaultStartOffsetDays = cfg.defaultStartOffsetDays,
            skipSundayOnClStart = cfg.skipSundayOnClStart,
            skipGhOnClStart = cfg.skipGhOnClStart,
            skipRhOnClStart = cfg.skipRhOnClStart,
            clSundayNotDeducted = cfg.clSundayNotDeducted,
            clGhNotDeducted = cfg.clGhNotDeducted,
            clAutoUseRh = cfg.clAutoUseRh,
            elSundayCounts = cfg.elSundayCounts,
            excludeSundayBeforeEl = cfg.excludeSundayBeforeEl,
            excludeSundayAfterEl = cfg.excludeSundayAfterEl,
            elGhCounts = cfg.elGhCounts,
            elRhCounts = cfg.elRhCounts,
            saturdayEndJoinsMonday = cfg.saturdayEndJoinsMonday,
            joinSkipSunday = cfg.joinSkipSunday,
            joinSkipMondayGh = cfg.joinSkipMondayGh,
            joinSkipAnyGh = cfg.joinSkipAnyGh,
            welcomeMessage = cfg.welcomeMessage,
            officialNote = cfg.officialNote
        )
    }
}

@Dao
interface HolidayDao {
    @Query("SELECT * FROM holidays ORDER BY date ASC, type ASC, name ASC")
    fun observeAll(): Flow<List<HolidayEntity>>

    @Query("SELECT COUNT(*) FROM holidays")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<HolidayEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: HolidayEntity)

    @Query("DELETE FROM holidays WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM holidays")
    suspend fun clearAll()
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM settings WHERE id = 'global' LIMIT 1")
    fun observeSettings(): Flow<SettingsEntity?>

    @Query("SELECT COUNT(*) FROM settings")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: SettingsEntity)
}

@Database(entities = [HolidayEntity::class, SettingsEntity::class], version = 1, exportSchema = false)
abstract class BsfDatabase : RoomDatabase() {
    abstract fun holidayDao(): HolidayDao
    abstract fun settingsDao(): SettingsDao

    companion object {
        @Volatile
        private var instance: BsfDatabase? = null

        fun getInstance(context: Context): BsfDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    BsfDatabase::class.java,
                    "bsf_leave_cache.db"
                ).build().also { instance = it }
            }
        }
    }
}
