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
import com.snake.mobilespoofing.account.AuthException
import com.snake.mobilespoofing.account.AuthNetworkException
import com.snake.mobilespoofing.account.AuthRepository
import com.snake.mobilespoofing.ai.AiAssistantController
import com.snake.mobilespoofing.ai.LlmConfig
import com.snake.mobilespoofing.ai.ScenarioDraft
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
import com.snake.mobilespoofing.ui.input.CoordinateParseError
import com.snake.mobilespoofing.ui.input.CoordinateParseResult
import com.snake.mobilespoofing.ui.input.parseCoordinateInput
import com.snake.mobilespoofing.ui.chat.ChatDraftCodec
import com.snake.mobilespoofing.ui.chat.ChatIntent
import com.snake.mobilespoofing.ui.chat.ChatIntentRouter
import com.snake.mobilespoofing.ui.chat.ChatMessageKind
import com.snake.mobilespoofing.ui.chat.ChatPrompts
import com.snake.mobilespoofing.ui.chat.ChatRole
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
    private val savedStateHandle: SavedStateHandle,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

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
            if (ChatIntentRouter.classify(text) == ChatIntent.SCENARIO_REQUEST) {
                val outcome = AiAssistantController(chatLlmClient).generate(text)
                val now = System.currentTimeMillis()
                val draft = outcome.draft
                if (draft != null) {
                    chatRepository.insertMessage(
                        ChatMessageEntity(
                            conversationId = conversationId,
                            role = ChatRole.ASSISTANT,
                            content = ChatDraftCodec.encode(draft),
                            kind = ChatMessageKind.SCENARIO_DRAFT,
                            createdAt = now,
                        ),
                    )
                    outcome.warning?.takeIf { it.isNotBlank() }?.let { warning ->
                        chatRepository.insertMessage(
                            ChatMessageEntity(
                                conversationId = conversationId,
                                role = ChatRole.ASSISTANT,
                                content = warning,
                                kind = ChatMessageKind.TEXT,
                                createdAt = now + 1,
                            ),
                        )
                    }
                } else {
                    chatRepository.insertMessage(
                        ChatMessageEntity(
                            conversationId = conversationId,
                            role = ChatRole.ASSISTANT,
                            content = outcome.error?.takeIf { it.isNotBlank() }
                                ?: appContext.getString(R.string.chat_scenario_failed),
                            kind = ChatMessageKind.TEXT,
                            createdAt = now,
                        ),
                    )
                }
                chatRepository.touchConversation(conversationId, now)
                _uiState.update {
                    it.copy(chat = it.chat.copy(sending = false, error = null, retryText = null))
                }
                return
            }

            val client = chatLlmClient
            val reply = if (client == null) {
                appContext.getString(R.string.chat_no_llm_reply)
            } else {
                val history = chatRepository.observeMessages(conversationId).first()
                ChatPrompts.normalizeReply(
                    client.complete(
                        systemPrompt = ChatPrompts.SYSTEM_PROMPT,
                        userText = ChatPrompts.buildUserMessage(history),
                    ),
                )
            }
            val now = System.currentTimeMillis()
            chatRepository.insertMessage(
                ChatMessageEntity(
                    conversationId = conversationId,
                    role = ChatRole.ASSISTANT,
                    content = reply,
                    kind = ChatMessageKind.TEXT,
                    createdAt = now,
                ),
            )
            chatRepository.touchConversation(conversationId, now)
            _uiState.update { it.copy(chat = it.chat.copy(sending = false, error = null, retryText = null)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.update {
                it.copy(chat = it.chat.copy(sending = false, error = chatErrorMessage(e), retryText = text))
            }
        }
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
            } catch (e: AuthException) {
                if (e.httpStatus == 401) {
                    authRepository.clearSession()
                    _uiState.update {
                        it.copy(account = it.account.copy(user = null, checking = false, error = null))
                    }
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

    fun login(username: String, password: String) {
        if (_uiState.value.account.loading) return
        _uiState.update { it.copy(account = it.account.copy(loading = true, error = null)) }
        viewModelScope.launch {
            try {
                val session = authRepository.login(username.trim(), password)
                _uiState.update {
                    it.copy(
                        account = it.account.copy(
                            user = session.user,
                            loading = false,
                            error = null,
                            notice = null,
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

    fun register(username: String, password: String, nickname: String) {
        if (_uiState.value.account.loading) return
        _uiState.update { it.copy(account = it.account.copy(loading = true, error = null)) }
        viewModelScope.launch {
            try {
                authRepository.register(username.trim(), password, nickname.trim().ifEmpty { null })
                _uiState.update {
                    it.copy(
                        account = it.account.copy(
                            loading = false,
                            error = null,
                            registerSuccessUsername = username.trim(),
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
        authRepository.clearSession()
        _uiState.update {
            it.copy(
                account = it.account.copy(
                    user = null,
                    error = null,
                    notice = null,
                    registerSuccessUsername = null,
                ),
            )
        }
    }

    fun updateProfile(nickname: String, email: String?, bio: String) {
        val token = authRepository.cachedSession()?.token
        if (token == null) {
            _uiState.update {
                it.copy(account = it.account.copy(error = appContext.getString(R.string.account_not_logged_in)))
            }
            return
        }
        _uiState.update { it.copy(account = it.account.copy(loading = true, error = null, notice = null)) }
        viewModelScope.launch {
            try {
                val user = authRepository.updateProfile(token, nickname, email, bio)
                _uiState.update {
                    it.copy(
                        account = it.account.copy(
                            user = user,
                            loading = false,
                            error = null,
                            notice = appContext.getString(R.string.account_profile_saved),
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

    fun changePassword(oldPassword: String, newPassword: String) {
        val token = authRepository.cachedSession()?.token
        if (token == null) {
            _uiState.update {
                it.copy(account = it.account.copy(error = appContext.getString(R.string.account_not_logged_in)))
            }
            return
        }
        _uiState.update { it.copy(account = it.account.copy(loading = true, error = null, notice = null)) }
        viewModelScope.launch {
            try {
                authRepository.changePassword(token, oldPassword, newPassword)
                _uiState.update {
                    it.copy(
                        account = it.account.copy(
                            loading = false,
                            error = null,
                            notice = appContext.getString(R.string.account_change_password_success),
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

    fun clearAccountError() {
        if (_uiState.value.account.error != null) {
            _uiState.update { it.copy(account = it.account.copy(error = null)) }
        }
    }

    fun clearAccountNotice() {
        if (_uiState.value.account.notice != null) {
            _uiState.update { it.copy(account = it.account.copy(notice = null)) }
        }
    }

    fun clearRegisterSuccess() {
        if (_uiState.value.account.registerSuccessUsername != null) {
            _uiState.update { it.copy(account = it.account.copy(registerSuccessUsername = null)) }
        }
    }

    private fun accountErrorMessage(error: Throwable): String = when (error) {
        is AuthNetworkException -> appContext.getString(
            R.string.account_error_network,
            error.message?.takeIf { it.isNotBlank() } ?: appContext.getString(R.string.account_error_generic),
        )
        is AuthException -> when (error.code) {
            "USERNAME_TAKEN" -> appContext.getString(R.string.account_error_username_taken)
            "UNAUTHORIZED", "INVALID_CREDENTIALS", "INVALID_TOKEN" ->
                error.message?.takeIf { it.isNotBlank() }
                    ?: appContext.getString(R.string.account_error_unauthorized)
            else -> error.message?.takeIf { it.isNotBlank() }
                ?: appContext.getString(R.string.account_error_generic)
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
