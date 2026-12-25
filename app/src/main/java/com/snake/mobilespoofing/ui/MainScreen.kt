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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.core.geo.EndBehavior
import com.snake.mobilespoofing.core.geo.TravelSpeeds
import com.snake.mobilespoofing.core.model.FavoriteItem
import com.snake.mobilespoofing.ui.geo.PlaceHit
import com.snake.mobilespoofing.ui.geo.PlaceSearchHistory
import com.snake.mobilespoofing.ui.geo.PlaceSearchOutcome
import com.snake.mobilespoofing.ui.geo.PlaceSearchScreen
import com.snake.mobilespoofing.ui.geo.PlaceSearchSource
import com.snake.mobilespoofing.ui.scenario.routeSummary
import com.snake.mobilespoofing.ui.scenario.routeSummaryText
import com.snake.mobilespoofing.ui.components.AppTopBar
import com.snake.mobilespoofing.ui.components.BottomActionBar
import com.snake.mobilespoofing.ui.components.BoundaryNote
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
    /**
     * Detailed place search used by the full-screen search page: AMap POI search with the bundled
     * city directory as fallback. Suspending so the screen can debounce and cancel naturally.
     */
    val onSearchPlaces: suspend (String, Int) -> PlaceSearchOutcome =
        { _, _ -> PlaceSearchOutcome(emptyList(), PlaceSearchSource.ONLINE) },
    /** Applies a search result (GCJ02) through the normal point/waypoint path. */
    val onSelectPlace: (PlaceHit) -> Unit = {},
    /** Adds a search hit to favorites, or removes it again when its heart is already filled. */
    val onTogglePlaceFavorite: (PlaceHit) -> Unit = {},
    /** Kept for compatibility with older callers; the search page uses [onSelectPlace]. */
    val onSelectWgsPoint: (Double, Double) -> Unit = { _, _ -> },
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
    val context = LocalContext.current
    var favoriteName by rememberSaveable { mutableStateOf("") }
    var showRegionSearch by rememberSaveable { mutableStateOf(false) }
    val placeHistory = remember(context) { PlaceSearchHistory(context) }

    if (showRegionSearch) {
        PlaceSearchScreen(
            search = actions.onSearchPlaces,
            history = placeHistory,
            currentPoint = state.selectedPoint,
            favorites = state.favorites,
            onToggleFavorite = actions.onTogglePlaceFavorite,
            onPick = { hit ->
                actions.onSelectPlace(hit)
                showRegionSearch = false
            },
            onClose = { showRegionSearch = false },
        )
    } else {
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
                        OutlinedButton(
                            onClick = { showRegionSearch = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(AppRadius.chip),
                            border = BorderStroke(1.dp, colors.hairline),
                            contentPadding = PaddingValues(horizontal = AppSpacing.lg),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = colors.muted,
                                )
                                Text(
                                    text = stringResource(R.string.place_search_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        MapCard(
                            state = state,
                            onPointSelected = { latLng ->
                                actions.onMapPointSelected(latLng.latitude, latLng.longitude)
                            },
                        )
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
    }
}
