package com.snake.mobilespoofing.ui.scenario

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.core.data.ScenarioCodec
import com.snake.mobilespoofing.core.data.ScenarioEntity
import com.snake.mobilespoofing.core.data.ScenarioStopsCodec
import com.snake.mobilespoofing.core.geo.EndBehavior
import com.snake.mobilespoofing.core.geo.RouteFileCodec
import com.snake.mobilespoofing.core.geo.TravelSpeeds
import com.snake.mobilespoofing.ui.MainUiState
import com.snake.mobilespoofing.ui.SimulationMode
import com.snake.mobilespoofing.ui.components.ScreenTopBar
import com.snake.mobilespoofing.ui.formatPoint
import com.snake.mobilespoofing.ui.label
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors
import kotlinx.coroutines.launch

private const val SCENARIO_LIST_KEY = 0L
private const val SCENARIO_NEW_KEY = -1L

/**
 * The scenario-library two-step flow: list → editor → back to list.
 *
 * Only this small wrapper holds navigation state; both screens below stay stateless. Editing an
 * existing row first loads it into the main editor state (`applyScenario`) so the editor can show
 * the "current state" summary and the user can adjust it with the same controls as the main page.
 */
@Composable
fun ScenarioFlow(
    state: MainUiState,
    onBack: () -> Unit,
    onApplyScenario: (ScenarioEntity) -> Unit,
    onEditScenario: (ScenarioEntity) -> Unit,
    onDeleteScenario: (Long) -> Unit,
    onSaveCurrentAsScenario: (String, String) -> Unit,
    onUpdateScenario: (ScenarioEntity) -> Unit,
    onTravelSpeedChanged: (TravelSpeeds) -> Unit,
    onEndBehaviorChanged: (EndBehavior) -> Unit,
    onRouteSpeedMultiplierChanged: (Double) -> Unit,
    onRouteDwellEachChanged: (Double) -> Unit,
    onImportRouteFile: (String) -> Unit,
    onMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var editorKey by rememberSaveable { mutableStateOf(SCENARIO_LIST_KEY) }

    if (editorKey == SCENARIO_LIST_KEY) {
        ScenarioListScreen(
            state = state,
            onBack = onBack,
            onApply = onApplyScenario,
            onEdit = { entity ->
                onEditScenario(entity)
                editorKey = entity.id
            },
            onDelete = onDeleteScenario,
            onCreate = { editorKey = SCENARIO_NEW_KEY },
            onSaveCurrent = { editorKey = SCENARIO_NEW_KEY },
            onImportRouteFile = onImportRouteFile,
            onMessageShown = onMessageShown,
            modifier = modifier,
        )
    } else {
        val editing = if (editorKey == SCENARIO_NEW_KEY) {
            null
        } else {
            state.scenarios.firstOrNull { it.id == editorKey }
        }
        if (editing == null && editorKey != SCENARIO_NEW_KEY) {
            // The row vanished while we were editing (deleted elsewhere): go back to the list.
            LaunchedEffect(editorKey) { editorKey = SCENARIO_LIST_KEY }
        } else {
            ScenarioEditorScreen(
                state = state,
                editingId = editing?.id,
                initialName = editing?.name.orEmpty(),
                initialNote = editing?.note.orEmpty(),
                onTravelSpeedChanged = onTravelSpeedChanged,
                onEndBehaviorChanged = onEndBehaviorChanged,
                onRouteSpeedMultiplierChanged = onRouteSpeedMultiplierChanged,
                onRouteDwellEachChanged = onRouteDwellEachChanged,
                onSave = { name, note ->
                    if (editing != null) {
                        val stops = state.routeDwellSeconds.take(state.routeWaypoints.size)
                        onUpdateScenario(
                            editing.copy(
                                name = name,
                                note = note,
                                speedName = state.travelSpeed.name,
                                endBehavior = state.endBehavior.name,
                                speedMultiplier = state.routeSpeedMultiplier,
                                stopsJson = stops
                                    .takeIf { list -> list.any { it > 0.0 } }
                                    ?.let(ScenarioStopsCodec::encode),
                            ),
                        )
                    } else {
                        onSaveCurrentAsScenario(name, note)
                    }
                    editorKey = SCENARIO_LIST_KEY
                },
                onCancel = { editorKey = SCENARIO_LIST_KEY },
                onMessageShown = onMessageShown,
                modifier = modifier,
            )
        }
    }
}

/**
 * 场景库 — every saved scenario, newest-updated first.
 *
 * Tapping a card applies it to the main editor and returns home. The per-row edit button opens
 * the editor for that row; the delete button asks for confirmation first.
 */
@Composable
fun ScenarioListScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onApply: (ScenarioEntity) -> Unit,
    onEdit: (ScenarioEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onCreate: () -> Unit,
    onSaveCurrent: () -> Unit,
    modifier: Modifier = Modifier,
    onMessageShown: () -> Unit = {},
    onImportRouteFile: (String) -> Unit = {},
) {
    val colors = MaterialTheme.appColors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Read localized templates once here (configuration-aware) instead of in the launcher
    // callbacks below, where Context.getString would be flagged as not configuration-aware.
    val exportedTemplate = stringResource(R.string.msg_route_exported)
    val exportFailedMessage = stringResource(R.string.msg_route_export_failed)
    val importReadFailedMessage = stringResource(R.string.msg_route_import_read_failed)
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingDelete by remember { mutableStateOf<ScenarioEntity?>(null) }
    var pendingExport by remember { mutableStateOf<Pair<String, String>?>(null) }

    // Export: the file is produced first, then written to the Uri the user picks. Keeping it in a
    // state variable is what lets the launcher callback (which has no scenario argument) find it.
    val createDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/gpx+xml"),
    ) { uri ->
        val export = pendingExport
        pendingExport = null
        if (uri != null && export != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    output.write(export.second.toByteArray(Charsets.UTF_8))
                }
                scope.launch {
                    snackbarHostState.showSnackbar(
                        String.format(java.util.Locale.ROOT, exportedTemplate, export.first),
                    )
                }
            } catch (_: Exception) {
                scope.launch {
                    snackbarHostState.showSnackbar(exportFailedMessage)
                }
            }
        }
    }

    val openDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = try {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        } catch (_: Exception) {
            null
        }
        if (text == null) {
            scope.launch {
                snackbarHostState.showSnackbar(importReadFailedMessage)
            }
        } else {
            onImportRouteFile(text)
        }
    }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            onMessageShown()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        topBar = {
            ScreenTopBar(
                title = stringResource(R.string.scenario_title),
                onBack = onBack,
                actions = {
                    TextButton(
                        onClick = {
                            openDocument.launch(
                                arrayOf(
                                    "application/gpx+xml",
                                    "application/vnd.google-earth.kml+xml",
                                    "application/xml",
                                    "text/xml",
                                    "text/plain",
                                    "*/*",
                                ),
                            )
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.scenario_import_route),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.ink,
                        )
                    }
                    TextButton(onClick = onCreate) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = colors.ink,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(AppSpacing.xs))
                        Text(
                            text = stringResource(R.string.scenario_new),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.ink,
                        )
                    }
                },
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
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            item(key = "current-editor") {
                CurrentEditorCard(state = state, onSaveCurrent = onSaveCurrent)
            }

            if (state.scenarios.isEmpty()) {
                item(key = "scenario-empty") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AppRadius.control),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.hairline),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xl),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        ) {
                            Text(
                                text = stringResource(R.string.scenario_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.ink,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = stringResource(R.string.scenario_empty_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            } else {
                item(key = "scenario-count") {
                    Text(
                        text = stringResource(R.string.scenario_list_count, state.scenarios.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                    )
                }
                items(state.scenarios, key = { it.id }) { entity ->
                    ScenarioCard(
                        entity = entity,
                        onApply = { onApply(entity) },
                        onEdit = { onEdit(entity) },
                        onDelete = { pendingDelete = entity },
                        onExport = {
                            val points = ScenarioCodec.decode(entity.waypointsJson).orEmpty()
                            if (points.isEmpty() || points.size > RouteFileCodec.MAX_POINTS) {
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        exportFailedMessage,
                                    )
                                }
                            } else {
                                pendingExport = entity.name to RouteFileCodec.exportGpx(entity.name, points)
                                createDocument.launch("${entity.name.ifBlank { "route" }}.gpx")
                            }
                        },
                    )
                }
            }
        }
    }

    pendingDelete?.let { entity ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.scenario_delete_title)) },
            text = { Text(stringResource(R.string.scenario_delete_message, entity.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(entity.id)
                        pendingDelete = null
                    },
                ) {
                    Text(stringResource(R.string.action_delete), color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun CurrentEditorCard(
    state: MainUiState,
    onSaveCurrent: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    val summary = when (state.mode) {
        SimulationMode.STATIC -> state.selectedPoint?.let {
            stringResource(
                R.string.scenario_current_static,
                formatPoint(it.latitude, it.longitude),
            )
        } ?: stringResource(R.string.scenario_current_empty)

        SimulationMode.ROUTE -> stringResource(
            R.string.scenario_current_route,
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
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            Text(
                text = stringResource(R.string.scenario_current_title),
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.titleSmall,
                color = colors.ink,
            )
            OutlinedButton(
                onClick = onSaveCurrent,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AppRadius.chip),
                border = BorderStroke(1.dp, colors.hairline),
            ) {
                Text(
                    text = stringResource(R.string.scenario_save_current),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.ink,
                )
            }
        }
    }
}

@Composable
private fun ScenarioCard(
    entity: ScenarioEntity,
    onApply: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onExport: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    val points = remember(entity.waypointsJson) {
        ScenarioCodec.decode(entity.waypointsJson).orEmpty()
    }
    val pointCount = points.size
    val speed = TravelSpeeds.entries.firstOrNull { it.name == entity.speedName }
    val endBehavior = EndBehavior.entries.firstOrNull { it.name == entity.endBehavior }
        ?: EndBehavior.STOP
    val isRoute = entity.mode == SimulationMode.ROUTE.name
    val summary = if (isRoute) {
        remember(entity) {
            routeSummary(
                points = points,
                travelSpeed = speed ?: TravelSpeeds.WALKING,
                endBehavior = endBehavior,
                speedMultiplier = entity.speedMultiplier,
                dwellSeconds = ScenarioStopsCodec.decode(entity.stopsJson),
            )
        }
    } else {
        null
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onApply),
        shape = RoundedCornerShape(AppRadius.control),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline),
    ) {
        Column(
            modifier = Modifier.padding(
                start = AppSpacing.lg,
                end = AppSpacing.xs,
                top = AppSpacing.sm,
                bottom = AppSpacing.md,
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = entity.name,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = stringResource(R.string.action_edit),
                        tint = colors.muted,
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.scenario_delete_title),
                        tint = colors.muted,
                    )
                }
            }

            Row(
                modifier = Modifier.padding(end = AppSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                ScenarioBadge(
                    text = stringResource(if (isRoute) R.string.mode_route else R.string.mode_static),
                    highlighted = isRoute,
                )
                Text(
                    text = stringResource(
                        if (isRoute) R.string.scenario_waypoints_count else R.string.scenario_points_count,
                        pointCount,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
                speed?.let {
                    Text(
                        text = it.label(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
                Text(
                    text = stringResource(
                        if (entity.source == SCENARIO_SOURCE_AI) {
                            R.string.scenario_source_ai
                        } else if (entity.source == SCENARIO_SOURCE_IMPORT) {
                            R.string.scenario_source_import
                        } else {
                            R.string.scenario_source_manual
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }

            if (summary != null) {
                Text(
                    text = routeSummaryText(summary),
                    modifier = Modifier.padding(end = AppSpacing.md),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.muted,
                )
            }

            if (entity.note.isNotBlank()) {
                Text(
                    text = entity.note,
                    modifier = Modifier.padding(end = AppSpacing.md),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onExport) {
                    Text(
                        text = stringResource(R.string.scenario_export_gpx),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accentCyan,
                    )
                }
            }
        }
    }
}

@Composable
private fun ScenarioBadge(text: String, highlighted: Boolean) {
    val colors = MaterialTheme.appColors
    Surface(
        shape = RoundedCornerShape(AppRadius.chip),
        color = if (highlighted) colors.cyanSoft else colors.surfaceMuted,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            color = colors.ink,
        )
    }
}
