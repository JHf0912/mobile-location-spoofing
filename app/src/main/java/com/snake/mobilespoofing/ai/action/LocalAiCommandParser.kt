package com.snake.mobilespoofing.ai.action

import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.GeoPoint

/**
 * Deterministic, offline keyword parser for the app-action vocabulary.
 *
 * This is the no-LLM fallback: a handful of obvious Chinese commands ("开始模拟", "清空路线",
 * "去聊天", "看状态", "定位到 32.4698, 119.9402") are recognised without any network call.
 * [parse] returns null when nothing matches so the caller can fall through to the LLM path or
 * to the plain chat answer.
 *
 * It is intentionally conservative: every action it returns is checked by [AiActionValidator], so
 * an out-of-range coordinate sentence yields null rather than a "successful" invalid action.
 */
object LocalAiCommandParser {

    fun parse(text: String): AiPlan? {
        val input = text.trim()
        if (input.isEmpty()) return null

        parseGenerateScenario(input)?.let { return it }
        parseRoute(input)?.let { return it }
        parsePoint(input)?.let { return it }
        parseAddFriend(input)?.let { return it }
        parseGroupMessage(input)?.let { return it }
        parseChatMessage(input)?.let { return it }
        parseGroupTarget(input)?.let { return it }
        parseChatTarget(input)?.let { return it }
        parseNamed(input)?.let { return it }
        parseKeyword(input)?.let { return it }
        return null
    }

    // ---------------------------------------------------------------- coordinates

    /** "32.4698, 119.9402" — the comma is the separator (ASCII or Chinese). */
    private val PAIR = Regex("""(?<![\d.])(-?\d{1,3}\.\d+)\s*[,，]\s*(-?\d{1,3}\.\d+)(?![\d.])""")

    /** "32.4698 119.9402" — whitespace separated, both must carry a decimal point. */
    private val WHITESPACE_PAIR =
        Regex("""(?<![\d.])-?\d{1,3}\.\d+\s+-?\d{1,3}\.\d+(?![\d.])""")

    private val LAT_LABEL = Regex(
        """(?:纬度|北纬|lat(?:itude)?)\s*[:：=]?\s*(-?\d{1,3}(?:\.\d+)?)""",
        RegexOption.IGNORE_CASE,
    )
    private val LNG_LABEL = Regex(
        """(?:经度|东经|lng|lon(?:gitude)?)\s*[:：=]?\s*(-?\d{1,3}(?:\.\d+)?)""",
        RegexOption.IGNORE_CASE,
    )

    /** Extracts every coordinate pair from [text], in order. */
    private fun extractPoints(text: String): List<GeoPoint> {
        val pairs = PAIR.findAll(text).map { match ->
            GeoPoint(match.groupValues[1].toDouble(), match.groupValues[2].toDouble(), CoordType.WGS84)
        }.toList()
        if (pairs.isNotEmpty()) return pairs

        val whitespace = WHITESPACE_PAIR.findAll(text).mapNotNull { match ->
            val parts = match.value.trim().split(Regex("""\s+"""))
            if (parts.size != 2) return@mapNotNull null
            val latitude = parts[0].toDoubleOrNull() ?: return@mapNotNull null
            val longitude = parts[1].toDoubleOrNull() ?: return@mapNotNull null
            GeoPoint(latitude, longitude, CoordType.WGS84)
        }.toList()
        if (whitespace.isNotEmpty()) return whitespace

        val latitudes = LAT_LABEL.findAll(text).mapNotNull { it.groupValues[1].toDoubleOrNull() }.toList()
        val longitudes = LNG_LABEL.findAll(text).mapNotNull { it.groupValues[1].toDoubleOrNull() }.toList()
        if (latitudes.isNotEmpty() && latitudes.size == longitudes.size) {
            return latitudes.indices.map { index ->
                GeoPoint(latitudes[index], longitudes[index], CoordType.WGS84)
            }
        }
        return emptyList()
    }

    // ---------------------------------------------------------------- speed / end behavior words

    private fun detectSpeed(text: String): String? {
        val value = text.lowercase()
        return when {
            value.contains("步行") || value.contains("走路") -> "WALKING"
            value.contains("跑步") || value.contains("奔跑") -> "RUNNING"
            value.contains("骑行") || value.contains("骑车") || value.contains("自行车") -> "CYCLING"
            value.contains("驾车") || value.contains("开车") || value.contains("驾驶") -> "DRIVING"
            else -> null
        }
    }

    private fun detectEndBehavior(text: String): String? = when {
        text.contains("环线") || text.contains("循环") || text.contains("绕圈") || text.contains("环绕") -> "LOOP"
        text.contains("往返") || text.contains("来回") || text.contains("折返") || text.contains("乒乓") -> "PING_PONG"
        text.contains("停止") || text.contains("停下") -> "STOP"
        else -> null
    }

    // ---------------------------------------------------------------- structured sentences

    private fun parseRoute(input: String): AiPlan? {
        val points = extractPoints(input)
        if (points.size < 2) return null
        val action = AppAiAction.SetRoute(
            points = points,
            speed = detectSpeed(input),
            endBehavior = detectEndBehavior(input),
        )
        if (!AiActionValidator.isValid(action)) return null
        return AiPlan("好的，已为你设置 ${points.size} 个途经点的路线。", listOf(action))
    }

    private fun parsePoint(input: String): AiPlan? {
        val points = extractPoints(input)
        if (points.size != 1) return null
        val point = points[0]
        val action = if (input.contains("途经点") || input.contains("途经")) {
            AppAiAction.AddWaypoint(point.latitude, point.longitude)
        } else {
            AppAiAction.SetPoint(point.latitude, point.longitude)
        }
        return single(action)
    }

    private val SEND_CHAT = Regex(
        """(?:给|向)\s*(.+?)\s*发(?:送)?(?:消息|私信)?\s*[:：]?\s*(.+)$""",
    )

    private val SEND_GROUP = Regex(
        """(?:给|向|在)\s*(.+?(?:群|群聊))\s*(?:里|中)?\s*发(?:送)?(?:条|个)?(?:消息)?\s*[:：]?\s*(.+)$""",
    )

    private fun parseGroupMessage(input: String): AiPlan? {
        val match = SEND_GROUP.find(input.trim()) ?: return null
        val group = match.groupValues[1].trim().trim('：', ':', '，', ',', ' ', '"', '“', '”', '「', '」', '《', '》')
        val message = match.groupValues[2].trim()
        if (group.isEmpty() || message.isEmpty()) return null
        return single(AppAiAction.SendGroupMessage(group, message))
    }

    private fun parseChatMessage(input: String): AiPlan? {
        val match = SEND_CHAT.find(input.trim()) ?: return null
        val nickname = match.groupValues[1].trim().trim('：', ':', '，', ',', ' ')
        val message = match.groupValues[2].trim()
        if (nickname.isEmpty() || message.isEmpty()) return null
        return single(AppAiAction.SendChatMessage(nickname, message))
    }

    private val CHAT_TARGET = Regex("""(?:和|跟|与)\s*([^\s，,。]+?)\s*的?\s*聊天""")
    private val GROUP_TARGET = Regex("""(?:和|跟|与)\s*([^\s，,。]+?)\s*的?\s*群聊""")

    private fun parseGroupTarget(input: String): AiPlan? {
        val match = GROUP_TARGET.find(input) ?: return null
        val group = match.groupValues[1].trim().trim('：', ':', '，', ',', ' ', '"', '“', '”', '「', '」', '《', '》')
        if (group.isEmpty()) return null
        return single(AppAiAction.OpenGroupChat(group))
    }

    private fun parseChatTarget(input: String): AiPlan? {
        val match = CHAT_TARGET.find(input) ?: return null
        val nickname = match.groupValues[1].trim()
        if (nickname.isEmpty()) return null
        return single(AppAiAction.OpenChat(nickname))
    }

    private val ADD_FRIEND_TARGET = Regex("""(?:加|添加)\s*(.+?)\s*(?:为|做)?\s*(?:好友|朋友)$""")
    private val ADD_FRIEND_SUFFIX = Regex("""(?:添加|加)\s*好友\s*[:：]?\s*(.+)$""")

    private fun parseAddFriend(input: String): AiPlan? {
        val text = input.trim()
        val query = (ADD_FRIEND_TARGET.find(text)?.groupValues?.get(1)
            ?: ADD_FRIEND_SUFFIX.find(text)?.groupValues?.get(1))
            ?.trim()
            ?.trim('：', ':', '，', ',', ' ', '"', '“', '”', '「', '」', '《', '》')
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        return single(AppAiAction.AddFriend(query))
    }

    private fun parseGenerateScenario(input: String): AiPlan? {
        val triggers = listOf("生成场景", "生成一个场景", "生成个场景", "帮我生成场景", "生成路线场景")
        for (trigger in triggers) {
            val rest = suffixAfter(input, trigger) ?: continue
            return single(AppAiAction.GenerateScenario(rest))
        }
        return null
    }

    /** "删除收藏 公司" / "保存场景：校园单点" etc. Returns the trimmed text after the trigger. */
    private fun suffixAfter(input: String, trigger: String): String? {
        val index = input.indexOf(trigger)
        if (index < 0) return null
        val rest = input.substring(index + trigger.length)
            .trim()
            .trim('：', ':', '，', ',', '。', '.', ' ', '"', '“', '”', '「', '」', '《', '》')
            .trim()
        return rest.ifEmpty { null }
    }

    private fun parseNamed(input: String): AiPlan? {
        suffixAfter(input, "删除收藏")?.let { return single(AppAiAction.DeleteFavorite(it)) }
        suffixAfter(input, "移除收藏")?.let { return single(AppAiAction.DeleteFavorite(it)) }
        suffixAfter(input, "取消收藏")?.let { return single(AppAiAction.DeleteFavorite(it)) }
        suffixAfter(input, "添加收藏")?.let { return single(AppAiAction.AddFavorite(it)) }
        suffixAfter(input, "新增收藏")?.let { return single(AppAiAction.AddFavorite(it)) }
        suffixAfter(input, "保存收藏")?.let { return single(AppAiAction.AddFavorite(it)) }
        suffixAfter(input, "保存场景")?.let { return single(AppAiAction.SaveScenario(it)) }
        suffixAfter(input, "保存为场景")?.let { return single(AppAiAction.SaveScenario(it)) }
        suffixAfter(input, "加载场景")?.let { return single(AppAiAction.LoadScenario(it)) }
        suffixAfter(input, "载入场景")?.let { return single(AppAiAction.LoadScenario(it)) }
        suffixAfter(input, "应用场景")?.let { return single(AppAiAction.LoadScenario(it)) }
        suffixAfter(input, "删除场景")?.let { return single(AppAiAction.DeleteScenario(it)) }
        return null
    }

    // ---------------------------------------------------------------- keyword commands

    private fun parseKeyword(input: String): AiPlan? {
        val compact = input.lowercase().filterNot { it.isWhitespace() }

        if (containsAny(compact, "退出登录", "登出", "退出账号", "注销账号")) return single(AppAiAction.Logout)
        if (containsAny(compact, "清空历史", "清除历史", "删除历史", "清空所有历史")) {
            return single(AppAiAction.ClearHistory)
        }
        if (containsAny(compact, "清空路线", "清除路线", "清空途经点", "清空路径")) {
            return single(AppAiAction.ClearRoute)
        }
        if (compact.contains("撤销") || compact.contains("撤回")) return single(AppAiAction.UndoWaypoint)
        if (compact == "开始" || containsAny(compact, "开始模拟", "启动模拟", "开始定位")) {
            return single(AppAiAction.StartMock)
        }
        if (compact == "停止" || containsAny(compact, "停止模拟", "结束模拟", "停止定位")) {
            return single(AppAiAction.StopMock)
        }
        if (containsAny(compact, "使用当前位置", "使用当前定位", "用当前位置", "用当前定位", "当前位置作为", "定位到当前位置")) {
            return single(AppAiAction.UseCurrentLocation)
        }
        if (containsAny(compact, "诊断", "环境检查", "检查环境", "检测环境")) return single(AppAiAction.Diagnose)
        if (compact.contains("状态")) return single(AppAiAction.GetStatus)

        if (containsAny(compact, "收藏列表", "查看收藏", "我的收藏", "所有收藏", "收藏夹")) {
            return single(AppAiAction.ListFavorites)
        }
        if (containsAny(compact, "场景列表", "查看场景", "所有场景", "场景库")) {
            return single(AppAiAction.ListScenarios)
        }
        if (containsAny(compact, "历史记录", "查看历史", "运行历史")) return single(AppAiAction.ShowHistory)
        if (containsAny(compact, "管理后台", "后台管理", "管理员")) return single(AppAiAction.OpenAdmin)
        if (containsAny(compact, "设置页面", "设置页", "打开设置", "进入设置")) {
            return single(AppAiAction.OpenScreen("SETTINGS"))
        }
        if (compact.contains("场景生成")) return single(AppAiAction.OpenScreen("SCENE_GEN"))
        if (containsAny(compact, "登录页", "打开登录", "去登录")) return single(AppAiAction.OpenScreen("LOGIN"))
        if (compact.contains("打开场景")) return single(AppAiAction.OpenScreen("SCENARIOS"))

        if (containsAny(compact, "去ai", "ai助手", "打开ai", "进入ai")) return single(AppAiAction.OpenTab("AI"))
        if (containsAny(compact, "去模拟定位", "打开模拟定位", "模拟定位页", "进入模拟定位", "去定位")) {
            return single(AppAiAction.OpenTab("LOCATION"))
        }
        if (containsAny(compact, "去聊天", "打开聊天", "进入聊天", "聊天页")) return single(AppAiAction.OpenTab("CHAT"))
        if (containsAny(compact, "去我的", "打开我的", "我的页", "个人中心")) return single(AppAiAction.OpenTab("ME"))

        if (containsAny(compact, "单点模式", "静态模式", "切换单点", "切换静态")) {
            return single(AppAiAction.SetMode("STATIC"))
        }
        if (containsAny(compact, "路线模式", "切换到路线", "切换路线")) {
            return single(AppAiAction.SetMode("ROUTE"))
        }

        if (compact.contains("速度") || compact.contains("模式") || compact.contains("改为")) {
            detectSpeed(input)?.let { return single(AppAiAction.SetSpeed(it)) }
        }
        if (containsAny(compact, "终点", "到达后", "行为")) {
            detectEndBehavior(input)?.let { return single(AppAiAction.SetEndBehavior(it)) }
        }
        return null
    }

    private fun containsAny(text: String, vararg words: String): Boolean = words.any { text.contains(it) }

    /** Validates, then wraps one action in a plan with a short Chinese reply. */
    private fun single(action: AppAiAction): AiPlan? {
        if (!AiActionValidator.isValid(action)) return null
        return AiPlan(replyFor(action), listOf(action))
    }

    private fun replyFor(action: AppAiAction): String = when (action) {
        is AppAiAction.OpenTab -> "好的，已切换到 ${action.tab} 页面。"
        is AppAiAction.OpenScreen -> "好的，已打开 ${action.screen} 页面。"
        is AppAiAction.SetPoint -> "好的，已把模拟定位点设为 ${action.latitude}, ${action.longitude}。"
        is AppAiAction.SetRoute -> "好的，已为你设置 ${action.points.size} 个途经点的路线。"
        is AppAiAction.AddWaypoint -> "好的，已添加途经点 ${action.latitude}, ${action.longitude}。"
        AppAiAction.UndoWaypoint -> "好的，已撤销最后一个途经点。"
        AppAiAction.ClearRoute -> "好的，已清空路线。"
        is AppAiAction.SetMode -> "好的，已切换为 ${action.mode} 模式。"
        is AppAiAction.SetSpeed -> "好的，已把速度设为 ${action.speed}。"
        is AppAiAction.SetEndBehavior -> "好的，已把终点行为设为 ${action.endBehavior}。"
        AppAiAction.UseCurrentLocation -> "好的，已使用当前位置。"
        AppAiAction.StartMock -> "好的，开始模拟。"
        AppAiAction.StopMock -> "好的，已停止模拟。"
        AppAiAction.GetStatus -> "好的，这是当前状态。"
        is AppAiAction.AddFavorite -> "好的，已添加收藏「${action.name}」。"
        AppAiAction.ListFavorites -> "好的，这是你的收藏列表。"
        is AppAiAction.DeleteFavorite -> "好的，已删除收藏「${action.name}」。"
        is AppAiAction.SaveScenario -> "好的，已保存场景「${action.name}」。"
        AppAiAction.ListScenarios -> "好的，这是你的场景列表。"
        is AppAiAction.LoadScenario -> "好的，已加载场景「${action.name}」。"
        is AppAiAction.DeleteScenario -> "好的，已删除场景「${action.name}」。"
        AppAiAction.ShowHistory -> "好的，这是运行历史。"
        AppAiAction.ClearHistory -> "好的，已清空历史记录。"
        AppAiAction.Diagnose -> "好的，正在诊断模拟环境。"
        is AppAiAction.OpenChat -> "好的，已打开聊天。"
        is AppAiAction.SendChatMessage -> "好的，消息已发送给 ${action.nickname}。"
        is AppAiAction.AddFriend -> "好的，正在添加好友「${action.query}」。"
        is AppAiAction.OpenGroupChat -> "好的，正在打开群聊「${action.group}」。"
        is AppAiAction.SendGroupMessage -> "好的，消息已发送到群聊「${action.group}」。"
        AppAiAction.OpenAdmin -> "好的，已打开管理后台。"
        AppAiAction.Logout -> "好的，已退出登录。"
        is AppAiAction.GenerateScenario -> "好的，正在为你生成场景。"
    }
}
