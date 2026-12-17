package com.snake.mobilespoofing.ui.chat

import com.snake.mobilespoofing.ai.ScenarioDraft
import com.snake.mobilespoofing.ai.ScenarioJsonParser
import org.json.JSONArray
import org.json.JSONObject

/**
 * Serializes a [ScenarioDraft] into the `content` of a `SCENARIO_DRAFT` chat message and back.
 *
 * The written JSON is the same object shape ScenarioJsonParser accepts (name / mode / waypoints /
 * speedName / endBehaviorName / note), so reading it back goes through the already-tested parser
 * and the draft survives process death as an ordinary message row.
 */
object ChatDraftCodec {

    fun encode(draft: ScenarioDraft): String = JSONObject().apply {
        put("name", draft.name)
        put("mode", draft.mode)
        put(
            "waypoints",
            JSONArray().apply {
                draft.waypoints.forEach { point ->
                    put(
                        JSONObject().apply {
                            put("lat", point.latitude)
                            put("lng", point.longitude)
                        },
                    )
                }
            },
        )
        if (draft.speedName != null) put("speedName", draft.speedName)
        if (draft.endBehaviorName != null) put("endBehaviorName", draft.endBehaviorName)
        put("note", draft.note)
        put("source", draft.source)
    }.toString()

    /** Returns null when [content] is not a draft JSON object (the caller shows a fallback). */
    fun decode(content: String): ScenarioDraft? = ScenarioJsonParser.parseOrNull(content)
}
