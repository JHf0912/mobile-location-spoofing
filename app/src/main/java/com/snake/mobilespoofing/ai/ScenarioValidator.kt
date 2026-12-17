package com.snake.mobilespoofing.ai

import com.snake.mobilespoofing.core.geo.EndBehavior
import com.snake.mobilespoofing.core.geo.TravelSpeeds
import com.snake.mobilespoofing.ui.scenario.SCENARIO_NAME_MAX_LENGTH

/** Thrown by [ScenarioValidator.requireValid] with every validation message. */
class ScenarioValidationException(val errors: List<String>) :
    Exception(errors.joinToString("；"))

/**
 * Semantic validation for a [ScenarioDraft] produced by an LLM or the offline parser.
 *
 * `validate` returns every error it finds (empty list == valid) so the screen can show all fixes
 * at once. The rules mirror what the editor and movement sources accept:
 *
 *  - finite coordinates in WGS84 range, and no more than [MAX_WAYPOINTS] points;
 *  - mode is one of the two `SimulationMode` names; STATIC has one point, ROUTE at least two;
 *  - speedName / endBehaviorName are real enum names, and must be present (non-null) for ROUTE.
 */
object ScenarioValidator {

    const val MAX_WAYPOINTS = 50
    /** Mirrors the scenario editor's name limit (after trimming), so both paths agree. */
    const val MAX_NAME_LENGTH = SCENARIO_NAME_MAX_LENGTH

    private val SPEED_NAMES: Set<String> = TravelSpeeds.entries.map { it.name }.toSet()
    private val END_BEHAVIOR_NAMES: Set<String> = EndBehavior.entries.map { it.name }.toSet()

    fun validate(draft: ScenarioDraft): List<String> {
        val errors = ArrayList<String>()

        if (draft.name.isBlank()) errors += "场景名称不能为空"
        if (draft.name.trim().length > MAX_NAME_LENGTH) {
            errors += "场景名称不能超过 $MAX_NAME_LENGTH 个字符"
        }
        if (draft.mode != ScenarioModes.STATIC && draft.mode != ScenarioModes.ROUTE) {
            errors += "mode 必须是 STATIC 或 ROUTE，当前为 \"${draft.mode}\""
        }
        if (draft.waypoints.isEmpty()) errors += "至少需要 1 个坐标点"
        if (draft.waypoints.size > MAX_WAYPOINTS) {
            errors += "坐标点最多 $MAX_WAYPOINTS 个，当前 ${draft.waypoints.size} 个"
        }
        if (draft.mode == ScenarioModes.ROUTE && draft.waypoints.size < 2) {
            errors += "ROUTE 模式至少需要 2 个坐标点"
        }
        if (draft.mode == ScenarioModes.STATIC && draft.waypoints.size > 1) {
            errors += "STATIC 模式只能有 1 个坐标点"
        }

        draft.waypoints.forEachIndexed { index, point ->
            val label = "第 ${index + 1} 个坐标点"
            if (!point.latitude.isFinite()) {
                errors += "$label 的纬度不是有限数值"
            } else if (point.latitude < -90.0 || point.latitude > 90.0) {
                errors += "$label 的纬度超出范围 [-90, 90]：${point.latitude}"
            }
            if (!point.longitude.isFinite()) {
                errors += "$label 的经度不是有限数值"
            } else if (point.longitude < -180.0 || point.longitude > 180.0) {
                errors += "$label 的经度超出范围 [-180, 180]：${point.longitude}"
            }
        }

        val speed = draft.speedName
        if (speed == null) {
            if (draft.mode == ScenarioModes.ROUTE) {
                errors += "ROUTE 模式必须指定 speedName（${SPEED_NAMES.joinToString("/")}）"
            }
        } else if (speed !in SPEED_NAMES) {
            errors += "speedName 无效：\"$speed\"（可选：${SPEED_NAMES.joinToString("/")}）"
        }

        val endBehavior = draft.endBehaviorName
        if (endBehavior == null) {
            if (draft.mode == ScenarioModes.ROUTE) {
                errors += "ROUTE 模式必须指定 endBehaviorName（${END_BEHAVIOR_NAMES.joinToString("/")}）"
            }
        } else if (endBehavior !in END_BEHAVIOR_NAMES) {
            errors += "endBehaviorName 无效：\"$endBehavior\"（可选：${END_BEHAVIOR_NAMES.joinToString("/")}）"
        }

        return errors
    }

    fun isValid(draft: ScenarioDraft): Boolean = validate(draft).isEmpty()

    /** Returns [draft] when valid, otherwise throws [ScenarioValidationException]. */
    fun requireValid(draft: ScenarioDraft): ScenarioDraft {
        val errors = validate(draft)
        if (errors.isNotEmpty()) throw ScenarioValidationException(errors)
        return draft
    }
}
