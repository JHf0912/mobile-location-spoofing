package com.snake.mobilespoofing.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.snake.mobilespoofing.BuildConfig
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.account.AuthApiException
import com.snake.mobilespoofing.account.AuthRepository
import com.snake.mobilespoofing.account.isUnauthorized
import com.snake.mobilespoofing.admin.AdminApi
import com.snake.mobilespoofing.admin.AdminApiException
import com.snake.mobilespoofing.admin.isBadKey
import com.snake.mobilespoofing.feedback.FeedbackApi
import com.snake.mobilespoofing.ai.AiAssistantController
import com.snake.mobilespoofing.ai.AiMemoryPolicy
import com.snake.mobilespoofing.ai.LlmConfig
import com.snake.mobilespoofing.ai.ScenarioDraft
import com.snake.mobilespoofing.ai.action.AiActionCatalog
import com.snake.mobilespoofing.ai.action.AiActionContext
import com.snake.mobilespoofing.ai.action.AiActionParser
import com.snake.mobilespoofing.ai.action.AiPlan
import com.snake.mobilespoofing.ai.action.AppAiAction
import com.snake.mobilespoofing.ai.action.LocalAiCommandParser
import com.snake.mobilespoofing.ai.action.SocialActionMatcher
import com.snake.mobilespoofing.ai.action.SocialTargetMatch
import com.snake.mobilespoofing.core.data.ChatConversationEntity
import com.snake.mobilespoofing.core.data.ChatMessageEntity
import com.snake.mobilespoofing.core.data.ChatRepository
import com.snake.mobilespoofing.core.data.FavoriteRepository
import com.snake.mobilespoofing.core.data.RunRecordEntity
import com.snake.mobilespoofing.core.data.RunRecordRepository
import com.snake.mobilespoofing.core.data.ScenarioCodec
import com.snake.mobilespoofing.core.data.ScenarioEntity
import com.snake.mobilespoofing.core.data.ScenarioRepository
import com.snake.mobilespoofing.core.data.ScenarioStopsCodec
import com.snake.mobilespoofing.core.geo.CoordinateTransformer
import com.snake.mobilespoofing.core.geo.EndBehavior
import com.snake.mobilespoofing.core.geo.RouteFileCodec
import com.snake.mobilespoofing.core.geo.RouteFileException
import com.snake.mobilespoofing.core.geo.TravelSpeeds
import com.snake.mobilespoofing.core.location.CurrentLocationSource
import com.snake.mobilespoofing.core.location.MockPermissionChecker
import com.snake.mobilespoofing.core.location.MockStatusStore
import com.snake.mobilespoofing.core.location.SessionConfigStore
import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.FavoriteItem
import com.snake.mobilespoofing.core.model.GeoPoint
import com.snake.mobilespoofing.core.model.SessionState
import com.snake.mobilespoofing.core.model.canStartNewSession
import com.snake.mobilespoofing.core.model.isSessionActive
import com.snake.mobilespoofing.domain.StartMockUseCase
import com.snake.mobilespoofing.domain.StopMockUseCase
import com.snake.mobilespoofing.social.SocialApi
import com.snake.mobilespoofing.social.SocialApiException
import com.snake.mobilespoofing.social.isUnauthorized
import com.snake.mobilespoofing.update.AppUpdateEvaluator
import com.snake.mobilespoofing.update.AppUpdateStore
import com.snake.mobilespoofing.update.AppVersionApi
import com.snake.mobilespoofing.update.UpdateDecision
import com.snake.mobilespoofing.update.UpdateDownloadMath
import com.snake.mobilespoofing.update.UpdateDownloadPhase
import com.snake.mobilespoofing.update.UpdateDownloadState
import com.snake.mobilespoofing.update.UpdateDownloader
import com.snake.mobilespoofing.update.UpdateUrl
import com.snake.mobilespoofing.ui.admin.AdminUiState
import com.snake.mobilespoofing.ui.input.CoordinateParseError
import com.snake.mobilespoofing.ui.input.CoordinateParseResult
import com.snake.mobilespoofing.ui.input.parseCoordinateInput
import com.snake.mobilespoofing.ui.chat.AttachmentStore
import com.snake.mobilespoofing.ui.chat.ChatAttachment
import com.snake.mobilespoofing.ui.chat.ChatAttachmentCodec
import com.snake.mobilespoofing.ui.chat.ChatAttachmentPolicy
import com.snake.mobilespoofing.ui.chat.ChatDraftCodec
import com.snake.mobilespoofing.ui.chat.ChatIntent
import com.snake.mobilespoofing.ui.chat.ChatIntentRouter
import com.snake.mobilespoofing.ui.chat.ChatMessageKind
import com.snake.mobilespoofing.ui.chat.ChatPrompts
import com.snake.mobilespoofing.ui.chat.ChatRole
import com.snake.mobilespoofing.ui.chat.AiActionConfirmation
import com.snake.mobilespoofing.ui.chat.AiActionConfirmationDecision
import com.snake.mobilespoofing.ui.chat.AiActionExecutor
import com.snake.mobilespoofing.ui.chat.AiActionText
import com.snake.mobilespoofing.ui.chat.AiMemoryStore
import com.snake.mobilespoofing.ui.geo.RegionDirectory
import com.snake.mobilespoofing.ui.geo.RegionHit
import com.snake.mobilespoofing.ui.geo.AmapPlaceSearcher
import com.snake.mobilespoofing.ui.geo.PlaceHit
import com.snake.mobilespoofing.ui.geo.PlaceFavoriteMatcher
import com.snake.mobilespoofing.ui.geo.PlaceSearchOutcome
import com.snake.mobilespoofing.ui.geo.PlaceSearchSource
import com.snake.mobilespoofing.ui.geo.distanceMetersFrom
import com.snake.mobilespoofing.ui.geo.regionHitToPlaceHit
import com.snake.mobilespoofing.ui.scenario.SCENARIO_NAME_MAX_LENGTH
import com.snake.mobilespoofing.ui.scenario.SCENARIO_SOURCE_AI
import com.snake.mobilespoofing.ui.scenario.SCENARIO_SOURCE_IMPORT
import com.snake.mobilespoofing.ui.scenario.SCENARIO_SOURCE_MANUAL
import com.snake.mobilespoofing.ui.scenario.ScenarioDraftError
import com.snake.mobilespoofing.ui.scenario.ScenarioEditorValues
import com.snake.mobilespoofing.ui.scenario.ScenarioNameError
import com.snake.mobilespoofing.ui.scenario.currentScenarioPoints
import com.snake.mobilespoofing.ui.scenario.scenarioDraftError
import com.snake.mobilespoofing.ui.scenario.scenarioEditorValues
import com.snake.mobilespoofing.ui.scenario.scenarioNameError
import com.snake.mobilespoofing.ui.social.displayName
import com.snake.mobilespoofing.ui.social.displayNameOf
import com.snake.mobilespoofing.ui.social.remarkForNickname
import com.snake.mobilespoofing.ui.social.SocialOperationResult
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class MainViewModel @Inject constructor(
    private val favoriteRepository: FavoriteRepository,
    private val startMockUseCase: StartMockUseCase,
    private val stopMockUseCase: StopMockUseCase,
    private val statusStore: MockStatusStore,
    private val permissionChecker: MockPermissionChecker,
    private val currentLocationSource: CurrentLocationSource,
    private val sessionConfigStore: SessionConfigStore,
    private val scenarioRepository: ScenarioRepository,
    private val runRecordRepository: RunRecordRepository,
    private val chatRepository: ChatRepository,
    private val authRepository: AuthRepository,
    private val socialApi: SocialApi,
    private val adminApi: AdminApi,
    private val feedbackApi: FeedbackApi,
    private val appVersionApi: AppVersionApi,
    private val appUpdateStore: AppUpdateStore,
    private val savedStateHandle: SavedStateHandle,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    /** Lazy offline place lookup over the bundled `regions/` assets. */
    private val regionDirectory = RegionDirectory(appContext.assets)

    /** Online POI search through the AMap Search SDK; the offline directory is the fallback. */
    private val amapPlaceSearcher = AmapPlaceSearcher(appContext)

    /** Local (SharedPreferences) store for the chat list's pinned / muted conversation ids. */
    private val socialPrefs = com.snake.mobilespoofing.ui.social.SocialPrefs(appContext)

    /** Local-only long-term memory / personal profile for the AI chat. */
    private val aiMemoryStore = AiMemoryStore(appContext)

    /** Executes a validated [AppAiAction] against this ViewModel's own operations. */
    private val aiActionExecutor = AiActionExecutor(this)

    /** In-app APK download + system installer launcher for the 版本更新提醒 flow. */
    private val updateDownloader = UpdateDownloader(appContext)

    /** The running APK download, so a 「取消下载」 or dismiss can cancel it cooperatively. */
    private var updateDownloadJob: Job? = null

    /**
     * The in-flight user search (group-member picker / 添加朋友). A query change or a newer search
     * cancels it so a slow answer for an older query can never land in the current results.
     */
    private var userSearchJob: Job? = null

    /** Serializes heart toggles on the place-search screen so a double tap cannot save twice. */
    private var placeFavoriteJob: Job? = null

    /** The startup fix is requested at most once per ViewModel, never on every resume. */
    private var defaultLocationRequested = false

    /** Scenario most recently applied or saved, used as the run record label. */
    private var currentScenarioName: String? = null

    private val runRecordTracker = RunRecordTracker(
        nowWall = { System.currentTimeMillis() },
        nowElapsed = { SystemClock.elapsedRealtime() },
    )

    init {
        _uiState.update { it.copy(chat = it.chat.copy(memories = aiMemoryStore.load())) }
        // Restore before the collectors start: the session collector emits immediately, and a
        // restore afterwards would overwrite whatever it just published.
        restoreEditorState()
        observeSession()
        observeFavorites()
        observeScenarios()
        observeRunRecords()
        observeChatConversations()
        refreshCapabilities()
        restoreSession()
        refreshServerHealth()
        checkAppUpdate(manual = false)
        // Load the client-only chat preferences so pinned/muted survive a restart.
        _uiState.update {
            it.copy(
                social = it.social.copy(
                    pinnedConversationIds = socialPrefs.loadPinned(),
                    mutedConversationIds = socialPrefs.loadMuted(),
                ),
            )
        }
    }

    /**
     * Map taps arrive in GCJ02 — that is AMap's datum — and are converted immediately, so every
     * position held in state is WGS84.
     */
    fun onMapPointSelected(latitude: Double, longitude: Double) {
        val wgs84 = CoordinateTransformer.toWgs84(GeoPoint(latitude, longitude, CoordType.GCJ02))
        updateEditorState { state ->
            when (state.mode) {
                SimulationMode.STATIC -> state.copy(selectedPoint = wgs84, message = null).clearedPlaceLabel()
                SimulationMode.ROUTE -> state.copy(
                    routeWaypoints = state.appendedWaypoint(wgs84),
                    message = null,
                ).clearedPlaceLabel()
            }
        }
    }

    fun onModeChanged(mode: SimulationMode) {
        updateEditorState { it.copy(mode = mode, message = null).clearedPlaceLabel() }
    }

    /**
     * Applies a typed or pasted coordinate. Plain `lat,lon` is WGS84 (the parser's default);
     * `geo:` forms are WGS84 by definition. This is a separate entry point from
     * [onMapPointSelected], whose coordinates are GCJ02 from AMap.
     *
     * Returns true only when the input was accepted, so the field can keep the text (and the
     * user can fix it) after a rejection.
     */
    fun onCoordinateInput(raw: String): Boolean {
        val point = when (val result = parseCoordinateInput(raw)) {
            is CoordinateParseResult.Ok -> result.point

            is CoordinateParseResult.Invalid -> {
                _uiState.update { it.copy(message = appContext.getString(result.reason.messageRes())) }
                return false
            }
        }

        // A full route must not report success: the field would clear and the user would think
        // the coordinate was added. Keep the text and explain the cap instead.
        val current = _uiState.value
        if (current.mode == SimulationMode.ROUTE &&
            appendRouteWaypoint(current.routeWaypoints, point) is RouteAppendResult.Full
        ) {
            _uiState.update {
                it.copy(
                    message = appContext.getString(
                        R.string.msg_route_full,
                        EditorSnapshot.MAX_ROUTE_WAYPOINTS,
                    ),
                )
            }
            return false
        }

        updateEditorState { state ->
            when (state.mode) {
                SimulationMode.STATIC -> state.copy(selectedPoint = point, message = null).clearedPlaceLabel()
                SimulationMode.ROUTE -> when (val append = appendRouteWaypoint(state.routeWaypoints, point)) {
                    is RouteAppendResult.Appended -> state.copy(
                        routeWaypoints = append.waypoints,
                        message = null,
                    ).clearedPlaceLabel()
                    // The pre-check above already rejected a full route; keep the state unchanged
                    // if an editor change still races us here.
                    RouteAppendResult.Full -> state
                }
            }
        }
        return true
    }

    private fun CoordinateParseError.messageRes(): Int = when (this) {
        CoordinateParseError.Empty -> R.string.msg_coordinate_empty
        CoordinateParseError.Malformed -> R.string.msg_coordinate_malformed
        CoordinateParseError.OutOfRange -> R.string.msg_coordinate_out_of_range
        CoordinateParseError.NotFinite -> R.string.msg_coordinate_not_finite
    }

    /**
     * Applies a place picked from the offline region directory. The coordinates are WGS84, so this
     * is the same boundary rule as [onCoordinateInput]: set the point in STATIC, append a waypoint
     * in ROUTE.
     */
    fun selectWgsPoint(latitude: Double, longitude: Double) {
        if (!latitude.isFinite() || !longitude.isFinite() ||
            latitude !in -90.0..90.0 || longitude !in -180.0..180.0
        ) {
            _uiState.update { it.copy(message = appContext.getString(R.string.msg_coordinate_out_of_range)) }
            return
        }
        val point = GeoPoint(latitude, longitude, CoordType.WGS84)
        val current = _uiState.value
        if (current.mode == SimulationMode.ROUTE &&
            appendRouteWaypoint(current.routeWaypoints, point) is RouteAppendResult.Full
        ) {
            _uiState.update {
                it.copy(
                    message = appContext.getString(
                        R.string.msg_route_full,
                        EditorSnapshot.MAX_ROUTE_WAYPOINTS,
                    ),
                )
            }
            return
        }
        updateEditorState { state ->
            when (state.mode) {
                SimulationMode.STATIC -> state.copy(selectedPoint = point, message = null).clearedPlaceLabel()
                SimulationMode.ROUTE -> {
                    val appended = appendRouteWaypoint(state.routeWaypoints, point)
                    if (appended is RouteAppendResult.Appended) {
                        state.copy(routeWaypoints = appended.waypoints, message = null).clearedPlaceLabel()
                    } else {
                        state
                    }
                }
            }
        }
    }

    /**
     * Replaces the route editor with an imported WGS84 waypoint list (deep link / `ACTION_SEND`
     * route share). Out-of-range points are dropped, the list is capped at the saved-state limit,
     * and a route shorter than the minimum is rejected with a message instead of being applied.
     */
    fun setWgsRoute(points: List<GeoPoint>) {
        val sanitized = points.asSequence()
            .filter {
                it.latitude.isFinite() && it.longitude.isFinite() &&
                    it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0
            }
            .take(EditorSnapshot.MAX_ROUTE_WAYPOINTS)
            .map { GeoPoint(it.latitude, it.longitude, CoordType.WGS84) }
            .toList()

        if (sanitized.size < MainUiState.MIN_ROUTE_WAYPOINTS) {
            showMessage(
                appContext.getString(R.string.msg_route_too_short, MainUiState.MIN_ROUTE_WAYPOINTS),
            )
            return
        }

        updateEditorState {
            it.copy(
                mode = SimulationMode.ROUTE,
                routeWaypoints = sanitized,
                selectedPoint = null,
                routeDwellSeconds = emptyList(),
                message = appContext.getString(R.string.msg_route_loaded, sanitized.size),
            ).clearedPlaceLabel()
        }
    }

    /** Publishes a one-off user-facing message; the active screen shows it via the snackbar host. */
    fun showMessage(text: String) {
        _uiState.update { it.copy(message = text) }
    }

    /** Resource-based overload so Compose callers do not need `LocalContext.current.getString`. */
    fun showMessage(resId: Int) {
        showMessage(appContext.getString(resId))
    }

    /** Offline place search over the bundled region assets; safe to call from a Compose effect. */
    suspend fun searchRegions(query: String, limit: Int = 30): List<RegionHit> =
        try {
            regionDirectory.search(query, limit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }

    /**
     * Detailed place search for the search screen: AMap POI search first, then the bundled
     * city/district directory when the online call fails or returns nothing. Every hit gets a
     * distance from the current selected point (when one exists) for display.
     */
    suspend fun searchPlaces(query: String, limit: Int = 20): PlaceSearchOutcome {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return PlaceSearchOutcome(emptyList(), PlaceSearchSource.ONLINE)
        }
        val origin = _uiState.value.selectedPoint

        val online = try {
            amapPlaceSearcher.search(trimmed, limit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        if (online.isNotEmpty()) {
            return PlaceSearchOutcome(
                hits = online.map { it.withDistanceFrom(origin) },
                source = PlaceSearchSource.ONLINE,
            )
        }

        val offline = try {
            regionDirectory.search(trimmed, limit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        if (offline.isNotEmpty()) {
            return PlaceSearchOutcome(
                hits = offline.map { regionHitToPlaceHit(it).withDistanceFrom(origin) },
                source = PlaceSearchSource.OFFLINE,
                message = appContext.getString(R.string.place_search_offline_note),
            )
        }
        return PlaceSearchOutcome(
            hits = emptyList(),
            source = PlaceSearchSource.ONLINE,
            message = appContext.getString(R.string.place_search_no_result),
        )
    }

    /**
     * Applies a search hit. Its GCJ02 coordinates go through the same [onMapPointSelected] path as
     * a map tap (STATIC replaces the point, ROUTE appends a waypoint); only a static selection
     * keeps the human label/address, since a route has many points.
     */
    fun selectPlace(hit: PlaceHit) {
        onMapPointSelected(hit.lat, hit.lng)
        if (_uiState.value.mode == SimulationMode.STATIC) {
            val label = hit.name.trim().ifBlank { hit.address.trim() }
            _uiState.update {
                it.copy(
                    selectedPointLabel = label.takeIf { value -> value.isNotEmpty() },
                    selectedPointAddress = hit.address.trim().takeIf { value -> value.isNotEmpty() },
                )
            }
        } else {
            _uiState.update { it.copy(selectedPointLabel = null, selectedPointAddress = null) }
        }
    }

    /**
     * Heart button on a place-search result: save the place (its human name + WGS84 point) or
     * remove the existing favorite at the same name/place. Favorites still flow from Room, so the
     * heart state and the list below the map update from the same source of truth.
     */
    fun togglePlaceFavorite(hit: PlaceHit) {
        if (placeFavoriteJob?.isActive == true) return
        placeFavoriteJob = viewModelScope.launch {
            try {
                val existing = PlaceFavoriteMatcher.findFavorite(hit, _uiState.value.favorites)
                if (existing != null) {
                    favoriteRepository.delete(existing.id)
                    _uiState.update { it.copy(message = appContext.getString(R.string.place_search_favorite_removed)) }
                } else {
                    val name = PlaceFavoriteMatcher.displayName(hit)
                        .ifBlank { appContext.getString(R.string.favorite_unnamed) }
                    favoriteRepository.save(name, PlaceFavoriteMatcher.wgs84Point(hit))
                    _uiState.update { it.copy(message = appContext.getString(R.string.msg_favorite_saved)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(message = appContext.getString(R.string.msg_save_failed, e.message.orEmpty()))
                }
            }
        }
    }

    private fun PlaceHit.withDistanceFrom(origin: GeoPoint?): PlaceHit =
        copy(distanceMeters = distanceMetersFrom(origin, this))

    fun onTravelSpeedChanged(speed: TravelSpeeds) {
        updateEditorState { it.copy(travelSpeed = speed) }
    }

    fun onEndBehaviorChanged(behavior: EndBehavior) {
        updateEditorState { it.copy(endBehavior = behavior) }
    }

    /** Route playback multiplier from the scenario editor; clamped to the movement source's range. */
    fun onRouteSpeedMultiplierChanged(multiplier: Double) {
        val clamped = multiplier.coerceIn(1.0, 5.0)
        updateEditorState { it.copy(routeSpeedMultiplier = clamped) }
    }

    /**
     * One "dwell at every waypoint" value from the editor. A single number is repeated for each
     * current waypoint; zero/blank clears the stops entirely.
     */
    fun onRouteDwellEachChanged(seconds: Double) {
        val sanitized = if (seconds.isFinite() && seconds > 0.0) seconds else 0.0
        updateEditorState { state ->
            val stops = if (sanitized <= 0.0 || state.routeWaypoints.isEmpty()) {
                emptyList()
            } else {
                List(state.routeWaypoints.size) { sanitized }
            }
            state.copy(routeDwellSeconds = stops)
        }
    }

    /** Seeds a short demo route around Taizhou so the route UI can be tried without a map. */
    fun loadSampleRoute() {
        updateEditorState {
            it.copy(
                mode = SimulationMode.ROUTE,
                routeWaypoints = SAMPLE_ROUTE_POINTS,
                routeDwellSeconds = emptyList(),
                message = null,
            ).clearedPlaceLabel()
        }
    }

    fun onUndoLastWaypoint() {
        updateEditorState { state ->
            if (state.routeWaypoints.isEmpty()) state
            else state.copy(
                routeWaypoints = state.routeWaypoints.dropLast(1),
                // Keep stops aligned with the surviving waypoints; a stale trailing dwell would
                // make the movement source reject the next start.
                routeDwellSeconds = state.routeDwellSeconds.dropLast(1),
            ).clearedPlaceLabel()
        }
    }

    fun onClearRoute() {
        // Clearing the route must also drop the per-waypoint stops (they are index-aligned with the
        // waypoints) and reset the playback multiplier, otherwise the next route inherits them.
        updateEditorState {
            it.copy(
                routeWaypoints = emptyList(),
                routeDwellSeconds = emptyList(),
                routeSpeedMultiplier = 1.0,
                message = null,
            ).clearedPlaceLabel()
        }
    }

    fun saveFavorite(name: String, groupName: String = "", onSaved: () -> Unit) {
        val state = _uiState.value
        if (state.mode != SimulationMode.STATIC) {
            // A route is a list of waypoints; the favorites table stores a single point. Saving
            // here used to store a stale selectedPoint that had nothing to do with the route.
            _uiState.update { it.copy(message = appContext.getString(R.string.msg_route_favorite_unsupported)) }
            return
        }
        val target = state.selectedPoint ?: run {
            _uiState.update { it.copy(message = appContext.getString(R.string.msg_select_point)) }
            return
        }
        viewModelScope.launch {
            try {
                favoriteRepository.save(name, target, groupName.trim())
                _uiState.update { it.copy(message = appContext.getString(R.string.msg_favorite_saved)) }
                // The text field is cleared only here: a failed save must keep the typed name so
                // the user can retry without retyping it.
                onSaved()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(message = appContext.getString(R.string.msg_save_failed, e.message.orEmpty()))
                }
            }
        }
    }

    fun removeFavorite(id: Long) {
        viewModelScope.launch {
            try {
                favoriteRepository.delete(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(message = appContext.getString(R.string.msg_delete_failed, e.message.orEmpty()))
                }
            }
        }
    }

    fun pickFavorite(item: FavoriteItem) {
        // Convert at the boundary, exactly like a map tap. A legacy/corrupt row can carry a
        // non-WGS84 datum, and both movement sources require WGS84.
        val wgs84 = CoordinateTransformer.toWgs84(item.point)
        updateEditorState { state ->
            when (state.mode) {
                SimulationMode.STATIC -> state.copy(
                    selectedPoint = wgs84,
                    message = null,
                    selectedPointLabel = item.name.trim().takeIf { it.isNotEmpty() },
                    selectedPointAddress = null,
                )
                // In route mode a favorite is a waypoint, not a replacement for the whole route.
                SimulationMode.ROUTE -> state.copy(
                    routeWaypoints = state.appendedWaypoint(wgs84),
                    message = null,
                ).clearedPlaceLabel()
            }
        }
    }

    // ---- Course feature: scenario library ------------------------------------------------

    /**
     * Loads a stored scenario into the editor state.
     *
     * The codec always stores WGS84 pairs, which is what the editor holds. A row whose JSON does
     * not decode (or whose mode is unknown) reports a message instead of crashing the collector.
     */
    fun applyScenario(entity: ScenarioEntity) {
        val points = ScenarioCodec.decode(entity.waypointsJson) ?: run {
            showScenarioInvalid()
            return
        }
        val values = scenarioEditorValues(
            modeName = entity.mode,
            points = points,
            speedName = entity.speedName,
            endBehaviorName = entity.endBehavior,
            speedMultiplier = entity.speedMultiplier,
            dwellSeconds = ScenarioStopsCodec.decode(entity.stopsJson),
        ) ?: run {
            showScenarioInvalid()
            return
        }
        applyScenarioValues(values, entity.name)
    }

    /** Applies an AI draft to the editor; same mapping rules as [applyScenario]. */
    fun applyDraft(draft: ScenarioDraft) {
        val values = scenarioEditorValues(
            modeName = draft.mode,
            points = draft.waypoints,
            speedName = draft.speedName,
            endBehaviorName = draft.endBehaviorName,
        ) ?: run {
            showScenarioInvalid()
            return
        }
        applyScenarioValues(values, draft.name)
    }

    private fun applyScenarioValues(values: ScenarioEditorValues, name: String) {
        val label = name.trim()
        currentScenarioName = label.takeIf { it.isNotEmpty() }
        updateEditorState { state ->
            state.copy(
                mode = values.mode,
                selectedPoint = values.selectedPoint,
                routeWaypoints = values.routeWaypoints,
                travelSpeed = values.travelSpeed,
                endBehavior = values.endBehavior,
                routeSpeedMultiplier = values.speedMultiplier,
                routeDwellSeconds = values.dwellSeconds,
                message = appContext.getString(
                    R.string.msg_scenario_applied,
                    label.ifEmpty { appContext.getString(R.string.run_record_manual_scenario) },
                ),
            ).clearedPlaceLabel()
        }
    }

    private fun showScenarioInvalid() {
        _uiState.update { it.copy(message = appContext.getString(R.string.msg_scenario_invalid)) }
    }

    /**
     * Saves the current editor state (mode + WGS84 points + playback extras) as a new manual
     * scenario. [speedMultiplier]/[dwellSeconds] default to what the editor currently holds, so
     * older callers keep working while the scenario editor can override them explicitly.
     */
    fun saveCurrentAsScenario(
        name: String,
        note: String = "",
        speedMultiplier: Double? = null,
        dwellSeconds: List<Double>? = null,
    ) {
        val trimmedName = name.trim()
        scenarioNameError(trimmedName)?.let { error ->
            showScenarioNameError(error)
            return
        }

        val state = _uiState.value
        val points = state.currentScenarioPoints()
        if (points == null) {
            _uiState.update {
                it.copy(
                    message = when (state.mode) {
                        SimulationMode.STATIC -> appContext.getString(R.string.msg_select_point)
                        SimulationMode.ROUTE -> appContext.getString(
                            R.string.msg_route_too_short,
                            MainUiState.MIN_ROUTE_WAYPOINTS,
                        )
                    },
                )
            }
            return
        }

        val now = System.currentTimeMillis()
        val multiplier = speedMultiplier ?: state.routeSpeedMultiplier
        val stops = if (state.mode == SimulationMode.ROUTE) {
            (dwellSeconds ?: state.routeDwellSeconds).take(points.size)
        } else {
            emptyList()
        }
        val entity = ScenarioEntity(
            name = trimmedName,
            mode = state.mode.name,
            waypointsJson = ScenarioCodec.encode(points),
            speedName = state.travelSpeed.name,
            endBehavior = state.endBehavior.name,
            source = SCENARIO_SOURCE_MANUAL,
            note = note.trim(),
            createdAt = now,
            updatedAt = now,
            speedMultiplier = multiplier,
            stopsJson = stops.takeIf { list -> list.any { it > 0.0 } }?.let(ScenarioStopsCodec::encode),
        )
        viewModelScope.launch {
            try {
                scenarioRepository.add(entity)
                currentScenarioName = trimmedName
                _uiState.update {
                    it.copy(message = appContext.getString(R.string.msg_scenario_saved, trimmedName))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        message = appContext.getString(R.string.msg_scenario_save_failed, e.message.orEmpty()),
                    )
                }
            }
        }
    }

    /** Updates an existing scenario row in place and stamps its updatedAt. */
    fun updateScenario(entity: ScenarioEntity) {
        viewModelScope.launch {
            try {
                scenarioRepository.update(entity.copy(updatedAt = System.currentTimeMillis()))
                currentScenarioName = entity.name.trim().takeIf { it.isNotEmpty() }
                _uiState.update {
                    it.copy(message = appContext.getString(R.string.msg_scenario_updated, entity.name))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        message = appContext.getString(R.string.msg_scenario_save_failed, e.message.orEmpty()),
                    )
                }
            }
        }
    }

    /**
     * Imports a GPX/KML file's text as a ROUTE scenario. Parsing is delegated to
     * [RouteFileCodec], which rejects unsupported/malformed input with [RouteFileException]; the
     * user always gets a message instead of a silent no-op. A file with fewer than two usable
     * points cannot be run, so it is not stored.
     */
    fun importRouteFile(content: String) {
        val route = try {
            RouteFileCodec.parse(content)
        } catch (e: RouteFileException) {
            _uiState.update { it.copy(message = appContext.getString(R.string.msg_route_import_failed, e.message.orEmpty())) }
            return
        } catch (e: Exception) {
            _uiState.update { it.copy(message = appContext.getString(R.string.msg_route_import_failed, e.message.orEmpty())) }
            return
        }

        if (route.points.size < MainUiState.MIN_ROUTE_WAYPOINTS) {
            _uiState.update { it.copy(message = appContext.getString(R.string.msg_route_import_too_short)) }
            return
        }

        val name = route.name?.trim()?.takeIf { it.isNotEmpty() }
            ?: appContext.getString(R.string.scenario_import_default_name)
        val now = System.currentTimeMillis()
        val entity = ScenarioEntity(
            name = name.take(SCENARIO_NAME_MAX_LENGTH),
            mode = SimulationMode.ROUTE.name,
            waypointsJson = ScenarioCodec.encode(route.points),
            speedName = TravelSpeeds.WALKING.name,
            endBehavior = EndBehavior.STOP.name,
            source = SCENARIO_SOURCE_IMPORT,
            note = appContext.getString(R.string.scenario_import_note, route.format.uppercase()),
            createdAt = now,
            updatedAt = now,
        )
        viewModelScope.launch {
            try {
                scenarioRepository.add(entity)
                // Load it straight into the editor so the import is immediately usable.
                applyScenario(entity)
                _uiState.update {
                    it.copy(
                        message = appContext.getString(
                            R.string.msg_route_imported,
                            name,
                            route.points.size,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(message = appContext.getString(R.string.msg_scenario_save_failed, e.message.orEmpty()))
                }
            }
        }
    }

    fun deleteScenario(id: Long) {
        val name = _uiState.value.scenarios.firstOrNull { it.id == id }?.name.orEmpty()
        viewModelScope.launch {
            try {
                scenarioRepository.delete(id)
                _uiState.update {
                    it.copy(message = appContext.getString(R.string.msg_scenario_deleted, name))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        message = appContext.getString(R.string.msg_scenario_delete_failed, e.message.orEmpty()),
                    )
                }
            }
        }
    }

    /**
     * Stores an AI-generated draft as a scenario after validating its name and points. The draft
     * is not applied to the editor: the AI screen decides when to call [applyDraft].
     */
    fun saveDraft(draft: ScenarioDraft) {
        scenarioDraftError(draft.name, draft.mode, draft.waypoints.size)?.let { error ->
            showScenarioDraftError(error)
            return
        }
        val values = scenarioEditorValues(
            modeName = draft.mode,
            points = draft.waypoints,
            speedName = draft.speedName,
            endBehaviorName = draft.endBehaviorName,
        ) ?: run {
            showScenarioInvalid()
            return
        }
        val points = if (values.mode == SimulationMode.ROUTE) {
            values.routeWaypoints
        } else {
            listOfNotNull(values.selectedPoint)
        }
        val now = System.currentTimeMillis()
        val entity = ScenarioEntity(
            name = draft.name.trim(),
            mode = values.mode.name,
            waypointsJson = ScenarioCodec.encode(points),
            speedName = values.travelSpeed.name,
            endBehavior = values.endBehavior.name,
            source = draft.source.trim().ifEmpty { SCENARIO_SOURCE_AI },
            note = draft.note.trim(),
            createdAt = now,
            updatedAt = now,
            speedMultiplier = values.speedMultiplier,
            stopsJson = null,
        )
        viewModelScope.launch {
            try {
                scenarioRepository.add(entity)
                _uiState.update {
                    it.copy(message = appContext.getString(R.string.msg_scenario_saved, entity.name))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        message = appContext.getString(R.string.msg_scenario_save_failed, e.message.orEmpty()),
                    )
                }
            }
        }
    }

    private fun showScenarioNameError(error: ScenarioNameError) {
        val message = when (error) {
            ScenarioNameError.REQUIRED -> appContext.getString(R.string.scenario_name_required)
            ScenarioNameError.TOO_LONG -> appContext.getString(
                R.string.scenario_name_too_long,
                SCENARIO_NAME_MAX_LENGTH,
            )
        }
        _uiState.update { it.copy(message = message) }
    }

    private fun showScenarioDraftError(error: ScenarioDraftError) {
        val message = when (error) {
            ScenarioDraftError.NAME_REQUIRED -> appContext.getString(R.string.scenario_name_required)
            ScenarioDraftError.NAME_TOO_LONG -> appContext.getString(
                R.string.scenario_name_too_long,
                SCENARIO_NAME_MAX_LENGTH,
            )
            ScenarioDraftError.INVALID_MODE, ScenarioDraftError.NO_POINTS ->
                appContext.getString(R.string.msg_scenario_invalid)
            ScenarioDraftError.ROUTE_TOO_SHORT -> appContext.getString(
                R.string.msg_route_too_short,
                MainUiState.MIN_ROUTE_WAYPOINTS,
            )
        }
        _uiState.update { it.copy(message = message) }
    }

    // ---- Course feature: run history ------------------------------------------------------

    fun deleteRunRecord(id: Long) {
        viewModelScope.launch {
            try {
                runRecordRepository.delete(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(message = appContext.getString(R.string.msg_delete_failed, e.message.orEmpty()))
                }
            }
        }
    }

    fun clearRunRecords() {
        viewModelScope.launch {
            try {
                runRecordRepository.clearAll()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(message = appContext.getString(R.string.msg_delete_failed, e.message.orEmpty()))
                }
            }
        }
    }

    // ---- AI chat tab ------------------------------------------------------------------------

    private var chatMessagesJob: Job? = null

    /**
     * Created once per ViewModel from BuildConfig. Release builds point at the server-side proxy
     * and use the signed-in user's Bearer token; debug builds may use a local direct key.
     */
    private val chatLlmClient = LlmConfig.fromBuildConfig()
        .createClient(tokenProvider = { authRepository.cachedToken() })

    /** Lets the stateless AI scenario screen construct the same proxy client. */
    fun currentAuthToken(): String? = authRepository.cachedToken()

    /** Copies picked files into app storage and turns image attachments into data URLs. */
    private val attachmentStore = AttachmentStore(appContext)

    private fun observeChatConversations() {
        viewModelScope.launch {
            try {
                chatRepository.observeConversations().collect { conversations ->
                    _uiState.update { it.copy(chat = it.chat.copy(conversations = conversations)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(chat = it.chat.copy(error = chatErrorMessage(e))) }
            }
        }
    }

    fun onChatInputChange(text: String) {
        _uiState.update { it.copy(chat = it.chat.copy(input = text.take(ChatPrompts.MAX_INPUT_LENGTH))) }
    }

    /** Adds a composer attachment after the shared policy check (count / size). */
    fun addChatAttachment(attachment: ChatAttachment) {
        var rejected = false
        _uiState.update { state ->
            val error = ChatAttachmentPolicy.validateAdd(state.chat.pendingAttachments, attachment)
            if (error != null) {
                rejected = true
                state.copy(chat = state.chat.copy(attachmentError = error))
            } else {
                rejected = false
                state.copy(
                    chat = state.chat.copy(
                        pendingAttachments = state.chat.pendingAttachments + attachment,
                        attachmentError = null,
                    ),
                )
            }
        }
        // The store already copied the file; a rejected candidate must not leak a copy.
        if (rejected) attachmentStore.delete(attachment)
    }

    fun removeChatAttachment(id: String) {
        val removed = _uiState.value.chat.pendingAttachments.firstOrNull { it.id == id }
        _uiState.update { state ->
            state.copy(
                chat = state.chat.copy(
                    pendingAttachments = state.chat.pendingAttachments.filterNot { it.id == id },
                    attachmentError = null,
                ),
            )
        }
        removed?.let { attachmentStore.delete(it) }
    }

    /** Shows a composer-level attachment / voice error (from an import failure or permission). */
    fun setChatAttachmentError(message: String) {
        _uiState.update { it.copy(chat = it.chat.copy(attachmentError = message)) }
    }

    fun clearChatAttachmentError() {
        _uiState.update {
            if (it.chat.attachmentError == null) it else it.copy(chat = it.chat.copy(attachmentError = null))
        }
    }

    /**
     * Sends one chat message: ensures a conversation exists (title = first <=20 chars), inserts the
     * USER row, then answers via the scenario generator (SCENARIO_REQUEST) or the general chat
     * prompt. The answer is inserted as an ASSISTANT row; a failure sets `chat.error` (the user
     * message stays) so the UI can offer [retryChat].
     *
     * Attachments pending in the composer are encoded on the USER row and cleared atomically; an
     * attachment-only send is allowed (the text may be empty).
     */
    fun sendChat(text: String) {
        val value = text.trim().take(ChatPrompts.MAX_INPUT_LENGTH)
        val chat = _uiState.value.chat
        val attachments = chat.pendingAttachments
        if ((value.isEmpty() && attachments.isEmpty()) || chat.sending) return
        val title = value.ifBlank {
            attachments.firstOrNull()?.displayName?.takeIf { it.isNotBlank() }
                ?: appContext.getString(R.string.chat_attachment_image)
        }
        _uiState.update {
            it.copy(
                chat = it.chat.copy(
                    input = "",
                    sending = true,
                    error = null,
                    retryText = null,
                    pendingAttachments = emptyList(),
                    attachmentError = null,
                ),
            )
        }
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                var conversationId = _uiState.value.chat.activeConversationId
                if (conversationId == null) {
                    conversationId = chatRepository.insertConversation(
                        ChatConversationEntity(
                            title = ChatPrompts.conversationTitle(title),
                            createdAt = now,
                            updatedAt = now,
                        ),
                    )
                    activateChatConversation(conversationId)
                }
                chatRepository.insertMessage(
                    ChatMessageEntity(
                        conversationId = conversationId,
                        role = ChatRole.USER,
                        content = value,
                        kind = ChatMessageKind.TEXT,
                        createdAt = now,
                        attachmentsJson = if (attachments.isEmpty()) null else ChatAttachmentCodec.encode(attachments),
                    ),
                )
                chatRepository.touchConversation(conversationId, now)
                replyToChat(conversationId, value)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        chat = it.chat.copy(
                            sending = false,
                            error = chatErrorMessage(e),
                            retryText = value,
                            // A failed insert must not lose the attachments that were cleared above.
                            pendingAttachments = (attachments + it.chat.pendingAttachments)
                                .distinctBy { pending -> pending.id },
                        ),
                    )
                }
            }
        }
    }

    /** Re-runs the failed reply without inserting the user message a second time. */
    fun retryChat() {
        val chat = _uiState.value.chat
        val text = chat.retryText ?: return
        val conversationId = chat.activeConversationId ?: return
        if (chat.sending) return
        _uiState.update { it.copy(chat = it.chat.copy(sending = true, error = null)) }
        viewModelScope.launch {
            try {
                replyToChat(conversationId, text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(chat = it.chat.copy(sending = false, error = chatErrorMessage(e), retryText = text))
                }
            }
        }
    }

    fun newChatConversation() {
        if (_uiState.value.chat.sending) return
        activateChatConversation(null)
        _uiState.update {
            it.copy(chat = it.chat.copy(input = "", pendingAttachments = emptyList(), attachmentError = null))
        }
    }

    /** Clears all AI long-term memories when the user asks to forget the personal profile. */
    fun clearAiMemory() {
        aiMemoryStore.save(emptyList())
        _uiState.update { it.copy(chat = it.chat.copy(memories = emptyList())) }
    }

    /** Adds one memory from the memory page; normalized, de-duplicated, bounded locally. */
    fun addAiMemory(text: String) {
        val normalized = AiMemoryPolicy.normalize(listOf(text))
        if (normalized.isEmpty()) return
        val before = _uiState.value.chat.memories
        val merged = AiMemoryPolicy.merge(before, normalized)
        if (merged == before) return
        aiMemoryStore.save(merged)
        _uiState.update { it.copy(chat = it.chat.copy(memories = merged)) }
    }

    /** Replaces the memory at [index]; a blank/secret input removes it instead of saving junk. */
    fun updateAiMemory(index: Int, text: String) {
        val memories = _uiState.value.chat.memories
        if (index !in memories.indices) return
        val normalized = AiMemoryPolicy.normalize(listOf(text))
        val updated = memories.toMutableList()
        if (normalized.isEmpty()) {
            updated.removeAt(index)
        } else {
            updated[index] = normalized.first()
        }
        val final = AiMemoryPolicy.normalize(updated)
        aiMemoryStore.save(final)
        _uiState.update { it.copy(chat = it.chat.copy(memories = final)) }
    }

    /** Removes the memory at [index]. */
    fun deleteAiMemory(index: Int) {
        val memories = _uiState.value.chat.memories
        if (index !in memories.indices) return
        val updated = memories.toMutableList().apply { removeAt(index) }
        aiMemoryStore.save(updated)
        _uiState.update { it.copy(chat = it.chat.copy(memories = updated)) }
    }

    private fun absorbAiMemories(plan: AiPlan) {
        if (plan.memories.isEmpty()) return
        val before = _uiState.value.chat.memories
        val merged = AiMemoryPolicy.merge(before, plan.memories)
        if (merged == before) return
        aiMemoryStore.save(merged)
        _uiState.update { it.copy(chat = it.chat.copy(memories = merged)) }
    }

    fun selectChatConversation(conversationId: Long) {
        if (_uiState.value.chat.sending) return
        activateChatConversation(conversationId)
    }

    fun deleteChatConversation(conversationId: Long) {
        viewModelScope.launch {
            try {
                // Delete the copied attachment files of this conversation before its rows go.
                val attachments = chatRepository.observeMessages(conversationId).first()
                    .flatMap { ChatAttachmentCodec.decode(it.attachmentsJson) }
                attachments.forEach { attachmentStore.delete(it) }
                chatRepository.deleteMessages(conversationId)
                chatRepository.deleteConversation(conversationId)
                if (_uiState.value.chat.activeConversationId == conversationId) {
                    activateChatConversation(null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(chat = it.chat.copy(error = chatErrorMessage(e))) }
            }
        }
    }

    /**
     * Deletes every AI conversation, message and their attachment files in one pass, leaving the
     * social chat untouched. Local-only: this touches Room and the attachment files, never a
     * server API.
     */
    fun clearAllAiChatHistory() {
        val conversations = _uiState.value.chat.conversations
        // Cancels the active message subscription and clears in-memory chat state (also deletes
        // any attachments still pending in the composer).
        activateChatConversation(null)
        viewModelScope.launch {
            try {
                conversations.forEach { conversation ->
                    val attachments = chatRepository.observeMessages(conversation.id).first()
                        .flatMap { ChatAttachmentCodec.decode(it.attachmentsJson) }
                    attachments.forEach { attachmentStore.delete(it) }
                }
                chatRepository.deleteAllChats()
                _uiState.update {
                    it.copy(
                        chat = it.chat.copy(
                            activeConversationId = null,
                            messages = emptyList(),
                            error = null,
                            retryText = null,
                            pendingActions = emptyList(),
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(chat = it.chat.copy(error = chatErrorMessage(e))) }
            }
        }
    }

    private fun activateChatConversation(conversationId: Long?) {
        chatMessagesJob?.cancel()
        chatMessagesJob = null
        val pending = _uiState.value.chat.pendingAttachments
        _uiState.update {
            it.copy(
                chat = it.chat.copy(
                    activeConversationId = conversationId,
                    messages = emptyList(),
                    error = null,
                    retryText = null,
                    pendingActions = emptyList(),
                    pendingAttachments = emptyList(),
                    attachmentError = null,
                ),
            )
        }
        // Attachments pending in the composer belong to the conversation we just left.
        pending.forEach { attachmentStore.delete(it) }
        if (conversationId == null) return
        chatMessagesJob = viewModelScope.launch {
            try {
                chatRepository.observeMessages(conversationId).collect { messages ->
                    _uiState.update { state ->
                        if (state.chat.activeConversationId == conversationId) {
                            state.copy(chat = state.chat.copy(messages = messages))
                        } else {
                            state
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(chat = it.chat.copy(error = chatErrorMessage(e))) }
            }
        }
    }

    private suspend fun replyToChat(conversationId: Long, text: String) {
        try {
            val pending = _uiState.value.chat.pendingActions
            if (pending.isNotEmpty()) {
                when (AiActionConfirmation.classify(text)) {
                    AiActionConfirmationDecision.CONFIRM -> {
                        clearPendingActions()
                        val results = aiActionExecutor.executeAll(pending)
                        insertAssistantText(conversationId, results.joinToString("\n") { it.message })
                        return
                    }
                    AiActionConfirmationDecision.CANCEL -> {
                        clearPendingActions()
                        insertAssistantText(conversationId, appContext.getString(R.string.chat_action_cancelled))
                        return
                    }
                    // Any other text is a new instruction: drop the pending actions and handle it.
                    null -> clearPendingActions()
                }
            }

            val client = chatLlmClient
            if (client == null) {
                // No LLM key: the deterministic local command parser is the action path.
                val localPlan = LocalAiCommandParser.parse(text)
                if (localPlan != null) {
                    deliverAiPlan(conversationId, localPlan)
                    return
                }
                insertAssistantText(conversationId, appContext.getString(R.string.chat_no_llm_reply))
                return
            }

            val history = chatRepository.observeMessages(conversationId).first()
            val userText = ChatPrompts.buildUserMessage(history)
            // IMAGE attachments and PDF pages both become image parts in the multimodal request.
            val imageDataUrls = attachmentStore.imageDataUrls(
                ChatAttachmentCodec.decode(
                    history.lastOrNull { it.role == ChatRole.USER }?.attachmentsJson,
                ),
            )
            val actionSystemPrompt = AiActionContext.systemPrompt(aiStateSummary())
            val raw = if (imageDataUrls.isNotEmpty()) {
                client.completeWithImages(actionSystemPrompt, userText, imageDataUrls)
            } else {
                client.complete(actionSystemPrompt, userText)
            }
            val plan = AiActionParser.parsePlan(raw)
            if (plan != null) {
                deliverAiPlan(conversationId, plan)
                return
            }

            // Not an action-plan JSON reply: fall back to the pre-existing plain chat prompt.
            val reply = ChatPrompts.normalizeReply(
                if (imageDataUrls.isNotEmpty()) {
                    client.completeWithImages(ChatPrompts.SYSTEM_PROMPT, userText, imageDataUrls)
                } else {
                    client.complete(
                        systemPrompt = ChatPrompts.SYSTEM_PROMPT,
                        userText = userText,
                    )
                },
            )
            insertAssistantText(conversationId, reply)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.update {
                it.copy(chat = it.chat.copy(sending = false, error = chatErrorMessage(e), retryText = text))
            }
        }
    }

    private fun aiStateSummary(): String = AiActionText.stateSummary(_uiState.value)

    private fun clearPendingActions() {
        if (_uiState.value.chat.pendingActions.isNotEmpty()) {
            _uiState.update { it.copy(chat = it.chat.copy(pendingActions = emptyList())) }
        }
    }

    /** Appends one ASSISTANT text message and settles the chat sending flags. */
    private suspend fun insertAssistantText(conversationId: Long, text: String) {
        val now = System.currentTimeMillis()
        chatRepository.insertMessage(
            ChatMessageEntity(
                conversationId = conversationId,
                role = ChatRole.ASSISTANT,
                content = text,
                kind = ChatMessageKind.TEXT,
                createdAt = now,
            ),
        )
        chatRepository.touchConversation(conversationId, now)
        _uiState.update { it.copy(chat = it.chat.copy(sending = false, error = null, retryText = null)) }
    }

    /**
     * Hands a parsed [AiPlan] to the executor. Confirmation-required actions are parked in
     * `chat.pendingActions` and answered with 「确认执行吗？」; the next 确认/取消 resolves them.
     */
    private suspend fun deliverAiPlan(conversationId: Long, plan: AiPlan) {
        absorbAiMemories(plan)
        val reply = plan.reply.trim()
        if (plan.actions.isEmpty()) {
            insertAssistantText(conversationId, reply.ifEmpty { appContext.getString(R.string.chat_error_generic) })
            return
        }
        if (plan.actions.any { AiActionCatalog.isConfirmationRequired(it) }) {
            _uiState.update { it.copy(chat = it.chat.copy(pendingActions = plan.actions)) }
            val message = listOf(reply, AiActionConfirmation.prompt(plan.actions))
                .filter { it.isNotBlank() }
                .joinToString("\n")
            insertAssistantText(conversationId, message)
            return
        }
        val results = aiActionExecutor.executeAll(plan.actions)
        val message = listOf(reply, results.joinToString("\n") { it.message })
            .filter { it.isNotBlank() }
            .joinToString("\n")
        insertAssistantText(conversationId, message)
    }

    private fun chatErrorMessage(error: Throwable): String =
        error.message?.takeIf { it.isNotBlank() } ?: appContext.getString(R.string.chat_error_generic)

    // ---- "我的" account tab -----------------------------------------------------------------

    private fun restoreSession() {
        val session = authRepository.cachedSession() ?: return
        _uiState.update { it.copy(account = it.account.copy(user = session.user, checking = true)) }
        viewModelScope.launch {
            try {
                val user = authRepository.me(session.token)
                authRepository.saveUser(user)
                _uiState.update {
                    it.copy(
                        account = it.account.copy(
                            user = user,
                            checking = false,
                            error = null,
                            serverConnected = true,
                            serverError = null,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthApiException) {
                if (e.isUnauthorized) {
                    authRepository.clearSession()
                    onSessionCleared()
                } else {
                    _uiState.update {
                        it.copy(
                            account = it.account.copy(
                                checking = false,
                                serverConnected = false,
                                serverError = accountErrorMessage(e),
                            ),
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        account = it.account.copy(
                            checking = false,
                            serverConnected = false,
                            serverError = accountErrorMessage(e),
                        ),
                    )
                }
            }
        }
    }

    fun refreshServerHealth() {
        viewModelScope.launch {
            _uiState.update { it.copy(account = it.account.copy(serverChecking = true)) }
            try {
                authRepository.health()
                _uiState.update {
                    it.copy(account = it.account.copy(serverConnected = true, serverError = null, serverChecking = false))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        account = it.account.copy(
                            serverConnected = false,
                            serverError = accountErrorMessage(e),
                            serverChecking = false,
                        ),
                    )
                }
            }
        }
    }

    fun login(nickname: String, password: String) {
        if (_uiState.value.account.loading) return
        _uiState.update { it.copy(account = it.account.copy(loading = true, error = null)) }
        viewModelScope.launch {
            try {
                val session = authRepository.login(nickname.trim(), password)
                _uiState.update {
                    it.copy(
                        account = it.account.copy(
                            user = session.user,
                            loading = false,
                            error = null,
                            serverConnected = true,
                            serverError = null,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(account = it.account.copy(loading = false, error = accountErrorMessage(e))) }
            }
        }
    }

    /**
     * Registers a new account. The live `/api/register` returns a token immediately, so a
     * successful registration also signs the user in (`account.user` is set).
     *
     * [userCode] is the optional public user ID: blank lets the server assign `u%06d`.
     */
    fun register(nickname: String, password: String, userCode: String = "") {
        if (_uiState.value.account.loading) return
        _uiState.update { it.copy(account = it.account.copy(loading = true, error = null)) }
        viewModelScope.launch {
            try {
                val session = authRepository.register(
                    nickname.trim(),
                    password,
                    userCode.trim().ifBlank { null },
                )
                _uiState.update {
                    it.copy(
                        account = it.account.copy(
                            user = session.user,
                            loading = false,
                            error = null,
                            serverConnected = true,
                            serverError = null,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(account = it.account.copy(loading = false, error = accountErrorMessage(e))) }
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            try {
                authRepository.logout()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // AuthRepository.logout clears the local session in its finally block.
            }
            onSessionCleared()
        }
    }

    /** Clears everything that only exists while a session is signed in. */
    private fun onSessionCleared() {
        userSearchJob?.cancel()
        userSearchJob = null
        // The next account must not be compared with this one's unread baseline (also drops any
        // pending "new messages" notification).
        com.snake.mobilespoofing.service.MessageNotificationScheduler.clearState(appContext)
        // The personal profile belongs to the signed-in account; never show it to the next one.
        clearAiMemory()
        _uiState.update {
            it.copy(
                account = it.account.copy(user = null, error = null, checking = false),
                social = com.snake.mobilespoofing.ui.social.SocialUiState(
                    // Pinned / muted are client preferences, not session data: keep them.
                    pinnedConversationIds = it.social.pinnedConversationIds,
                    mutedConversationIds = it.social.mutedConversationIds,
                ),
            )
        }
    }

    fun clearAccountError() {
        if (_uiState.value.account.error != null) {
            _uiState.update { it.copy(account = it.account.copy(error = null)) }
        }
    }

    private fun accountErrorMessage(error: Throwable): String = when (error) {
        is AuthApiException -> when {
            error.status == 0 -> appContext.getString(
                R.string.account_error_network,
                error.message.takeIf { it.isNotBlank() } ?: appContext.getString(R.string.account_error_generic),
            )
            error.message.isNotBlank() -> error.message
            error.status == 401 -> appContext.getString(R.string.account_error_unauthorized)
            else -> appContext.getString(R.string.account_error_generic)
        }
        else -> error.message?.takeIf { it.isNotBlank() }
            ?: appContext.getString(R.string.account_error_generic)
    }

    fun startMock() {
        val state = _uiState.value

        // Re-check every time instead of trusting the values captured when the screen rendered:
        // the mock-location AppOp and the location permission can both change in Settings while
        // this activity is backgrounded. The service re-checks as well, but a stale check here
        // would let the user reach a start path that fails later.
        val hasPermission = hasLocationPermission()
        val canMock = permissionChecker.canMockLocation()
        _uiState.update { it.copy(permissionGranted = hasPermission, canMock = canMock) }

        if (!hasPermission) {
            _uiState.update { it.copy(message = appContext.getString(R.string.msg_permission_required)) }
            return
        }
        if (!canMock) {
            _uiState.update { it.copy(message = appContext.getString(R.string.msg_mock_app_required)) }
            return
        }
        // Any live session including Starting/Degraded/Stopping, and the non-terminal
        // teardown-timeout window, refuses a second start. The collected UI session can lag a
        // just-emitted transition by one dispatch, so the store is the gate authority here.
        val currentSession = statusStore.state.value
        if (!currentSession.canStartNewSession) {
            val messageRes = if (currentSession.isSessionActive) {
                R.string.msg_already_running
            } else {
                // Only the non-terminal teardown window reaches here while inactive: the previous
                // session's providers may still be unregistering.
                R.string.msg_teardown_in_progress
            }
            _uiState.update { it.copy(message = appContext.getString(messageRes)) }
            return
        }

        val spec = buildMovementSpec(state) ?: run {
            _uiState.update {
                it.copy(
                    message = when (state.mode) {
                        SimulationMode.STATIC -> appContext.getString(R.string.msg_select_point)
                        SimulationMode.ROUTE -> appContext.getString(
                            R.string.msg_route_too_short,
                            MainUiState.MIN_ROUTE_WAYPOINTS,
                        )
                    },
                )
            }
            return
        }

        startMockUseCase(spec)
    }

    fun stopMock() {
        // No pre-emptive clear: the stop is not confirmed yet, and an editor edit dispatched in
        // the same frame would immediately re-sync against a still-active store phase anyway.
        // The Stopping -> Idle transition (below) re-syncs the pending spec from the editor once
        // the session has actually ended, so the explicit stop is not undone by a stale sync.
        stopMockUseCase()
    }

    fun refreshCapabilities() {
        val granted = hasLocationPermission()
        val canMock = permissionChecker.canMockLocation()
        val batteryWhitelisted = appContext
            .getSystemService(PowerManager::class.java)
            ?.isIgnoringBatteryOptimizations(appContext.packageName) == true
        // A denied POST_NOTIFICATIONS does not stop a foreground service, but the user cannot see
        // its status or its Stop action. The checklist row and the request dialog both cover it.
        val notificationsGranted = NotificationManagerCompat.from(appContext).areNotificationsEnabled()
        _uiState.update {
            it.copy(
                permissionGranted = granted,
                canMock = canMock,
                batteryWhitelisted = batteryWhitelisted,
                notificationsGranted = notificationsGranted,
            )
        }
    }

    /**
     * Seeds the editor with the device's real position once the location permission is granted.
     *
     * Runs at most once per ViewModel. A point the user picked while the fix was in flight wins:
     * the emptiness check is repeated right before applying, not only before the request.
     */
    fun useCurrentLocationAsDefault() {
        if (defaultLocationRequested) return
        val state = _uiState.value
        if (state.selectedPoint != null || state.routeWaypoints.isNotEmpty()) {
            defaultLocationRequested = true
            return
        }
        if (!hasLocationPermission()) {
            // Permission may still be granted later; do not consume the one attempt yet.
            return
        }
        defaultLocationRequested = true

        viewModelScope.launch {
            val point = currentLocationSource.current() ?: return@launch
            val current = _uiState.value
            if (current.selectedPoint != null || current.routeWaypoints.isNotEmpty()) return@launch
            updateEditorState { it.copy(selectedPoint = point, message = null).clearedPlaceLabel() }
        }
    }

    /**
     * Coarse is enough for a location-type foreground service, and mock injection itself needs no
     * runtime location permission. Checking FINE only rejected users who chose "Approximate".
     */
    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    /**
     * Applies an editor change, then persists the editor fields and re-syncs the pending session
     * spec. Session, favorites and capability updates do not touch either: only the fields listed
     * in [EditorSnapshot] survive process death, and only editor edits change what a later start
     * should run.
     */
    private fun updateEditorState(transform: (MainUiState) -> MainUiState) {
        _uiState.update(transform)
        val state = _uiState.value
        state.toEditorSnapshot().writeTo(savedStateHandle)
        syncPendingSpec(state)
    }

    private fun restoreEditorState() {
        updateEditorState { state -> readEditorSnapshot(savedStateHandle).applyTo(state) }
    }

    private fun syncPendingSpec(state: MainUiState) {
        // The collected UI session can lag a just-dispatched transition; the store is the
        // authority for whether a live session currently owns its spec.
        when (val decision = pendingSpecDecision(state, statusStore.state.value)) {
            PendingSpecDecision.Keep -> Unit
            is PendingSpecDecision.Update -> sessionConfigStore.set(decision.spec)
            PendingSpecDecision.Clear -> sessionConfigStore.clear()
        }
    }

    /**
     * Copies the phase/epoch state verbatim. The timer is derived from the session epoch, so a
     * recreated ViewModel that subscribes late immediately sees the running session's epoch and no
     * longer resets the timer to the first tick it happens to observe.
     *
     * Every observed inactive phase re-syncs the pending spec. `StateFlow` deduplicates equal
     * values, so a conflated transition into Idle must not be missed; active phases Keep the spec
     * the service is already running.
     */
    private fun observeSession() {
        viewModelScope.launch {
            statusStore.state.collect { session ->
                _uiState.update { it.copy(session = session) }
                if (shouldSyncPendingSpecForObservedSession(session)) {
                    syncPendingSpec(_uiState.value)
                }
                recordRunForObservedSession(session)
            }
        }
    }

    /**
     * Turns the observed session phase into a run record on the trailing edge of a session.
     *
     * [RunRecordTracker] decides when a record opens/closes and de-duplicates repeated emissions of
     * the same session, so the collector can feed it every state. The repository write is
     * fire-and-forget: a lost history row must never break session observation.
     */
    private fun recordRunForObservedSession(session: SessionState) {
        val moment = runRecordTracker.onSession(session) ?: return
        val record = RunRecordEntity(
            scenarioName = currentScenarioName
                ?: appContext.getString(R.string.run_record_manual_scenario),
            mode = _uiState.value.mode.name,
            startedAt = moment.startedAt,
            endedAt = moment.endedAt,
            durationMs = moment.durationMs,
            outcome = moment.outcome,
        )
        viewModelScope.launch {
            try {
                runRecordRepository.add(record)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        message = appContext.getString(R.string.msg_run_record_save_failed, e.message.orEmpty()),
                    )
                }
            }
        }
    }

    /** Mirrors the favorites collector's retry-free shape: one subscription, error surfaced once. */
    private fun observeScenarios() {
        viewModelScope.launch {
            try {
                scenarioRepository.observeAll().collect { scenarios ->
                    _uiState.update { it.copy(scenarios = scenarios) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        message = appContext.getString(R.string.msg_load_scenarios_failed, e.message.orEmpty()),
                    )
                }
            }
        }
    }

    private fun observeRunRecords() {
        viewModelScope.launch {
            try {
                runRecordRepository.observeAll().collect { records ->
                    _uiState.update { it.copy(runRecords = records) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        message = appContext.getString(R.string.msg_load_run_records_failed, e.message.orEmpty()),
                    )
                }
            }
        }
    }

    /**
     * Subscribes to favorites with bounded retries. A Room error ends the flow, and the old
     * implementation caught it once and let the collector finish: the screen then kept stale rows
     * forever with only a one-off snackbar. The attempt budget is per ViewModel lifetime and is
     * not reset by an emission, so an emit-then-throw flow still reaches the limit; after the last
     * attempt the list is cleared and the error is surfaced, so stale data is never presented as
     * current.
     */
    private fun observeFavorites() {
        viewModelScope.launch {
            collectFavoritesWithRetry(
                source = { favoriteRepository.observeAll() },
                onValue = { favorites ->
                    _uiState.update { it.copy(favorites = favorites) }
                },
                onFailure = { attempt, error ->
                    // Surface the first failure at once; the retries themselves stay quiet so a
                    // transient error does not queue one snackbar per attempt.
                    if (attempt == 1) showFavoritesLoadFailure(error)
                },
                onExhausted = { error ->
                    _uiState.update {
                        it.copy(
                            favorites = emptyList(),
                            message = favoritesLoadFailureMessage(error),
                        )
                    }
                },
            )
        }
    }

    private fun showFavoritesLoadFailure(error: Throwable) {
        _uiState.update { it.copy(message = favoritesLoadFailureMessage(error)) }
    }

    private fun favoritesLoadFailureMessage(error: Throwable): String =
        appContext.getString(R.string.msg_load_favorites_failed, error.message.orEmpty())

    // ---- Navigation (also driven by AI actions) ------------------------------------------

    fun onTabSelected(tab: AppTab) {
        _uiState.update { it.copy(currentTab = tab, currentScreen = AppScreen.HOME) }
    }

    fun navigateTo(screen: AppScreen) {
        _uiState.update { it.copy(currentScreen = screen) }
    }

    // ---- AI action primitives --------------------------------------------------------------

    fun aiSetPoint(latitude: Double, longitude: Double) {
        updateEditorState { state ->
            state.copy(
                mode = SimulationMode.STATIC,
                selectedPoint = GeoPoint(latitude, longitude, CoordType.WGS84),
                message = null,
            ).clearedPlaceLabel()
        }
    }

    fun aiSetRoute(points: List<GeoPoint>, speed: TravelSpeeds?, endBehavior: EndBehavior?) {
        updateEditorState { state ->
            state.copy(
                mode = SimulationMode.ROUTE,
                routeWaypoints = points,
                travelSpeed = speed ?: state.travelSpeed,
                endBehavior = endBehavior ?: state.endBehavior,
                routeDwellSeconds = emptyList(),
                message = null,
            ).clearedPlaceLabel()
        }
    }

    /** Appends one WGS84 waypoint; false when the saved-state cap is reached. */
    fun aiAddWaypoint(latitude: Double, longitude: Double): Boolean {
        val point = GeoPoint(latitude, longitude, CoordType.WGS84)
        val appended = appendRouteWaypoint(_uiState.value.routeWaypoints, point)
        if (appended is RouteAppendResult.Full) return false
        updateEditorState { state ->
            state.copy(
                mode = SimulationMode.ROUTE,
                routeWaypoints = (appended as RouteAppendResult.Appended).waypoints,
                message = null,
            ).clearedPlaceLabel()
        }
        return true
    }

    suspend fun aiUseCurrentLocation(): Boolean {
        val point = currentLocationSource.current() ?: return false
        updateEditorState {
            it.copy(mode = SimulationMode.STATIC, selectedPoint = point, message = null).clearedPlaceLabel()
        }
        return true
    }

    suspend fun aiAddFavorite(name: String): Boolean {
        val state = _uiState.value
        if (state.mode != SimulationMode.STATIC) return false
        val target = state.selectedPoint ?: return false
        favoriteRepository.save(name, target)
        return true
    }

    suspend fun aiDeleteFavorite(name: String): Boolean {
        val item = _uiState.value.favorites.firstOrNull { it.name == name.trim() } ?: return false
        favoriteRepository.delete(item.id)
        return true
    }

    fun aiSaveScenario(name: String): Boolean {
        if (scenarioNameError(name.trim()) != null) return false
        if (_uiState.value.currentScenarioPoints() == null) return false
        saveCurrentAsScenario(name)
        return true
    }

    fun aiLoadScenario(name: String): Boolean {
        val entity = _uiState.value.scenarios.firstOrNull { it.name == name.trim() } ?: return false
        applyScenario(entity)
        return true
    }

    fun aiDeleteScenario(name: String): Boolean {
        val entity = _uiState.value.scenarios.firstOrNull { it.name == name.trim() } ?: return false
        deleteScenario(entity.id)
        return true
    }

    /** Generates a scenario draft for the AI chat; the draft is not applied to the editor. */
    suspend fun aiGenerateScenario(text: String): com.snake.mobilespoofing.ai.AiGenerationOutcome =
        AiAssistantController(chatLlmClient).generate(text)

    /** Publishes a generated draft into the active AI chat as a SCENARIO_DRAFT message. */
    suspend fun aiPublishScenarioDraft(draft: ScenarioDraft) {
        val conversationId = _uiState.value.chat.activeConversationId ?: return
        chatRepository.insertMessage(
            ChatMessageEntity(
                conversationId = conversationId,
                role = ChatRole.ASSISTANT,
                content = ChatDraftCodec.encode(draft),
                kind = ChatMessageKind.SCENARIO_DRAFT,
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    // ---- 聊天 tab: live social API ---------------------------------------------------------

    private fun socialErrorText(error: Throwable): String = when (error) {
        is SocialApiException -> if (error.status == 0) {
            appContext.getString(
                R.string.social_error_network,
                error.message.takeIf { it.isNotBlank() } ?: appContext.getString(R.string.social_error_generic),
            )
        } else {
            error.message.takeIf { it.isNotBlank() } ?: appContext.getString(R.string.social_error_generic)
        }
        else -> error.message?.takeIf { it.isNotBlank() } ?: appContext.getString(R.string.social_error_generic)
    }

    /** A 401 from any social call: drop the cached session and let the screens show 去登录. */
    private fun onSocialUnauthorized() {
        authRepository.clearSession()
        onSessionCleared()
    }

    fun refreshSocialConversations() {
        val token = authRepository.cachedToken() ?: return
        val social = _uiState.value.social
        if (social.conversationsLoading) return
        _uiState.update {
            it.copy(social = it.social.copy(conversationsLoading = true, conversationsError = null))
        }
        viewModelScope.launch {
            try {
                val list = socialApi.listConversations(token)
                _uiState.update {
                    it.copy(
                        social = it.social.copy(
                            conversations = list,
                            conversationsLoading = false,
                            conversationsLoaded = true,
                            conversationsError = null,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocialApiException) {
                if (e.isUnauthorized) {
                    onSocialUnauthorized()
                    return@launch
                }
                _uiState.update {
                    it.copy(
                        social = it.social.copy(
                            conversationsLoading = false,
                            conversationsError = socialErrorText(e),
                        ),
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        social = it.social.copy(
                            conversationsLoading = false,
                            conversationsError = socialErrorText(e),
                        ),
                    )
                }
            }
        }
    }

    fun openSocialConversation(conversation: com.snake.mobilespoofing.social.ConversationDto) {
        _uiState.update {
            it.copy(
                social = it.social.copy(
                    activeConversationId = conversation.id,
                    // The display name (a dm's remark when set) is what the title should fall back
                    // to before the refreshed conversation row arrives.
                    activeConversationName = conversation.displayName,
                    activeConversationType = conversation.type,
                    messages = emptyList(),
                    messagesLoading = true,
                    messagesLoadingOlder = false,
                    messagesHasMore = true,
                    messagesError = null,
                    input = "",
                    sending = false,
                    sendFailedText = null,
                    replyTo = null,
                    translations = emptyMap(),
                    translatingId = null,
                    unreadAtOpen = conversation.unread,
                    showMembers = false,
                    members = emptyList(),
                    membersError = null,
                ),
            )
        }
        viewModelScope.launch { loadInitialSocialMessages(conversation.id) }
        navigateTo(AppScreen.CHAT_ROOM)
    }

    private suspend fun loadInitialSocialMessages(conversationId: Long) {
        val token = authRepository.cachedToken() ?: return
        try {
            val messages = socialApi.listMessages(token, conversationId, after = 0, limit = SOCIAL_MESSAGE_PAGE_SIZE)
            _uiState.update { state ->
                if (state.social.activeConversationId != conversationId) state
                else state.copy(
                    social = state.social.copy(
                        messages = messages,
                        messagesLoading = false,
                        messagesLoadingOlder = false,
                        messagesHasMore = messages.size >= SOCIAL_MESSAGE_PAGE_SIZE,
                        messagesError = null,
                    ),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SocialApiException) {
            if (e.isUnauthorized) {
                onSocialUnauthorized()
                return
            }
            _uiState.update { state ->
                if (state.social.activeConversationId != conversationId) state
                else state.copy(
                    social = state.social.copy(
                        messagesLoading = false,
                        messagesError = socialErrorText(e),
                    ),
                )
            }
        } catch (e: Exception) {
            _uiState.update { state ->
                if (state.social.activeConversationId != conversationId) state
                else state.copy(
                    social = state.social.copy(
                        messagesLoading = false,
                        messagesError = socialErrorText(e),
                    ),
                )
            }
        }
    }

    fun closeSocialConversation() {
        _uiState.update {
            it.copy(
                social = it.social.copy(
                    activeConversationId = null,
                    activeConversationName = "",
                    activeConversationType = "",
                    messages = emptyList(),
                    messagesLoading = false,
                    messagesLoadingOlder = false,
                    messagesHasMore = true,
                    messagesError = null,
                    input = "",
                    sending = false,
                    sendFailedText = null,
                    replyTo = null,
                    translations = emptyMap(),
                    translatingId = null,
                    unreadAtOpen = 0,
                    showMembers = false,
                    members = emptyList(),
                    membersLoading = false,
                    membersError = null,
                ),
            )
        }
    }

    /** Poll with `after = 最后一个消息 id` while the room's composer is visible (every 5 s). */
    fun pollSocialMessages() {
        val social = _uiState.value.social
        val conversationId = social.activeConversationId ?: return
        if (social.messagesLoading || social.sending) return
        val token = authRepository.cachedToken() ?: return
        val after = social.messages.maxOfOrNull { it.id } ?: 0L
        viewModelScope.launch {
            try {
                val newer = socialApi.listMessages(token, conversationId, after = after, limit = 50)
                if (newer.isEmpty()) return@launch
                _uiState.update { state ->
                    if (state.social.activeConversationId != conversationId) return@update state
                    val known = state.social.messages.mapTo(HashSet()) { it.id }
                    val fresh = newer.filter { it.id !in known }
                    if (fresh.isEmpty()) return@update state
                    state.copy(social = state.social.copy(messages = state.social.messages + fresh))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocialApiException) {
                if (e.isUnauthorized) {
                    onSocialUnauthorized()
                    return@launch
                }
                // A polling failure must not wipe the messages already on screen.
                _uiState.update {
                    it.copy(social = it.social.copy(messagesError = socialErrorText(e)))
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(social = it.social.copy(messagesError = socialErrorText(e))) }
            }
        }
    }

    fun onSocialInputChange(text: String) {
        _uiState.update {
            it.copy(
                social = it.social.copy(
                    input = text.take(SOCIAL_MAX_INPUT),
                    // Editing the box clears a previous failed-send banner.
                    sendFailedText = null,
                ),
            )
        }
    }

    /** Loads the previous page on demand when the user scrolls to the top of a long chat. */
    fun loadOlderSocialMessages() {
        val social = _uiState.value.social
        val conversationId = social.activeConversationId ?: return
        if (social.messagesLoading || social.messagesLoadingOlder || !social.messagesHasMore) return
        val oldestId = social.messages.minOfOrNull { it.id } ?: return
        val token = authRepository.cachedToken() ?: return
        _uiState.update { it.copy(social = it.social.copy(messagesLoadingOlder = true, messagesError = null)) }
        viewModelScope.launch {
            try {
                val older = socialApi.listMessages(
                    token = token,
                    conversationId = conversationId,
                    after = 0,
                    limit = SOCIAL_MESSAGE_PAGE_SIZE,
                    before = oldestId,
                )
                _uiState.update { state ->
                    if (state.social.activeConversationId != conversationId) state
                    else state.copy(
                        social = state.social.copy(
                            messages = (older + state.social.messages).distinctBy { it.id }.sortedBy { it.id },
                            messagesLoadingOlder = false,
                            messagesHasMore = older.size >= SOCIAL_MESSAGE_PAGE_SIZE,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocialApiException) {
                if (e.isUnauthorized) {
                    onSocialUnauthorized()
                    return@launch
                }
                _uiState.update {
                    it.copy(social = it.social.copy(messagesLoadingOlder = false, messagesError = socialErrorText(e)))
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(social = it.social.copy(messagesLoadingOlder = false, messagesError = socialErrorText(e)))
                }
            }
        }
    }

    /** Clears a failed room load and retries the initial 200-message fetch. */
    fun retrySocialMessages() {
        val conversationId = _uiState.value.social.activeConversationId ?: return
        _uiState.update { it.copy(social = it.social.copy(messagesLoading = true, messagesError = null)) }
        viewModelScope.launch { loadInitialSocialMessages(conversationId) }
    }

    /** Remembers the message the composer will quote; null clears the quote preview. */
    fun setSocialReplyTo(message: com.snake.mobilespoofing.social.MessageDto?) {
        _uiState.update { it.copy(social = it.social.copy(replyTo = message)) }
    }

    fun sendSocialMessage() {
        val social = _uiState.value.social
        val conversationId = social.activeConversationId ?: return
        val text = social.input.trim()
        if (text.isEmpty() || social.sending) return
        val token = authRepository.cachedToken() ?: return
        val reply = social.replyTo
        // The quote is prepended into the text the server stores (no server-side reply field).
        val content = if (reply != null) {
            com.snake.mobilespoofing.ui.social.formatReplyContent(reply, text)
        } else {
            text
        }
        _uiState.update {
            it.copy(social = it.social.copy(sending = true, messagesError = null, sendFailedText = null))
        }
        viewModelScope.launch {
            try {
                val id = socialApi.sendMessage(token, conversationId, content)
                val user = _uiState.value.account.user
                val message = com.snake.mobilespoofing.social.MessageDto(
                    id = id,
                    senderId = user?.id ?: 0L,
                    senderNickname = user?.nickname.orEmpty(),
                    kind = "text",
                    content = content,
                    createdAt = System.currentTimeMillis(),
                )
                _uiState.update { state ->
                    if (state.social.activeConversationId != conversationId) state
                    else state.copy(
                        social = state.social.copy(
                            messages = state.social.messages + message,
                            input = "",
                            sending = false,
                            sendFailedText = null,
                            replyTo = null,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocialApiException) {
                if (e.isUnauthorized) {
                    onSocialUnauthorized()
                    return@launch
                }
                // Keep the text so the composer can offer a retry; don't wipe the transcript.
                _uiState.update {
                    it.copy(social = it.social.copy(sending = false, sendFailedText = text))
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(social = it.social.copy(sending = false, sendFailedText = text))
                }
            }
        }
    }

    /**
     * Sends a picture: upload the compressed bytes to /api/media first, then post a normal
     * `kind=image` message whose content is the returned server-relative URL.
     */
    fun sendSocialImage(imageBytes: ByteArray) {
        sendSocialMedia(imageBytes, kind = "image")
    }

    /** Sends a recorded voice clip: upload it to /api/media (kind=voice), then post the message. */
    fun sendSocialVoice(voiceBytes: ByteArray) {
        sendSocialMedia(voiceBytes, kind = "voice")
    }

    /** Sends a locally compressed gallery video: upload kind=video first, then post the message. */
    fun sendSocialVideo(videoBytes: ByteArray) {
        sendSocialMedia(videoBytes, kind = "video")
    }

    /**
     * Uploads one media blob for the open conversation and appends the message locally. The
     * 5 MB ceiling is enforced here as well as in the pickers so an oversized blob can never be
     * sent even if a caller skips local compression.
     */
    private fun sendSocialMedia(bytes: ByteArray, kind: String) {
        val social = _uiState.value.social
        val conversationId = social.activeConversationId ?: return
        if (social.sending) return
        if (bytes.isEmpty()) return
        if (bytes.size > MAX_SOCIAL_UPLOAD_BYTES) {
            _uiState.update {
                it.copy(
                    social = it.social.copy(
                        actionMessage = appContext.getString(
                            R.string.social_media_too_large,
                            bytes.size / (1024 * 1024),
                        ),
                    ),
                )
            }
            return
        }
        val token = authRepository.cachedToken() ?: return
        _uiState.update {
            it.copy(social = it.social.copy(sending = true, messagesError = null, actionMessage = null))
        }
        viewModelScope.launch {
            try {
                val url = socialApi.uploadMedia(token, bytes, kind)
                val id = socialApi.sendMessage(token, conversationId, url, kind = kind)
                val user = _uiState.value.account.user
                val message = com.snake.mobilespoofing.social.MessageDto(
                    id = id,
                    senderId = user?.id ?: 0L,
                    senderNickname = user?.nickname.orEmpty(),
                    kind = kind,
                    content = url,
                    createdAt = System.currentTimeMillis(),
                    senderAvatarUrl = user?.avatarUrl.orEmpty(),
                )
                _uiState.update { state ->
                    if (state.social.activeConversationId != conversationId) {
                        state.copy(social = state.social.copy(sending = false))
                    } else {
                        state.copy(
                            social = state.social.copy(
                                messages = state.social.messages + message,
                                sending = false,
                                replyTo = null,
                            ),
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocialApiException) {
                if (e.isUnauthorized) {
                    onSocialUnauthorized()
                    return@launch
                }
                _uiState.update {
                    it.copy(
                        social = it.social.copy(
                            sending = false,
                            actionMessage = socialErrorText(e),
                        ),
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        social = it.social.copy(
                            sending = false,
                            actionMessage = socialErrorText(e),
                        ),
                    )
                }
            }
        }
    }

    /** Opens / closes the 设置备注 editor for one contact. */
    fun openSocialRemark(friend: com.snake.mobilespoofing.social.FriendDto) {
        _uiState.update { it.copy(social = it.social.copy(remarkTarget = friend)) }
    }

    fun closeSocialRemark() {
        if (_uiState.value.social.remarkTarget != null) {
            _uiState.update { it.copy(social = it.social.copy(remarkTarget = null, remarkSaving = false)) }
        }
    }

    /**
     * POST /api/friends/remark then refresh every place a name is displayed: the contact list, the
     * conversation list, the open room's members and its messages. A blank remark clears it.
     */
    fun saveSocialRemark(remark: String) {
        val target = _uiState.value.social.remarkTarget ?: return
        if (_uiState.value.social.remarkSaving) return
        val token = authRepository.cachedToken() ?: return
        val trimmed = remark.trim().take(SOCIAL_MAX_REMARK_LENGTH)
        _uiState.update { it.copy(social = it.social.copy(remarkSaving = true)) }
        viewModelScope.launch {
            try {
                socialApi.setRemark(token, target.id, trimmed)
                val conversations = runCatching { socialApi.listConversations(token) }.getOrNull()
                val friends = runCatching { socialApi.listFriends(token) }.getOrNull()
                val conversationId = _uiState.value.social.activeConversationId
                val members = conversationId?.let {
                    runCatching { socialApi.listMembers(token, it) }.getOrNull()
                }
                val messages = conversationId?.let {
                    runCatching { socialApi.listMessages(token, it, after = 0, limit = 200) }.getOrNull()
                }
                val refreshedFriend = friends?.firstOrNull { it.id == target.id }
                _uiState.update { state ->
                    state.copy(
                        social = state.social.copy(
                            remarkTarget = null,
                            remarkSaving = false,
                            friends = friends ?: state.social.friends,
                            conversations = conversations ?: state.social.conversations,
                            members = if (members != null && state.social.activeConversationId == conversationId) {
                                members
                            } else {
                                state.social.members
                            },
                            messages = if (messages != null && state.social.activeConversationId == conversationId) {
                                messages
                            } else {
                                state.social.messages
                            },
                            friendsLoading = false,
                            friendsError = null,
                            actionMessage = appContext.getString(
                                R.string.social_remark_saved,
                                refreshedFriend?.let { displayNameOf(trimmed, it.nickname) } ?: target.nickname,
                            ),
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocialApiException) {
                if (e.isUnauthorized) {
                    onSocialUnauthorized()
                    return@launch
                }
                _uiState.update {
                    it.copy(
                        social = it.social.copy(
                            remarkSaving = false,
                            actionMessage = socialErrorText(e),
                        ),
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        social = it.social.copy(
                            remarkSaving = false,
                            actionMessage = socialErrorText(e),
                        ),
                    )
                }
            }
        }
    }

    /** Re-sends the last failed message (the input box already holds it, or is refilled). */
    fun retrySendSocialMessage() {
        val social = _uiState.value.social
        val failed = social.sendFailedText ?: return
        if (social.sending) return
        if (social.input.isBlank()) {
            _uiState.update { it.copy(social = it.social.copy(input = failed.take(SOCIAL_MAX_INPUT))) }
        }
        sendSocialMessage()
    }

    fun loadSocialFriends() {
        val token = authRepository.cachedToken() ?: return
        if (_uiState.value.social.friendsLoading) return
        _uiState.update { it.copy(social = it.social.copy(friendsLoading = true, friendsError = null)) }
        viewModelScope.launch {
            try {
                val friends = socialApi.listFriends(token)
                val requests = socialApi.listFriendRequests(token)
                _uiState.update {
                    it.copy(
                        social = it.social.copy(
                            friends = friends,
                            friendRequests = requests,
                            friendsLoading = false,
                            friendsError = null,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocialApiException) {
                if (e.isUnauthorized) {
                    onSocialUnauthorized()
                    return@launch
                }
                _uiState.update {
                    it.copy(social = it.social.copy(friendsLoading = false, friendsError = socialErrorText(e)))
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(social = it.social.copy(friendsLoading = false, friendsError = socialErrorText(e)))
                }
            }
        }
    }

    fun onSocialUserQueryChange(text: String) {
        val query = text.take(50)
        // Whatever is in flight belongs to the previous text: cancel it and drop its results
        // immediately, so the new query can never be answered with (or tap through to) old users.
        userSearchJob?.cancel()
        userSearchJob = null
        _uiState.update {
            it.copy(
                social = it.social.copy(
                    userQuery = query,
                    userResults = emptyList(),
                    userResultsQuery = "",
                    searching = false,
                    searchError = null,
                ),
            )
        }
    }

    fun searchSocialUsers() {
        val query = _uiState.value.social.userQuery.trim()
        if (query.isEmpty()) return
        val token = authRepository.cachedToken() ?: return
        // Do not drop a newer query just because an older request is still running: cancel that
        // request and let this one take over `searching` / `userResults`.
        userSearchJob?.cancel()
        _uiState.update {
            it.copy(
                social = it.social.copy(
                    searching = true,
                    searchError = null,
                    userResults = emptyList(),
                    userResultsQuery = query,
                ),
            )
        }
        userSearchJob = viewModelScope.launch {
            try {
                val users = socialApi.searchUsers(token, query)
                _uiState.update { state ->
                    // The input may have changed while the request was on the wire: a result that
                    // does not belong to the query in the box is discarded, not rendered.
                    if (state.social.userQuery.trim() != query) {
                        state
                    } else {
                        state.copy(
                            social = state.social.copy(
                                userResults = users,
                                userResultsQuery = query,
                                searching = false,
                                searchError = null,
                            ),
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocialApiException) {
                if (e.isUnauthorized) {
                    onSocialUnauthorized()
                    return@launch
                }
                publishUserSearchError(query, socialErrorText(e))
            } catch (e: Exception) {
                publishUserSearchError(query, socialErrorText(e))
            }
        }
    }

    /** Only the search that still matches the current input may publish its error. */
    private fun publishUserSearchError(query: String, message: String) {
        _uiState.update { state ->
            if (state.social.userQuery.trim() != query) {
                state
            } else {
                state.copy(
                    social = state.social.copy(
                        searching = false,
                        searchError = message,
                        userResults = emptyList(),
                        userResultsQuery = "",
                    ),
                )
            }
        }
    }

    fun sendSocialFriendRequest(nickname: String) {
        val token = authRepository.cachedToken() ?: return
        val requestedIds = _uiState.value.social.userResults
            .filter { it.nickname == nickname }.map { it.id }.toSet()
        viewModelScope.launch {
            try {
                socialApi.sendFriendRequest(token, nickname)
                _uiState.update {
                    it.copy(
                        social = it.social.copy(
                            actionMessage = appContext.getString(R.string.social_friend_request_sent, nickname),
                            sentFriendRequestIds = it.social.sentFriendRequestIds + requestedIds,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocialApiException) {
                if (e.isUnauthorized) {
                    onSocialUnauthorized()
                    return@launch
                }
                _uiState.update { it.copy(social = it.social.copy(actionMessage = socialErrorText(e))) }
            } catch (e: Exception) {
                _uiState.update { it.copy(social = it.social.copy(actionMessage = socialErrorText(e))) }
            }
        }
    }

    fun acceptSocialFriendRequest(requestId: Long) {
        val token = authRepository.cachedToken() ?: return
        viewModelScope.launch {
            try {
                socialApi.acceptFriendRequest(token, requestId)
                _uiState.update {
                    it.copy(
                        social = it.social.copy(
                            friendRequests = it.social.friendRequests.filterNot { r -> r.id == requestId },
                            actionMessage = appContext.getString(R.string.social_friend_accepted),
                        ),
                    )
                }
                loadSocialFriends()
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocialApiException) {
                if (e.isUnauthorized) {
                    onSocialUnauthorized()
                    return@launch
                }
                _uiState.update { it.copy(social = it.social.copy(actionMessage = socialErrorText(e))) }
            } catch (e: Exception) {
                _uiState.update { it.copy(social = it.social.copy(actionMessage = socialErrorText(e))) }
            }
        }
    }

    /** Create (or get) a dm with [nickname] and open its room. */
    fun createSocialDm(nickname: String) {
        val token = authRepository.cachedToken() ?: return
        viewModelScope.launch {
            try {
                val id = socialApi.createDm(token, nickname)
                openSocialConversation(localDmConversation(id, nickname))
                // Pull the authoritative conversation row (it carries the server-side remark) so
                // the room title and the chat list show the remark instead of the bare nickname.
                refreshSocialConversations()
                navigateTo(AppScreen.CHAT_ROOM)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocialApiException) {
                if (e.isUnauthorized) {
                    onSocialUnauthorized()
                    return@launch
                }
                _uiState.update { it.copy(social = it.social.copy(actionMessage = socialErrorText(e))) }
            } catch (e: Exception) {
                _uiState.update { it.copy(social = it.social.copy(actionMessage = socialErrorText(e))) }
            }
        }
    }

    /**
     * The dm row we open right after `POST /api/conversations`, before the refreshed list arrives.
     * [nickname] stays the API identifier; the remark from contacts / search only drives display.
     */
    private fun localDmConversation(id: Long, nickname: String): com.snake.mobilespoofing.social.ConversationDto {
        val social = _uiState.value.social
        return com.snake.mobilespoofing.social.ConversationDto(
            id = id,
            type = "dm",
            name = nickname,
            remark = remarkForNickname(nickname, social.friends, social.userResults),
        )
    }

    fun createSocialGroup(name: String, members: List<String>) {
        val token = authRepository.cachedToken() ?: return
        viewModelScope.launch {
            try {
                val id = socialApi.createGroup(token, name, members)
                openSocialConversation(
                    com.snake.mobilespoofing.social.ConversationDto(id = id, type = "group", name = name),
                )
                navigateTo(AppScreen.CHAT_ROOM)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocialApiException) {
                if (e.isUnauthorized) {
                    onSocialUnauthorized()
                    return@launch
                }
                _uiState.update { it.copy(social = it.social.copy(actionMessage = socialErrorText(e))) }
            } catch (e: Exception) {
                _uiState.update { it.copy(social = it.social.copy(actionMessage = socialErrorText(e))) }
            }
        }
    }

    /** 群聊: add a member by nickname. The server rejects non-owner/admin with a message we show. */
    fun addSocialMember(nickname: String) {
        val token = authRepository.cachedToken() ?: return
        val conversationId = _uiState.value.social.activeConversationId ?: return
        viewModelScope.launch {
            try {
                socialApi.addMember(token, conversationId, nickname)
                // Refresh members so the add-member picker filters the new member out and 群信息
                // reflects the change immediately.
                val members = runCatching { socialApi.listMembers(token, conversationId) }.getOrNull()
                _uiState.update { state ->
                    state.copy(
                        social = state.social.copy(
                            actionMessage = appContext.getString(R.string.social_member_added, nickname),
                            members = if (members != null && state.social.activeConversationId == conversationId) {
                                members
                            } else {
                                state.social.members
                            },
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocialApiException) {
                if (e.isUnauthorized) {
                    onSocialUnauthorized()
                    return@launch
                }
                _uiState.update { it.copy(social = it.social.copy(actionMessage = socialErrorText(e))) }
            } catch (e: Exception) {
                _uiState.update { it.copy(social = it.social.copy(actionMessage = socialErrorText(e))) }
            }
        }
    }

    fun clearSocialActionMessage() {
        if (_uiState.value.social.actionMessage != null) {
            _uiState.update { it.copy(social = it.social.copy(actionMessage = null)) }
        }
    }

    /** Changes the signed-in user's nickname; the server owns the 30-day cooldown. */
    fun changeNickname(raw: String) {
        val nick = raw.trim()
        val state = _uiState.value
        val token = authRepository.cachedToken() ?: return
        if (state.social.profileSaving) return
        if (nick.isEmpty() || nick.length > 30) {
            _uiState.update { it.copy(social = it.social.copy(actionMessage = "昵称需为 1–30 个字符")) }
            return
        }
        if (nick == state.account.user?.nickname) {
            _uiState.update { it.copy(social = it.social.copy(actionMessage = "新昵称和当前昵称相同")) }
            return
        }
        _uiState.update { it.copy(social = it.social.copy(profileSaving = true, actionMessage = null)) }
        viewModelScope.launch {
            try {
                val updated = authRepository.updateNickname(token, nick)
                _uiState.update {
                    it.copy(
                        account = it.account.copy(user = updated),
                        social = it.social.copy(profileSaving = false, actionMessage = "昵称已更新"),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(social = it.social.copy(profileSaving = false, actionMessage = socialErrorText(e)))
                }
            }
        }
    }

    /** Uploads a client-compressed avatar to the server and updates the cached user. */
    fun uploadAvatar(imageBytes: ByteArray) {
        val token = authRepository.cachedToken() ?: return
        if (_uiState.value.social.avatarUploading) return
        _uiState.update { it.copy(social = it.social.copy(avatarUploading = true, actionMessage = null)) }
        viewModelScope.launch {
            try {
                val updated = authRepository.uploadAvatar(token, imageBytes)
                _uiState.update {
                    it.copy(
                        account = it.account.copy(user = updated),
                        social = it.social.copy(avatarUploading = false, actionMessage = "头像已更新"),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(social = it.social.copy(avatarUploading = false, actionMessage = socialErrorText(e)))
                }
            }
        }
    }

    /** Removes the custom avatar and returns to the initial-letter fallback. */
    fun removeAvatar() {
        val token = authRepository.cachedToken() ?: return
        if (_uiState.value.social.avatarUploading) return
        _uiState.update { it.copy(social = it.social.copy(avatarUploading = true, actionMessage = null)) }
        viewModelScope.launch {
            try {
                val updated = authRepository.removeAvatar(token)
                _uiState.update {
                    it.copy(
                        account = it.account.copy(user = updated),
                        social = it.social.copy(avatarUploading = false, actionMessage = "已恢复默认头像"),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(social = it.social.copy(avatarUploading = false, actionMessage = socialErrorText(e)))
                }
            }
        }
    }

    // ---- 聊天 tab: list preferences & 群成员 ------------------------------------------------

    fun onSocialConversationQueryChange(q: String) {
        _uiState.update { it.copy(social = it.social.copy(conversationQuery = q.take(60))) }
    }

    fun togglePinConversation(id: Long) {
        val current = _uiState.value.social.pinnedConversationIds
        val next = if (id in current) current - id else current + id
        socialPrefs.savePinned(next)
        _uiState.update { it.copy(social = it.social.copy(pinnedConversationIds = next)) }
    }

    fun toggleMuteConversation(id: Long) {
        val current = _uiState.value.social.mutedConversationIds
        val next = if (id in current) current - id else current + id
        socialPrefs.saveMuted(next)
        _uiState.update { it.copy(social = it.social.copy(mutedConversationIds = next)) }
    }

    /** Translates [message] to 简体中文 via the configured LLM and shows it under the bubble. */
    fun translateSocialMessage(message: com.snake.mobilespoofing.social.MessageDto) {
        val client = chatLlmClient
        if (client == null) {
            _uiState.update {
                it.copy(social = it.social.copy(actionMessage = appContext.getString(R.string.social_translate_no_key)))
            }
            return
        }
        if (_uiState.value.social.translatingId != null) return
        _uiState.update { it.copy(social = it.social.copy(translatingId = message.id)) }
        viewModelScope.launch {
            try {
                val reply = client.complete(
                    systemPrompt = "你是一名翻译助手，只输出译文。",
                    userText = "把下面这条聊天消息翻译成简体中文，只输出译文：\n${message.content}",
                )
                val translated = reply.trim()
                _uiState.update { state ->
                    state.copy(
                        social = state.social.copy(
                            translations = state.social.translations + (message.id to translated),
                            translatingId = null,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(social = it.social.copy(translatingId = null)) }
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        social = it.social.copy(
                            translatingId = null,
                            actionMessage = appContext.getString(
                                R.string.social_translate_failed,
                                e.message?.takeIf { it.isNotBlank() } ?: appContext.getString(R.string.social_error_generic),
                            ),
                        ),
                    )
                }
            }
        }
    }

    fun openSocialMembers() {
        _uiState.update { it.copy(social = it.social.copy(showMembers = true)) }
        loadSocialMembers()
    }

    fun closeSocialMembers() {
        _uiState.update { it.copy(social = it.social.copy(showMembers = false)) }
    }

    fun loadSocialMembers() {
        val conversationId = _uiState.value.social.activeConversationId ?: return
        val token = authRepository.cachedToken() ?: return
        if (_uiState.value.social.membersLoading) return
        _uiState.update { it.copy(social = it.social.copy(membersLoading = true, membersError = null)) }
        viewModelScope.launch {
            try {
                val members = socialApi.listMembers(token, conversationId)
                _uiState.update { state ->
                    if (state.social.activeConversationId != conversationId) state
                    else state.copy(
                        social = state.social.copy(
                            members = members,
                            membersLoading = false,
                            membersError = null,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocialApiException) {
                if (e.isUnauthorized) {
                    onSocialUnauthorized()
                    return@launch
                }
                _uiState.update {
                    it.copy(social = it.social.copy(membersLoading = false, membersError = socialErrorText(e)))
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(social = it.social.copy(membersLoading = false, membersError = socialErrorText(e)))
                }
            }
        }
    }

    /** Leaves the open group: close the room + members, refresh the list, report the result. */
    fun leaveSocialConversation() {
        val conversationId = _uiState.value.social.activeConversationId ?: return
        val token = authRepository.cachedToken() ?: return
        viewModelScope.launch {
            try {
                socialApi.leaveConversation(token, conversationId)
                closeSocialMembers()
                closeSocialConversation()
                navigateTo(AppScreen.HOME)
                refreshSocialConversations()
                _uiState.update {
                    it.copy(social = it.social.copy(actionMessage = appContext.getString(R.string.social_leave_success)))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocialApiException) {
                if (e.isUnauthorized) {
                    onSocialUnauthorized()
                    return@launch
                }
                _uiState.update { it.copy(social = it.social.copy(actionMessage = socialErrorText(e))) }
            } catch (e: Exception) {
                _uiState.update { it.copy(social = it.social.copy(actionMessage = socialErrorText(e))) }
            }
        }
    }

    private fun aiChatErrorText(error: SocialApiException): String = when {
        error.isUnauthorized -> "登录已过期，请重新登录。"
        error.status == 404 -> "没有找到这个用户，请确认昵称是否正确。"
        error.status == 403 && error.message.contains("还不是好友") ->
            "对方还不是你的好友。先发送好友申请，等对方通过后再发消息。"
        else -> socialErrorText(error)
    }

    private fun aiSocialError(error: Throwable): String = when (error) {
        is SocialApiException -> aiChatErrorText(error)
        else -> socialErrorText(error)
    }

    suspend fun aiOpenChat(nickname: String): SocialOperationResult {
        val token = authRepository.cachedToken()
            ?: return SocialOperationResult(false, "请先登录后再使用聊天功能。")
        return try {
            val id = socialApi.createDm(token, nickname)
            _uiState.update { it.copy(currentTab = AppTab.CHAT, currentScreen = AppScreen.HOME) }
            openSocialConversation(localDmConversation(id, nickname))
            refreshSocialConversations()
            navigateTo(AppScreen.CHAT_ROOM)
            SocialOperationResult(true, "已打开与「$nickname」的聊天。")
        } catch (e: CancellationException) {
            throw e
        } catch (e: SocialApiException) {
            if (e.isUnauthorized) onSocialUnauthorized()
            SocialOperationResult(false, aiChatErrorText(e))
        } catch (e: Exception) {
            SocialOperationResult(false, aiSocialError(e))
        }
    }

    suspend fun aiSendChatMessage(nickname: String, text: String): SocialOperationResult {
        val token = authRepository.cachedToken()
            ?: return SocialOperationResult(false, "请先登录后再使用聊天功能。")
        return try {
            val id = socialApi.createDm(token, nickname)
            val messageId = socialApi.sendMessage(token, id, text)
            val user = _uiState.value.account.user
            val message = com.snake.mobilespoofing.social.MessageDto(
                id = messageId,
                senderId = user?.id ?: 0L,
                senderNickname = user?.nickname.orEmpty(),
                kind = "text",
                content = text,
                createdAt = System.currentTimeMillis(),
            )
            _uiState.update { state ->
                if (state.social.activeConversationId == id) {
                    state.copy(
                        social = state.social.copy(
                            messages = state.social.messages + message,
                            sending = false,
                        ),
                    )
                } else {
                    state
                }
            }
            SocialOperationResult(true, "已发送给「$nickname」：$text")
        } catch (e: CancellationException) {
            throw e
        } catch (e: SocialApiException) {
            if (e.isUnauthorized) onSocialUnauthorized()
            SocialOperationResult(false, aiChatErrorText(e))
        } catch (e: Exception) {
            SocialOperationResult(false, aiSocialError(e))
        }
    }

    private fun aiUserCandidate(user: com.snake.mobilespoofing.social.UserDto): String =
        "${user.nickname}（${user.userCode.ifBlank { user.id.toString() }}）"

    private fun markFriendRequestSent(user: com.snake.mobilespoofing.social.UserDto, message: String) {
        _uiState.update {
            it.copy(
                social = it.social.copy(
                    sentFriendRequestIds = it.social.sentFriendRequestIds + user.id,
                    actionMessage = message,
                ),
            )
        }
    }

    private suspend fun aiSendFriendRequest(
        token: String,
        user: com.snake.mobilespoofing.social.UserDto,
    ): SocialOperationResult = try {
        socialApi.sendFriendRequest(token, user.nickname)
        _uiState.update {
            it.copy(
                social = it.social.copy(
                    sentFriendRequestIds = it.social.sentFriendRequestIds + user.id,
                    actionMessage = "已向「${user.nickname}」发送好友申请",
                ),
            )
        }
        SocialOperationResult(true, "已向「${user.nickname}」发送好友申请，等待对方通过。")
    } catch (e: CancellationException) {
        throw e
    } catch (e: SocialApiException) {
        if (e.isUnauthorized) onSocialUnauthorized()
        when {
            e.status == 409 && e.message.contains("已经是好友") -> {
                markFriendRequestSent(user, "你和「${user.nickname}」已经是好友了，可以直接发消息。")
                SocialOperationResult(true, "你和「${user.nickname}」已经是好友了，可以直接发消息。")
            }
            e.status == 409 && e.message.contains("已申请") -> {
                markFriendRequestSent(user, "已向「${user.nickname}」发送过好友申请")
                SocialOperationResult(true, "已经向「${user.nickname}」发送过好友申请了，请等待对方处理。")
            }
            e.status == 400 && e.message.contains("不能加自己") ->
                SocialOperationResult(false, "不能添加自己为好友。")
            else -> SocialOperationResult(false, socialErrorText(e))
        }
    } catch (e: Exception) {
        SocialOperationResult(false, socialErrorText(e))
    }

    /** The AI add_friend action: find one unambiguous user, then send the real friend request. */
    suspend fun aiAddFriend(query: String): SocialOperationResult {
        val q = query.trim()
        if (q.isEmpty()) return SocialOperationResult(false, "请提供要添加的好友昵称或用户 ID。")
        val token = authRepository.cachedToken()
            ?: return SocialOperationResult(false, "请先登录后再添加好友。")
        return try {
            val users = socialApi.searchUsers(token, q)
            when (val match = SocialActionMatcher.matchUser(q, users)) {
                is SocialTargetMatch.Found -> aiSendFriendRequest(token, match.target)
                is SocialTargetMatch.Multiple -> SocialOperationResult(
                    false,
                    "找到多个匹配的用户：${match.candidates.take(5).joinToString("、") { aiUserCandidate(it) }}。请用用户 ID 再试。",
                )
                is SocialTargetMatch.None -> if (match.suggestions.isEmpty()) {
                    SocialOperationResult(false, "没有找到昵称或用户 ID 为「$q」的用户。")
                } else {
                    SocialOperationResult(
                        false,
                        "没有找到完全匹配的用户。相关用户：${match.suggestions.take(5).joinToString("、") { aiUserCandidate(it) }}。请说出完整昵称或用户 ID。",
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SocialApiException) {
            if (e.isUnauthorized) onSocialUnauthorized()
            SocialOperationResult(false, socialErrorText(e))
        } catch (e: Exception) {
            SocialOperationResult(false, socialErrorText(e))
        }
    }

    /** Fetches fresh conversations and resolves one group name without guessing between candidates. */
    private suspend fun aiResolveGroup(
        token: String,
        groupName: String,
    ): SocialTargetMatch<com.snake.mobilespoofing.social.ConversationDto> {
        val conversations = socialApi.listConversations(token)
        _uiState.update { state ->
            state.copy(
                social = state.social.copy(
                    conversations = conversations,
                    conversationsLoaded = true,
                ),
            )
        }
        return SocialActionMatcher.matchGroup(groupName, conversations)
    }

    private fun aiGroupFailure(
        groupName: String,
        match: SocialTargetMatch<com.snake.mobilespoofing.social.ConversationDto>,
    ): SocialOperationResult = when (match) {
        is SocialTargetMatch.Found -> SocialOperationResult(false, "内部匹配状态异常。")
        is SocialTargetMatch.Multiple -> SocialOperationResult(
            false,
            "找到多个名称相近的群聊：${match.candidates.take(5).joinToString("、") { "${it.name}（ID ${it.id}）" }}。请把群名说完整。",
        )
        is SocialTargetMatch.None -> SocialOperationResult(
            false,
            buildString {
                append("没有找到名为「$groupName」的群聊。")
                val hints = match.suggestions.take(5).joinToString("、") { "${it.name}（ID ${it.id}）" }
                if (hints.isNotEmpty()) append("你是不是想找：$hints？请确认完整群名。")
                else append("请确认群名，或到聊天列表查看你已加入的群。")
            },
        )
    }

    suspend fun aiOpenGroupChat(groupName: String): SocialOperationResult {
        val token = authRepository.cachedToken()
            ?: return SocialOperationResult(false, "请先登录后再使用聊天功能。")
        return try {
            when (val match = aiResolveGroup(token, groupName)) {
                is SocialTargetMatch.Found -> {
                    _uiState.update { it.copy(currentTab = AppTab.CHAT, currentScreen = AppScreen.HOME) }
                    openSocialConversation(match.target)
                    SocialOperationResult(true, "已打开群聊「${match.target.name}」。")
                }
                is SocialTargetMatch.Multiple,
                is SocialTargetMatch.None,
                -> aiGroupFailure(groupName, match)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SocialApiException) {
            if (e.isUnauthorized) onSocialUnauthorized()
            SocialOperationResult(false, socialErrorText(e))
        } catch (e: Exception) {
            SocialOperationResult(false, socialErrorText(e))
        }
    }

    suspend fun aiSendGroupMessage(groupName: String, text: String): SocialOperationResult {
        val token = authRepository.cachedToken()
            ?: return SocialOperationResult(false, "请先登录后再使用聊天功能。")
        return try {
            when (val match = aiResolveGroup(token, groupName)) {
                is SocialTargetMatch.Found -> {
                    val group = match.target
                    val messageId = socialApi.sendMessage(token, group.id, text)
                    val user = _uiState.value.account.user
                    val now = System.currentTimeMillis()
                    val message = com.snake.mobilespoofing.social.MessageDto(
                        id = messageId,
                        senderId = user?.id ?: 0L,
                        senderNickname = user?.nickname.orEmpty(),
                        kind = "text",
                        content = text,
                        createdAt = now,
                    )
                    _uiState.update { state ->
                        state.copy(
                            social = state.social.copy(
                                conversations = state.social.conversations.map {
                                    if (it.id == group.id) {
                                        it.copy(lastContent = text, lastAt = now / 1000L, lastKind = "text")
                                    } else {
                                        it
                                    }
                                },
                                messages = if (state.social.activeConversationId == group.id) {
                                    state.social.messages + message
                                } else {
                                    state.social.messages
                                },
                            ),
                        )
                    }
                    SocialOperationResult(true, "已发送到群聊「${group.name}」：$text")
                }
                is SocialTargetMatch.Multiple,
                is SocialTargetMatch.None,
                -> aiGroupFailure(groupName, match)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SocialApiException) {
            if (e.isUnauthorized) onSocialUnauthorized()
            SocialOperationResult(false, socialErrorText(e))
        } catch (e: Exception) {
            SocialOperationResult(false, socialErrorText(e))
        }
    }

    // ---- 管理入口 (admin) ------------------------------------------------------------------

    private fun adminErrorText(error: Throwable): String = when (error) {
        is AdminApiException -> if (error.status == 0) {
            appContext.getString(
                R.string.admin_error_network,
                error.message.takeIf { it.isNotBlank() } ?: appContext.getString(R.string.admin_error_generic),
            )
        } else {
            error.message.takeIf { it.isNotBlank() } ?: appContext.getString(R.string.admin_error_generic)
        }
        else -> error.message?.takeIf { it.isNotBlank() } ?: appContext.getString(R.string.admin_error_generic)
    }

    fun onFeedbackTextChange(text: String) {
        _uiState.update {
            it.copy(feedback = it.feedback.copy(text = text.take(2000), error = null))
        }
    }

    fun submitFeedback() {
        val state = _uiState.value.feedback
        if (state.submitting) return
        val content = state.text.trim()
        if (content.isEmpty()) {
            _uiState.update { it.copy(feedback = it.feedback.copy(error = appContext.getString(R.string.feedback_content_required))) }
            return
        }
        val token = authRepository.cachedToken()
        if (token == null) {
            _uiState.update { it.copy(feedback = it.feedback.copy(error = appContext.getString(R.string.feedback_login_required))) }
            return
        }
        val device = "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}"
        _uiState.update { it.copy(feedback = it.feedback.copy(submitting = true, message = null, error = null)) }
        viewModelScope.launch {
            try {
                feedbackApi.submit(token, content, BuildConfig.VERSION_NAME, device)
                _uiState.update {
                    it.copy(
                        feedback = it.feedback.copy(
                            text = "",
                            submitting = false,
                            message = appContext.getString(R.string.feedback_success),
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        feedback = it.feedback.copy(
                            submitting = false,
                            error = e.message?.takeIf { it.isNotBlank() }
                                ?: appContext.getString(R.string.feedback_error_generic),
                        ),
                    )
                }
            }
        }
    }

    fun clearFeedbackMessage() {
        _uiState.update { it.copy(feedback = it.feedback.copy(message = null, error = null)) }
    }

    fun adminKeyChange(text: String) {
        _uiState.update { it.copy(admin = it.admin.copy(key = text.take(200), authError = null)) }
    }

    /** Checks the admin key by calling stats once. A 401/403 means 密钥不正确. Not persisted. */
    fun adminLogin() {
        val admin = _uiState.value.admin
        if (admin.authenticating) return
        val key = admin.key.trim()
        if (key.isEmpty()) {
            _uiState.update { it.copy(admin = it.admin.copy(authError = appContext.getString(R.string.admin_key_required))) }
            return
        }
        val token = authRepository.cachedToken()
        if (token == null) {
            _uiState.update { it.copy(admin = it.admin.copy(authError = appContext.getString(R.string.admin_login_required))) }
            return
        }
        _uiState.update { it.copy(admin = it.admin.copy(authenticating = true, authError = null)) }
        viewModelScope.launch {
            try {
                val stats = adminApi.stats(token, key)
                _uiState.update {
                    it.copy(
                        admin = it.admin.copy(
                            authenticating = false,
                            authenticated = true,
                            stats = stats,
                            error = null,
                            authError = null,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AdminApiException) {
                _uiState.update {
                    it.copy(
                        admin = it.admin.copy(
                            authenticating = false,
                            authenticated = false,
                            stats = null,
                            authError = if (e.isBadKey) {
                                appContext.getString(R.string.admin_key_wrong)
                            } else {
                                adminErrorText(e)
                            },
                        ),
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        admin = it.admin.copy(
                            authenticating = false,
                            authError = adminErrorText(e),
                        ),
                    )
                }
            }
        }
    }

    fun adminRefresh() {
        val admin = _uiState.value.admin
        if (!admin.authenticated || admin.loading) return
        val key = admin.key.trim()
        val token = authRepository.cachedToken() ?: return
        _uiState.update { it.copy(admin = it.admin.copy(loading = true, error = null)) }
        viewModelScope.launch {
            try {
                val stats = adminApi.stats(token, key)
                _uiState.update { it.copy(admin = it.admin.copy(stats = stats, loading = false, error = null)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AdminApiException) {
                if (e.isBadKey) {
                    _uiState.update {
                        it.copy(
                            admin = it.admin.copy(
                                loading = false,
                                authenticated = false,
                                stats = null,
                                authError = appContext.getString(R.string.admin_key_wrong),
                            ),
                        )
                    }
                } else {
                    _uiState.update { it.copy(admin = it.admin.copy(loading = false, error = adminErrorText(e))) }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(admin = it.admin.copy(loading = false, error = adminErrorText(e))) }
            }
        }
    }

    /** 禁止 / 恢复: true = block, false = unblock. The screen shows a confirm dialog first. */
    fun adminSetBlocked(userId: Long, block: Boolean) {
        val admin = _uiState.value.admin
        if (admin.busyUserId != null) return
        val token = authRepository.cachedToken() ?: return
        _uiState.update { it.copy(admin = it.admin.copy(busyUserId = userId, actionError = null)) }
        viewModelScope.launch {
            try {
                if (block) {
                    adminApi.blockUser(token, admin.key.trim(), userId)
                } else {
                    adminApi.unblockUser(token, admin.key.trim(), userId)
                }
                val stats = adminApi.stats(token, admin.key.trim())
                _uiState.update {
                    it.copy(admin = it.admin.copy(stats = stats, busyUserId = null, actionError = null))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AdminApiException) {
                _uiState.update { it.copy(admin = it.admin.copy(busyUserId = null, actionError = adminErrorText(e))) }
            } catch (e: Exception) {
                _uiState.update { it.copy(admin = it.admin.copy(busyUserId = null, actionError = adminErrorText(e))) }
            }
        }
    }

    fun clearAdminActionError() {
        if (_uiState.value.admin.actionError != null) {
            _uiState.update { it.copy(admin = it.admin.copy(actionError = null)) }
        }
    }

    /** Loads the 版本管理 snapshot (latest + history). Called whenever the dashboard opens. */
    fun loadAdminAppVersion() {
        val admin = _uiState.value.admin
        if (!admin.authenticated) return
        val key = admin.key.trim()
        val token = authRepository.cachedToken() ?: return
        viewModelScope.launch {
            try {
                val version = adminApi.appVersion(token, key)
                _uiState.update { it.copy(admin = it.admin.copy(appVersion = version, versionError = null)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(admin = it.admin.copy(versionError = adminErrorText(e))) }
            }
        }
    }

    /** Validates the 版本管理 form, POSTs it, then reloads the snapshot and shows a message. */
    fun publishAdminAppVersion(
        versionCodeText: String,
        versionName: String,
        downloadUrl: String,
        notes: String,
        mandatory: Boolean,
    ) {
        val admin = _uiState.value.admin
        if (admin.versionPublishing) return
        val versionCode = versionCodeText.trim().toIntOrNull()
        if (versionCode == null || versionCode <= 0) {
            _uiState.update {
                it.copy(
                    admin = it.admin.copy(
                        versionError = appContext.getString(R.string.admin_version_error_code),
                        versionMessage = null,
                    ),
                )
            }
            return
        }
        val name = versionName.trim()
        if (name.isEmpty()) {
            _uiState.update {
                it.copy(
                    admin = it.admin.copy(
                        versionError = appContext.getString(R.string.admin_version_error_name),
                        versionMessage = null,
                    ),
                )
            }
            return
        }
        val url = downloadUrl.trim()
        // Accept an absolute http(s) URL or a server-relative path (e.g. "/downloads/app.apk"),
        // which openUpdateDownload resolves against API_BASE_URL at install time.
        val validUrl = url.startsWith("http://") || url.startsWith("https://") || url.startsWith("/")
        if (!validUrl) {
            _uiState.update {
                it.copy(
                    admin = it.admin.copy(
                        versionError = appContext.getString(R.string.admin_version_error_url),
                        versionMessage = null,
                    ),
                )
            }
            return
        }
        val key = admin.key.trim()
        val token = authRepository.cachedToken()
        if (token == null) {
            _uiState.update {
                it.copy(admin = it.admin.copy(versionError = appContext.getString(R.string.admin_login_required)))
            }
            return
        }
        _uiState.update {
            it.copy(admin = it.admin.copy(versionPublishing = true, versionError = null, versionMessage = null))
        }
        viewModelScope.launch {
            try {
                adminApi.publishAppVersion(token, key, versionCode, name, url, notes.trim(), mandatory)
                val appVersion = adminApi.appVersion(token, key)
                _uiState.update {
                    it.copy(
                        admin = it.admin.copy(
                            appVersion = appVersion,
                            versionPublishing = false,
                            versionError = null,
                            versionMessage = appContext.getString(R.string.admin_version_published, name),
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(admin = it.admin.copy(versionPublishing = false, versionError = adminErrorText(e)))
                }
            }
        }
    }

    /** Leaves the admin flow and forgets the key (no persistence). */
    fun adminExit() {
        _uiState.update { it.copy(admin = AdminUiState(), currentScreen = AppScreen.HOME) }
    }

    // ---- 版本更新提醒 (app update) ---------------------------------------------------------

    /**
     * Fetches the newest advertised version and decides what to show.
     *
     * [manual] is the 我的 → 检查更新 tap: it reports 「已是最新版本」 and always re-opens an
     * optional dialog. A background check is silent when there is nothing new.
     */
    fun checkAppUpdate(manual: Boolean = false) {
        if (_uiState.value.update.checking) return
        _uiState.update { it.copy(update = it.update.copy(checking = true, message = null)) }
        viewModelScope.launch {
            try {
                val info = appVersionApi.latest()
                when (AppUpdateEvaluator.evaluate(BuildConfig.VERSION_CODE, info)) {
                    UpdateDecision.NONE -> _uiState.update {
                        it.copy(
                            update = UpdateUiState(
                                message = if (manual) appContext.getString(R.string.update_latest) else null,
                            ),
                        )
                    }

                    UpdateDecision.OPTIONAL -> _uiState.update { state ->
                        val sameVersion = state.update.info?.versionCode == info?.versionCode
                        state.copy(
                            update = state.update.copy(
                                info = info,
                                decision = UpdateDecision.OPTIONAL,
                                dialogVisible = manual ||
                                    appUpdateStore.dismissedVersionCode() != info?.versionCode,
                                checking = false,
                                message = null,
                                download = if (sameVersion) state.update.download else UpdateDownloadState(),
                            ),
                        )
                    }

                    UpdateDecision.MANDATORY -> _uiState.update { state ->
                        val sameVersion = state.update.info?.versionCode == info?.versionCode
                        state.copy(
                            update = state.update.copy(
                                info = info,
                                decision = UpdateDecision.MANDATORY,
                                dialogVisible = true,
                                checking = false,
                                message = null,
                                download = if (sameVersion) state.update.download else UpdateDownloadState(),
                            ),
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        update = state.update.copy(
                            checking = false,
                            message = if (manual) appContext.getString(R.string.update_check_failed) else null,
                        ),
                    )
                }
            }
        }
    }

    fun checkUpdateManually() = checkAppUpdate(manual = true)

    fun clearUpdateMessage() {
        if (_uiState.value.update.message != null) {
            _uiState.update { it.copy(update = it.update.copy(message = null)) }
        }
    }

    /**
     * 「稍后」: remember this version and hide the dialog. A mandatory update cannot be dismissed,
     * and neither can a dialog whose APK is still downloading — that path must go through
     * [cancelUpdateDownload] so the coroutine stops instead of finishing in the background.
     */
    fun dismissUpdate() {
        val update = _uiState.value.update
        if (update.decision == UpdateDecision.MANDATORY) return
        if (update.download.phase == UpdateDownloadPhase.DOWNLOADING) return
        update.info?.let { appUpdateStore.dismiss(it.versionCode) }
        _uiState.update {
            it.copy(
                update = it.update.copy(
                    dialogVisible = false,
                    download = UpdateDownloadState(),
                ),
            )
        }
    }

    /**
     * 「取消下载」: cancels the in-flight download job, deletes the partial file and resets the
     * download state to IDLE so nothing auto-installs afterwards.
     */
    fun cancelUpdateDownload() {
        val update = _uiState.value.update
        if (update.download.phase != UpdateDownloadPhase.DOWNLOADING) return
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        update.info?.let { updateDownloader.discardPartial(it.versionName) }
        _uiState.update { it.copy(update = it.update.copy(download = UpdateDownloadState())) }
    }

    /**
     * Downloads the advertised APK in-app and launches the system installer.
     *
     * A leading `/` download path is resolved against [BuildConfig.API_BASE_URL] and must be https.
     * Android 8+ ("install unknown apps") must be granted first: instead of failing, this jumps to
     * the settings screen and reports the reason on the download state. While a download is in
     * flight a second tap is a no-op and the dialog offers 「取消下载」 instead of 「稍后」; once
     * downloaded, a tap relaunches the installer (kept retryable if the installer cannot start).
     *
     * Only [UpdateDownloadState.error] is used to report failures here — never
     * [UpdateUiState.message], which pops a separate alert on top of this dialog.
     */
    fun openUpdateDownload() {
        val update = _uiState.value.update
        val info = update.info
        val url = UpdateUrl.resolve(info?.downloadUrl.orEmpty(), BuildConfig.API_BASE_URL)
        if (url == null) {
            setUpdateDownloadError(appContext.getString(R.string.update_download_invalid))
            return
        }

        // Already fetched: relaunch the installer instead of downloading a second copy.
        if (update.download.phase == UpdateDownloadPhase.DOWNLOADED) {
            val file = update.download.filePath?.let { File(it) }
            if (file != null && file.exists()) {
                if (!updateDownloader.installApk(file)) {
                    // Keep DOWNLOADED + filePath so a later tap can retry the install.
                    setUpdateDownloadError(appContext.getString(R.string.update_download_failed))
                }
                return
            }
        }

        // A transfer is already running; ignore duplicate taps.
        if (update.download.phase == UpdateDownloadPhase.DOWNLOADING) return

        if (!updateDownloader.canRequestPackageInstalls()) {
            updateDownloader.openInstallPermissionSettings()
            setUpdateDownloadError(appContext.getString(R.string.update_need_install_permission))
            return
        }

        val versionName = info?.versionName.orEmpty()
        updateDownloadJob?.cancel()
        _uiState.update {
            it.copy(
                update = it.update.copy(
                    download = UpdateDownloadState(phase = UpdateDownloadPhase.DOWNLOADING, percent = 0),
                ),
            )
        }
        updateDownloadJob = viewModelScope.launch {
            try {
                var lastPercent: Int? = null
                var first = true
                val file = updateDownloader.download(url, versionName) { downloaded, total ->
                    val percent = UpdateDownloadMath.percent(downloaded, total)
                    // Throttle to integer-percent changes; an unknown length stays indeterminate.
                    if (first || percent != lastPercent) {
                        first = false
                        lastPercent = percent
                        _uiState.update { state ->
                            val current = state.update.download
                            if (current.phase != UpdateDownloadPhase.DOWNLOADING) {
                                state
                            } else {
                                state.copy(
                                    update = state.update.copy(
                                        download = current.copy(
                                            percent = percent ?: current.percent,
                                            downloadedBytes = downloaded,
                                            totalBytes = if (total > 0L) total else current.totalBytes,
                                        ),
                                    ),
                                )
                            }
                        }
                    }
                }
                // The user may have cancelled while the last chunk was streaming: the state is then
                // back to IDLE, and the finished archive must NOT be installed.
                if (_uiState.value.update.download.phase != UpdateDownloadPhase.DOWNLOADING) return@launch
                _uiState.update { state ->
                    state.copy(
                        update = state.update.copy(
                            download = UpdateDownloadState(
                                phase = UpdateDownloadPhase.DOWNLOADED,
                                percent = 100,
                                downloadedBytes = file.length(),
                                totalBytes = state.update.download.totalBytes,
                                filePath = file.absolutePath,
                            ),
                        ),
                    )
                }
                if (!updateDownloader.installApk(file)) {
                    // Keep DOWNLOADED + filePath so a later tap can retry the install.
                    if (_uiState.value.update.download.phase == UpdateDownloadPhase.DOWNLOADED) {
                        setUpdateDownloadError(appContext.getString(R.string.update_download_failed))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_uiState.value.update.download.phase == UpdateDownloadPhase.DOWNLOADING) {
                    _uiState.update { state ->
                        state.copy(
                            update = state.update.copy(
                                download = state.update.download.copy(
                                    phase = UpdateDownloadPhase.FAILED,
                                    error = e.message ?: appContext.getString(R.string.update_download_failed),
                                ),
                            ),
                        )
                    }
                }
            }
        }
    }

    /** Sets (or clears) the download error without touching the dialog-driving [UpdateUiState.message]. */
    private fun setUpdateDownloadError(error: String?) {
        _uiState.update {
            it.copy(update = it.update.copy(download = it.update.download.copy(error = error)))
        }
    }

    companion object {
        const val SOCIAL_MAX_INPUT = 5000
        const val SOCIAL_MESSAGE_PAGE_SIZE = 30

        /** A remark is a short alias; the server truncates longer values anyway. */
        const val SOCIAL_MAX_REMARK_LENGTH = 30

        /** The server's /api/media ceiling; nothing larger may be uploaded. */
        const val MAX_SOCIAL_UPLOAD_BYTES = 5 * 1024 * 1024

        /** A 4-point demo route around Taizhou (WGS84), for trying the route UI without a map. */
        val SAMPLE_ROUTE_POINTS: List<GeoPoint> = listOf(
            GeoPoint(32.4698, 119.9402, CoordType.WGS84),
            GeoPoint(32.4745, 119.9455, CoordType.WGS84),
            GeoPoint(32.4790, 119.9520, CoordType.WGS84),
            GeoPoint(32.4725, 119.9585, CoordType.WGS84),
        )
    }

    /**
     * The saved-state route cap also bounds the live editor, so a restore never truncates a route
     * the user has just built. Extra taps beyond the cap are ignored.
     */
    private fun MainUiState.appendedWaypoint(point: GeoPoint): List<GeoPoint> =
        when (val append = appendRouteWaypoint(routeWaypoints, point)) {
            is RouteAppendResult.Appended -> append.waypoints
            RouteAppendResult.Full -> routeWaypoints
        }

    /**
     * Drops a search-derived place label. Every selection path that does NOT come from the place
     * search must call this, otherwise the hero card would keep showing 「碧桂园·凤凰城」 after the
     * user picked a different point by tapping the map or typing coordinates.
     */
    private fun MainUiState.clearedPlaceLabel(): MainUiState =
        if (selectedPointLabel == null && selectedPointAddress == null) {
            this
        } else {
            copy(selectedPointLabel = null, selectedPointAddress = null)
        }
}
