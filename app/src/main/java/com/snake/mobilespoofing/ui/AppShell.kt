package com.snake.mobilespoofing.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import com.snake.mobilespoofing.MainRoute
import com.snake.mobilespoofing.ui.account.MeScreen
import com.snake.mobilespoofing.ui.chat.ChatScreen
import com.snake.mobilespoofing.ui.components.AppBottomNavBar
import com.snake.mobilespoofing.ui.theme.appColors

/**
 * The bottom-tab shell: a state-preserving host for the three root tabs plus the bottom nav bar.
 *
 * The content box takes all the height above the NavigationBar. `consumeWindowInsets(navigationBars)`
 * stops the inner screens (MainScreen's BottomActionBar calls navigationBarsPadding()) from adding
 * the system navigation-bar inset a second time — the nav bar owns that inset now. A
 * [rememberSaveableStateHolder] keyed by the tab name keeps each tab's rememberSaveable state
 * (input text, dialogs, scroll positions) across tab switches.
 */
@Composable
internal fun AppTabShell(
    tab: AppTab,
    onTabSelected: (AppTab) -> Unit,
    viewModel: MainViewModel,
    uiState: MainUiState,
    onOpenScenarios: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenScenarioAssistant: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenRegister: () -> Unit,
    onOpenProfileEdit: () -> Unit,
    onOpenChangePassword: () -> Unit,
) {
    val holder = rememberSaveableStateHolder()

    Column(Modifier.fillMaxSize().background(MaterialTheme.appColors.background)) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .consumeWindowInsets(WindowInsets.navigationBars),
        ) {
            holder.SaveableStateProvider(tab.name) {
                when (tab) {
                    AppTab.AI -> ChatScreen(
                        uiState = uiState,
                        onInputChange = viewModel::onChatInputChange,
                        onSend = viewModel::sendChat,
                        onRetry = viewModel::retryChat,
                        onNewConversation = viewModel::newChatConversation,
                        onSelectConversation = viewModel::selectChatConversation,
                        onDeleteConversation = viewModel::deleteChatConversation,
                        onOpenScenarioAssistant = onOpenScenarioAssistant,
                        onApplyDraft = { draft ->
                            viewModel.applyDraft(draft)
                            onTabSelected(AppTab.LOCATION)
                        },
                        onSaveDraft = viewModel::saveDraft,
                    )

                    AppTab.LOCATION -> MainRoute(
                        viewModel = viewModel,
                        onOpenScenarios = onOpenScenarios,
                        onOpenHistory = onOpenHistory,
                    )

                    AppTab.ME -> MeScreen(
                        state = uiState.account,
                        scenarioCount = uiState.scenarios.size,
                        runRecordCount = uiState.runRecords.size,
                        onLogin = onOpenLogin,
                        onRegister = onOpenRegister,
                        onProfile = onOpenProfileEdit,
                        onChangePassword = onOpenChangePassword,
                        onLogout = viewModel::logout,
                        onRefreshHealth = viewModel::refreshServerHealth,
                    )
                }
            }
        }
        AppBottomNavBar(selected = tab, onSelected = onTabSelected)
    }
}
