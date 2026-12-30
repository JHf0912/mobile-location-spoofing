package com.snake.mobilespoofing

import android.Manifest
import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.snake.mobilespoofing.ui.AppScreen
import com.snake.mobilespoofing.ui.AppTab
import com.snake.mobilespoofing.ui.AppTabShell
import com.snake.mobilespoofing.ui.DeepLinkParser
import com.snake.mobilespoofing.ui.MainActions
import com.snake.mobilespoofing.ui.MainScreen
import com.snake.mobilespoofing.ui.MainViewModel
import com.snake.mobilespoofing.ui.PendingLocationAction
import com.snake.mobilespoofing.ui.SimulationMode
import com.snake.mobilespoofing.ui.admin.AdminScreen
import com.snake.mobilespoofing.ui.ai.AiAssistantScreen
import com.snake.mobilespoofing.ui.account.LoginScreen
import com.snake.mobilespoofing.ui.account.RegisterScreen
import com.snake.mobilespoofing.ui.account.EditProfileScreen
import com.snake.mobilespoofing.ui.chat.AiMemoryScreen
import com.snake.mobilespoofing.ui.feedback.FeedbackScreen
import com.snake.mobilespoofing.ui.history.HistoryScreen
import com.snake.mobilespoofing.ui.scenario.ScenarioFlow
import com.snake.mobilespoofing.ui.social.ChatRoomScreen
import com.snake.mobilespoofing.ui.social.AddFriendScreen
import com.snake.mobilespoofing.ui.social.ContactsScreen
import com.snake.mobilespoofing.ui.social.NewChatScreen
import com.snake.mobilespoofing.ui.social.NewGroupScreen
import com.snake.mobilespoofing.ui.theme.MockLocationTheme
import com.snake.mobilespoofing.ui.update.UpdateDialog
import com.snake.mobilespoofing.service.MessageNotificationRuntime
import com.snake.mobilespoofing.service.MessageNotificationScheduler
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel by viewModels<MainViewModel>()

    /**
     * A deep link / share action waiting to be applied once the Compose tree is ready. Parsed in
     * [onCreate] (cold start) and [onNewIntent] (`singleTop` re-delivery), then consumed by
     * [AppRoot]. Kept off the saved state on purpose: a configuration change must not replay it.
     */
    private var pendingAction by mutableStateOf<PendingLocationAction?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // A fresh launch reads the intent; a recreation after rotation restores `pendingAction` as
        // null (the Compose state was already consumed), so the action is not applied twice.
        if (savedInstanceState == null) {
            pendingAction = parseIntentAction(intent)
        }
        setContent {
            MockLocationTheme {
                AppRoot(
                    viewModel = viewModel,
                    pendingAction = pendingAction,
                    onPendingActionHandled = ::consumePendingAction,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // `singleTop` delivers a second link here instead of recreating the activity.
        setIntent(intent)
        pendingAction = parseIntentAction(intent)
    }

    override fun onResume() {
        super.onResume()
        // The mock-location AppOp and the runtime permissions are changed in Settings while this
        // activity is backgrounded. Without this refresh, returning from Developer Options left
        // canMock=false and the Start button blocked until the process was restarted.
        viewModel.refreshCapabilities()
    }

    override fun onStart() {
        super.onStart()
        // While an activity is visible the in-app chat badge is on screen: the message poller
        // advances its baseline without posting a duplicate system notification.
        MessageNotificationRuntime.appInForeground = true
    }

    override fun onStop() {
        MessageNotificationRuntime.appInForeground = false
        super.onStop()
    }

    private fun parseIntentAction(intent: Intent?): PendingLocationAction? {
        if (intent == null) return null
        return DeepLinkParser.parseIntent(
            action = intent.action,
            uri = intent.dataString,
            routeJson = intent.getStringExtra(DeepLinkParser.EXTRA_ROUTE_JSON),
            sharedText = if (intent.action == Intent.ACTION_SEND) {
                intent.getStringExtra(Intent.EXTRA_TEXT)
            } else {
                null
            },
        )
    }

    /** Clears both the UI flag and the delivered intent so a later restore cannot replay it. */
    private fun consumePendingAction() {
        pendingAction = null
        intent?.let { delivered ->
            delivered.action = null
            delivered.data = null
            delivered.removeExtra(DeepLinkParser.EXTRA_ROUTE_JSON)
            delivered.removeExtra(Intent.EXTRA_TEXT)
        }
    }
}

/**
 * Top-level navigation for the single-activity app: a bottom-tab shell (AI 助手 / 模拟定位 / 聊天 / 我的)
 * plus full-screen secondary pages ([AppScreen]) shown above it.
 *
 * There is no Navigation Compose dependency: [MainUiState.currentTab] and
 * [MainUiState.currentScreen] drive the UI and [BackHandler] returns any secondary page to HOME
 * (the tab that opened it). Keeping the tab in state lets AI actions (OpenTab) switch it too.
 */
@Composable
private fun AppRoot(
    viewModel: MainViewModel,
    pendingAction: PendingLocationAction? = null,
    onPendingActionHandled: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val screen = uiState.currentScreen
    val context = LocalContext.current

    // Ask for notification permission once the user is signed in, and start the inbox poller.
    // Signing out stops it. Both are keyed on the account id so they run on a real change only.
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* The system notification is simply skipped when denied. */ }
    val accountId = uiState.account.user?.id
    LaunchedEffect(accountId) {
        if (accountId != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            MessageNotificationScheduler.start(context)
            requestExactAlarmAccessIfNeeded(context)
        } else {
            MessageNotificationScheduler.stop(context)
        }
    }

    // Applied once the tree exists. The action is a closed set (set point / set route / share), so
    // nothing beyond these three editor operations can be driven from a link.
    LaunchedEffect(pendingAction) {
        when (val action = pendingAction) {
            null -> Unit

            is PendingLocationAction.SetPoint -> {
                viewModel.onModeChanged(SimulationMode.STATIC)
                viewModel.selectWgsPoint(action.point.latitude, action.point.longitude)
                viewModel.onTabSelected(AppTab.LOCATION)
                // A deep link / share may only *prepare* a session, never start one silently: the
                // user must see the point on the map and tap 开始模拟 themselves. (The `start=1`
                // hint is parsed for compatibility but deliberately has no effect.)
                viewModel.showMessage(R.string.msg_deeplink_tap_start)
                onPendingActionHandled()
            }

            is PendingLocationAction.SetRoute -> {
                viewModel.setWgsRoute(action.points)
                viewModel.onTabSelected(AppTab.LOCATION)
                onPendingActionHandled()
            }

            is PendingLocationAction.SharedPoint -> {
                viewModel.onModeChanged(SimulationMode.STATIC)
                viewModel.selectWgsPoint(action.point.latitude, action.point.longitude)
                viewModel.onTabSelected(AppTab.LOCATION)
                viewModel.showMessage(R.string.msg_deeplink_point_set)
                onPendingActionHandled()
            }
        }
    }

    // Used by the AI assistant's permission row. The main screen keeps its own launcher because
    // it is composed only on HOME.
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refreshCapabilities()
    }

    BackHandler(enabled = screen != AppScreen.HOME) {
        when (screen) {
            AppScreen.ADMIN -> viewModel.adminExit()
            AppScreen.ADD_FRIEND -> viewModel.navigateTo(AppScreen.FRIENDS)
            else -> viewModel.navigateTo(AppScreen.HOME)
        }
    }

    when (screen) {
        AppScreen.HOME -> AppTabShell(
            tab = uiState.currentTab,
            viewModel = viewModel,
            uiState = uiState,
        )

        AppScreen.SCENARIOS -> ScenarioFlow(
            state = uiState,
            onBack = { viewModel.navigateTo(AppScreen.HOME) },
            onApplyScenario = { entity ->
                viewModel.applyScenario(entity)
                viewModel.navigateTo(AppScreen.HOME)
            },
            onEditScenario = viewModel::applyScenario,
            onDeleteScenario = viewModel::deleteScenario,
            onSaveCurrentAsScenario = { name, note -> viewModel.saveCurrentAsScenario(name, note) },
            onUpdateScenario = viewModel::updateScenario,
            onTravelSpeedChanged = viewModel::onTravelSpeedChanged,
            onEndBehaviorChanged = viewModel::onEndBehaviorChanged,
            onRouteSpeedMultiplierChanged = viewModel::onRouteSpeedMultiplierChanged,
            onRouteDwellEachChanged = viewModel::onRouteDwellEachChanged,
            onImportRouteFile = viewModel::importRouteFile,
            onMessageShown = viewModel::clearMessage,
        )

        AppScreen.HISTORY -> HistoryScreen(
            state = uiState,
            onBack = { viewModel.navigateTo(AppScreen.HOME) },
            onDelete = viewModel::deleteRunRecord,
            onClearAll = viewModel::clearRunRecords,
            onMessageShown = viewModel::clearMessage,
        )

        AppScreen.AI -> AiAssistantScreen(
            uiState = uiState,
            onBack = { viewModel.navigateTo(AppScreen.HOME) },
            onApplyDraft = { draft ->
                viewModel.applyDraft(draft)
                viewModel.navigateTo(AppScreen.HOME)
                viewModel.onTabSelected(AppTab.LOCATION)
            },
            onSaveDraft = viewModel::saveDraft,
            onRequestPermissions = { permissionLauncher.launch(requiredPermissions()) },
            onOpenDeveloperOptions = { openDeveloperOptions(context) },
            onOpenBatterySettings = { openBatteryOptimizationSettings(context) },
            onOpenNotificationSettings = { openNotificationSettings(context) },
            authTokenProvider = viewModel::currentAuthToken,
        )

        AppScreen.AI_MEMORY -> AiMemoryScreen(
            memories = uiState.chat.memories,
            onBack = { viewModel.navigateTo(AppScreen.HOME) },
            onAdd = viewModel::addAiMemory,
            onUpdate = viewModel::updateAiMemory,
            onDelete = viewModel::deleteAiMemory,
            onClear = viewModel::clearAiMemory,
        )

        AppScreen.LOGIN -> LoginScreen(
            state = uiState.account,
            onBack = { viewModel.navigateTo(AppScreen.HOME) },
            onLogin = viewModel::login,
            onGoRegister = { viewModel.navigateTo(AppScreen.REGISTER) },
            onLoggedIn = { viewModel.navigateTo(AppScreen.HOME) },
            onClearError = viewModel::clearAccountError,
        )

        AppScreen.REGISTER -> RegisterScreen(
            state = uiState.account,
            onBack = { viewModel.navigateTo(AppScreen.HOME) },
            onRegister = viewModel::register,
            onRegistered = { viewModel.navigateTo(AppScreen.HOME) },
            onGoLogin = { viewModel.navigateTo(AppScreen.LOGIN) },
            onClearError = viewModel::clearAccountError,
        )

        AppScreen.CHAT_ROOM -> ChatRoomScreen(
            uiState = uiState,
            onInputChange = viewModel::onSocialInputChange,
            onSend = viewModel::sendSocialMessage,
            onSendImage = viewModel::sendSocialImage,
            onSendVoice = viewModel::sendSocialVoice,
            onSendVideo = viewModel::sendSocialVideo,
            onPoll = viewModel::pollSocialMessages,
            onLoadOlder = viewModel::loadOlderSocialMessages,
            onRetry = viewModel::retrySocialMessages,
            onBack = {
                viewModel.closeSocialConversation()
                viewModel.navigateTo(AppScreen.HOME)
            },
            onAddMember = viewModel::addSocialMember,
            onMemberQueryChange = viewModel::onSocialUserQueryChange,
            onSearchMembers = viewModel::searchSocialUsers,
            onClearActionMessage = viewModel::clearSocialActionMessage,
            onReplyTo = viewModel::setSocialReplyTo,
            onTranslate = viewModel::translateSocialMessage,
            onRetrySend = viewModel::retrySendSocialMessage,
            onOpenMembers = viewModel::openSocialMembers,
            onCloseMembers = viewModel::closeSocialMembers,
            onReloadMembers = viewModel::loadSocialMembers,
            onLeaveGroup = viewModel::leaveSocialConversation,
        )

        AppScreen.FRIENDS -> ContactsScreen(
            uiState = uiState,
            onBack = { viewModel.navigateTo(AppScreen.HOME) },
            onReload = viewModel::loadSocialFriends,
            onAcceptRequest = viewModel::acceptSocialFriendRequest,
            onOpenFriend = viewModel::createSocialDm,
            onOpenAddFriend = { viewModel.navigateTo(AppScreen.ADD_FRIEND) },
            onOpenRemark = viewModel::openSocialRemark,
            onCloseRemark = viewModel::closeSocialRemark,
            onSaveRemark = viewModel::saveSocialRemark,
            onClearActionMessage = viewModel::clearSocialActionMessage,
        )

        AppScreen.ADD_FRIEND -> AddFriendScreen(
            uiState = uiState,
            onBack = { viewModel.navigateTo(AppScreen.FRIENDS) },
            onQueryChange = viewModel::onSocialUserQueryChange,
            onSearch = viewModel::searchSocialUsers,
            onSendRequest = viewModel::sendSocialFriendRequest,
            onOpenFriend = viewModel::createSocialDm,
            onReload = viewModel::loadSocialFriends,
            onClearActionMessage = viewModel::clearSocialActionMessage,
        )

        AppScreen.NEW_CHAT -> NewChatScreen(
            uiState = uiState,
            onBack = { viewModel.navigateTo(AppScreen.HOME) },
            onReload = viewModel::loadSocialFriends,
            onOpenFriend = viewModel::createSocialDm,
        )

        AppScreen.NEW_GROUP -> NewGroupScreen(
            uiState = uiState,
            onBack = { viewModel.navigateTo(AppScreen.HOME) },
            onReload = viewModel::loadSocialFriends,
            onCreateGroup = viewModel::createSocialGroup,
        )

        AppScreen.EDIT_PROFILE -> EditProfileScreen(
            uiState = uiState,
            onBack = { viewModel.navigateTo(AppScreen.HOME) },
            onChangeNickname = viewModel::changeNickname,
            onUploadAvatar = viewModel::uploadAvatar,
            onRemoveAvatar = viewModel::removeAvatar,
            onClearMessage = viewModel::clearSocialActionMessage,
        )

        AppScreen.FEEDBACK -> FeedbackScreen(
            state = uiState.feedback,
            onTextChange = viewModel::onFeedbackTextChange,
            onSubmit = viewModel::submitFeedback,
            onClearMessage = viewModel::clearFeedbackMessage,
            onBack = { viewModel.navigateTo(AppScreen.HOME) },
        )

        AppScreen.ADMIN -> AdminScreen(
            uiState = uiState,
            onKeyChange = viewModel::adminKeyChange,
            onLogin = viewModel::adminLogin,
            onRefresh = viewModel::adminRefresh,
            onSetBlocked = viewModel::adminSetBlocked,
            onExit = viewModel::adminExit,
            onLoadAppVersion = viewModel::loadAdminAppVersion,
            onPublishVersion = viewModel::publishAdminAppVersion,
        )
    }

    // 版本更新提醒: hosted at the root so it covers every screen, including admin.
    if (uiState.update.dialogVisible) {
        UpdateDialog(
            state = uiState.update,
            currentVersionName = BuildConfig.VERSION_NAME,
            onDownload = viewModel::openUpdateDownload,
            onDismiss = viewModel::dismissUpdate,
            onCancelDownload = viewModel::cancelUpdateDownload,
        )
    }
}

/** One-time prompt so the 30 s inbox alarm can be exact; the repeating alarm still works without it. */
private fun requestExactAlarmAccessIfNeeded(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
    if (alarmManager.canScheduleExactAlarms()) return
    val prefs = context.getSharedPreferences("message_notifications", Context.MODE_PRIVATE)
    if (prefs.getBoolean("asked_exact_alarm", false)) return
    prefs.edit().putBoolean("asked_exact_alarm", true).apply()
    runCatching {
        context.startActivity(
            Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

@Composable
internal fun MainRoute(
    viewModel: MainViewModel,
    onOpenScenarios: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refreshCapabilities()
    }

    // Ask for location as soon as the screen appears; the editor wants the current position as
    // its default, and the checklist row is too easy to overlook. The flag keeps a denial from
    // re-prompting on every recomposition.
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refreshCapabilities()
    }
    var askedForLocationOnLaunch by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!uiState.permissionGranted && !askedForLocationOnLaunch) {
            askedForLocationOnLaunch = true
            locationPermissionLauncher.launch(locationPermissions())
        }
    }

    // The default fix is only meaningful once permission exists. Keying on the flag also covers a
    // grant from the checklist row or from Settings while the app was backgrounded.
    LaunchedEffect(uiState.permissionGranted) {
        if (uiState.permissionGranted) {
            viewModel.useCurrentLocationAsDefault()
        }
    }

    LaunchedEffect(uiState.message) {
        uiState.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    MainScreen(
        state = uiState,
        actions = MainActions(
            onMapPointSelected = viewModel::onMapPointSelected,
            onCoordinateInput = viewModel::onCoordinateInput,
            onModeChanged = viewModel::onModeChanged,
            onTravelSpeedChanged = viewModel::onTravelSpeedChanged,
            onEndBehaviorChanged = viewModel::onEndBehaviorChanged,
            onRouteSpeedMultiplierChanged = viewModel::onRouteSpeedMultiplierChanged,
            onUndoWaypoint = viewModel::onUndoLastWaypoint,
            onClearRoute = viewModel::onClearRoute,
            onLoadSampleRoute = viewModel::loadSampleRoute,
            onSelectWgsPoint = viewModel::selectWgsPoint,
            onSearchPlaces = viewModel::searchPlaces,
            onSelectPlace = viewModel::selectPlace,
            onTogglePlaceFavorite = viewModel::togglePlaceFavorite,
            onSaveFavorite = { name, group, onSaved -> viewModel.saveFavorite(name, group, onSaved) },
            onRemoveFavorite = viewModel::removeFavorite,
            onPickFavorite = viewModel::pickFavorite,
            onStart = viewModel::startMock,
            onStop = viewModel::stopMock,
            onRequestPermissions = { permissionLauncher.launch(requiredPermissions()) },
            onOpenDeveloperOptions = { openDeveloperOptions(context) },
            onOpenBatterySettings = { openBatteryOptimizationSettings(context) },
            onOpenNotificationSettings = { openNotificationSettings(context) },
            onOpenScenarios = onOpenScenarios,
            onOpenHistory = onOpenHistory,
        ),
        snackbarHostState = snackbarHostState,
    )
}

private fun locationPermissions(): Array<String> = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

private fun requiredPermissions(): Array<String> = buildList {
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(Manifest.permission.POST_NOTIFICATIONS)
    }
}.toTypedArray()

private fun openDeveloperOptions(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        val target = if (intent.resolveActivity(context.packageManager) != null) intent else fallback
        context.startActivity(target)
    } catch (_: ActivityNotFoundException) {
        startActivitySafely(context, fallback)
    }
}

private fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = "package:${context.packageName}".toUri()
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    try {
        val target = if (intent.resolveActivity(context.packageManager) != null) intent else fallback
        context.startActivity(target)
    } catch (_: ActivityNotFoundException) {
        startActivitySafely(context, fallback)
    }
}

private fun openBatteryOptimizationSettings(context: Context) {
    val packageUri = Uri.parse("package:${context.packageName}")
    val requestIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
        data = packageUri
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val listIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = packageUri
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    try {
        val target = when {
            requestIntent.resolveActivity(context.packageManager) != null -> requestIntent
            listIntent.resolveActivity(context.packageManager) != null -> listIntent
            else -> fallback
        }
        context.startActivity(target)
    } catch (_: Exception) {
        // The fallback can itself be unresolvable on heavily stripped OEM builds; crashing the
        // app is worse than doing nothing and leaving the user in the current screen.
        startActivitySafely(context, fallback)
    }
}

private fun startActivitySafely(context: Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // No settings activity handled the intent.
    }
}
