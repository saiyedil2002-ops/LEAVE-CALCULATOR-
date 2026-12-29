package com.example.data.remote

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.local.BsfDatabase
import com.example.data.local.HolidayEntity
import com.example.data.local.SettingsEntity
import com.example.domain.AdminBackupItem
import com.example.domain.HolidayItem
import com.example.domain.HolidayType
import com.example.domain.LeaveDate
import com.example.domain.LeaveRulesConfig
import com.example.domain.SeedHolidays2027
import com.example.domain.SyncState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

const val OWNER_ADMIN_EMAIL = "ussaiyedil1812@gmail.com"

data class BackupPayload(
    val holidays: List<HolidayItem>,
    val settings: LeaveRulesConfig
)

class BsfRepository(
    private val db: FirebaseFirestore,
    private val localDb: BsfDatabase,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        localDb = BsfDatabase.getInstance(context.applicationContext)
    )

    private val holidayDao = localDb.holidayDao()
    private val settingsDao = localDb.settingsDao()

    private val _syncState = MutableStateFlow<SyncState>(SyncState.Idle)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    val holidaysFlow: Flow<List<HolidayItem>> = holidayDao.observeAll()
        .map { entities -> entities.map { it.toDomain() } }

    val settingsFlow: Flow<LeaveRulesConfig> = settingsDao.observeSettings()
        .map { it?.toDomain() ?: LeaveRulesConfig() }

    /**
     * Ensures offline cache always has the official 2027 GH/RH list on first run.
     */
    suspend fun ensureLocalSeed() = withContext(Dispatchers.IO) {
        if (holidayDao.count() == 0) {
            holidayDao.upsertAll(SeedHolidays2027.defaultHolidays.map(HolidayEntity::fromDomain))
        }
        if (settingsDao.count() == 0) {
            settingsDao.upsert(SettingsEntity.fromDomain(LeaveRulesConfig()))
        }
    }

    /**
     * Public read-only realtime sync from Firestore into the local Room cache.
     * Works for all users without requiring login or registration.
     */
    fun observeCloudHolidaysSync(): Flow<Int> = db.collection("holidays")
        .snapshots()
        .map { snapshot ->
            val items = snapshot.documents.mapNotNull { doc ->
                val rawName = doc.getString("name") ?: return@mapNotNull null
                val rawDate = doc.getString("date") ?: return@mapNotNull null
                val rawType = doc.getString("type") ?: return@mapNotNull null
                val year = (doc.getLong("year") ?: LeaveDate.parseIso(rawDate)?.year?.toLong() ?: 2027L).toInt()
                val notes = doc.getString("notes") ?: ""
                HolidayItem(
                    id = doc.id,
                    name = rawName,
                    date = rawDate,
                    type = HolidayType.fromRaw(rawType).name,
                    year = year,
                    notes = notes
                )
            }
            if (items.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    holidayDao.clearAll()
                    holidayDao.upsertAll(items.map(HolidayEntity::fromDomain))
                }
                _syncState.value = SyncState.Synced("${items.size} holidays synced")
            } else {
                _syncState.value = SyncState.Offline("Using pre-seeded 2027 calendar")
            }
            items.size
        }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            handleFirestoreError(fsErr ?: error, OperationType.LIST, "holidays")
            _syncState.value = SyncState.Offline("Offline cache active")
            emit(0)
        }

    fun observeCloudSettingsSync(): Flow<LeaveRulesConfig?> = db.collection("settings")
        .document("global")
        .snapshots()
        .map { snapshot ->
            if (!snapshot.exists()) return@map null
            val config = snapshot.toObject(LeaveRulesConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return@map null
            withContext(Dispatchers.IO) {
                settingsDao.upsert(SettingsEntity.fromDomain(config))
            }
            config
        }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            handleFirestoreError(fsErr ?: error, OperationType.GET, "settings/global")
            emit(null)
        }

    suspend fun refreshFromCloud(): Result<String> {
        _syncState.value = SyncState.Syncing
        return try {
            val holidaySnap = db.collection("holidays").get().await()
            val remoteHolidays = holidaySnap.documents.mapNotNull { doc ->
                val rawName = doc.getString("name") ?: return@mapNotNull null
                val rawDate = doc.getString("date") ?: return@mapNotNull null
                val rawType = doc.getString("type") ?: return@mapNotNull null
                val year = (doc.getLong("year") ?: LeaveDate.parseIso(rawDate)?.year?.toLong() ?: 2027L).toInt()
                HolidayItem(
                    id = doc.id,
                    name = rawName,
                    date = rawDate,
                    type = HolidayType.fromRaw(rawType).name,
                    year = year,
                    notes = doc.getString("notes") ?: ""
                )
            }
            if (remoteHolidays.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    holidayDao.clearAll()
                    holidayDao.upsertAll(remoteHolidays.map(HolidayEntity::fromDomain))
                }
            }

            val settingsSnap = db.collection("settings").document("global").get().await()
            if (settingsSnap.exists()) {
                val cfg = settingsSnap.toObject(LeaveRulesConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (cfg != null) {
                    withContext(Dispatchers.IO) {
                        settingsDao.upsert(SettingsEntity.fromDomain(cfg))
                    }
                }
            }
            val msg = if (remoteHolidays.isNotEmpty()) {
                "Synced ${remoteHolidays.size} holidays from cloud"
            } else {
                "Cloud empty — showing 2027 default list"
            }
            _syncState.value = SyncState.Synced(msg)
            Result.success(msg)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "holidays")
            _syncState.value = SyncState.Offline("Offline cache active")
            Result.failure(e)
        }
    }

    // --- ADMIN AUTH CHECK ---
    fun isCurrentUserVerifiedAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        return user.isEmailVerified && user.email.equals(OWNER_ADMIN_EMAIL, ignoreCase = true)
    }

    private fun requireAdminEmail(): String {
        val user = auth.currentUser
            ?: throw IllegalStateException("Admin must sign in with Google first.")
        check(user.isEmailVerified && user.email.equals(OWNER_ADMIN_EMAIL, ignoreCase = true)) {
            "Signed-in account is not authorized as owner admin."
        }
        return user.email ?: OWNER_ADMIN_EMAIL
    }

    private fun sanitizeId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        return cleaned.ifBlank { "h_${UUID.randomUUID().toString().replace("-", "").take(12)}" }.take(100)
    }

    // --- ADMIN HOLIDAY CRUD ---
    suspend fun upsertHoliday(holiday: HolidayItem, isNew: Boolean): Result<HolidayItem> {
        val docId = sanitizeId(
            if (holiday.id.isBlank()) {
                "${holiday.type.lowercase()}_${holiday.date.replace("-", "_")}_${UUID.randomUUID().toString().take(6)}"
            } else {
                holiday.id
            }
        )
        val path = "holidays/$docId"
        return try {
            requireAdminEmail()
            val trimmedName = holiday.name.trim()
            require(trimmedName.length in 1..120) { "Holiday name must be 1–120 characters." }
            val parsed = LeaveDate.parseIso(holiday.date)
                ?: throw IllegalArgumentException("Date must be valid YYYY-MM-DD format.")
            val trimmedNotes = holiday.notes.trim().take(200)
            val validType = HolidayType.fromRaw(holiday.type).name

            val docRef = db.collection("holidays").document(docId)
            if (isNew) {
                val payload = mutableMapOf<String, Any>(
                    "name" to trimmedName,
                    "date" to parsed.toIsoString(),
                    "type" to validType,
                    "year" to parsed.year,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (trimmedNotes.isNotEmpty()) payload["notes"] = trimmedNotes
                docRef.set(payload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any>(
                    "name" to trimmedName,
                    "date" to parsed.toIsoString(),
                    "type" to validType,
                    "year" to parsed.year,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                updatePayload["notes"] = trimmedNotes
                docRef.update(updatePayload).await()
            }

            val saved = HolidayItem(
                id = docId,
                name = trimmedName,
                date = parsed.toIsoString(),
                type = validType,
                year = parsed.year,
                notes = trimmedNotes
            )
            withContext(Dispatchers.IO) {
                holidayDao.upsert(HolidayEntity.fromDomain(saved))
            }
            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNew) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteHoliday(holidayId: String): Result<Unit> {
        val path = "holidays/$holidayId"
        return try {
            requireAdminEmail()
            require(holidayId.isNotBlank()) { "Invalid holiday ID." }
            db.collection("holidays").document(holidayId).delete().await()
            withContext(Dispatchers.IO) {
                holidayDao.deleteById(holidayId)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun seed2027HolidaysToCloud(): Result<Int> {
        return try {
            requireAdminEmail()
            val seeds = SeedHolidays2027.defaultHolidays
            val batch = db.batch()
            for (h in seeds) {
                val ref = db.collection("holidays").document(h.id)
                val map = mutableMapOf<String, Any>(
                    "name" to h.name,
                    "date" to h.date,
                    "type" to h.type,
                    "year" to h.year,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (h.notes.isNotBlank()) map["notes"] = h.notes
                batch.set(ref, map)
            }
            batch.commit().await()
            withContext(Dispatchers.IO) {
                holidayDao.upsertAll(seeds.map(HolidayEntity::fromDomain))
            }
            Result.success(seeds.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "holidays")
            Result.failure(e)
        }
    }

    // --- ADMIN SETTINGS CRUD ---
    suspend fun saveSettings(config: LeaveRulesConfig): Result<Unit> {
        val path = "settings/global"
        return try {
            requireAdminEmail()
            require(config.rhAnnualQuota in 0..10) { "Annual RH quota must be between 0 and 10." }
            require(config.defaultStartOffsetDays in 0..2) { "Default offset must be 0, 1, or 2 days." }
            require(config.welcomeMessage.trim().length in 1..300) { "Welcome message must be 1–300 chars." }
            require(config.officialNote.trim().length <= 300) { "Official note must be 0–300 chars." }

            val docRef = db.collection("settings").document("global")
            val exists = docRef.get().await().exists()

            val payload = mutableMapOf<String, Any>(
                "rhAnnualQuota" to config.rhAnnualQuota,
                "saturdayDepartureStartsMonday" to config.saturdayDepartureStartsMonday,
                "defaultStartOffsetDays" to config.defaultStartOffsetDays,
                "skipSundayOnClStart" to config.skipSundayOnClStart,
                "skipGhOnClStart" to config.skipGhOnClStart,
                "skipRhOnClStart" to config.skipRhOnClStart,
                "clSundayNotDeducted" to config.clSundayNotDeducted,
                "clGhNotDeducted" to config.clGhNotDeducted,
                "clAutoUseRh" to config.clAutoUseRh,
                "elSundayCounts" to config.elSundayCounts,
                "excludeSundayBeforeEl" to config.excludeSundayBeforeEl,
                "excludeSundayAfterEl" to config.excludeSundayAfterEl,
                "elGhCounts" to config.elGhCounts,
                "elRhCounts" to config.elRhCounts,
                "saturdayEndJoinsMonday" to config.saturdayEndJoinsMonday,
                "joinSkipSunday" to config.joinSkipSunday,
                "joinSkipMondayGh" to config.joinSkipMondayGh,
                "joinSkipAnyGh" to config.joinSkipAnyGh,
                "welcomeMessage" to config.welcomeMessage.trim(),
                "officialNote" to config.officialNote.trim(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (exists) {
                docRef.update(payload).await()
            } else {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            }

            withContext(Dispatchers.IO) {
                settingsDao.upsert(SettingsEntity.fromDomain(config))
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- ADMIN CLOUD BACKUPS ---
    fun observeBackups(): Flow<List<AdminBackupItem>> = db.collection("admin_backups")
        .snapshots()
        .map { snapshot ->
            snapshot.toObjects(AdminBackupItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            handleFirestoreError(fsErr ?: error, OperationType.LIST, "admin_backups")
            throw error
        }

    suspend fun createCloudBackup(
        label: String,
        holidays: List<HolidayItem>,
        settings: LeaveRulesConfig
    ): Result<Unit> {
        val docId = sanitizeId("backup_${System.currentTimeMillis()}")
        val path = "admin_backups/$docId"
        return try {
            val email = requireAdminEmail()
            val trimmedLabel = label.trim().ifBlank { "Backup ${LeaveDate.today().toDisplayString()}" }.take(120)
            val json = exportBackupJson(holidays, settings)
            val payload = mapOf(
                "label" to trimmedLabel,
                "holidayCount" to holidays.size,
                "createdByEmail" to email,
                "payloadJson" to json,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("admin_backups").document(docId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBackup(backupId: String): Result<Unit> {
        val path = "admin_backups/$backupId"
        return try {
            requireAdminEmail()
            db.collection("admin_backups").document(backupId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun restoreFromBackupJson(jsonString: String): Result<Int> {
        return try {
            requireAdminEmail()
            val parsed = parseBackupJson(jsonString)
            // Push settings first
            saveSettings(parsed.settings).getOrThrow()
            // Sync holidays to Firestore in batches of 400
            val existingDocs = db.collection("holidays").get().await().documents
            val existingIds = existingDocs.map { it.id }.toSet()
            val newIds = parsed.holidays.map { sanitizeId(it.id) }.toSet()

            // Delete removed IDs
            val toDelete = existingIds - newIds
            for (chunk in toDelete.chunked(400)) {
                val delBatch = db.batch()
                chunk.forEach { delBatch.delete(db.collection("holidays").document(it)) }
                delBatch.commit().await()
            }

            // Upsert backup items
            for (chunk in parsed.holidays.chunked(400)) {
                val batch = db.batch()
                for (h in chunk) {
                    val docId = sanitizeId(h.id)
                    val ref = db.collection("holidays").document(docId)
                    val map = mutableMapOf<String, Any>(
                        "name" to h.name.trim().take(120),
                        "date" to h.date,
                        "type" to HolidayType.fromRaw(h.type).name,
                        "year" to h.year,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    val isExisting = existingIds.contains(docId)
                    if (!isExisting) {
                        map["createdAt"] = FieldValue.serverTimestamp()
                    }
                    val trimmedNotes = h.notes.trim().take(200)
                    if (isExisting) {
                        map["notes"] = trimmedNotes
                        batch.update(ref, map)
                    } else {
                        if (trimmedNotes.isNotEmpty()) map["notes"] = trimmedNotes
                        batch.set(ref, map)
                    }
                }
                batch.commit().await()
            }

            val sanitizedForCache = parsed.holidays.map { h ->
                h.copy(
                    id = sanitizeId(h.id),
                    name = h.name.trim().take(120),
                    type = HolidayType.fromRaw(h.type).name,
                    notes = h.notes.trim().take(200)
                )
            }
            withContext(Dispatchers.IO) {
                holidayDao.clearAll()
                holidayDao.upsertAll(sanitizedForCache.map(HolidayEntity::fromDomain))
            }
            Log.i("BsfRepository", "Restored ${parsed.holidays.size} holidays from backup")
            Result.success(parsed.holidays.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "holidays")
            Result.failure(e)
        }
    }

    companion object {
        fun exportBackupJson(holidays: List<HolidayItem>, settings: LeaveRulesConfig): String {
            val root = JSONObject()
            val arr = JSONArray()
            for (h in holidays) {
                arr.put(JSONObject().apply {
                    put("id", h.id)
                    put("name", h.name)
                    put("date", h.date)
                    put("type", h.type)
                    put("year", h.year)
                    put("notes", h.notes)
                })
            }
            val cfgObj = JSONObject().apply {
                put("rhAnnualQuota", settings.rhAnnualQuota)
                put("saturdayDepartureStartsMonday", settings.saturdayDepartureStartsMonday)
                put("defaultStartOffsetDays", settings.defaultStartOffsetDays)
                put("skipSundayOnClStart", settings.skipSundayOnClStart)
                put("skipGhOnClStart", settings.skipGhOnClStart)
                put("skipRhOnClStart", settings.skipRhOnClStart)
                put("clSundayNotDeducted", settings.clSundayNotDeducted)
                put("clGhNotDeducted", settings.clGhNotDeducted)
                put("clAutoUseRh", settings.clAutoUseRh)
                put("elSundayCounts", settings.elSundayCounts)
                put("excludeSundayBeforeEl", settings.excludeSundayBeforeEl)
                put("excludeSundayAfterEl", settings.excludeSundayAfterEl)
                put("elGhCounts", settings.elGhCounts)
                put("elRhCounts", settings.elRhCounts)
                put("saturdayEndJoinsMonday", settings.saturdayEndJoinsMonday)
                put("joinSkipSunday", settings.joinSkipSunday)
                put("joinSkipMondayGh", settings.joinSkipMondayGh)
                put("joinSkipAnyGh", settings.joinSkipAnyGh)
                put("welcomeMessage", settings.welcomeMessage)
                put("officialNote", settings.officialNote)
            }
            root.put("version", 1)
            root.put("exportedAt", LeaveDate.today().toIsoString())
            root.put("holidays", arr)
            root.put("settings", cfgObj)
            return root.toString(2)
        }

        fun parseBackupJson(raw: String): BackupPayload {
            val root = JSONObject(raw)
            val arr = root.getJSONArray("holidays")
            val holidays = mutableListOf<HolidayItem>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val rawDate = o.getString("date")
                val parsedDate = LeaveDate.parseIso(rawDate)
                    ?: throw IllegalArgumentException("Invalid holiday date '$rawDate' at index $i.")
                val trimmedName = o.getString("name").trim()
                require(trimmedName.isNotEmpty()) { "Holiday name cannot be empty at index $i." }
                val year = o.optInt("year", parsedDate.year)
                holidays.add(
                    HolidayItem(
                        id = o.optString("id").ifBlank { "imp_${i}_${parsedDate.toIsoString().replace("-", "_")}" },
                        name = trimmedName,
                        date = parsedDate.toIsoString(),
                        type = HolidayType.fromRaw(o.getString("type")).name,
                        year = year,
                        notes = o.optString("notes", "")
                    )
                )
            }
            val cfgObj = root.optJSONObject("settings")
            val settings = if (cfgObj != null) {
                LeaveRulesConfig(
                    rhAnnualQuota = cfgObj.optInt("rhAnnualQuota", 2),
                    saturdayDepartureStartsMonday = cfgObj.optBoolean("saturdayDepartureStartsMonday", true),
                    defaultStartOffsetDays = cfgObj.optInt("defaultStartOffsetDays", 1),
                    skipSundayOnClStart = cfgObj.optBoolean("skipSundayOnClStart", true),
                    skipGhOnClStart = cfgObj.optBoolean("skipGhOnClStart", true),
                    skipRhOnClStart = cfgObj.optBoolean("skipRhOnClStart", true),
                    clSundayNotDeducted = cfgObj.optBoolean("clSundayNotDeducted", true),
                    clGhNotDeducted = cfgObj.optBoolean("clGhNotDeducted", true),
                    clAutoUseRh = cfgObj.optBoolean("clAutoUseRh", true),
                    elSundayCounts = cfgObj.optBoolean("elSundayCounts", true),
                    excludeSundayBeforeEl = cfgObj.optBoolean("excludeSundayBeforeEl", true),
                    excludeSundayAfterEl = cfgObj.optBoolean("excludeSundayAfterEl", true),
                    elGhCounts = cfgObj.optBoolean("elGhCounts", true),
                    elRhCounts = cfgObj.optBoolean("elRhCounts", true),
                    saturdayEndJoinsMonday = cfgObj.optBoolean("saturdayEndJoinsMonday", true),
                    joinSkipSunday = cfgObj.optBoolean("joinSkipSunday", true),
                    joinSkipMondayGh = cfgObj.optBoolean("joinSkipMondayGh", true),
                    joinSkipAnyGh = cfgObj.optBoolean("joinSkipAnyGh", false),
                    welcomeMessage = cfgObj.optString("welcomeMessage", LeaveRulesConfig().welcomeMessage),
                    officialNote = cfgObj.optString("officialNote", LeaveRulesConfig().officialNote)
                )
            } else {
                LeaveRulesConfig()
            }
            return BackupPayload(holidays = holidays, settings = settings)
        }
    }
}
