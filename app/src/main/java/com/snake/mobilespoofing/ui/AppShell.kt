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
import com.snake.mobilespoofing.ui.social.ChatListScreen
import com.snake.mobilespoofing.ui.theme.appColors

/**
 * The bottom-tab shell: a state-preserving host for the four root tabs plus the bottom nav bar.
 *
 * Order: AI 助手 | 模拟定位 | 聊天 | 我的. The content box takes all the height above the
 * NavigationBar. `consumeWindowInsets(navigationBars)` stops the inner screens (MainScreen's
 * BottomActionBar calls navigationBarsPadding()) from adding the system navigation-bar inset a
 * second time — the nav bar owns that inset now. A [rememberSaveableStateHolder] keyed by the
 * tab name keeps each tab's rememberSaveable state (input text, dialogs, scroll positions)
 * across tab switches.
 */
@Composable
internal fun AppTabShell(
    tab: AppTab,
    viewModel: MainViewModel,
    uiState: MainUiState,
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
                        onOpenScenarioAssistant = { viewModel.navigateTo(AppScreen.AI) },
                        onApplyDraft = { draft ->
                            viewModel.applyDraft(draft)
                            viewModel.onTabSelected(AppTab.LOCATION)
                        },
                        onSaveDraft = viewModel::saveDraft,
                        onAddAttachment = viewModel::addChatAttachment,
                        onRemoveAttachment = viewModel::removeChatAttachment,
                        onAttachmentError = viewModel::setChatAttachmentError,
                        onClearAttachmentError = viewModel::clearChatAttachmentError,
                    )

                    AppTab.LOCATION -> MainRoute(
                        viewModel = viewModel,
                        onOpenScenarios = { viewModel.navigateTo(AppScreen.SCENARIOS) },
                        onOpenHistory = { viewModel.navigateTo(AppScreen.HISTORY) },
                    )

                    AppTab.CHAT -> ChatListScreen(
                        uiState = uiState,
                        onRefresh = viewModel::refreshSocialConversations,
                        onOpenConversation = viewModel::openSocialConversation,
                        onOpenFriends = { viewModel.navigateTo(AppScreen.FRIENDS) },
                        onOpenLogin = { viewModel.navigateTo(AppScreen.LOGIN) },
                        onQueryChange = viewModel::onSocialConversationQueryChange,
                        onTogglePin = viewModel::togglePinConversation,
                        onToggleMute = viewModel::toggleMuteConversation,
                        onClearActionMessage = viewModel::clearSocialActionMessage,
                    )

                    AppTab.ME -> MeScreen(
                        state = uiState.account,
                        scenarioCount = uiState.scenarios.size,
                        runRecordCount = uiState.runRecords.size,
                        onLogin = { viewModel.navigateTo(AppScreen.LOGIN) },
                        onRegister = { viewModel.navigateTo(AppScreen.REGISTER) },
                        onOpenAdmin = { viewModel.navigateTo(AppScreen.ADMIN) },
                        onLogout = viewModel::logout,
                        onRefreshHealth = viewModel::refreshServerHealth,
                        update = uiState.update,
                        onCheckUpdate = viewModel::checkUpdateManually,
                        onClearUpdateMessage = viewModel::clearUpdateMessage,
                    )
                }
            }
        }
        AppBottomNavBar(selected = tab, onSelected = viewModel::onTabSelected)
    }
}
