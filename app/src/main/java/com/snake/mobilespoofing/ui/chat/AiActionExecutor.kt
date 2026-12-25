package com.snake.mobilespoofing.ui.chat

import com.snake.mobilespoofing.ai.AiDiagnosis
import com.snake.mobilespoofing.ai.AiMemoryPolicy
import com.snake.mobilespoofing.ai.DiagnosticsSnapshot
import com.snake.mobilespoofing.ai.action.AiActionValidator
import com.snake.mobilespoofing.ai.action.AppAiAction
import com.snake.mobilespoofing.core.data.ScenarioCodec
import com.snake.mobilespoofing.core.geo.EndBehavior
import com.snake.mobilespoofing.core.geo.TravelSpeeds
import com.snake.mobilespoofing.core.model.FavoriteItem
import com.snake.mobilespoofing.core.model.GeoPoint
import com.snake.mobilespoofing.core.model.SessionState
import com.snake.mobilespoofing.ui.AppScreen
import com.snake.mobilespoofing.ui.AppTab
import com.snake.mobilespoofing.ui.MainUiState
import com.snake.mobilespoofing.ui.MainViewModel
import com.snake.mobilespoofing.ui.SimulationMode
import com.snake.mobilespoofing.core.data.ScenarioEntity
import java.util.Locale
import kotlinx.coroutines.CancellationException

/** What executing one [AppAiAction] produced: a short Chinese line for the assistant bubble. */
data class AiActionResult(val ok: Boolean, val message: String)

/**
 * Executes [AppAiAction]s against the operations [MainViewModel] already owns.
 *
 * This is the only place that turns a parsed action into a side effect. It accepts exactly the
 * sealed [AppAiAction] types — there is no reflective dispatch and nothing outside the catalog
 * can be invoked. Each action is validated again with [AiActionValidator] before it runs.
 */
internal class AiActionExecutor(private val viewModel: MainViewModel) {

    suspend fun executeAll(actions: List<AppAiAction>): List<AiActionResult> =
        actions.map { execute(it) }

    suspend fun execute(action: AppAiAction): AiActionResult {
        if (!AiActionValidator.isValid(action)) {
            return AiActionResult(false, "动作参数无效，已跳过。")
        }
        return try {
            when (action) {
                is AppAiAction.OpenTab -> openTab(action)
                is AppAiAction.OpenScreen -> openScreen(action)
                is AppAiAction.SetPoint -> setPoint(action)
                is AppAiAction.SetRoute -> setRoute(action)
                is AppAiAction.AddWaypoint -> addWaypoint(action)
                AppAiAction.UndoWaypoint -> undoWaypoint()
                AppAiAction.ClearRoute -> {
                    viewModel.onClearRoute()
                    ok("已清空路线。")
                }
                is AppAiAction.SetMode -> setMode(action)
                is AppAiAction.SetSpeed -> setSpeed(action)
                is AppAiAction.SetEndBehavior -> setEndBehavior(action)
                AppAiAction.UseCurrentLocation -> useCurrentLocation()
                AppAiAction.StartMock -> startMock()
                AppAiAction.StopMock -> {
                    viewModel.stopMock()
                    ok("已请求停止模拟。")
                }
                AppAiAction.GetStatus -> AiActionResult(true, AiActionText.stateSummary(viewModel.uiState.value))
                is AppAiAction.AddFavorite -> addFavorite(action)
                AppAiAction.ListFavorites -> AiActionResult(true, AiActionText.favoriteList(viewModel.uiState.value.favorites))
                is AppAiAction.DeleteFavorite -> deleteFavorite(action)
                is AppAiAction.SaveScenario -> saveScenario(action)
                AppAiAction.ListScenarios -> AiActionResult(true, AiActionText.scenarioList(viewModel.uiState.value.scenarios))
                is AppAiAction.LoadScenario -> loadScenario(action)
                is AppAiAction.DeleteScenario -> deleteScenario(action)
                AppAiAction.ShowHistory -> {
                    val count = viewModel.uiState.value.runRecords.size
                    viewModel.navigateTo(AppScreen.HISTORY)
                    ok("已打开历史记录（共 $count 条）。")
                }
                AppAiAction.ClearHistory -> {
                    viewModel.clearRunRecords()
                    ok("已清空历史记录。")
                }
                AppAiAction.Diagnose -> AiActionResult(true, diagnose())
                is AppAiAction.OpenChat -> openChat(action)
                is AppAiAction.SendChatMessage -> sendChatMessage(action)
                is AppAiAction.AddFriend -> addFriend(action)
                is AppAiAction.OpenGroupChat -> openGroupChat(action)
                is AppAiAction.SendGroupMessage -> sendGroupMessage(action)
                AppAiAction.OpenAdmin -> {
                    viewModel.navigateTo(AppScreen.ADMIN)
                    ok("已打开管理入口。")
                }
                AppAiAction.Logout -> {
                    viewModel.logout()
                    ok("已退出登录。")
                }
                is AppAiAction.GenerateScenario -> generateScenario(action)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AiActionResult(false, "执行失败：${e.message?.takeIf { it.isNotBlank() } ?: "未知错误"}")
        }
    }

    private fun ok(message: String) = AiActionResult(true, message)

    private fun fail(message: String) = AiActionResult(false, message)

    private fun openTab(action: AppAiAction.OpenTab): AiActionResult {
        val tab = AppTab.entries.firstOrNull { it.name == action.tab }
            ?: return fail("未知的 Tab：${action.tab}")
        viewModel.onTabSelected(tab)
        return ok("已切换到「${tab.name}」Tab。")
    }

    private fun openScreen(action: AppAiAction.OpenScreen): AiActionResult = when (action.screen) {
        "SCENARIOS" -> { viewModel.navigateTo(AppScreen.SCENARIOS); ok("已打开场景库。") }
        "HISTORY" -> { viewModel.navigateTo(AppScreen.HISTORY); ok("已打开历史记录。") }
        "LOGIN" -> { viewModel.navigateTo(AppScreen.LOGIN); ok("已打开登录页。") }
        "ADMIN" -> { viewModel.navigateTo(AppScreen.ADMIN); ok("已打开管理入口。") }
        "SCENE_GEN" -> { viewModel.navigateTo(AppScreen.AI); ok("已打开场景生成。") }
        "SETTINGS" -> {
            viewModel.onTabSelected(AppTab.ME)
            ok("已打开「我的」页面，设置入口在页面内。")
        }
        else -> fail("未知的页面：${action.screen}")
    }

    private fun setPoint(action: AppAiAction.SetPoint): AiActionResult {
        viewModel.aiSetPoint(action.latitude, action.longitude)
        return ok("已设置模拟定位点：${coord(action.latitude, action.longitude)}（单点模式）。")
    }

    private fun setRoute(action: AppAiAction.SetRoute): AiActionResult {
        val speed = action.speed?.let { name -> TravelSpeeds.entries.firstOrNull { it.name == name } }
        val end = action.endBehavior?.let { name -> EndBehavior.entries.firstOrNull { it.name == name } }
        viewModel.aiSetRoute(action.points, speed, end)
        val extras = buildList {
            speed?.let { add("速度 ${it.name}") }
            end?.let { add("终点行为 ${it.name}") }
        }
        val suffix = if (extras.isEmpty()) "" else "，${extras.joinToString("，")}"
        return ok("已设置路线：${action.points.size} 个途经点$suffix。")
    }

    private fun addWaypoint(action: AppAiAction.AddWaypoint): AiActionResult {
        val added = viewModel.aiAddWaypoint(action.latitude, action.longitude)
        return if (added) {
            ok("已添加途经点 ${coord(action.latitude, action.longitude)}。")
        } else {
            fail("途经点已达上限，未添加。")
        }
    }

    private fun undoWaypoint(): AiActionResult {
        val before = viewModel.uiState.value.routeWaypoints.size
        if (before == 0) return fail("当前没有可撤销的途经点。")
        viewModel.onUndoLastWaypoint()
        return ok("已撤销最后一个途经点（剩余 ${before - 1} 个）。")
    }

    private fun setMode(action: AppAiAction.SetMode): AiActionResult {
        val mode = SimulationMode.entries.firstOrNull { it.name == action.mode }
            ?: return fail("未知的模式：${action.mode}")
        viewModel.onModeChanged(mode)
        return ok("已切换为${if (mode == SimulationMode.ROUTE) "路线" else "单点"}模式。")
    }

    private fun setSpeed(action: AppAiAction.SetSpeed): AiActionResult {
        val speed = TravelSpeeds.entries.firstOrNull { it.name == action.speed }
            ?: return fail("未知的速度：${action.speed}")
        viewModel.onTravelSpeedChanged(speed)
        return ok("已把速度设为 ${speed.name}。")
    }

    private fun setEndBehavior(action: AppAiAction.SetEndBehavior): AiActionResult {
        val behavior = EndBehavior.entries.firstOrNull { it.name == action.endBehavior }
            ?: return fail("未知的终点行为：${action.endBehavior}")
        viewModel.onEndBehaviorChanged(behavior)
        return ok("已把终点行为设为 ${behavior.name}。")
    }

    private suspend fun useCurrentLocation(): AiActionResult =
        if (viewModel.aiUseCurrentLocation()) {
            val point = viewModel.uiState.value.selectedPoint
            ok("已使用当前位置作为模拟定位点" + (point?.let { "：${coord(it.latitude, it.longitude)}" } ?: "") + "。")
        } else {
            fail("无法获取当前位置，请检查定位权限。")
        }

    private fun startMock(): AiActionResult {
        val before = viewModel.uiState.value.message
        viewModel.startMock()
        val after = viewModel.uiState.value
        val message = after.message
        if (message != null && message != before) return fail(message)
        return ok("已请求开始模拟。")
    }

    private suspend fun addFavorite(action: AppAiAction.AddFavorite): AiActionResult =
        if (viewModel.aiAddFavorite(action.name)) {
            viewModel.clearMessage()
            ok("已把当前模拟点保存为收藏「${action.name}」。")
        } else {
            fail("请先在单点模式下选择一个位置。")
        }

    private suspend fun deleteFavorite(action: AppAiAction.DeleteFavorite): AiActionResult =
        if (viewModel.aiDeleteFavorite(action.name)) ok("已删除收藏「${action.name}」。")
        else fail("未找到收藏「${action.name}」。")

    private fun saveScenario(action: AppAiAction.SaveScenario): AiActionResult =
        if (viewModel.aiSaveScenario(action.name)) ok("已保存场景「${action.name}」。")
        else fail("当前没有可保存的点位。")

    private fun loadScenario(action: AppAiAction.LoadScenario): AiActionResult =
        if (viewModel.aiLoadScenario(action.name)) ok("已载入场景「${action.name}」。")
        else fail("未找到场景「${action.name}」。")

    private fun deleteScenario(action: AppAiAction.DeleteScenario): AiActionResult =
        if (viewModel.aiDeleteScenario(action.name)) ok("已删除场景「${action.name}」。")
        else fail("未找到场景「${action.name}」。")

    private fun diagnose(): String {
        val state = viewModel.uiState.value
        val snapshot = DiagnosticsSnapshot(
            permissionGranted = state.permissionGranted,
            canMock = state.canMock,
            batteryWhitelisted = state.batteryWhitelisted,
            notificationsGranted = state.notificationsGranted,
            sessionPhase = state.session.phase.name,
            sessionReason = sessionReasonName(state),
            canStartSession = state.canStartSession,
        )
        val result = AiDiagnosis.ruleBasedDiagnosis(snapshot)
        return buildString {
            append(result.summary)
            if (result.causes.isNotEmpty()) {
                append("\n")
                append(result.causes.joinToString("\n") { "· $it" })
            }
        }
    }

    private fun sessionReasonName(state: MainUiState): String? = when (val session = state.session) {
        is com.snake.mobilespoofing.core.model.SessionState.Degraded -> session.reason.name
        is com.snake.mobilespoofing.core.model.SessionState.Error -> session.reason.name
        else -> null
    }

    private suspend fun openChat(action: AppAiAction.OpenChat): AiActionResult {
        val nickname = action.nickname?.trim()?.takeIf { it.isNotEmpty() }
        if (nickname == null) {
            viewModel.onTabSelected(AppTab.CHAT)
            return ok("已打开聊天。")
        }
        val result = viewModel.aiOpenChat(nickname)
        return AiActionResult(result.ok, result.message)
    }

    private suspend fun sendChatMessage(action: AppAiAction.SendChatMessage): AiActionResult {
        val text = action.text.trim()
        if (text.isEmpty()) return fail("消息内容为空。")
        val result = viewModel.aiSendChatMessage(action.nickname, text)
        return AiActionResult(result.ok, result.message)
    }

    private suspend fun addFriend(action: AppAiAction.AddFriend): AiActionResult {
        val result = viewModel.aiAddFriend(action.query)
        return AiActionResult(result.ok, result.message)
    }

    private suspend fun openGroupChat(action: AppAiAction.OpenGroupChat): AiActionResult {
        val result = viewModel.aiOpenGroupChat(action.group)
        return AiActionResult(result.ok, result.message)
    }

    private suspend fun sendGroupMessage(action: AppAiAction.SendGroupMessage): AiActionResult {
        val text = action.text.trim()
        if (text.isEmpty()) return fail("消息内容为空。")
        val result = viewModel.aiSendGroupMessage(action.group, text)
        return AiActionResult(result.ok, result.message)
    }

    private suspend fun generateScenario(action: AppAiAction.GenerateScenario): AiActionResult {
        val outcome = viewModel.aiGenerateScenario(action.text)
        val draft = outcome.draft
        return if (draft != null) {
            viewModel.aiPublishScenarioDraft(draft)
            ok("已生成场景草稿「${draft.name}」，可在对话里「载入主界面」或「保存为场景」。")
        } else {
            fail(outcome.error?.takeIf { it.isNotBlank() } ?: "场景生成失败。")
        }
    }

    private fun coord(latitude: Double, longitude: Double): String =
        String.format(Locale.ROOT, "%.5f, %.5f", latitude, longitude)
}

/**
 * Pure text helpers used by [AiActionExecutor] (and by the AI state summary prompt). Kept here
 * so they can be unit-tested without an Android runtime.
 */
object AiActionText {

    /** A plain-text snapshot of everything the model may want to know before deciding an action. */
    fun stateSummary(state: MainUiState): String = buildString {
        appendLine("当前 Tab：${state.currentTab.name}；当前页面：${state.currentScreen.name}")
        appendLine("模拟模式：${state.mode.name}")
        val selectedPoint = state.selectedPoint
        val placeLabel = state.selectedPointLabel?.trim().orEmpty()
        val placeAddress = state.selectedPointAddress?.trim().orEmpty()
        appendLine(
            "单点位置：" + when {
                selectedPoint == null -> "未设置"
                placeLabel.isNotEmpty() -> buildString {
                    append(placeLabel)
                    if (placeAddress.isNotEmpty() && placeAddress != placeLabel) append("，").append(placeAddress)
                    append("（").append(point(selectedPoint.latitude, selectedPoint.longitude)).append("）")
                }
                else -> point(selectedPoint.latitude, selectedPoint.longitude)
            },
        )
        val routeText = if (state.routeWaypoints.isEmpty()) {
            ""
        } else {
            val head = state.routeWaypoints.take(5).joinToString("；") { point(it.latitude, it.longitude) }
            val more = if (state.routeWaypoints.size > 5) "；…" else ""
            "（$head$more）"
        }
        appendLine("路线途经点：${state.routeWaypoints.size} 个$routeText")
        appendLine("速度：${state.travelSpeed.name}；到达终点后：${state.endBehavior.name}")
        appendLine("会话状态：${state.session.phase.name}")
        val livePoint = when (val session = state.session) {
            is SessionState.Running -> session.lastPointWgs84
            is SessionState.Degraded -> session.lastPointWgs84
            else -> null
        }
        if (livePoint != null) {
            appendLine("正在模拟的位置：${point(livePoint.latitude, livePoint.longitude)}")
        }
        appendLine(
            "环境：定位权限=${yesNo(state.permissionGranted)}，模拟位置应用=${yesNo(state.canMock)}，" +
                "电池白名单=${yesNo(state.batteryWhitelisted)}，通知权限=${yesNo(state.notificationsGranted)}，" +
                "可开始=${yesNo(state.canStartSession)}，可停止=${yesNo(state.canStop)}",
        )
        appendLine(
            "账号：" + (state.account.user?.let { "已登录（昵称 ${it.nickname}，id=${it.id}）" } ?: "未登录"),
        )
        appendLine("收藏：${state.favorites.size} 个" + names(state.favorites.map { it.name }))
        appendLine("场景：${state.scenarios.size} 个" + names(state.scenarios.map { it.name }))
        val friendNames = state.social.friends.map { it.nickname }.filter { it.isNotBlank() }
        if (friendNames.isNotEmpty()) {
            appendLine("已加载好友：${friendNames.size} 个" + names(friendNames))
        }
        val groupNames = state.social.conversations
            .filter { it.type == "group" }
            .map { it.name }
            .filter { it.isNotBlank() }
            .distinct()
        if (groupNames.isNotEmpty()) {
            appendLine("已加载群聊：${groupNames.size} 个" + names(groupNames))
        }
        if (state.chat.memories.isNotEmpty()) append(AiMemoryPolicy.promptBlock(state.chat.memories))
        appendLine("历史记录：${state.runRecords.size} 条")
        appendLine("待确认动作：${state.chat.pendingActions.size} 个")
    }

    fun favoriteList(favorites: List<FavoriteItem>): String {
        if (favorites.isEmpty()) return "还没有收藏。"
        return buildString {
            appendLine("收藏（${favorites.size}）：")
            favorites.forEachIndexed { index, item ->
                append("${index + 1}. ${item.name} — ${point(item.point.latitude, item.point.longitude)}")
                if (index != favorites.lastIndex) appendLine()
            }
        }
    }

    fun scenarioList(scenarios: List<ScenarioEntity>): String {
        if (scenarios.isEmpty()) return "还没有保存的场景。"
        return buildString {
            appendLine("场景（${scenarios.size}）：")
            scenarios.forEachIndexed { index, scenario ->
                val count = ScenarioCodec.decode(scenario.waypointsJson)?.size ?: 0
                append("${index + 1}. ${scenario.name} — ${scenario.mode} ${count} 点")
                if (index != scenarios.lastIndex) appendLine()
            }
        }
    }

    private fun names(names: List<String>): String =
        if (names.isEmpty()) "" else "：" + names.take(10).joinToString("、") + if (names.size > 10) "…" else ""

    private fun point(latitude: Double, longitude: Double): String =
        String.format(Locale.ROOT, "%.5f, %.5f", latitude, longitude)

    private fun yesNo(value: Boolean): String = if (value) "是" else "否"
}
