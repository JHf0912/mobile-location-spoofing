package com.snake.mobilespoofing.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.core.geo.EndBehavior
import com.snake.mobilespoofing.core.geo.TravelSpeeds
import com.snake.mobilespoofing.core.model.FavoriteItem
import com.snake.mobilespoofing.ui.geo.RegionHit
import com.snake.mobilespoofing.ui.scenario.routeSummary
import com.snake.mobilespoofing.ui.scenario.routeSummaryText
import com.snake.mobilespoofing.ui.components.AppTopBar
import com.snake.mobilespoofing.ui.components.BottomActionBar
import com.snake.mobilespoofing.ui.components.BoundaryNote
import com.snake.mobilespoofing.ui.components.CoordinateInputField
import com.snake.mobilespoofing.ui.components.FavoriteSection
import com.snake.mobilespoofing.ui.components.LiveDiagnosticsCard
import com.snake.mobilespoofing.ui.components.MapCard
import com.snake.mobilespoofing.ui.components.ModeSegmentedControl
import com.snake.mobilespoofing.ui.components.RouteControls
import com.snake.mobilespoofing.ui.components.SectionHeader
import com.snake.mobilespoofing.ui.components.SetupChecklist
import com.snake.mobilespoofing.ui.components.StatusHero
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.appColors
import kotlinx.coroutines.delay

/** All UI events in one object, so [MainScreen] stays stateless and previews stay cheap. */
data class MainActions(
    val onMapPointSelected: (Double, Double) -> Unit = { _, _ -> },
    /** Returns true when the coordinate was accepted, so the field knows whether to clear. */
    val onCoordinateInput: (String) -> Boolean = { false },
    val onModeChanged: (SimulationMode) -> Unit = {},
    val onTravelSpeedChanged: (TravelSpeeds) -> Unit = {},
    val onEndBehaviorChanged: (EndBehavior) -> Unit = {},
    val onRouteSpeedMultiplierChanged: (Double) -> Unit = {},
    val onUndoWaypoint: () -> Unit = {},
    val onClearRoute: () -> Unit = {},
    val onLoadSampleRoute: () -> Unit = {},
    /** Applies a WGS84 point picked from the offline place directory. */
    val onSelectWgsPoint: (Double, Double) -> Unit = { _, _ -> },
    /** Offline place search; the screen calls this from a dialog. */
    val onSearchRegions: suspend (String, Int) -> List<RegionHit> = { _, _ -> emptyList() },
    /**
     * Saves the named point. The callback runs only after the repository write succeeded, so the
     * text field can clear without losing a name whose save failed.
     */
    val onSaveFavorite: (String, String, () -> Unit) -> Unit = { _, _, _ -> },
    val onRemoveFavorite: (Long) -> Unit = {},
    val onPickFavorite: (FavoriteItem) -> Unit = {},
    val onStart: () -> Unit = {},
    val onStop: () -> Unit = {},
    val onRequestPermissions: () -> Unit = {},
    val onOpenDeveloperOptions: () -> Unit = {},
    val onOpenBatterySettings: () -> Unit = {},
    val onOpenNotificationSettings: () -> Unit = {},
    /** Course UI: top-level destinations reachable from the app bar. */
    val onOpenScenarios: () -> Unit = {},
    val onOpenHistory: () -> Unit = {},
)

@Composable
fun MainScreen(
    state: MainUiState,
    actions: MainActions,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val colors = MaterialTheme.appColors
    var favoriteName by rememberSaveable { mutableStateOf("") }
    var showRegionSearch by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        topBar = {
            AppTopBar(
                session = state.session,
                onOpenScenarios = actions.onOpenScenarios,
                onOpenHistory = actions.onOpenHistory,
            )
        },
        bottomBar = {
            BottomActionBar(
                canStart = state.canStartSession,
                canStop = state.canStop,
                onStart = actions.onStart,
                onStop = actions.onStop,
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
            item(key = "hero") {
                StaggeredEntrance(index = 0) {
                    StatusHero(state)
                }
            }

            item(key = "location") {
                StaggeredEntrance(index = 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                        SectionHeader(
                            title = stringResource(R.string.section_location),
                            subtitle = stringResource(
                                if (state.mode == SimulationMode.STATIC) {
                                    R.string.section_location_hint_static
                                } else {
                                    R.string.section_location_hint_route
                                },
                            ),
                        )
                        ModeSegmentedControl(
                            selected = state.mode,
                            onSelected = actions.onModeChanged,
                        )
                        MapCard(
                            state = state,
                            onPointSelected = { latLng ->
                                actions.onMapPointSelected(latLng.latitude, latLng.longitude)
                            },
                        )
                        CoordinateInputField(onSubmit = actions.onCoordinateInput)
                        OutlinedButton(
                            onClick = { showRegionSearch = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(AppRadius.chip),
                            border = BorderStroke(1.dp, colors.hairline),
                        ) {
                            Text(
                                text = stringResource(R.string.geo_search_open),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.ink,
                            )
                        }
                    }
                }
            }

            if (state.mode == SimulationMode.ROUTE) {
                item(key = "route") {
                    StaggeredEntrance(index = 2) {
                        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                            SectionHeader(title = stringResource(R.string.section_route))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                            ) {
                                OutlinedButton(
                                    onClick = actions.onLoadSampleRoute,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp),
                                    shape = RoundedCornerShape(AppRadius.chip),
                                    border = BorderStroke(1.dp, colors.hairline),
                                ) {
                                    Text(
                                        text = stringResource(R.string.route_sample),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.ink,
                                    )
                                }
                            }
                            RouteControls(
                                state = state,
                                onSpeedChanged = actions.onTravelSpeedChanged,
                                onEndBehaviorChanged = actions.onEndBehaviorChanged,
                                onUndo = actions.onUndoWaypoint,
                                onClear = actions.onClearRoute,
                            )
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
                                    style = MaterialTheme.typography.bodySmall
                                        .copy(fontFeatureSettings = "tnum"),
                                    color = colors.muted,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "setup") {
                StaggeredEntrance(index = 3) {
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                        SectionHeader(
                            title = stringResource(R.string.section_setup),
                            subtitle = stringResource(R.string.section_setup_hint),
                        )
                        SetupChecklist(
                            permissionGranted = state.permissionGranted,
                            canMock = state.canMock,
                            batteryWhitelisted = state.batteryWhitelisted,
                            notificationsGranted = state.notificationsGranted,
                            onRequestPermission = actions.onRequestPermissions,
                            onOpenDeveloperOptions = actions.onOpenDeveloperOptions,
                            onOpenBatterySettings = actions.onOpenBatterySettings,
                            onOpenNotificationSettings = actions.onOpenNotificationSettings,
                        )
                    }
                }
            }

            item(key = "diagnostics") {
                StaggeredEntrance(index = 4) {
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                        SectionHeader(
                            title = stringResource(R.string.section_diagnostics),
                            subtitle = stringResource(R.string.section_diagnostics_hint),
                        )
                        LiveDiagnosticsCard(state)
                    }
                }
            }

            item(key = "boundary-note") {
                StaggeredEntrance(index = 5) {
                    BoundaryNote()
                }
            }

            item(key = "favorites") {
                StaggeredEntrance(index = 6) {
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                        SectionHeader(title = stringResource(R.string.section_favorites))
                        FavoriteSection(
                            favorites = state.favorites,
                            favoriteName = favoriteName,
                            onFavoriteNameChange = { favoriteName = it },
                            canSave = state.mode == SimulationMode.STATIC && state.selectedPoint != null,
                            onSave = { name, group ->
                                // Clear the field only once the save succeeded; on failure the
                                // typed name stays so the user can retry it.
                                actions.onSaveFavorite(name, group) { favoriteName = "" }
                            },
                            onPick = actions.onPickFavorite,
                            onDelete = actions.onRemoveFavorite,
                        )
                    }
                }
            }

            item(key = "bottom-space") {
                Spacer(Modifier.height(AppSpacing.sm))
            }
        }
    }

    if (showRegionSearch) {
        RegionSearchDialog(
            search = actions.onSearchRegions,
            onPick = { hit ->
                actions.onSelectWgsPoint(hit.lat, hit.lng)
                showRegionSearch = false
            },
            onDismiss = { showRegionSearch = false },
        )
    }
}

/**
 * Offline place search dialog. The query is debounced 250 ms so typing does not re-filter the
 * 6 000-entry directory on every character; results are shown in a scrollable list and a tap
 * applies the WGS84 position through [onPick].
 */
@Composable
private fun RegionSearchDialog(
    search: suspend (String, Int) -> List<RegionHit>,
    onPick: (RegionHit) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<RegionHit>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        val term = query.trim()
        if (term.isEmpty()) {
            results = emptyList()
            loading = false
            searched = false
            return@LaunchedEffect
        }
        loading = true
        delay(250)
        results = search(term, 30)
        loading = false
        searched = true
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.geo_search_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.geo_search_hint),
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

                when {
                    loading -> Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = AppSpacing.md),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.height(20.dp))
                        Text(
                            text = stringResource(R.string.geo_search_loading),
                            modifier = Modifier.padding(start = AppSpacing.sm),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                        )
                    }

                    searched && results.isEmpty() -> Text(
                        text = stringResource(R.string.geo_search_empty),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = AppSpacing.md),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )

                    else -> Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        results.forEach { hit ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Button) { onPick(hit) }
                                    .padding(vertical = AppSpacing.sm),
                            ) {
                                Text(
                                    text = hit.display,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = com.snake.mobilespoofing.ui.formatPoint(hit.lat, hit.lng),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = colors.muted,
                                )
                            }
                            HorizontalDivider(color = colors.hairline)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
