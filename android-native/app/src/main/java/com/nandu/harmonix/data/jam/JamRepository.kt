package com.nandu.harmonix.data.jam

import android.util.Log
import com.nandu.harmonix.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import javax.inject.Inject
import javax.inject.Singleton

sealed interface JamSessionState {
    data object Disconnected : JamSessionState
    data class Connecting(val roomCode: String? = null) : JamSessionState
    data class Active(
        val roomCode: String,
        val userId: String,
        val displayName: String,
        val isHost: Boolean,
        val roomMode: String,
        val participants: List<ParticipantPayload>,
        val currentTrack: TrackInfoPayload? = null,
        val isPlaying: Boolean = false,
        val positionMs: Long = 0L,
        val hostId: String = "",
        val coHostId: String = "",
        val roomName: String = "",
        val queue: List<TrackInfoPayload> = emptyList(),
    ) : JamSessionState {
        val isMainHost: Boolean get() = userId.isNotEmpty() && userId == hostId
    }
    data class Error(val message: String) : JamSessionState
}

sealed interface RemotePlaybackEvent {
    val fromUserId: String?
    data class Play(val positionMs: Long, val serverTimeMs: Long, override val fromUserId: String? = null) : RemotePlaybackEvent
    data class Pause(val positionMs: Long, override val fromUserId: String? = null) : RemotePlaybackEvent
    data class Seek(val positionMs: Long, override val fromUserId: String? = null) : RemotePlaybackEvent
    data class ChangeTrack(val track: TrackInfoPayload, val isPlaying: Boolean, val positionMs: Long, override val fromUserId: String? = null) : RemotePlaybackEvent
    data class FullSync(val playback: PlaybackStatePayload) : RemotePlaybackEvent {
        override val fromUserId: String? = null
    }
}

@Singleton
class JamRepository @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val settingsRepository: SettingsRepository,
) {
    companion object {
        private const val TAG = "HarmonixJam"
        const val DEFAULT_JAM_SERVER_WS = "wss://jam.clashgram.org/ws"
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val _sessionState = MutableStateFlow<JamSessionState>(JamSessionState.Disconnected)
    val sessionState: StateFlow<JamSessionState> = _sessionState.asStateFlow()

    private val _chatMessages = MutableSharedFlow<ChatMessagePayload>(extraBufferCapacity = 64)
    val chatMessages: SharedFlow<ChatMessagePayload> = _chatMessages.asSharedFlow()

    private val _remotePlaybackEvents = MutableSharedFlow<RemotePlaybackEvent>(extraBufferCapacity = 16)
    val remotePlaybackEvents: SharedFlow<RemotePlaybackEvent> = _remotePlaybackEvents.asSharedFlow()

    private var activeWebSocket: WebSocket? = null
    private var pingJob: Job? = null
    private var pendingJoinRequest: JamEnvelope? = null

    fun createRoom(displayName: String, roomMode: String = JamProtocolConstants.MODE_COLLABORATIVE) {
        val name = displayName.trim().ifEmpty { "Listener" }
        _sessionState.value = JamSessionState.Connecting()
        val request = CreateRoomRequest(name = name, roomMode = roomMode)
        pendingJoinRequest = JamEnvelope(
            type = JamProtocolConstants.MSG_CREATE_ROOM,
            payload = json.encodeToJsonElement(request),
        )
        connect()
    }

    fun joinRoom(roomCode: String, displayName: String) {
        val code = parseJamCode(roomCode)
        if (code.isEmpty()) {
            _sessionState.value = JamSessionState.Error("Invalid room code")
            return
        }
        val name = displayName.trim().ifEmpty { "Listener" }
        _sessionState.value = JamSessionState.Connecting(roomCode = code)
        val request = JoinRoomRequest(roomCode = code, name = name)
        pendingJoinRequest = JamEnvelope(
            type = JamProtocolConstants.MSG_JOIN_ROOM,
            payload = json.encodeToJsonElement(request),
        )
        connect()
    }

    fun leaveRoom() {
        val ws = activeWebSocket
        if (ws != null) {
            val leaveMsg = json.encodeToString(JamEnvelope(JamProtocolConstants.MSG_LEAVE_ROOM))
            ws.send(leaveMsg)
            ws.close(1000, "User left")
        }
        cleanup()
        _sessionState.value = JamSessionState.Disconnected
    }

    fun sendChat(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val ws = activeWebSocket ?: return
        val req = SendChatRequest(text = trimmed)
        val envelope = JamEnvelope(
            type = JamProtocolConstants.MSG_SEND_CHAT,
            payload = json.encodeToJsonElement(req),
        )
        ws.send(json.encodeToString(envelope))
    }

    fun broadcastPlaybackAction(
        action: String,
        track: TrackInfoPayload? = null,
        positionMs: Long = 0L,
        isPlaying: Boolean = false,
        clientTimeMs: Long = System.currentTimeMillis(),
    ) {
        val ws = activeWebSocket ?: return
        val payload = PlaybackActionPayload(
            action = action,
            track = track,
            positionMs = positionMs,
            clientTimeMs = clientTimeMs,
            isPlaying = isPlaying,
        )
        val envelope = JamEnvelope(
            type = JamProtocolConstants.MSG_PLAYBACK_ACTION,
            payload = json.encodeToJsonElement(payload),
        )
        ws.send(json.encodeToString(envelope))
    }

    fun broadcastQueue(queue: List<TrackInfoPayload>) {
        val ws = activeWebSocket ?: return
        val payload = QueueUpdateRequest(queue = queue)
        val envelope = JamEnvelope(
            type = JamProtocolConstants.MSG_QUEUE_UPDATE,
            payload = json.encodeToJsonElement(payload),
        )
        ws.send(json.encodeToString(envelope))
    }

    private fun connect() {
        cleanup()
        scope.launch {
            val serverUrl = resolveJamServerUrl()
            Log.d(TAG, "Connecting to Jam server: $serverUrl")
            val request = Request.Builder()
                .url(serverUrl)
                .build()

            activeWebSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    Log.d(TAG, "WebSocket connected to $serverUrl")
                    startHeartbeat(webSocket)
                    pendingJoinRequest?.let { joinReq ->
                        webSocket.send(json.encodeToString(joinReq))
                        pendingJoinRequest = null
                    }
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleIncomingMessage(text)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    Log.e(TAG, "WebSocket error on $serverUrl: ${t.message}", t)
                    if (serverUrl != DEFAULT_JAM_SERVER_WS) {
                        Log.i(TAG, "Retrying with fallback Jam server: $DEFAULT_JAM_SERVER_WS")
                        connectToUrl(DEFAULT_JAM_SERVER_WS)
                        return
                    }
                    cleanup()
                    _sessionState.value = JamSessionState.Error("Connection lost: ${t.message ?: "Unknown error"}")
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    Log.d(TAG, "WebSocket closed ($code): $reason")
                    cleanup()
                    if (_sessionState.value is JamSessionState.Active) {
                        _sessionState.value = JamSessionState.Disconnected
                    }
                }
            })
        }
    }

    private fun connectToUrl(url: String) {
        val request = Request.Builder().url(url).build()
        activeWebSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "Fallback WebSocket connected to $url")
                startHeartbeat(webSocket)
                pendingJoinRequest?.let { joinReq ->
                    webSocket.send(json.encodeToString(joinReq))
                    pendingJoinRequest = null
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleIncomingMessage(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                cleanup()
                _sessionState.value = JamSessionState.Error("Connection lost: ${t.message ?: "Unknown error"}")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                cleanup()
                if (_sessionState.value is JamSessionState.Active) {
                    _sessionState.value = JamSessionState.Disconnected
                }
            }
        })
    }

    private suspend fun resolveJamServerUrl(): String {
        val syncUrl = runCatching { settingsRepository.settings.first().syncBaseUrl }.getOrNull()?.trim()
        if (!syncUrl.isNullOrBlank()) {
            val base = syncUrl.trimEnd('/')
            val wsBase = if (base.startsWith("https://")) base.replaceFirst("https://", "wss://")
            else if (base.startsWith("http://")) base.replaceFirst("http://", "ws://")
            else if (base.startsWith("wss://") || base.startsWith("ws://")) base
            else "wss://$base"
            return if (wsBase.endsWith("/ws")) wsBase else "$wsBase/ws"
        }
        return DEFAULT_JAM_SERVER_WS
    }

    private fun handleIncomingMessage(text: String) {
        try {
            val envelope = json.decodeFromString<JamEnvelope>(text)
            val payload = envelope.payload ?: return

            when (envelope.type) {
                JamProtocolConstants.MSG_ROOM_CREATED -> {
                    val p = json.decodeFromJsonElement<RoomCreatedPayload>(payload)
                    _sessionState.value = JamSessionState.Active(
                        roomCode = p.roomCode,
                        userId = p.userId,
                        displayName = p.name,
                        isHost = p.isHost,
                        roomMode = p.roomMode,
                        participants = listOf(
                            ParticipantPayload(userId = p.userId, name = p.name, isHost = true),
                        ),
                        hostId = p.userId,
                    )
                }

                JamProtocolConstants.MSG_SYNC_STATE -> {
                    val p = json.decodeFromJsonElement<SyncStatePayload>(payload)
                    _sessionState.value = JamSessionState.Active(
                        roomCode = p.roomCode,
                        userId = p.userId,
                        displayName = p.name,
                        isHost = p.isHost,
                        roomMode = p.roomMode,
                        participants = p.participants,
                        currentTrack = p.playback.currentTrack,
                        isPlaying = p.playback.isPlaying,
                        positionMs = p.playback.positionMs,
                        hostId = p.hostId,
                        coHostId = p.coHostId,
                        roomName = p.roomName,
                        queue = p.playback.queue,
                    )
                    _remotePlaybackEvents.tryEmit(RemotePlaybackEvent.FullSync(p.playback))
                }

                JamProtocolConstants.MSG_SYNC_PLAYBACK -> {
                    val p = json.decodeFromJsonElement<PlaybackActionPayload>(payload)
                    updateCurrentPlayback(p)
                    when (p.action) {
                        JamProtocolConstants.ACTION_PLAY -> {
                            _remotePlaybackEvents.tryEmit(RemotePlaybackEvent.Play(p.positionMs, p.serverTimeMs, p.fromUserId))
                        }
                        JamProtocolConstants.ACTION_PAUSE -> {
                            _remotePlaybackEvents.tryEmit(RemotePlaybackEvent.Pause(p.positionMs, p.fromUserId))
                        }
                        JamProtocolConstants.ACTION_SEEK -> {
                            _remotePlaybackEvents.tryEmit(RemotePlaybackEvent.Seek(p.positionMs, p.fromUserId))
                        }
                        JamProtocolConstants.ACTION_CHANGE_TRACK -> {
                            p.track?.let { t ->
                                _remotePlaybackEvents.tryEmit(RemotePlaybackEvent.ChangeTrack(t, p.isPlaying, p.positionMs, p.fromUserId))
                            }
                        }
                    }
                }

                JamProtocolConstants.MSG_CHAT_MESSAGE -> {
                    val msg = json.decodeFromJsonElement<ChatMessagePayload>(payload)
                    _chatMessages.tryEmit(msg)
                }

                JamProtocolConstants.MSG_USER_JOINED -> {
                    val p = json.decodeFromJsonElement<ParticipantPayload>(payload)
                    val curr = _sessionState.value as? JamSessionState.Active ?: return
                    val updated = (curr.participants.filter { it.userId != p.userId } + p)
                    _sessionState.value = curr.copy(participants = updated)
                }

                JamProtocolConstants.MSG_USER_LEFT -> {
                    val p = json.decodeFromJsonElement<UserLeftPayload>(payload)
                    val curr = _sessionState.value as? JamSessionState.Active ?: return
                    val updated = curr.participants.filter { it.userId != p.userId }
                    _sessionState.value = curr.copy(participants = updated)
                }

                JamProtocolConstants.MSG_QUEUE_UPDATED -> {
                    val p = json.decodeFromJsonElement<QueueUpdatedPayload>(payload)
                    val curr = _sessionState.value as? JamSessionState.Active ?: return
                    _sessionState.value = curr.copy(queue = p.queue)
                }

                JamProtocolConstants.MSG_ERROR -> {
                    val p = json.decodeFromJsonElement<ErrorPayload>(payload)
                    Log.w(TAG, "Server error: ${p.message} (${p.code})")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error handling message", e)
        }
    }

    private fun updateCurrentPlayback(p: PlaybackActionPayload) {
        val curr = _sessionState.value as? JamSessionState.Active ?: return
        val newTrack = p.track ?: curr.currentTrack
        _sessionState.value = curr.copy(
            currentTrack = newTrack,
            isPlaying = if (p.action == JamProtocolConstants.ACTION_PAUSE) false else p.isPlaying,
            positionMs = p.positionMs,
        )
    }

    private fun startHeartbeat(webSocket: WebSocket) {
        pingJob?.cancel()
        pingJob = scope.launch {
            while (isActive) {
                delay(25000)
                try {
                    val ping = json.encodeToString(JamEnvelope(JamProtocolConstants.MSG_PING))
                    webSocket.send(ping)
                } catch (e: Exception) {
                    break
                }
            }
        }
    }

    private fun cleanup() {
        pingJob?.cancel()
        pingJob = null
        activeWebSocket = null
    }
}
