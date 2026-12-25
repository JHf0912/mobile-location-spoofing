package com.snake.mobilespoofing.ai.action

/**
 * Semantic validation of a single [AppAiAction] after it has been parsed (or constructed by the
 * local parser / tests). Every rule the executor relies on lives here:
 *
 *  - coordinates are finite and inside the WGS84 range ([-90,90] / [-180,180]);
 *  - a route has 2..50 points;
 *  - mode, speed, endBehavior, tab and screen use the exact legal names;
 *  - text/name fields are non-blank and bounded in length.
 *
 * [validate] returns every error (an empty list means valid) instead of throwing, so callers can
 * surface the first problem or log all of them. The parser rejects a whole plan if any action
 * fails validation.
 */
object AiActionValidator {

    const val MIN_ROUTE_POINTS = 2
    const val MAX_ROUTE_POINTS = 50
    const val MAX_TEXT_LENGTH = 500
    const val MAX_NAME_LENGTH = 40
    const val MAX_NICKNAME_LENGTH = 40
    const val MAX_GROUP_NAME_LENGTH = 40

    fun isValid(action: AppAiAction): Boolean = validate(action).isEmpty()

    fun validateAll(actions: List<AppAiAction>): List<String> =
        actions.flatMapIndexed { index, action ->
            validate(action).map { "actions[$index]: $it" }
        }

    fun validate(action: AppAiAction): List<String> {
        val errors = ArrayList<String>()

        fun checkPoint(label: String, latitude: Double, longitude: Double) {
            if (!latitude.isFinite()) {
                errors += "$label 纬度不是有限数值"
            } else if (latitude < -90.0 || latitude > 90.0) {
                errors += "$label 纬度超出范围 [-90, 90]：$latitude"
            }
            if (!longitude.isFinite()) {
                errors += "$label 经度不是有限数值"
            } else if (longitude < -180.0 || longitude > 180.0) {
                errors += "$label 经度超出范围 [-180, 180]：$longitude"
            }
        }

        fun checkName(label: String, name: String) {
            val trimmed = name.trim()
            if (trimmed.isEmpty()) errors += "$label 不能为空"
            if (trimmed.length > MAX_NAME_LENGTH) errors += "$label 不能超过 $MAX_NAME_LENGTH 个字符"
        }

        fun checkText(label: String, text: String) {
            if (text.isBlank()) errors += "$label 不能为空"
            if (text.length > MAX_TEXT_LENGTH) errors += "$label 不能超过 $MAX_TEXT_LENGTH 个字符"
        }

        when (action) {
            is AppAiAction.OpenTab -> if (action.tab !in AiActionCatalog.TABS) {
                errors += "tab 无效：\"${action.tab}\"（可选：${AiActionCatalog.TABS.joinToString("/")}）"
            }

            is AppAiAction.OpenScreen -> if (action.screen !in AiActionCatalog.SCREENS) {
                errors += "screen 无效：\"${action.screen}\"（可选：${AiActionCatalog.SCREENS.joinToString("/")}）"
            }

            is AppAiAction.SetPoint -> checkPoint("坐标点", action.latitude, action.longitude)

            is AppAiAction.AddWaypoint -> checkPoint("途经点", action.latitude, action.longitude)

            is AppAiAction.SetRoute -> {
                if (action.points.size < MIN_ROUTE_POINTS) {
                    errors += "路线至少需要 $MIN_ROUTE_POINTS 个坐标点，当前 ${action.points.size} 个"
                }
                if (action.points.size > MAX_ROUTE_POINTS) {
                    errors += "路线最多 $MAX_ROUTE_POINTS 个坐标点，当前 ${action.points.size} 个"
                }
                action.points.forEachIndexed { index, point ->
                    checkPoint("第 ${index + 1} 个坐标点", point.latitude, point.longitude)
                }
                val speed = action.speed
                if (speed != null && speed !in AiActionCatalog.SPEEDS) {
                    errors += "speed 无效：\"$speed\"（可选：${AiActionCatalog.SPEEDS.joinToString("/")}）"
                }
                val endBehavior = action.endBehavior
                if (endBehavior != null && endBehavior !in AiActionCatalog.END_BEHAVIORS) {
                    errors += "endBehavior 无效：\"$endBehavior\"（可选：${AiActionCatalog.END_BEHAVIORS.joinToString("/")}）"
                }
            }

            AppAiAction.UndoWaypoint,
            AppAiAction.ClearRoute,
            AppAiAction.UseCurrentLocation,
            AppAiAction.StartMock,
            AppAiAction.StopMock,
            AppAiAction.GetStatus,
            AppAiAction.ListFavorites,
            AppAiAction.ListScenarios,
            AppAiAction.ShowHistory,
            AppAiAction.ClearHistory,
            AppAiAction.Diagnose,
            AppAiAction.OpenAdmin,
            AppAiAction.Logout,
            -> Unit

            is AppAiAction.SetMode -> if (action.mode !in AiActionCatalog.MODES) {
                errors += "mode 无效：\"${action.mode}\"（可选：${AiActionCatalog.MODES.joinToString("/")}）"
            }

            is AppAiAction.SetSpeed -> if (action.speed !in AiActionCatalog.SPEEDS) {
                errors += "speed 无效：\"${action.speed}\"（可选：${AiActionCatalog.SPEEDS.joinToString("/")}）"
            }

            is AppAiAction.SetEndBehavior -> if (action.endBehavior !in AiActionCatalog.END_BEHAVIORS) {
                errors += "endBehavior 无效：\"${action.endBehavior}\"（可选：${AiActionCatalog.END_BEHAVIORS.joinToString("/")}）"
            }

            is AppAiAction.AddFavorite -> checkName("收藏名称", action.name)
            is AppAiAction.DeleteFavorite -> checkName("收藏名称", action.name)
            is AppAiAction.SaveScenario -> checkName("场景名称", action.name)
            is AppAiAction.LoadScenario -> checkName("场景名称", action.name)
            is AppAiAction.DeleteScenario -> checkName("场景名称", action.name)

            is AppAiAction.OpenChat -> {
                val nickname = action.nickname
                if (nickname != null) {
                    if (nickname.isBlank()) errors += "昵称不能为空"
                    else if (nickname.length > MAX_NICKNAME_LENGTH) {
                        errors += "昵称不能超过 $MAX_NICKNAME_LENGTH 个字符"
                    }
                }
            }

            is AppAiAction.SendChatMessage -> {
                if (action.nickname.isBlank()) errors += "昵称不能为空"
                if (action.nickname.length > MAX_NICKNAME_LENGTH) {
                    errors += "昵称不能超过 $MAX_NICKNAME_LENGTH 个字符"
                }
                checkText("消息内容", action.text)
            }

            is AppAiAction.AddFriend -> {
                if (action.query.isBlank()) errors += "好友昵称或用户 ID 不能为空"
                if (action.query.length > MAX_NICKNAME_LENGTH) {
                    errors += "好友昵称或用户 ID 不能超过 $MAX_NICKNAME_LENGTH 个字符"
                }
            }

            is AppAiAction.OpenGroupChat -> {
                if (action.group.isBlank()) errors += "群聊名称不能为空"
                if (action.group.length > MAX_GROUP_NAME_LENGTH) {
                    errors += "群聊名称不能超过 $MAX_GROUP_NAME_LENGTH 个字符"
                }
            }

            is AppAiAction.SendGroupMessage -> {
                if (action.group.isBlank()) errors += "群聊名称不能为空"
                if (action.group.length > MAX_GROUP_NAME_LENGTH) {
                    errors += "群聊名称不能超过 $MAX_GROUP_NAME_LENGTH 个字符"
                }
                checkText("消息内容", action.text)
            }

            is AppAiAction.GenerateScenario -> checkText("场景描述", action.text)
        }

        return errors
    }
}
