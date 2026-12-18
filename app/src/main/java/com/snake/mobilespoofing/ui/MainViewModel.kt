package com.snake.mobilespoofing.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.account.AuthApiException
import com.snake.mobilespoofing.account.AuthRepository
import com.snake.mobilespoofing.account.isUnauthorized
import com.snake.mobilespoofing.admin.AdminApi
import com.snake.mobilespoofing.admin.AdminApiException
import com.snake.mobilespoofing.admin.isBadKey
import com.snake.mobilespoofing.ai.AiAssistantController
import com.snake.mobilespoofing.ai.LlmConfig
import com.snake.mobilespoofing.ai.ScenarioDraft
import com.snake.mobilespoofing.ai.action.AiActionCatalog
import com.snake.mobilespoofing.ai.action.AiActionContext
import com.snake.mobilespoofing.ai.action.AiActionParser
import com.snake.mobilespoofing.ai.action.AiPlan
import com.snake.mobilespoofing.ai.action.AppAiAction
import com.snake.mobilespoofing.ai.action.LocalAiCommandParser
import com.snake.mobilespoofing.core.data.ChatConversationEntity
import com.snake.mobilespoofing.core.data.ChatMessageEntity
import com.snake.mobilespoofing.core.data.ChatRepository
import com.snake.mobilespoofing.core.data.FavoriteRepository
import com.snake.mobilespoofing.core.data.RunRecordEntity
import com.snake.mobilespoofing.core.data.RunRecordRepository
import com.snake.mobilespoofing.core.data.ScenarioCodec
import com.snake.mobilespoofing.core.data.ScenarioEntity
import com.snake.mobilespoofing.core.data.ScenarioRepository
import com.snake.mobilespoofing.core.geo.CoordinateTransformer
import com.snake.mobilespoofing.core.geo.EndBehavior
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
import com.snake.mobilespoofing.ui.admin.AdminUiState
import com.snake.mobilespoofing.ui.input.CoordinateParseError
import com.snake.mobilespoofing.ui.input.CoordinateParseResult
import com.snake.mobilespoofing.ui.input.parseCoordinateInput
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
import com.snake.mobilespoofing.ui.scenario.SCENARIO_NAME_MAX_LENGTH
import com.snake.mobilespoofing.ui.scenario.SCENARIO_SOURCE_AI
import com.snake.mobilespoofing.ui.scenario.SCENARIO_SOURCE_MANUAL
import com.snake.mobilespoofing.ui.scenario.ScenarioDraftError
import com.snake.mobilespoofing.ui.scenario.ScenarioEditorValues
import com.snake.mobilespoofing.ui.scenario.ScenarioNameError
import com.snake.mobilespoofing.ui.scenario.currentScenarioPoints
import com.snake.mobilespoofing.ui.scenario.scenarioDraftError
import com.snake.mobilespoofing.ui.scenario.scenarioEditorValues
import com.snake.mobilespoofing.ui.scenario.scenarioNameError
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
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
    private val savedStateHandle: SavedStateHandle,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    /** Executes a validated [AppAiAction] against this ViewModel's own operations. */
    private val aiActionExecutor = AiActionExecutor(this)

    /** The startup fix is requested at most once per ViewModel, never on every resume. */
    private var defaultLocationRequested = false

    /** Scenario most recently applied or saved, used as the run record label. */
    private var currentScenarioName: String? = null

    private val runRecordTracker = RunRecordTracker(
        nowWall = { System.currentTimeMillis() },
        nowElapsed = { SystemClock.elapsedRealtime() },
    )

    init {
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
    }

    /**
     * Map taps arrive in GCJ02 — that is AMap's datum — and are converted immediately, so every
     * position held in state is WGS84.
     */
    fun onMapPointSelected(latitude: Double, longitude: Double) {
        val wgs84 = CoordinateTransformer.toWgs84(GeoPoint(latitude, longitude, CoordType.GCJ02))
        updateEditorState { state ->
            when (state.mode) {
                SimulationMode.STATIC -> state.copy(selectedPoint = wgs84, message = null)
                SimulationMode.ROUTE -> state.copy(
                    routeWaypoints = state.appendedWaypoint(wgs84),
                    message = null,
                )
            }
        }
    }

    fun onModeChanged(mode: SimulationMode) {
        updateEditorState { it.copy(mode = mode, message = null) }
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
                SimulationMode.STATIC -> state.copy(selectedPoint = point, message = null)
                SimulationMode.ROUTE -> when (val append = appendRouteWaypoint(state.routeWaypoints, point)) {
                    is RouteAppendResult.Appended -> state.copy(
                        routeWaypoints = append.waypoints,
                        message = null,
                    )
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

    fun onTravelSpeedChanged(speed: TravelSpeeds) {
        updateEditorState { it.copy(travelSpeed = speed) }
    }

    fun onEndBehaviorChanged(behavior: EndBehavior) {
        updateEditorState { it.copy(endBehavior = behavior) }
    }

    fun onUndoLastWaypoint() {
        updateEditorState { state ->
            if (state.routeWaypoints.isEmpty()) state
            else state.copy(routeWaypoints = state.routeWaypoints.dropLast(1))
        }
    }

    fun onClearRoute() {
        updateEditorState { it.copy(routeWaypoints = emptyList(), message = null) }
    }

    fun saveFavorite(name: String, onSaved: () -> Unit) {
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
                favoriteRepository.save(name, target)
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
                SimulationMode.STATIC -> state.copy(selectedPoint = wgs84, message = null)
                // In route mode a favorite is a waypoint, not a replacement for the whole route.
                SimulationMode.ROUTE -> state.copy(
                    routeWaypoints = state.appendedWaypoint(wgs84),
                    message = null,
                )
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
                message = appContext.getString(
                    R.string.msg_scenario_applied,
                    label.ifEmpty { appContext.getString(R.string.run_record_manual_scenario) },
                ),
            )
        }
    }

    private fun showScenarioInvalid() {
        _uiState.update { it.copy(message = appContext.getString(R.string.msg_scenario_invalid)) }
    }

    /** Saves the current editor state (mode + WGS84 points) as a new manual scenario. */
    fun saveCurrentAsScenario(name: String, note: String = "") {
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

    /** Created once per ViewModel from BuildConfig; null is the supported "no LLM key" mode. */
    private val chatLlmClient = LlmConfig.fromBuildConfig().createClient()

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

    /**
     * Sends one chat message: ensures a conversation exists (title = first <=20 chars), inserts the
     * USER row, then answers via the scenario generator (SCENARIO_REQUEST) or the general chat
     * prompt. The answer is inserted as an ASSISTANT row; a failure sets `chat.error` (the user
     * message stays) so the UI can offer [retryChat].
     */
    fun sendChat(text: String) {
        val value = text.trim().take(ChatPrompts.MAX_INPUT_LENGTH)
        val chat = _uiState.value.chat
        if (value.isEmpty() || chat.sending) return
        _uiState.update {
            it.copy(chat = it.chat.copy(input = "", sending = true, error = null, retryText = null))
        }
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                var conversationId = _uiState.value.chat.activeConversationId
                if (conversationId == null) {
                    conversationId = chatRepository.insertConversation(
                        ChatConversationEntity(
                            title = ChatPrompts.conversationTitle(value),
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
                    ),
                )
                chatRepository.touchConversation(conversationId, now)
                replyToChat(conversationId, value)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(chat = it.chat.copy(sending = false, error = chatErrorMessage(e), retryText = value))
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
        _uiState.update { it.copy(chat = it.chat.copy(input = "")) }
    }

    fun selectChatConversation(conversationId: Long) {
        if (_uiState.value.chat.sending) return
        activateChatConversation(conversationId)
    }

    fun deleteChatConversation(conversationId: Long) {
        viewModelScope.launch {
            try {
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

    private fun activateChatConversation(conversationId: Long?) {
        chatMessagesJob?.cancel()
        chatMessagesJob = null
        _uiState.update {
            it.copy(
                chat = it.chat.copy(
                    activeConversationId = conversationId,
                    messages = emptyList(),
                    error = null,
                    retryText = null,
                    pendingActions = emptyList(),
                ),
            )
        }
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
            val raw = client.complete(AiActionContext.systemPrompt(aiStateSummary()), userText)
            val plan = AiActionParser.parsePlan(raw)
            if (plan != null) {
                deliverAiPlan(conversationId, plan)
                return
            }

            // Not an action-plan JSON reply: fall back to the pre-existing plain chat prompt.
            val reply = ChatPrompts.normalizeReply(
                client.complete(
                    systemPrompt = ChatPrompts.SYSTEM_PROMPT,
                    userText = userText,
                ),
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
     */
    fun register(nickname: String, password: String) {
        if (_uiState.value.account.loading) return
        _uiState.update { it.copy(account = it.account.copy(loading = true, error = null)) }
        viewModelScope.launch {
            try {
                val session = authRepository.register(nickname.trim(), password)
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
        _uiState.update {
            it.copy(
                account = it.account.copy(user = null, error = null, checking = false),
                social = com.snake.mobilespoofing.ui.social.SocialUiState(),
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
            updateEditorState { it.copy(selectedPoint = point, message = null) }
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
            )
        }
    }

    fun aiSetRoute(points: List<GeoPoint>, speed: TravelSpeeds?, endBehavior: EndBehavior?) {
        updateEditorState { state ->
            state.copy(
                mode = SimulationMode.ROUTE,
                routeWaypoints = points,
                travelSpeed = speed ?: state.travelSpeed,
                endBehavior = endBehavior ?: state.endBehavior,
                message = null,
            )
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
            )
        }
        return true
    }

    suspend fun aiUseCurrentLocation(): Boolean {
        val point = currentLocationSource.current() ?: return false
        updateEditorState {
            it.copy(mode = SimulationMode.STATIC, selectedPoint = point, message = null)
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
                    activeConversationName = conversation.name,
                    activeConversationType = conversation.type,
                    messages = emptyList(),
                    messagesLoading = true,
                    messagesError = null,
                    input = "",
                    sending = false,
                ),
            )
        }
        viewModelScope.launch { loadInitialSocialMessages(conversation.id) }
        navigateTo(AppScreen.CHAT_ROOM)
    }

    private suspend fun loadInitialSocialMessages(conversationId: Long) {
        val token = authRepository.cachedToken() ?: return
        try {
            val messages = socialApi.listMessages(token, conversationId, after = 0, limit = 200)
            _uiState.update { state ->
                if (state.social.activeConversationId != conversationId) state
                else state.copy(
                    social = state.social.copy(
                        messages = messages,
                        messagesLoading = false,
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
                    messagesError = null,
                    input = "",
                    sending = false,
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
        _uiState.update { it.copy(social = it.social.copy(input = text.take(SOCIAL_MAX_INPUT))) }
    }

    /** Clears a failed room load and retries the initial 200-message fetch. */
    fun retrySocialMessages() {
        val conversationId = _uiState.value.social.activeConversationId ?: return
        _uiState.update { it.copy(social = it.social.copy(messagesLoading = true, messagesError = null)) }
        viewModelScope.launch { loadInitialSocialMessages(conversationId) }
    }

    fun sendSocialMessage() {
        val social = _uiState.value.social
        val conversationId = social.activeConversationId ?: return
        val text = social.input.trim()
        if (text.isEmpty() || social.sending) return
        val token = authRepository.cachedToken() ?: return
        _uiState.update { it.copy(social = it.social.copy(sending = true, messagesError = null)) }
        viewModelScope.launch {
            try {
                val id = socialApi.sendMessage(token, conversationId, text)
                val user = _uiState.value.account.user
                val message = com.snake.mobilespoofing.social.MessageDto(
                    id = id,
                    senderId = user?.id ?: 0L,
                    senderNickname = user?.nickname.orEmpty(),
                    kind = "text",
                    content = text,
                    createdAt = System.currentTimeMillis(),
                )
                _uiState.update { state ->
                    if (state.social.activeConversationId != conversationId) state
                    else state.copy(
                        social = state.social.copy(
                            messages = state.social.messages + message,
                            input = "",
                            sending = false,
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
                    it.copy(social = it.social.copy(sending = false, messagesError = socialErrorText(e)))
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(social = it.social.copy(sending = false, messagesError = socialErrorText(e)))
                }
            }
        }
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
        _uiState.update { it.copy(social = it.social.copy(userQuery = text.take(50))) }
    }

    fun searchSocialUsers() {
        val query = _uiState.value.social.userQuery.trim()
        if (query.isEmpty()) return
        val token = authRepository.cachedToken() ?: return
        if (_uiState.value.social.searching) return
        _uiState.update { it.copy(social = it.social.copy(searching = true, searchError = null)) }
        viewModelScope.launch {
            try {
                val users = socialApi.searchUsers(token, query)
                _uiState.update {
                    it.copy(social = it.social.copy(userResults = users, searching = false, searchError = null))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocialApiException) {
                if (e.isUnauthorized) {
                    onSocialUnauthorized()
                    return@launch
                }
                _uiState.update {
                    it.copy(social = it.social.copy(searching = false, searchError = socialErrorText(e)))
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(social = it.social.copy(searching = false, searchError = socialErrorText(e)))
                }
            }
        }
    }

    fun sendSocialFriendRequest(nickname: String) {
        val token = authRepository.cachedToken() ?: return
        viewModelScope.launch {
            try {
                socialApi.sendFriendRequest(token, nickname)
                _uiState.update {
                    it.copy(
                        social = it.social.copy(
                            actionMessage = appContext.getString(R.string.social_friend_request_sent, nickname),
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
                openSocialConversation(
                    com.snake.mobilespoofing.social.ConversationDto(id = id, type = "dm", name = nickname),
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
                _uiState.update {
                    it.copy(
                        social = it.social.copy(
                            actionMessage = appContext.getString(R.string.social_member_added, nickname),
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

    private suspend fun openChatWithNickname(nickname: String): Boolean {
        val token = authRepository.cachedToken() ?: return false
        return try {
            val id = socialApi.createDm(token, nickname)
            _uiState.update { it.copy(currentTab = AppTab.CHAT, currentScreen = AppScreen.HOME) }
            openSocialConversation(
                com.snake.mobilespoofing.social.ConversationDto(id = id, type = "dm", name = nickname),
            )
            navigateTo(AppScreen.CHAT_ROOM)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: SocialApiException) {
            if (e.isUnauthorized) onSocialUnauthorized()
            false
        } catch (e: Exception) {
            false
        }
    }

    suspend fun aiOpenChat(nickname: String): Boolean = openChatWithNickname(nickname)

    suspend fun aiSendChatMessage(nickname: String, text: String): Boolean {
        val token = authRepository.cachedToken() ?: return false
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
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: SocialApiException) {
            if (e.isUnauthorized) onSocialUnauthorized()
            false
        } catch (e: Exception) {
            false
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
        _uiState.update { it.copy(admin = it.admin.copy(authenticating = true, authError = null)) }
        viewModelScope.launch {
            try {
                val stats = adminApi.stats(key)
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
        _uiState.update { it.copy(admin = it.admin.copy(loading = true, error = null)) }
        viewModelScope.launch {
            try {
                val stats = adminApi.stats(key)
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
        _uiState.update { it.copy(admin = it.admin.copy(busyUserId = userId, actionError = null)) }
        viewModelScope.launch {
            try {
                if (block) adminApi.blockUser(admin.key.trim(), userId) else adminApi.unblockUser(admin.key.trim(), userId)
                val stats = adminApi.stats(admin.key.trim())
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

    /** Leaves the admin flow and forgets the key (no persistence). */
    fun adminExit() {
        _uiState.update { it.copy(admin = AdminUiState(), currentScreen = AppScreen.HOME) }
    }

    companion object {
        const val SOCIAL_MAX_INPUT = 5000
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
}
