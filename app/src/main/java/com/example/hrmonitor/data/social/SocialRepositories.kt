package com.example.hrmonitor.data.social

import com.example.hrmonitor.data.model.ChatMessage
import com.example.hrmonitor.data.model.FriendRow
import com.example.hrmonitor.data.model.MessageInsert
import com.example.hrmonitor.data.model.SearchUser
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.decodeRecord
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class SocialRepository(private val supabase: SupabaseClient) {

    suspend fun search(query: String): List<SearchUser> =
        supabase.postgrest.rpc("search_users", buildJsonObject { put("p_query", query) })
            .decodeList<SearchUser>()

    suspend fun friendships(): List<FriendRow> =
        supabase.postgrest.rpc("my_friendships").decodeList<FriendRow>()

    suspend fun sendRequest(targetId: String) {
        supabase.postgrest.rpc("send_friend_request", buildJsonObject { put("p_target", targetId) })
    }

    suspend fun respond(friendshipId: Long, accept: Boolean) {
        supabase.postgrest.rpc(
            "respond_friend_request",
            buildJsonObject { put("p_id", friendshipId); put("p_accept", accept) }
        )
    }

    suspend fun remove(friendshipId: Long) {
        supabase.postgrest.rpc("remove_friendship", buildJsonObject { put("p_id", friendshipId) })
    }
}

class ChatRepository(private val supabase: SupabaseClient) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var channel: RealtimeChannel? = null
    private var job: Job? = null

    private val _incoming = MutableSharedFlow<ChatMessage>(extraBufferCapacity = 64)
    val incoming: SharedFlow<ChatMessage> = _incoming.asSharedFlow()

    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val changes: SharedFlow<Unit> = _changes.asSharedFlow()

    @Volatile var realtimeOk: Boolean = false
        private set

    suspend fun start() {
        lock.withLock {
            if (channel != null) return@withLock
            val uid = supabase.auth.currentUserOrNull()?.id ?: return@withLock
            val ch = supabase.channel("messages-$uid")
            // postgresChangeFlow harus dibuat SEBELUM subscribe()
            val inserts = ch.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
                table = "messages"
            }
            val collector = scope.launch {
                inserts.collect { action ->
                    runCatching { action.decodeRecord<ChatMessage>() }.onSuccess { msg ->
                        _incoming.emit(msg)
                        _changes.emit(Unit)
                    }
                }
            }
            try {
                ch.subscribe()
                job = collector
                channel = ch
                realtimeOk = true
            } catch (e: Exception) {
                realtimeOk = false
                collector.cancel()
                runCatching { supabase.realtime.removeChannel(ch) }
            }
        }
    }

    suspend fun stop() {
        lock.withLock {
            job?.cancel(); job = null
            channel?.let { ch ->
                runCatching { ch.unsubscribe() }
                runCatching { supabase.realtime.removeChannel(ch) }
            }
            channel = null
            realtimeOk = false
        }
    }

    suspend fun conversation(otherId: String, limit: Int = 200): List<ChatMessage> =
        supabase.postgrest.rpc(
            "get_conversation",
            buildJsonObject { put("p_other", otherId); put("p_limit", limit) }
        ).decodeList<ChatMessage>()

    suspend fun send(myId: String, otherId: String, body: String): ChatMessage =
        supabase.from("messages")
            .insert(MessageInsert(myId, otherId, body.trim())) { select() }
            .decodeSingle<ChatMessage>()

    suspend fun markRead(otherId: String) {
        supabase.postgrest.rpc("mark_conversation_read", buildJsonObject { put("p_other", otherId) })
        _changes.tryEmit(Unit)
    }
}
