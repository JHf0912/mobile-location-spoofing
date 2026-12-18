package com.snake.mobilespoofing.update

/** What the app should do about the newest version the server advertises. */
enum class UpdateDecision { NONE, OPTIONAL, MANDATORY }

/** Pure version comparison: the server is only ever newer than the install, never older. */
object AppUpdateEvaluator {
    fun evaluate(currentVersionCode: Int, info: AppVersionInfo?): UpdateDecision {
        if (info == null) return UpdateDecision.NONE
        if (info.versionCode <= currentVersionCode) return UpdateDecision.NONE
        return if (info.mandatory) UpdateDecision.MANDATORY else UpdateDecision.OPTIONAL
    }
}
