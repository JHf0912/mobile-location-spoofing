package com.snake.mobilespoofing.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.ai.AiAssistantController
import com.snake.mobilespoofing.ai.AiDiagnosis
import com.snake.mobilespoofing.ai.DiagnosticAction
import com.snake.mobilespoofing.ai.DiagnosisResult
import com.snake.mobilespoofing.ai.DiagnosticsSnapshot
import com.snake.mobilespoofing.ai.LlmConfig
import com.snake.mobilespoofing.ai.ScenarioDraft
import com.snake.mobilespoofing.ai.ScenarioPrompts
import com.snake.mobilespoofing.core.model.SessionState
import com.snake.mobilespoofing.ui.MainUiState
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * "AI scenario assistant": describe a scenario in words -> an LLM (when LLM_API_KEY is configured) or the
 * deterministic offline parser produces a [ScenarioDraft] -> preview -> apply to the editor or
 * save it. It also hosts "AI diagnosis", which explains the permission/setup/session state.
 *
 * Stateless-ish by design: all state is local `remember` (no ViewModel/Hilt needed), the screen's
 * only inputs besides [uiState] are the callbacks below. The navigation agent calls this exact
 * signature.
 */
@Composable
fun AiAssistantScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onApplyDraft: (ScenarioDraft) -> Unit,
    onSaveDraft: (ScenarioDraft) -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenDeveloperOptions: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    /** Supplies the signed-in user's Bearer token when LLM calls go through the server proxy. */
    authTokenProvider: () -> String? = { null },
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    val scope = rememberCoroutineScope()
    val config = remember { LlmConfig.fromBuildConfig() }
    val client = remember(config) { config.createClient(authTokenProvider) }
    val controller = remember(client) { AiAssistantController(client) }
    val samplePrompts = listOf(
        stringResource(R.string.ai_sample_static),
        stringResource(R.string.ai_sample_route),
        stringResource(R.string.ai_sample_distance),
    )
    val blankInputError = stringResource(R.string.ai_error_blank_input)
    val diagnosisFailedTemplate = stringResource(R.string.ai_diagnosis_failed)
    val retryText = stringResource(R.string.ai_retry)

    var state by remember { mutableStateOf(AiAssistantUiState(llmConfigured = config.isConfigured)) }

    fun runGenerate() {
        if (state.isLoading) return
        if (state.input.isBlank()) {
            state = state.copy(error = blankInputError)
            return
        }
        state = state.copy(isLoading = true, error = null, warning = null)
        val text = state.input
        scope.launch {
            val outcome = controller.generate(text)
            state = state.copy(
                isLoading = false,
                draft = outcome.draft,
                error = outcome.error,
                warning = outcome.warning,
                usedOffline = outcome.usedOffline,
            )
        }
    }

    fun runDiagnose() {
        if (state.isDiagnosing) return
        val snapshot = buildDiagnosticsSnapshot(uiState)
        state = state.copy(isDiagnosing = true, diagnosisError = null)
        scope.launch {
            var failure: String? = null
            val result = try {
                controller.diagnose(snapshot)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e.message ?: e.javaClass.simpleName
                null
            }
            state = state.copy(
                isDiagnosing = false,
                diagnosis = result ?: state.diagnosis,
                diagnosisError = if (result == null) diagnosisFailedTemplate.format(failure ?: retryText) else null,
            )
        }
    }

    Column(modifier = modifier.fillMaxSize().background(colors.background)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) {
                Text("← " + stringResource(R.string.action_back), style = MaterialTheme.typography.labelLarge, color = colors.ink)
            }
            Spacer(Modifier.width(AppSpacing.xs))
            Text(
                text = stringResource(R.string.ai_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.ink,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.xl)
                .padding(bottom = AppSpacing.huge),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.lg),
        ) {
            Text(
                text = stringResource(R.string.ai_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )

            if (!state.llmConfigured) {
                Surface(
                    color = colors.cyanSoft,
                    shape = RoundedCornerShape(AppRadius.chip),
                ) {
                    Text(
                        text = stringResource(R.string.ai_offline_banner),
                        modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.ink,
                    )
                }
            }

            OutlinedTextField(
                value = state.input,
                onValueChange = { value ->
                    state = state.copy(
                        input = value.take(ScenarioPrompts.MAX_USER_TEXT_LENGTH),
                        error = null,
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isLoading,
                label = { Text(stringResource(R.string.ai_input_label, ScenarioPrompts.MAX_USER_TEXT_LENGTH)) },
                placeholder = { Text(stringResource(R.string.ai_input_placeholder)) },
                supportingText = {
                    Text("${state.input.length}/${ScenarioPrompts.MAX_USER_TEXT_LENGTH}")
                },
                minLines = 3,
                maxLines = 5,
                shape = RoundedCornerShape(AppRadius.control),
            )

            Text(
                text = stringResource(R.string.ai_samples_label),
                style = MaterialTheme.typography.labelMedium,
                color = colors.muted,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                samplePrompts.forEach { prompt ->
                    OutlinedButton(
                        onClick = { state = state.copy(input = prompt, error = null) },
                        enabled = !state.isLoading,
                        shape = RoundedCornerShape(AppRadius.chip),
                        contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = 0.dp),
                    ) {
                        Text(prompt, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
            ) {
                Button(
                    onClick = { runGenerate() },
                    enabled = state.input.isNotBlank() && !state.isLoading,
                    shape = RoundedCornerShape(AppRadius.control),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                        disabledContainerColor = colors.surfaceMuted,
                        disabledContentColor = colors.muted,
                    ),
                ) {
                    Text(
                        text = stringResource(if (state.isLoading) R.string.ai_generating else R.string.ai_generate),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                if (state.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = colors.accentCyan,
                    )
                }
            }

            state.error?.let { message ->
                Text(message, style = MaterialTheme.typography.bodyMedium, color = colors.danger)
                Text(
                    text = stringResource(R.string.ai_offline_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }

            state.warning?.let { warning ->
                Surface(
                    color = colors.amberSoft,
                    shape = RoundedCornerShape(AppRadius.chip),
                ) {
                    Text(
                        text = warning,
                        modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.ink,
                    )
                }
            }

            state.draft?.let { draft ->
                DraftPreviewCard(
                    draft = draft,
                    usedOffline = state.usedOffline,
                    onApply = { onApplyDraft(draft) },
                    onSave = { onSaveDraft(draft) },
                    onRegenerate = { runGenerate() },
                    regenerating = state.isLoading,
                )
            }

            Spacer(Modifier.height(AppSpacing.sm))

            Text(
                text = stringResource(R.string.ai_diagnosis_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.ink,
            )
            Text(
                text = stringResource(R.string.ai_diagnosis_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
            OutlinedButton(
                onClick = { runDiagnose() },
                enabled = !state.isDiagnosing,
                shape = RoundedCornerShape(AppRadius.control),
            ) {
                Text(
                    text = stringResource(
                        when {
                            state.isDiagnosing -> R.string.ai_diagnosing
                            state.diagnosis == null -> R.string.ai_run_diagnosis
                            else -> R.string.ai_rerun_diagnosis
                        },
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            if (state.isDiagnosing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = colors.accentCyan,
                )
            }
            state.diagnosisError?.let { message ->
                Text(message, style = MaterialTheme.typography.bodyMedium, color = colors.danger)
            }
            state.diagnosis?.let { diagnosis ->
                DiagnosisCard(
                    diagnosis = diagnosis,
                    onAction = { action ->
                        when (action) {
                            DiagnosticAction.REQUEST_PERMISSIONS -> onRequestPermissions()
                            DiagnosticAction.OPEN_DEV_OPTIONS -> onOpenDeveloperOptions()
                            DiagnosticAction.OPEN_BATTERY -> onOpenBatterySettings()
                            DiagnosticAction.OPEN_NOTIFICATION -> onOpenNotificationSettings()
                            DiagnosticAction.NONE -> Unit
                        }
                    },
                )
            }
        }
    }
}

/** Maps the screen's UI state to the flat snapshot [AiDiagnosis] takes. */
internal fun buildDiagnosticsSnapshot(uiState: MainUiState): DiagnosticsSnapshot {
    val session = uiState.session
    val sessionReason = when (session) {
        is SessionState.Degraded -> session.reason.name
        is SessionState.Error -> session.reason.name
        else -> null
    }
    return DiagnosticsSnapshot(
        permissionGranted = uiState.permissionGranted,
        canMock = uiState.canMock,
        batteryWhitelisted = uiState.batteryWhitelisted,
        notificationsGranted = uiState.notificationsGranted,
        sessionPhase = session.phase.name,
        sessionReason = sessionReason,
        canStartSession = uiState.canStartSession,
    )
}

@Composable
private fun DraftPreviewCard(
    draft: ScenarioDraft,
    usedOffline: Boolean,
    onApply: () -> Unit,
    onSave: () -> Unit,
    onRegenerate: () -> Unit,
    regenerating: Boolean,
) {
    val colors = MaterialTheme.appColors
    val modeText = when (draft.mode) {
        "ROUTE" -> stringResource(R.string.ai_mode_route)
        "STATIC" -> stringResource(R.string.ai_mode_static)
        else -> draft.mode
    }
    val sourceText = stringResource(if (usedOffline) R.string.ai_source_offline else R.string.ai_source_online)
    Card(
        shape = RoundedCornerShape(AppRadius.card),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            Text(
                text = draft.name,
                style = MaterialTheme.typography.titleMedium,
                color = colors.ink,
            )
            Text(
                text = "$modeText · $sourceText",
                style = MaterialTheme.typography.labelMedium,
                color = colors.muted,
            )

            Text(
                text = stringResource(R.string.ai_waypoints_count, draft.waypoints.size),
                style = MaterialTheme.typography.labelMedium,
                color = colors.muted,
            )
            draft.waypoints.take(5).forEachIndexed { index, point ->
                Text(
                    text = "${index + 1}. ${formatCoordinate(point.latitude)}, ${formatCoordinate(point.longitude)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.ink,
                )
            }
            if (draft.waypoints.size > 5) {
                Text(
                    text = stringResource(R.string.ai_waypoints_more, draft.waypoints.size - 5),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }

            Text(
                text = stringResource(
                    R.string.ai_speed_end_summary,
                    speedLabel(draft.speedName),
                    endBehaviorLabel(draft.endBehaviorName),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.ink,
            )
            if (draft.note.isNotBlank()) {
                Text(
                    text = stringResource(R.string.ai_note_line, draft.note),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                Button(
                    onClick = onApply,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(AppRadius.control),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                    ),
                ) { Text(stringResource(R.string.ai_action_apply), style = MaterialTheme.typography.labelLarge) }
                OutlinedButton(
                    onClick = onSave,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(AppRadius.control),
                ) { Text(stringResource(R.string.ai_action_save), style = MaterialTheme.typography.labelLarge) }
            }
            TextButton(onClick = onRegenerate, enabled = !regenerating) {
                Text(stringResource(R.string.ai_action_regenerate), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun DiagnosisCard(
    diagnosis: DiagnosisResult,
    onAction: (DiagnosticAction) -> Unit,
) {
    val colors = MaterialTheme.appColors
    Card(
        shape = RoundedCornerShape(AppRadius.card),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            Text(diagnosis.summary, style = MaterialTheme.typography.titleSmall, color = colors.ink)
            if (diagnosis.causes.isNotEmpty()) {
                Text(stringResource(R.string.ai_causes_title), style = MaterialTheme.typography.labelMedium, color = colors.muted)
                diagnosis.causes.forEach { cause ->
                    Text("• $cause", style = MaterialTheme.typography.bodySmall, color = colors.ink)
                }
            }
            if (diagnosis.nextActions.isNotEmpty()) {
                Text(stringResource(R.string.ai_actions_title), style = MaterialTheme.typography.labelMedium, color = colors.muted)
                diagnosis.nextActions.forEach { (label, action) ->
                    if (action != DiagnosticAction.NONE) {
                        OutlinedButton(
                            onClick = { onAction(action) },
                            shape = RoundedCornerShape(AppRadius.control),
                        ) { Text(label, style = MaterialTheme.typography.labelLarge) }
                    } else if (label.isNotBlank()) {
                        Text("• $label", style = MaterialTheme.typography.bodySmall, color = colors.muted)
                    }
                }
            }
        }
    }
}

private fun formatCoordinate(value: Double): String = String.format(Locale.US, "%.5f", value)

@Composable
private fun speedLabel(name: String?): String = when (name) {
    "WALKING" -> stringResource(R.string.ai_speed_walking)
    "RUNNING" -> stringResource(R.string.ai_speed_running)
    "CYCLING" -> stringResource(R.string.ai_speed_cycling)
    "DRIVING" -> stringResource(R.string.ai_speed_driving)
    null -> stringResource(R.string.ai_value_none)
    else -> name
}

@Composable
private fun endBehaviorLabel(name: String?): String = when (name) {
    "STOP" -> stringResource(R.string.ai_end_stop)
    "LOOP" -> stringResource(R.string.ai_end_loop)
    "PING_PONG" -> stringResource(R.string.ai_end_ping_pong)
    null -> stringResource(R.string.ai_value_none)
    else -> name
}
