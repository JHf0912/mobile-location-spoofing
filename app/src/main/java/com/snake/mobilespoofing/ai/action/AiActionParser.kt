package com.snake.mobilespoofing.ai.action

import com.snake.mobilespoofing.ai.jsonObjectCandidates
import com.snake.mobilespoofing.ai.AiMemoryPolicy
import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.GeoPoint
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Reads the JSON reply of the AI 操作助手 into an [AiPlan].
 *
 * Expected shape (one JSON object, possibly inside a ```json fence or surrounded by prose):
 *
 * ```json
 * {"reply":"好的，已为你设置坐标点。","actions":[{"name":"set_point","args":{"latitude":32.4698,"longitude":119.9402}}]}
 * ```
 *
 * The parser is deliberately total: malformed text, an unknown action, or any invalid argument
 * makes [parsePlan] return null instead of throwing (the detailed reasons are in
 * [parseResult]). A plan is rejected **as a whole** if any one action is unknown or invalid — the
 * UI never executes half of a half-understood plan.
 *
 * All accepted values are normalised before they reach the UI: enum-like strings are trimmed and
 * uppercased (`"walking"` -> `"WALKING"`), surrounding spaces are trimmed from names and text,
 * and every parsed [GeoPoint] is stamped [CoordType.WGS84]. Field aliases (`lat`/`lng`,
 * `speedName`, `end_behavior`, …) are accepted so a slightly sloppy model output still works.
 */
object AiActionParser {

    /** Upper bound on actions in one plan; a normal reply has 1–5. */
    const val MAX_ACTIONS = 32

    /** Null when unparseable/invalid; never throws. */
    fun parsePlan(raw: String): AiPlan? = parseResult(raw).plan

    /** Exception-free parse with the human-readable reasons when the reply is rejected. */
    fun parseResult(raw: String): AiActionParseResult {
        if (raw.isBlank()) return failure("回复为空")
        val candidates = jsonObjectCandidates(raw)
        if (candidates.isEmpty()) {
            return failure("回复中没有找到完整的 JSON 对象（需要 {...}）")
        }
        var lastJsonError: String? = null
        for (candidate in candidates) {
            val root = try {
                JSONObject(candidate)
            } catch (e: JSONException) {
                if (lastJsonError == null) lastJsonError = e.message
                continue
            }
            // Nested objects (a point, an args block) are also candidates; only an object with
            // reply/actions is a plan envelope. Try those in the order they appear.
            if (!root.has("reply") && !root.has("actions")) continue
            return readPlan(root)
        }
        return failure(
            if (lastJsonError != null) "JSON 格式有误：$lastJsonError"
            else "没有找到包含 reply 或 actions 的 JSON 对象",
        )
    }

    private fun failure(message: String): AiActionParseResult =
        AiActionParseResult(plan = null, errors = listOf(message))

    private fun readPlan(root: JSONObject): AiActionParseResult {
        val errors = ArrayList<String>()

        val reply = when (val rawReply = root.opt("reply")) {
            null, JSONObject.NULL -> ""
            is String -> rawReply.trim()
            else -> {
                errors += "reply 必须是字符串"
                ""
            }
        }

        val rawActions = root.opt("actions")
        val memories = readMemories(root)
        if (rawActions == null || rawActions == JSONObject.NULL) {
            // A reply-only object is a valid conversational answer with nothing to execute.
            return if (errors.isEmpty()) AiActionParseResult(AiPlan(reply, memories = memories))
            else AiActionParseResult(plan = null, errors = errors)
        }
        if (rawActions !is JSONArray) {
            errors += "actions 必须是数组"
            return AiActionParseResult(plan = null, errors = errors)
        }
        if (rawActions.length() > MAX_ACTIONS) {
            errors += "actions 最多 $MAX_ACTIONS 个，当前 ${rawActions.length()} 个"
        }

        val actions = ArrayList<AppAiAction>(rawActions.length())
        for (index in 0 until rawActions.length()) {
            val item = rawActions.opt(index)
            if (item !is JSONObject) {
                errors += "actions[$index] 必须是 JSON 对象"
                continue
            }
            try {
                val action = readAction(item)
                val actionErrors = AiActionValidator.validate(action)
                if (actionErrors.isNotEmpty()) {
                    errors += actionErrors.map { "actions[$index]: $it" }
                } else {
                    actions += action
                }
            } catch (e: ActionFormatException) {
                errors += "actions[$index]: ${e.message}"
            }
        }

        if (errors.isNotEmpty()) return AiActionParseResult(plan = null, errors = errors)
        return AiActionParseResult(AiPlan(reply = reply, actions = actions, memories = memories))
    }

    /**
     * Optional `memory` (alias `memories`) array in a normal reply. It is additive: a malformed
     * memory field never rejects the rest of the plan, because memory extraction is best-effort.
     */
    private fun readMemories(root: JSONObject): List<String> {
        val raw = root.opt("memory") ?: root.opt("memories") ?: return emptyList()
        if (raw == JSONObject.NULL) return emptyList()
        val array = raw as? JSONArray ?: return emptyList()
        val values = ArrayList<String>(array.length())
        for (index in 0 until array.length()) {
            val value = array.opt(index) as? String ?: continue
            values += value
        }
        return AiMemoryPolicy.normalize(values).take(AiMemoryPolicy.MAX_PER_TURN)
    }

    private fun readAction(obj: JSONObject): AppAiAction {
        val rawName = (obj.opt("name") as? String) ?: (obj.opt("action") as? String)
            ?: throw ActionFormatException("缺少动作 name")
        val name = rawName.trim().lowercase().replace('-', '_').replace(' ', '_')
        if (name.isEmpty()) throw ActionFormatException("缺少动作 name")
        val args = readArgs(obj)

        return when (name) {
            AiActionNames.OPEN_TAB -> AppAiAction.OpenTab(normalizeEnum(requiredString(args, "tab")))
            AiActionNames.OPEN_SCREEN -> AppAiAction.OpenScreen(normalizeEnum(requiredString(args, "screen")))

            AiActionNames.SET_POINT -> {
                val point = requiredPoint(args)
                AppAiAction.SetPoint(point.latitude, point.longitude)
            }

            AiActionNames.SET_ROUTE -> AppAiAction.SetRoute(
                points = requiredPoints(args),
                speed = optionalEnum(args, "speed", "speedName", "speed_name"),
                endBehavior = optionalEnum(
                    args,
                    "endBehavior",
                    "end_behavior",
                    "endBehaviorName",
                    "end_behavior_name",
                ),
            )

            AiActionNames.ADD_WAYPOINT -> {
                val point = requiredPoint(args)
                AppAiAction.AddWaypoint(point.latitude, point.longitude)
            }

            AiActionNames.UNDO_WAYPOINT -> AppAiAction.UndoWaypoint
            AiActionNames.CLEAR_ROUTE -> AppAiAction.ClearRoute
            AiActionNames.SET_MODE -> AppAiAction.SetMode(normalizeEnum(requiredString(args, "mode")))
            AiActionNames.SET_SPEED -> AppAiAction.SetSpeed(normalizeEnum(requiredString(args, "speed")))
            AiActionNames.SET_END_BEHAVIOR -> AppAiAction.SetEndBehavior(
                normalizeEnum(
                    requiredString(
                        args,
                        "endBehavior",
                        "end_behavior",
                        "endBehaviorName",
                        "end_behavior_name",
                    ),
                ),
            )

            AiActionNames.USE_CURRENT_LOCATION -> AppAiAction.UseCurrentLocation
            AiActionNames.START_MOCK -> AppAiAction.StartMock
            AiActionNames.STOP_MOCK -> AppAiAction.StopMock
            AiActionNames.GET_STATUS -> AppAiAction.GetStatus
            AiActionNames.ADD_FAVORITE -> AppAiAction.AddFavorite(requiredString(args, "name", "title"))
            AiActionNames.LIST_FAVORITES -> AppAiAction.ListFavorites
            AiActionNames.DELETE_FAVORITE -> AppAiAction.DeleteFavorite(requiredString(args, "name", "title"))
            AiActionNames.SAVE_SCENARIO -> AppAiAction.SaveScenario(requiredString(args, "name", "title"))
            AiActionNames.LIST_SCENARIOS -> AppAiAction.ListScenarios
            AiActionNames.LOAD_SCENARIO -> AppAiAction.LoadScenario(requiredString(args, "name", "title"))
            AiActionNames.DELETE_SCENARIO -> AppAiAction.DeleteScenario(requiredString(args, "name", "title"))
            AiActionNames.SHOW_HISTORY -> AppAiAction.ShowHistory
            AiActionNames.CLEAR_HISTORY -> AppAiAction.ClearHistory
            AiActionNames.DIAGNOSE -> AppAiAction.Diagnose
            AiActionNames.OPEN_CHAT -> AppAiAction.OpenChat(
                optionalString(args, "nickname", "nickName", "name")?.takeIf { it.isNotBlank() },
            )
            AiActionNames.SEND_CHAT_MESSAGE -> AppAiAction.SendChatMessage(
                nickname = requiredString(args, "nickname", "nickName"),
                text = requiredString(args, "text", "message"),
            )
            AiActionNames.ADD_FRIEND -> AppAiAction.AddFriend(
                query = requiredString(
                    args,
                    "query",
                    "nickname",
                    "nickName",
                    "name",
                    "userCode",
                    "user_code",
                    "userId",
                    "user_id",
                ),
            )
            AiActionNames.OPEN_GROUP_CHAT -> AppAiAction.OpenGroupChat(
                group = requiredString(args, "group", "groupName", "group_name", "name"),
            )
            AiActionNames.SEND_GROUP_MESSAGE -> AppAiAction.SendGroupMessage(
                group = requiredString(args, "group", "groupName", "group_name", "name"),
                text = requiredString(args, "text", "message", "content"),
            )
            AiActionNames.OPEN_ADMIN -> AppAiAction.OpenAdmin
            AiActionNames.LOGOUT -> AppAiAction.Logout
            AiActionNames.GENERATE_SCENARIO -> AppAiAction.GenerateScenario(
                requiredString(args, "text", "prompt", "description"),
            )

            else -> throw ActionFormatException("未知动作：$name")
        }
    }

    private fun readArgs(obj: JSONObject): JSONObject {
        val raw = when {
            obj.has("args") -> obj.opt("args")
            obj.has("arguments") -> obj.opt("arguments")
            else -> return JSONObject()
        }
        return when (raw) {
            null, JSONObject.NULL -> JSONObject()
            is JSONObject -> raw
            is String -> try {
                JSONObject(raw)
            } catch (_: JSONException) {
                throw ActionFormatException("args 不是合法的 JSON 对象")
            }
            else -> throw ActionFormatException("args 必须是 JSON 对象")
        }
    }

    private fun normalizeEnum(raw: String): String =
        raw.trim().trim('\'', '"', '`').trim().uppercase().replace('-', '_').replace(' ', '_')

    private fun requiredString(args: JSONObject, vararg keys: String): String {
        for (key in keys) {
            if (!args.has(key)) continue
            val value = args.opt(key)
            if (value == null || value == JSONObject.NULL) {
                throw ActionFormatException("参数 $key 不能为 null")
            }
            return when (value) {
                is String -> value.trim()
                is Number, is Boolean -> value.toString()
                else -> throw ActionFormatException("参数 $key 必须是字符串")
            }
        }
        throw ActionFormatException("缺少参数 ${keys.first()}")
    }

    private fun optionalString(args: JSONObject, vararg keys: String): String? {
        for (key in keys) {
            if (!args.has(key)) continue
            val value = args.opt(key)
            if (value == null || value == JSONObject.NULL) return null
            return when (value) {
                is String -> value.trim()
                is Number, is Boolean -> value.toString()
                else -> throw ActionFormatException("参数 $key 必须是字符串")
            }
        }
        return null
    }

    private fun optionalEnum(args: JSONObject, vararg keys: String): String? =
        optionalString(args, *keys)?.takeIf { it.isNotBlank() }?.let(::normalizeEnum)

    private fun numberValue(value: Any?, label: String): Double = when (value) {
        is Number -> value.toDouble()
        is String -> value.trim().toDoubleOrNull()
            ?: throw ActionFormatException("$label 必须是数字")
        else -> throw ActionFormatException("$label 必须是数字")
    }

    private fun requiredNumber(args: JSONObject, vararg keys: String): Double {
        for (key in keys) {
            if (args.has(key)) return numberValue(args.opt(key), "参数 $key")
        }
        throw ActionFormatException("缺少参数 ${keys.first()}")
    }

    private fun requiredPoint(args: JSONObject): GeoPoint {
        val latitude = requiredNumber(args, "latitude", "lat")
        val longitude = requiredNumber(args, "longitude", "lng", "lon")
        return GeoPoint(latitude, longitude, CoordType.WGS84)
    }

    private fun requiredPoints(args: JSONObject): List<GeoPoint> {
        val raw = when {
            args.has("points") -> args.opt("points")
            args.has("waypoints") -> args.opt("waypoints")
            else -> throw ActionFormatException("缺少参数 points")
        }
        if (raw == null || raw == JSONObject.NULL) throw ActionFormatException("缺少参数 points")
        val array = raw as? JSONArray ?: throw ActionFormatException("参数 points 必须是数组")
        val points = ArrayList<GeoPoint>(array.length())
        for (index in 0 until array.length()) {
            val item = array.opt(index)
            points += when (item) {
                is JSONObject -> {
                    val latitude = requiredNumber(item, "latitude", "lat")
                    val longitude = requiredNumber(item, "longitude", "lng", "lon")
                    GeoPoint(latitude, longitude, CoordType.WGS84)
                }

                is JSONArray -> {
                    if (item.length() < 2) {
                        throw ActionFormatException("points[$index] 必须是 [latitude, longitude] 两个数字")
                    }
                    val latitude = numberValue(item.opt(0), "points[$index][0]")
                    val longitude = numberValue(item.opt(1), "points[$index][1]")
                    GeoPoint(latitude, longitude, CoordType.WGS84)
                }

                else -> throw ActionFormatException("points[$index] 必须是包含 latitude/longitude 的对象或数组")
            }
        }
        return points
    }

    private class ActionFormatException(message: String) : Exception(message)
}
