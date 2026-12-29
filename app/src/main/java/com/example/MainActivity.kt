package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.configureAppCheck
import com.example.data.remote.BsfRepository
import com.example.ui.AppScreen
import com.example.ui.BsfViewModel
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.HolidayCalendarScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LeaveAssistantScreen
import com.example.ui.screens.LeaveCalculatorScreen
import com.example.ui.screens.StandardCalculatorScreen
import com.example.ui.theme.BsfLeaveTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent BEFORE setContent, ViewModels, or Firebase calls
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            val vm: BsfViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        BsfViewModel(BsfRepository(app.applicationContext))
                    }
                }
            )

            val screen by vm.currentScreen.collectAsStateWithLifecycle()
            val holidays by vm.holidays.collectAsStateWithLifecycle()
            val settings by vm.settings.collectAsStateWithLifecycle()
            val syncState by vm.syncState.collectAsStateWithLifecycle()
            val leaveForm by vm.leaveForm.collectAsStateWithLifecycle()
            val stdCalc by vm.stdCalc.collectAsStateWithLifecycle()
            val currentUser by vm.currentUser.collectAsStateWithLifecycle()
            val isVerifiedAdmin by vm.isVerifiedAdmin.collectAsStateWithLifecycle()
            val adminState by vm.adminState.collectAsStateWithLifecycle()
            val assistantMessages by vm.assistantMessages.collectAsStateWithLifecycle()
            val assistantState by vm.assistantState.collectAsStateWithLifecycle()

            BsfLeaveTheme(darkStatusIcons = false) {
                Crossfade(
                    targetState = screen,
                    animationSpec = tween(220),
                    label = "app_screen_transition"
                ) { target ->
                    when (target) {
                        AppScreen.HOME -> HomeScreen(
                            welcomeMessage = settings.welcomeMessage,
                            syncState = syncState,
                            holidayCount = holidays.size,
                            rhQuota = settings.rhAnnualQuota,
                            onNavigate = vm::navigateTo,
                            onRefreshSync = vm::refreshCloudSync
                        )

                        AppScreen.LEAVE_CALCULATOR -> LeaveCalculatorScreen(
                            form = leaveForm,
                            config = settings,
                            onLeaveTypeChange = vm::setLeaveType,
                            onDaysInputChange = vm::setDaysInput,
                            onStepDays = vm::stepDays,
                            onDepartureDateChange = vm::setDepartureDate,
                            onStepPrevRh = vm::stepPreviouslyUsedRh,
                            onModeChange = vm::setCalculationMode,
                            onManualStartChange = vm::setManualStartDate,
                            onToggleManualRh = vm::toggleManualRhDate,
                            onCalculate = vm::calculateLeave,
                            onAskAiExplain = vm::explainLatestCalculationWithAi,
                            onBack = vm::navigateBackToHome
                        )

                        AppScreen.HOLIDAY_CALENDAR -> HolidayCalendarScreen(
                            holidays = holidays,
                            onRefreshSync = vm::refreshCloudSync,
                            onBack = vm::navigateBackToHome
                        )

                        AppScreen.STANDARD_CALCULATOR -> StandardCalculatorScreen(
                            state = stdCalc,
                            onDigit = vm::onCalcDigit,
                            onDecimal = vm::onCalcDecimal,
                            onClear = vm::onCalcClear,
                            onDelete = vm::onCalcDelete,
                            onToggleSign = vm::onCalcToggleSign,
                            onPercent = vm::onCalcPercent,
                            onOperator = vm::onCalcOperator,
                            onEquals = vm::onCalcEquals,
                            onBack = vm::navigateBackToHome
                        )

                        AppScreen.AI_ASSISTANT -> LeaveAssistantScreen(
                            messages = assistantMessages,
                            uiState = assistantState,
                            latestCalculation = leaveForm.result,
                            onSendPrompt = vm::sendAssistantPrompt,
                            onClearChat = vm::clearAssistantChat,
                            onBack = vm::navigateBackToHome
                        )

                        AppScreen.ADMIN_PANEL -> AdminPanelScreen(
                            currentUser = currentUser,
                            isVerifiedAdmin = isVerifiedAdmin,
                            holidays = holidays,
                            settings = settings,
                            syncState = syncState,
                            adminState = adminState,
                            onSaveHoliday = vm::adminSaveHoliday,
                            onDeleteHoliday = vm::adminDeleteHoliday,
                            onSeed2027 = vm::adminSeed2027ToCloud,
                            onSaveSettings = vm::adminSaveSettings,
                            onCreateBackup = vm::adminCreateBackup,
                            onRestoreBackupJson = vm::adminRestoreBackup,
                            onDeleteBackup = vm::adminDeleteBackup,
                            onExportBackupJson = vm::exportBackupJson,
                            onClearMessages = vm::clearAdminMessages,
                            onBack = vm::navigateBackToHome
                        )
                    }
                }
            }
        }
    }
}
