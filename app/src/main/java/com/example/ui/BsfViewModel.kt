package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AssistantMessage
import com.example.ai.AssistantUiState
import com.example.ai.LeaveAssistantRepository
import com.example.data.remote.BsfRepository
import com.example.domain.AdminBackupItem
import com.example.domain.CalcOperator
import com.example.domain.CalculationMode
import com.example.domain.HolidayItem
import com.example.domain.LeaveCalculationRequest
import com.example.domain.LeaveCalculationResult
import com.example.domain.LeaveCalculatorEngine
import com.example.domain.LeaveDate
import com.example.domain.LeaveRulesConfig
import com.example.domain.LeaveType
import com.example.domain.StandardCalcState
import com.example.domain.StandardCalculatorEngine
import com.example.domain.SyncState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.UUID
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppScreen {
    HOME,
    LEAVE_CALCULATOR,
    HOLIDAY_CALENDAR,
    STANDARD_CALCULATOR,
    AI_ASSISTANT,
    ADMIN_PANEL
}

data class LeaveFormState(
    val leaveType: LeaveType = LeaveType.CL,
    val daysInput: String = "10",
    val departureDate: LeaveDate = LeaveDate(2027, 3, 19),
    val previouslyUsedRh: Int = 0,
    val mode: CalculationMode = CalculationMode.AUTO,
    val manualEffectiveStartDate: LeaveDate = LeaveDate(2027, 3, 20),
    val manualSelectedRhDates: Set<LeaveDate> = emptySet(),
    val errorMessage: String? = null,
    val result: LeaveCalculationResult? = null
)

data class AdminUiState(
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val backups: List<AdminBackupItem> = emptyList()
)

class BsfViewModel(
    private val repository: BsfRepository,
    private val assistantRepository: LeaveAssistantRepository = LeaveAssistantRepository()
) : ViewModel() {

    private val auth: FirebaseAuth = Firebase.auth
    private var backupsJob: Job? = null
    private var assistantJob: Job? = null

    private val _assistantMessages = MutableStateFlow<List<AssistantMessage>>(emptyList())
    val assistantMessages: StateFlow<List<AssistantMessage>> = _assistantMessages.asStateFlow()

    private val _assistantState = MutableStateFlow<AssistantUiState>(AssistantUiState.Idle)
    val assistantState: StateFlow<AssistantUiState> = _assistantState.asStateFlow()

    private val _currentScreen = MutableStateFlow(AppScreen.HOME)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    val holidays: StateFlow<List<HolidayItem>> = repository.holidaysFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val settings: StateFlow<LeaveRulesConfig> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), LeaveRulesConfig())

    val syncState: StateFlow<SyncState> = repository.syncState

    private val _currentUser = MutableStateFlow<FirebaseUser?>(auth.currentUser)
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

    private val _isVerifiedAdmin = MutableStateFlow(repository.isCurrentUserVerifiedAdmin())
    val isVerifiedAdmin: StateFlow<Boolean> = _isVerifiedAdmin.asStateFlow()

    private val _leaveForm = MutableStateFlow(LeaveFormState())
    val leaveForm: StateFlow<LeaveFormState> = _leaveForm.asStateFlow()

    private val _stdCalc = MutableStateFlow(StandardCalcState())
    val stdCalc: StateFlow<StandardCalcState> = _stdCalc.asStateFlow()

    private val _adminState = MutableStateFlow(AdminUiState())
    val adminState: StateFlow<AdminUiState> = _adminState.asStateFlow()

    private val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        _currentUser.value = firebaseAuth.currentUser
        val verified = repository.isCurrentUserVerifiedAdmin()
        _isVerifiedAdmin.value = verified
        if (verified) {
            startObservingBackups()
        } else {
            stopObservingBackups()
            _adminState.update { it.copy(backups = emptyList()) }
        }
    }

    init {
        auth.addAuthStateListener(authListener)
        viewModelScope.launch {
            repository.ensureLocalSeed()
        }
        // Start public read-only cloud sync immediately without requiring login
        viewModelScope.launch {
            repository.observeCloudHolidaysSync().collect { }
        }
        viewModelScope.launch {
            repository.observeCloudSettingsSync().collect { }
        }
        if (repository.isCurrentUserVerifiedAdmin()) {
            startObservingBackups()
        }
    }

    private fun startObservingBackups() {
        if (backupsJob != null) return
        backupsJob = viewModelScope.launch {
            repository.observeBackups()
                .catch { e ->
                    _adminState.update { it.copy(errorMessage = e.localizedMessage ?: "Failed to load backups") }
                }
                .collect { list ->
                    _adminState.update { it.copy(backups = list) }
                }
        }
    }

    private fun stopObservingBackups() {
        backupsJob?.cancel()
        backupsJob = null
    }

    override fun onCleared() {
        super.onCleared()
        auth.removeAuthStateListener(authListener)
        stopObservingBackups()
    }

    // --- Navigation ---
    fun navigateTo(screen: AppScreen) {
        _currentScreen.value = screen
    }

    fun navigateBackToHome() {
        _currentScreen.value = AppScreen.HOME
    }

    // --- Cloud Refresh ---
    fun refreshCloudSync() {
        viewModelScope.launch {
            repository.refreshFromCloud()
        }
    }

    // --- Leave Calculator Actions ---
    fun setLeaveType(type: LeaveType) {
        _leaveForm.update { it.copy(leaveType = type, errorMessage = null) }
    }

    fun setDaysInput(value: String) {
        val digitsOnly = value.filter { it.isDigit() }.take(3)
        _leaveForm.update { it.copy(daysInput = digitsOnly, errorMessage = null) }
    }

    fun stepDays(delta: Int) {
        val current = _leaveForm.value.daysInput.toIntOrNull() ?: 1
        val next = (current + delta).coerceIn(1, 365)
        _leaveForm.update { it.copy(daysInput = next.toString(), errorMessage = null) }
    }

    fun setDepartureDate(date: LeaveDate) {
        _leaveForm.update {
            val nextManual = if (it.manualEffectiveStartDate < date) date else it.manualEffectiveStartDate
            it.copy(departureDate = date, manualEffectiveStartDate = nextManual, errorMessage = null)
        }
    }

    fun stepPreviouslyUsedRh(delta: Int) {
        val maxQuota = settings.value.rhAnnualQuota
        _leaveForm.update {
            it.copy(
                previouslyUsedRh = (it.previouslyUsedRh + delta).coerceIn(0, maxQuota),
                errorMessage = null
            )
        }
    }

    fun setCalculationMode(mode: CalculationMode) {
        _leaveForm.update { it.copy(mode = mode, errorMessage = null) }
    }

    fun setManualStartDate(date: LeaveDate) {
        _leaveForm.update { it.copy(manualEffectiveStartDate = date, errorMessage = null) }
    }

    fun toggleManualRhDate(date: LeaveDate) {
        _leaveForm.update { state ->
            val nextSet = state.manualSelectedRhDates.toMutableSet()
            if (!nextSet.add(date)) nextSet.remove(date)
            state.copy(manualSelectedRhDates = nextSet, errorMessage = null)
        }
        calculateLeave()
    }

    fun calculateLeave() {
        val form = _leaveForm.value
        val cfg = settings.value
        val days = form.daysInput.toIntOrNull()
        if (days == null || days !in 1..365) {
            _leaveForm.update { it.copy(errorMessage = "Enter valid leave days between 1 and 365.") }
            return
        }
        if (form.previouslyUsedRh !in 0..cfg.rhAnnualQuota) {
            _leaveForm.update {
                it.copy(errorMessage = "Previously used RH must be between 0 and ${cfg.rhAnnualQuota}.")
            }
            return
        }
        if (form.mode == CalculationMode.MANUAL && form.manualEffectiveStartDate < form.departureDate) {
            _leaveForm.update {
                it.copy(errorMessage = "Effective start date cannot be before departure date.")
            }
            return
        }

        val request = LeaveCalculationRequest(
            leaveType = form.leaveType,
            requestedDays = days,
            departureDate = form.departureDate,
            previouslyUsedRh = form.previouslyUsedRh,
            mode = form.mode,
            manualEffectiveStartDate = if (form.mode == CalculationMode.MANUAL) form.manualEffectiveStartDate else null,
            manualSelectedRhDates = form.manualSelectedRhDates
        )

        val result = LeaveCalculatorEngine.calculate(
            request = request,
            holidays = holidays.value,
            config = cfg
        )
        _leaveForm.update { it.copy(result = result, errorMessage = null) }
    }

    // --- Standard Calculator Actions ---
    fun onCalcDigit(d: String) {
        _stdCalc.update { StandardCalculatorEngine.inputDigit(it, d) }
    }

    fun onCalcDecimal() {
        _stdCalc.update { StandardCalculatorEngine.inputDecimal(it) }
    }

    fun onCalcClear() {
        _stdCalc.value = StandardCalculatorEngine.clear()
    }

    fun onCalcDelete() {
        _stdCalc.update { StandardCalculatorEngine.deleteLast(it) }
    }

    fun onCalcToggleSign() {
        _stdCalc.update { StandardCalculatorEngine.toggleSign(it) }
    }

    fun onCalcPercent() {
        _stdCalc.update { StandardCalculatorEngine.applyPercent(it) }
    }

    fun onCalcOperator(op: CalcOperator) {
        _stdCalc.update { StandardCalculatorEngine.inputOperator(it, op) }
    }

    fun onCalcEquals() {
        _stdCalc.update { StandardCalculatorEngine.evaluate(it) }
    }

    // --- Admin Actions ---
    fun clearAdminMessages() {
        _adminState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun adminSaveHoliday(item: HolidayItem, isNew: Boolean) {
        viewModelScope.launch {
            _adminState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            val res = repository.upsertHoliday(item, isNew)
            _adminState.update {
                if (res.isSuccess) {
                    it.copy(isBusy = false, statusMessage = if (isNew) "Holiday added & synced." else "Holiday updated & synced.")
                } else {
                    it.copy(isBusy = false, errorMessage = res.exceptionOrNull()?.localizedMessage ?: "Failed to save holiday.")
                }
            }
        }
    }

    fun adminDeleteHoliday(holidayId: String) {
        viewModelScope.launch {
            _adminState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            val res = repository.deleteHoliday(holidayId)
            _adminState.update {
                if (res.isSuccess) it.copy(isBusy = false, statusMessage = "Holiday deleted from cloud.")
                else it.copy(isBusy = false, errorMessage = res.exceptionOrNull()?.localizedMessage ?: "Failed to delete holiday.")
            }
        }
    }

    fun adminSeed2027ToCloud() {
        viewModelScope.launch {
            _adminState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            val res = repository.seed2027HolidaysToCloud()
            _adminState.update {
                res.fold(
                    onSuccess = { count -> it.copy(isBusy = false, statusMessage = "Published $count official 2027 holidays to cloud.") },
                    onFailure = { err -> it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Seed failed.") }
                )
            }
        }
    }

    fun adminSaveSettings(config: LeaveRulesConfig) {
        viewModelScope.launch {
            _adminState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            val res = repository.saveSettings(config)
            _adminState.update {
                if (res.isSuccess) it.copy(isBusy = false, statusMessage = "Calculation rules saved & synced globally.")
                else it.copy(isBusy = false, errorMessage = res.exceptionOrNull()?.localizedMessage ?: "Failed to save rules.")
            }
        }
    }

    fun adminCreateBackup(label: String) {
        viewModelScope.launch {
            _adminState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            val res = repository.createCloudBackup(label, holidays.value, settings.value)
            _adminState.update {
                if (res.isSuccess) it.copy(isBusy = false, statusMessage = "Cloud backup snapshot created.")
                else it.copy(isBusy = false, errorMessage = res.exceptionOrNull()?.localizedMessage ?: "Backup failed.")
            }
        }
    }

    fun adminRestoreBackup(jsonPayload: String) {
        viewModelScope.launch {
            _adminState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            val res = repository.restoreFromBackupJson(jsonPayload)
            _adminState.update {
                res.fold(
                    onSuccess = { count -> it.copy(isBusy = false, statusMessage = "Restored $count holidays & rules cleanly.") },
                    onFailure = { err -> it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Restore failed.") }
                )
            }
        }
    }

    fun adminDeleteBackup(backupId: String) {
        viewModelScope.launch {
            _adminState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            val res = repository.deleteBackup(backupId)
            _adminState.update {
                if (res.isSuccess) it.copy(isBusy = false, statusMessage = "Backup deleted.")
                else it.copy(isBusy = false, errorMessage = res.exceptionOrNull()?.localizedMessage ?: "Delete failed.")
            }
        }
    }

    fun exportBackupJson(): String = BsfRepository.exportBackupJson(holidays.value, settings.value)

    // --- Firebase AI Logic (Gemini) Assistant Actions ---
    fun sendAssistantPrompt(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty()) return
        val historySnapshot = _assistantMessages.value
        val userMsg = AssistantMessage(
            id = "u_${UUID.randomUUID()}",
            isUser = true,
            text = prompt
        )
        _assistantMessages.value = historySnapshot + userMsg
        _assistantState.value = AssistantUiState.Loading

        assistantJob?.cancel()
        assistantJob = viewModelScope.launch {
            try {
                val finalReply = assistantRepository.streamReply(
                    userPrompt = prompt,
                    history = historySnapshot,
                    holidays = holidays.value,
                    rules = settings.value,
                    latestCalculation = _leaveForm.value.result,
                    onDelta = { partial ->
                        _assistantState.value = AssistantUiState.Streaming(partial)
                    }
                )
                if (finalReply.isNotBlank()) {
                    _assistantMessages.update {
                        it + AssistantMessage(
                            id = "m_${UUID.randomUUID()}",
                            isUser = false,
                            text = finalReply
                        )
                    }
                    _assistantState.value = AssistantUiState.Idle
                } else {
                    _assistantState.value = AssistantUiState.Error("Gemini returned an empty response. Please try again.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("BsfViewModel", "Gemini request timed out after fallback", e)
                _assistantState.value = AssistantUiState.Error("Request timed out. Please check your connection and try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("BsfViewModel", "Gemini assistant error", e)
                _assistantState.value = AssistantUiState.Error(
                    e.localizedMessage ?: "Failed to reach Gemini AI service."
                )
            }
        }
    }

    fun explainLatestCalculationWithAi() {
        val latest = _leaveForm.value.result ?: return
        _currentScreen.value = AppScreen.AI_ASSISTANT
        sendAssistantPrompt(
            "Explain my latest ${latest.leaveType.code} calculation from ${latest.departureDate.toDisplayString()} for ${latest.requestedDays} day(s) and suggest any nearby 2027 GH/RH tips to save leave days."
        )
    }

    fun clearAssistantChat() {
        assistantJob?.cancel()
        _assistantMessages.value = emptyList()
        _assistantState.value = AssistantUiState.Idle
    }
}
