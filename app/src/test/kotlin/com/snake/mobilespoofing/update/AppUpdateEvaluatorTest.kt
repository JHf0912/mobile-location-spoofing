package com.snake.mobilespoofing.update

import org.junit.Assert.assertEquals
import org.junit.Test

class AppUpdateEvaluatorTest {

    private fun info(versionCode: Int, mandatory: Boolean = false) = AppVersionInfo(
        versionCode = versionCode,
        versionName = "1.1.0",
        downloadUrl = "https://mobile.uhbijn.icu/download/app.apk",
        mandatory = mandatory,
    )

    @Test
    fun `null info is NONE`() {
        assertEquals(UpdateDecision.NONE, AppUpdateEvaluator.evaluate(1, null))
    }

    @Test
    fun `same version is NONE`() {
        assertEquals(UpdateDecision.NONE, AppUpdateEvaluator.evaluate(2, info(2)))
        assertEquals(UpdateDecision.NONE, AppUpdateEvaluator.evaluate(2, info(2, mandatory = true)))
    }

    @Test
    fun `older advertised version is NONE`() {
        assertEquals(UpdateDecision.NONE, AppUpdateEvaluator.evaluate(5, info(4, mandatory = true)))
    }

    @Test
    fun `newer optional version is OPTIONAL`() {
        assertEquals(UpdateDecision.OPTIONAL, AppUpdateEvaluator.evaluate(1, info(2)))
    }

    @Test
    fun `newer mandatory version is MANDATORY`() {
        assertEquals(UpdateDecision.MANDATORY, AppUpdateEvaluator.evaluate(1, info(2, mandatory = true)))
    }
}
