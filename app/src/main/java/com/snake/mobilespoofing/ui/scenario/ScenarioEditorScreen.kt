package com.snake.mobilespoofing.ui.scenario

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.core.geo.EndBehavior
import com.snake.mobilespoofing.core.geo.TravelSpeeds
import com.snake.mobilespoofing.ui.MainUiState
import com.snake.mobilespoofing.ui.SimulationMode
import com.snake.mobilespoofing.ui.components.ScreenTopBar
import com.snake.mobilespoofing.ui.components.SectionHeader
import com.snake.mobilespoofing.ui.formatPoint
import com.snake.mobilespoofing.ui.label
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSize
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors
import java.util.Locale

/**
 * Full-screen scenario editor.
 *
 * The point set itself comes from the main editor's current state (mode + waypoints are shown
 * read-only); this page only names that state, adds a note, and lets the route options be tweaked
 * with the same speed / end-behavior choices as the main screen.
 *
 * When [editingId] is non-null the screen updates that existing row instead of inserting a new
 * one — the caller has already loaded the row into the editor state.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScenarioEditorScreen(
    state: MainUiState,
    editingId: Long?,
    initialName: String,
    initialNote: String,
    onTravelSpeedChanged: (TravelSpeeds) -> Unit,
    onEndBehaviorChanged: (EndBehavior) -> Unit,
    onRouteSpeedMultiplierChanged: (Double) -> Unit,
    onRouteDwellEachChanged: (Double) -> Unit,
    onSave: (name: String, note: String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    onMessageShown: () -> Unit = {},
) {
    val colors = MaterialTheme.appColors
    val snackbarHostState = remember { SnackbarHostState() }
    var name by rememberSaveable(initialName) { mutableStateOf(initialName) }
    var note by rememberSaveable(initialNote) { mutableStateOf(initialNote) }
    var touched by rememberSaveable { mutableStateOf(false) }
    // One "hold at every waypoint" value; the state stores the expanded per-waypoint list.
    var dwellText by rememberSaveable { mutableStateOf(initialDwellText(state.routeDwellSeconds)) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            onMessageShown()
        }
    }

    val nameError = scenarioNameError(name)
    val errorText = when (nameError) {
        ScenarioNameError.REQUIRED -> stringResource(R.string.scenario_name_required)
        ScenarioNameError.TOO_LONG -> stringResource(
            R.string.scenario_name_too_long,
            SCENARIO_NAME_MAX_LENGTH,
        )
        null -> null
    }
    val showError = errorText != null && (touched || name.isNotEmpty())
    val isEditing = editingId != null

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        topBar = {
            ScreenTopBar(
                title = stringResource(
                    if (isEditing) R.string.scenario_editor_edit_title else R.string.scenario_editor_new_title,
                ),
                onBack = onCancel,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = AppSpacing.xl,
                end = AppSpacing.xl,
                top = AppSpacing.xl,
                bottom = AppSpacing.huge,
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xxl),
        ) {
            item(key = "scenario-name") {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    SectionHeader(title = stringResource(R.string.scenario_name_label))
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            touched = true
                            name = it
                        },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text(
                                text = stringResource(R.string.scenario_name_hint),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        singleLine = true,
                        isError = showError,
                        supportingText = if (showError) {
                            { Text(errorText.orEmpty()) }
                        } else {
                            null
                        },
                        shape = RoundedCornerShape(AppRadius.chip),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.surface,
                            unfocusedContainerColor = colors.surface,
                            focusedBorderColor = colors.accentCyan,
                            unfocusedBorderColor = colors.hairline,
                            focusedTextColor = colors.ink,
                            unfocusedTextColor = colors.ink,
                            focusedPlaceholderColor = colors.muted,
                            unfocusedPlaceholderColor = colors.muted,
                            cursorColor = colors.accentCyan,
                        ),
                    )
                    Text(
                        text = stringResource(R.string.scenario_name_counter, name.trim().length, SCENARIO_NAME_MAX_LENGTH),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                    )
                }
            }

            item(key = "scenario-note") {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    SectionHeader(title = stringResource(R.string.scenario_note_label))
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text(
                                text = stringResource(R.string.scenario_note_hint),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        minLines = 2,
                        shape = RoundedCornerShape(AppRadius.chip),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.surface,
                            unfocusedContainerColor = colors.surface,
                            focusedBorderColor = colors.accentCyan,
                            unfocusedBorderColor = colors.hairline,
                            focusedTextColor = colors.ink,
                            unfocusedTextColor = colors.ink,
                            focusedPlaceholderColor = colors.muted,
                            unfocusedPlaceholderColor = colors.muted,
                            cursorColor = colors.accentCyan,
                        ),
                    )
                }
            }

            item(key = "scenario-state") {
                ScenarioStateCard(state = state)
            }

            item(key = "scenario-speed") {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Text(
                        text = stringResource(R.string.route_speed),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                    )
                    FlowRow(
                        maxItemsInEachRow = 2,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        TravelSpeeds.entries.forEach { speed ->
                            ScenarioChoiceChip(
                                label = stringResource(
                                    R.string.speed_chip,
                                    speed.label(),
                                    speed.kilometersPerHour.toInt(),
                                ),
                                selected = speed == state.travelSpeed,
                                onClick = { onTravelSpeedChanged(speed) },
                            )
                        }
                    }
                }
            }

            item(key = "scenario-end-behavior") {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Text(
                        text = stringResource(R.string.route_end_behavior),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        EndBehavior.entries.forEach { behavior ->
                            ScenarioChoiceChip(
                                label = behavior.label(),
                                selected = behavior == state.endBehavior,
                                onClick = { onEndBehaviorChanged(behavior) },
                            )
                        }
                    }
                }
            }

            if (state.mode == SimulationMode.ROUTE) item(key = "scenario-speed-multiplier") {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.scenario_speed_multiplier),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.muted,
                        )
                        Text(
                            text = String.format(Locale.ROOT, "×%.1f", state.routeSpeedMultiplier),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.ink,
                        )
                    }
                    Slider(
                        value = state.routeSpeedMultiplier.toFloat(),
                        onValueChange = { onRouteSpeedMultiplierChanged(it.toDouble()) },
                        valueRange = 1f..5f,
                        steps = 7,
                    )
                    Text(
                        text = stringResource(R.string.scenario_speed_multiplier_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
            }

            if (state.mode == SimulationMode.ROUTE) item(key = "scenario-dwell") {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    SectionHeader(title = stringResource(R.string.scenario_dwell_label))
                    OutlinedTextField(
                        value = dwellText,
                        onValueChange = { raw ->
                            dwellText = raw.filter { it.isDigit() || it == '.' }.take(6)
                            onRouteDwellEachChanged(dwellText.toDoubleOrNull() ?: 0.0)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text(
                                text = stringResource(R.string.scenario_dwell_hint),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(AppRadius.chip),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.surface,
                            unfocusedContainerColor = colors.surface,
                            focusedBorderColor = colors.accentCyan,
                            unfocusedBorderColor = colors.hairline,
                            focusedTextColor = colors.ink,
                            unfocusedTextColor = colors.ink,
                            focusedPlaceholderColor = colors.muted,
                            unfocusedPlaceholderColor = colors.muted,
                            cursorColor = colors.accentCyan,
                        ),
                    )
                    Text(
                        text = stringResource(R.string.scenario_dwell_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
            }

            if (state.mode == SimulationMode.ROUTE) item(key = "scenario-route-summary") {
                val summary = routeSummary(
                    points = state.routeWaypoints,
                    travelSpeed = state.travelSpeed,
                    endBehavior = state.endBehavior,
                    speedMultiplier = state.routeSpeedMultiplier,
                    dwellSeconds = state.routeDwellSeconds,
                )
                if (summary != null) {
                    Text(
                        text = routeSummaryText(summary),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = colors.ink,
                    )
                }
            }

            item(key = "scenario-actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = AppSize.primaryButton),
                        shape = RoundedCornerShape(AppRadius.control),
                        border = BorderStroke(1.dp, colors.hairline),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.ink),
                    ) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    Button(
                        onClick = {
                            touched = true
                            if (nameError == null) onSave(name.trim(), note.trim())
                        },
                        enabled = nameError == null,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = AppSize.primaryButton),
                        shape = RoundedCornerShape(AppRadius.control),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary,
                            disabledContainerColor = colors.surfaceMuted,
                            disabledContentColor = colors.muted,
                        ),
                    ) {
                        Text(
                            text = stringResource(
                                if (isEditing) R.string.scenario_editor_update else R.string.scenario_editor_save,
                            ),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

/** Read-only summary of what the main editor currently holds: mode and points. */
@Composable
private fun ScenarioStateCard(state: MainUiState) {
    val colors = MaterialTheme.appColors
    val isRoute = state.mode == SimulationMode.ROUTE
    val pointsText = when (state.mode) {
        SimulationMode.STATIC -> state.selectedPoint?.let {
            formatPoint(it.latitude, it.longitude)
        } ?: stringResource(R.string.scenario_current_empty)

        SimulationMode.ROUTE -> stringResource(
            R.string.route_waypoints,
            state.routeWaypoints.size,
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadius.control),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline),
    ) {
        Column(
            modifier = Modifier.padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
            Text(
                text = stringResource(R.string.scenario_editor_mode),
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
            )
            Text(
                text = stringResource(if (isRoute) R.string.mode_route else R.string.mode_static),
                style = MaterialTheme.typography.titleSmall,
                color = colors.ink,
            )
            Text(
                text = stringResource(R.string.scenario_editor_points),
                modifier = Modifier.padding(top = AppSpacing.sm),
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
            )
            Text(
                text = pointsText,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.ink,
            )
            Text(
                text = stringResource(R.string.scenario_editor_points_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }
    }
}

@Composable
private fun ScenarioChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    val shape = RoundedCornerShape(AppRadius.chip)
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .background(if (selected) colors.cyanSoft else colors.surface, shape)
            .border(
                width = 1.dp,
                color = if (selected) colors.accentCyan else colors.hairline,
                shape = shape,
            )
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(horizontal = AppSpacing.md),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) colors.ink else colors.muted,
        )
    }
}

/** Seeds the single dwell field from a stored per-waypoint list (blank when there is no hold). */
private fun initialDwellText(stops: List<Double>): String {
    val first = stops.firstOrNull { it.isFinite() && it > 0.0 } ?: return ""
    return if (first % 1.0 == 0.0) first.toInt().toString() else first.toString()
}
