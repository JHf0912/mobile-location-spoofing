package com.snake.mobilespoofing.ai

import kotlinx.coroutines.CancellationException
import org.json.JSONObject

/**
 * The UI state fields the diagnosis needs, copied out of `MainUiState` so this layer stays
 * independent of Compose.
 *
 * [sessionPhase] is the `SessionPhase` name (`Idle`, `Starting`, `Running`, `Degraded`, `Stopping`,
 * `Error`); [sessionReason] is the degraded/error reason enum name, when there is one.
 */
data class DiagnosticsSnapshot(
    val permissionGranted: Boolean,
    val canMock: Boolean,
    val batteryWhitelisted: Boolean,
    val notificationsGranted: Boolean,
    val sessionPhase: String,
    val sessionReason: String? = null,
    val canStartSession: Boolean,
)

/** The concrete settings-screen action a diagnosis button can run. */
enum class DiagnosticAction {
    REQUEST_PERMISSIONS,
    OPEN_DEV_OPTIONS,
    OPEN_BATTERY,
    OPEN_NOTIFICATION,
    NONE,
}

/**
 * @property summary one-line explanation of the overall state
 * @property causes what is currently blocking a session (or why the live session is unhealthy)
 * @property nextActions button label -> action to run, in the order the user should try them
 */
data class DiagnosisResult(
    val summary: String,
    val causes: List<String>,
    val nextActions: List<Pair<String, DiagnosticAction>>,
)

/**
 * "AI 诊断": explains why the app cannot start a mock-location session (or what a live session's
 * degraded/error state means) and which settings screen to open next.
 *
 * [diagnose] uses the LLM when a client is supplied, asking for the same [DiagnosisResult] shape
 * as JSON. If no client exists (offline mode) or the model call / its JSON fails for any reason,
 * [ruleBasedDiagnosis] always returns a useful deterministic answer built from the snapshot. It
 * only ever points at normal Android settings (permission dialog, developer options, battery
 * optimisation, notification settings) — never root, hooks or detection evasion.
 */
object AiDiagnosis {

    suspend fun diagnose(snapshot: DiagnosticsSnapshot, client: LlmClient? = null): DiagnosisResult {
        if (client != null) {
            try {
                val response = client.complete(DIAGNOSIS_SYSTEM_PROMPT, buildDiagnosisUserMessage(snapshot))
                parseDiagnosisResponse(response)?.let { return it }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Any model failure falls through to the deterministic answer below.
            }
        }
        return ruleBasedDiagnosis(snapshot)
    }

    /**
     * The always-available deterministic diagnosis. Order: setup blockers first, then the session
     * phase's own explanation.
     */
    fun ruleBasedDiagnosis(snapshot: DiagnosticsSnapshot): DiagnosisResult {
        val causes = ArrayList<String>()
        val actions = ArrayList<Pair<String, DiagnosticAction>>()

        fun addAction(label: String, action: DiagnosticAction) {
            if (actions.none { it.second == action }) actions += label to action
        }

        if (!snapshot.permissionGranted) {
            causes += "未授予定位权限：系统不会把位置交给应用。"
            addAction("去授予定位权限", DiagnosticAction.REQUEST_PERMISSIONS)
        }
        if (!snapshot.canMock) {
            causes += "未选择模拟位置信息应用：请到开发者选项的「选择模拟位置信息应用」中选中本应用。"
            addAction("打开开发者选项", DiagnosticAction.OPEN_DEV_OPTIONS)
        }
        if (!snapshot.batteryWhitelisted) {
            causes += "未加入电池优化白名单：长时间模拟时系统可能限制后台运行。"
            addAction("打开电池优化设置", DiagnosticAction.OPEN_BATTERY)
        }
        if (!snapshot.notificationsGranted) {
            causes += "通知权限未授予：前台服务通知（含停止按钮）可能看不到，但不会阻止会话运行。"
            addAction("打开通知设置", DiagnosticAction.OPEN_NOTIFICATION)
        }

        val phase = normalizedPhase(snapshot.sessionPhase)
        val reason = reasonKey(snapshot.sessionReason)

        when (phase) {
            "Degraded" -> {
                causes += "会话处于降级运行：${degradedReasonText(reason)}"
                if (reason == "PermissionRevoked") {
                    addAction("去授予定位权限", DiagnosticAction.REQUEST_PERMISSIONS)
                }
            }

            "Error" -> {
                causes += "上一次会话出错：${errorReasonText(reason)}"
                when (reason) {
                    "PermissionDenied" -> addAction("去授予定位权限", DiagnosticAction.REQUEST_PERMISSIONS)
                    "MockAppNotSelected" -> addAction("打开开发者选项", DiagnosticAction.OPEN_DEV_OPTIONS)
                }
            }
        }

        val missingSetup = ArrayList<String>()
        if (!snapshot.permissionGranted) missingSetup += "定位权限"
        if (!snapshot.canMock) missingSetup += "模拟位置信息应用"

        val summary = when (phase) {
            "Running" -> "会话正在运行：模拟定位注入中。"
            "Starting" -> "会话正在启动，请稍候。"
            "Stopping" -> "会话正在停止，请稍候。"
            "Degraded" -> "会话处于降级运行：部分注入路径不可用，仍可停止会话。"
            "Error" -> "会话已停止并报错：${errorReasonText(reason)}"
            else -> when {
                missingSetup.isNotEmpty() ->
                    "当前还不能开始模拟定位：还缺 ${missingSetup.joinToString("、")}。"

                snapshot.canStartSession -> "设置已就绪，可以开始模拟定位。"
                snapshot.batteryWhitelisted ->
                    "设置已就绪，但还缺少可用的坐标或路线：请先在主界面选好位置。"

                else -> "主要设置已就绪；建议先把应用加入电池优化白名单，并在主界面选好坐标或路线。"
            }
        }

        return DiagnosisResult(summary = summary, causes = causes, nextActions = actions)
    }

    /** Parses the model's JSON reply; null means "not usable, use the deterministic answer". */
    internal fun parseDiagnosisResponse(raw: String): DiagnosisResult? {
        val json = extractFirstJsonObject(raw) ?: return null
        val root = try {
            JSONObject(json)
        } catch (_: Exception) {
            return null
        }
        val summary = root.optString("summary").trim()
        if (summary.isEmpty()) return null

        val causes = ArrayList<String>()
        root.optJSONArray("causes")?.let { array ->
            for (index in 0 until array.length()) {
                val item = array.opt(index) as? String ?: continue
                if (item.isNotBlank()) causes += item.trim()
            }
        }

        val actions = ArrayList<Pair<String, DiagnosticAction>>()
        root.optJSONArray("nextActions")?.let { array ->
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val label = item.optString("label").trim()
                val actionName = item.optString("action").trim().uppercase()
                val action = DiagnosticAction.entries.firstOrNull { it.name == actionName } ?: continue
                if (label.isNotEmpty() && action != DiagnosticAction.NONE) {
                    actions += label to action
                }
            }
        }

        return DiagnosisResult(summary = summary, causes = causes, nextActions = actions)
    }
}

private const val DIAGNOSIS_SYSTEM_PROMPT: String = """你是 Android 模拟定位开发者测试工具的「AI 诊断」助手。根据运行状态快照，用中文解释当前为什么不能开始模拟定位、或会话出了什么问题，并给出下一步建议。

只输出一个 JSON 对象，不要输出其他文字：
{"summary":"一句话总结当前状态","causes":["可能原因"],"nextActions":[{"label":"用户可点击的按钮文字","action":"REQUEST_PERMISSIONS|OPEN_DEV_OPTIONS|OPEN_BATTERY|OPEN_NOTIFICATION|NONE"}]}

字段含义：permissionGranted=是否已授予定位权限；canMock=是否已在开发者选项的「选择模拟位置信息应用」里选中本应用；batteryWhitelisted=是否已加入电池优化白名单；notificationsGranted=是否已授予通知权限；sessionPhase=会话阶段（Idle/Starting/Running/Degraded/Stopping/Error）；sessionReason=降级或错误原因枚举名；canStartSession=当前是否满足开始条件。

规则：
- causes 最多 4 条，每条简短中文；没有问题时可以是空数组。
- nextActions 的 action 只能是上述五个值之一；没有可执行操作时给空数组，不要编造按钮。
- 只能建议授予权限、打开开发者选项选择模拟位置信息应用、打开电池优化设置、打开通知设置等正常设置操作。
- 不得建议 root、越狱、hook、注入、绕过系统检测或隐藏模拟痕迹。"""

private fun buildDiagnosisUserMessage(snapshot: DiagnosticsSnapshot): String =
    JSONObject()
        .put("permissionGranted", snapshot.permissionGranted)
        .put("canMock", snapshot.canMock)
        .put("batteryWhitelisted", snapshot.batteryWhitelisted)
        .put("notificationsGranted", snapshot.notificationsGranted)
        .put("sessionPhase", snapshot.sessionPhase)
        .put("sessionReason", snapshot.sessionReason ?: JSONObject.NULL)
        .put("canStartSession", snapshot.canStartSession)
        .toString()

private fun normalizedPhase(raw: String): String = when {
    raw.contains("Degraded", ignoreCase = true) -> "Degraded"
    raw.contains("Error", ignoreCase = true) -> "Error"
    raw.contains("Starting", ignoreCase = true) -> "Starting"
    raw.contains("Running", ignoreCase = true) -> "Running"
    raw.contains("Stopping", ignoreCase = true) -> "Stopping"
    else -> "Idle"
}

private fun reasonKey(raw: String?): String =
    raw?.trim()?.substringAfterLast('.')?.trim().orEmpty()

private fun degradedReasonText(reason: String): String = when (reason) {
    "PushRejected" -> "系统拒绝了位置推送。"
    "PermissionRevoked" -> "定位权限已被撤销，注入无法继续。"
    "ProviderConflict" -> "模拟位置提供者发生冲突，部分注入路径不可用。"
    "EngineTimeout" -> "定位引擎响应超时。"
    "" -> "注入路径出现异常（未提供具体原因）。"
    else -> "降级原因：$reason。"
}

private fun errorReasonText(reason: String): String = when (reason) {
    "MissingSpec" -> "缺少可用的模拟参数（还没有选好坐标或路线）。"
    "PermissionDenied" -> "定位权限被拒绝。"
    "MockAppNotSelected" -> "未在开发者选项的「选择模拟位置信息应用」中选中本应用。"
    "EngineStartFailed" -> "定位引擎启动失败。"
    "SourceInvalid" -> "运动源参数无效。"
    "TooManyConsecutiveFailures" -> "连续注入失败次数过多，会话已停止。"
    "ServiceStartFailed" -> "前台服务启动失败。"
    "TeardownTimeout" -> "上一次会话的清理超时，仍在等待系统释放模拟位置提供者。"
    "Unknown" -> "发生未知错误。"
    "" -> "未提供具体错误原因。"
    else -> "错误原因：$reason。"
}
