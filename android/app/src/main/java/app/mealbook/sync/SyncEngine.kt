package app.mealbook.sync

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import app.mealbook.core.api.ErrorCodes
import app.mealbook.core.api.MyMess
import app.mealbook.core.api.SyncPage
import app.mealbook.core.api.SyncTables
import app.mealbook.data.MealDb
import app.mealbook.data.longValue
import app.mealbook.data.query
import app.mealbook.data.str
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Something the person should hear about, shown as a snackbar. */
sealed interface SyncNotice {
    /** The server refused a change made on this phone; the phone's copy is put back. */
    data class Refused(val messId: String, val type: String, val error: String) : SyncNotice

    /** I'm no longer a member of this mess (removed, or I left on another phone). */
    data class LeftMess(val messName: String) : SyncNotice
}

enum class SyncResult { DONE, OFFLINE, FAILED, SIGNED_OUT, GONE }

/**
 * Sends the outbox and pulls other phones' changes (ARCHITECTURE section 8).
 *
 * - **Send:** a change goes up 0.3 s after it is made (changes made together go as one batch),
 *   in order, at most 200 ops a request. The server answers each op: ok, or refused with a
 *   reason. Either way it leaves the outbox. After a refusal the phone downloads the mess again
 *   (a full re-sync), so its copy matches the server.
 * - **Pull:** while the app is open, a long poll: `GET /sync?since=N&wait=20` returns at once
 *   when something is new, or waits up to 20 s for a change. So other phones' changes arrive in
 *   about a second, without push notifications.
 * - **Offline:** nothing is lost. The outbox waits, the pull retries (1 s, 2 s, 4 s… up to 30 s),
 *   and a JobScheduler job sends the outbox when the network comes back, even with the app closed.
 */
class SyncEngine(
    private val db: MealDb,
    private val api: Api,
    private val session: Session,
    private val currentMess: () -> String?,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Asks JobScheduler to run [syncInBackground] once there is a network. */
    private val scheduleBackground: () -> Unit = {},
    private val waitSeconds: Int = 20,
    private val sendDelayMs: Long = 300,
    /** Where database and network work runs. */
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    data class Status(
        /** False after the last try got no answer from the server. */
        val reachable: Boolean = true,
        /** The last time a pull finished. */
        val lastSyncAt: Long? = null,
    )

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()

    private val _notices = MutableSharedFlow<SyncNotice>(extraBufferCapacity = 16)
    val notices: SharedFlow<SyncNotice> = _notices.asSharedFlow()

    /** Server time minus phone time, from the last sync: the phone's clock may be off. */
    @Volatile var serverOffsetMs: Long = 0
        private set

    /** The time by the server's clock, for cutoffs and locks. */
    fun now(): Long = clock() + serverOffsetMs

    private val sendLock = Mutex()
    private val kicks = Channel<Unit>(Channel.CONFLATED)
    private var live: Job? = null
    private var liveFor: String? = null
    @Volatile private var lastPullEmpty = false
    @Volatile private var foreground = false

    init {
        scope.launch {
            for (k in kicks) {
                delay(sendDelayMs)
                sendAll()
            }
        }
    }

    /** A change was made on this phone: send it soon. */
    fun kick() {
        kicks.trySend(Unit)
    }

    /** The app came to the front (true) or went to the back (false). */
    fun setForeground(on: Boolean) {
        foreground = on
        restartLive()
        if (!on && Outbox(db).count() > 0) scheduleBackground()
    }

    /**
     * Starts, stops or moves the live pull after the app came to the front, the current mess or
     * the session changed. [now] = true also cuts a retry wait short (the network came back).
     */
    @Synchronized
    fun restartLive(now: Boolean = false) {
        val want = if (foreground && session.token != null) currentMess() else null
        if (!now && want == liveFor && (want == null || live?.isActive == true)) return
        live?.cancel()
        liveFor = want
        live = if (want != null) scope.launch { liveLoop(want) } else null
    }

    private suspend fun liveLoop(messId: String) {
        var backoff = 1_000L
        while (currentCoroutineContext().isActive) {
            sendAll()
            val started = clock()
            val r = pull(messId, waitSeconds)
            when (r) {
                SyncResult.DONE -> {
                    backoff = 1_000L
                    // An older server without long polling answers at once with nothing new:
                    // then ask every 5 s instead of hammering it.
                    if (lastPullEmpty && clock() - started < 1_000) delay(5_000)
                }
                SyncResult.OFFLINE, SyncResult.FAILED -> {
                    delay(backoff)
                    backoff = (backoff * 2).coerceAtMost(30_000L)
                }
                SyncResult.SIGNED_OUT, SyncResult.GONE -> return
            }
        }
    }

    /** Sends, then pulls until up to date. For "Sync now", after joining, and in tests. */
    suspend fun syncOnce(messId: String): SyncResult {
        val sent = send(messId)
        if (sent == SyncResult.SIGNED_OUT || sent == SyncResult.GONE) return sent
        return pull(messId, 0)
    }

    /** The JobScheduler job: send every mess's outbox, then pull the current mess. True = all sent. */
    suspend fun syncInBackground(): Boolean {
        sendAll()
        currentMess()?.let { pull(it, 0) }
        return Outbox(db).count() == 0
    }

    // ---- sending ----

    private suspend fun sendAll() {
        if (session.token == null) return
        for (messId in Outbox(db).messesWithPending()) {
            if (send(messId) == SyncResult.OFFLINE) {
                scheduleBackground()
                return
            }
        }
    }

    /** Sends the mess's outbox in order, 200 ops at a time. */
    suspend fun send(messId: String): SyncResult = withContext(io) { sendLock.withLock { sendLocked(messId) } }

    private suspend fun sendLocked(messId: String): SyncResult {
        var refused = false
        while (true) {
            val batch = Outbox(db).pending(messId, 200)
            if (batch.isEmpty()) break
            when (val r = api.ops(messId, batch.map { it.envelope })) {
                is ApiResult.Ok -> {
                    reachable(true)
                    val answered = r.value.results.associateBy { it.opId }
                    db.write { tx -> Outbox.remove(tx, answered.keys) }
                    for (p in batch) {
                        val res = answered[p.opId] ?: continue
                        if (!res.ok) {
                            refused = true
                            _notices.tryEmit(SyncNotice.Refused(messId, p.type, res.error ?: ErrorCodes.INTERNAL))
                        }
                    }
                    if (answered.isEmpty()) break
                }
                is ApiResult.Failed -> {
                    reachable(true)
                    when {
                        r.status == 401 -> return signedOut()
                        r.status == 404 -> return gone(messId)
                        r.status == 400 -> {
                            // The request itself was refused (never expected): drop the batch, so
                            // one bad op can't hold up every later change.
                            db.write { tx -> Outbox.remove(tx, batch.map { it.opId }) }
                            for (p in batch) _notices.tryEmit(SyncNotice.Refused(messId, p.type, r.error))
                            refused = true
                        }
                        else -> return SyncResult.FAILED // rate limited or a server error: try later
                    }
                }
                is ApiResult.Offline -> {
                    reachable(false)
                    return SyncResult.OFFLINE
                }
            }
        }
        return if (refused) resyncOn(messId) else SyncResult.DONE
    }

    // ---- pulling ----

    /** Pulls every page since the last sync. With [wait] > 0 the first request is a long poll. */
    suspend fun pull(messId: String, wait: Int): SyncResult = withContext(io) { pullOn(messId, wait) }

    private suspend fun pullOn(messId: String, wait: Int): SyncResult {
        if (session.token == null) return SyncResult.SIGNED_OUT
        var since = sinceOf(messId)
        var first = true
        lastPullEmpty = true
        while (true) {
            val r = api.sync(messId, since, if (first) wait else 0)
            first = false
            when (r) {
                is ApiResult.Ok -> {
                    val page = r.value
                    serverOffsetMs = page.serverTime - clock()
                    if (page.changes.values.any { it.isNotEmpty() } || page.next != since) {
                        lastPullEmpty = false
                        applyPage(messId, page)
                    }
                    since = maxOf(since, page.next)
                    _status.update { it.copy(reachable = true, lastSyncAt = clock()) }
                    if (!page.hasMore) return SyncResult.DONE
                }
                is ApiResult.Failed -> {
                    reachable(true)
                    return when (r.status) {
                        401 -> signedOut()
                        404 -> gone(messId)
                        else -> SyncResult.FAILED
                    }
                }
                is ApiResult.Offline -> {
                    reachable(false)
                    return SyncResult.OFFLINE
                }
            }
        }
    }

    /**
     * Downloads the whole mess again and replaces this phone's copy, then puts the waiting
     * changes back on top. Used after a refusal, when the phone's copy is known to be wrong.
     */
    suspend fun resyncFully(messId: String): SyncResult = withContext(io) { resyncOn(messId) }

    private suspend fun resyncOn(messId: String): SyncResult {
        val pages = mutableListOf<SyncPage>()
        var since = 0L
        while (true) {
            when (val r = api.sync(messId, since)) {
                is ApiResult.Ok -> {
                    pages += r.value
                    since = r.value.next
                    if (!r.value.hasMore) break
                }
                is ApiResult.Failed -> return when (r.status) {
                    401 -> signedOut()
                    404 -> gone(messId)
                    else -> SyncResult.FAILED
                }
                is ApiResult.Offline -> {
                    reachable(false)
                    return SyncResult.OFFLINE
                }
            }
        }
        db.write { tx ->
            MealDb.deleteMess(tx, messId)
            for (p in pages) for ((key, rows) in p.changes) {
                val t = SyncTables.byKey[key] ?: continue
                for (row in rows) MealDb.applyRow(tx, t, row)
            }
            saveSince(tx, messId, since, exact = true)
            Outbox.replay(tx, messId, now())
        }
        _status.update { it.copy(reachable = true, lastSyncAt = clock()) }
        return SyncResult.DONE
    }

    private fun applyPage(messId: String, page: SyncPage) = db.write { tx ->
        for ((key, rows) in page.changes) {
            val t = SyncTables.byKey[key] ?: continue
            for (row in rows) MealDb.applyRow(tx, t, row)
        }
        saveSince(tx, messId, page.next, exact = false)
        Outbox.replay(tx, messId, now())
    }

    fun sinceOf(messId: String): Long = db.read { it.longValue("SELECT since FROM sync_state WHERE mess_id = ?", messId) } ?: 0L

    private fun saveSince(tx: SQLiteDatabase, messId: String, next: Long, exact: Boolean) {
        val old = tx.longValue("SELECT since FROM sync_state WHERE mess_id = ?", messId) ?: 0L
        tx.insertWithOnConflict(
            "sync_state", null,
            ContentValues().apply {
                put("mess_id", messId)
                // Two pulls can overlap (the long poll and "Sync now"): never go backwards, except
                // after a full re-sync, which must fetch again anything it may have dropped.
                put("since", if (exact) next else maxOf(old, next))
                put("synced_at", clock())
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    // ---- my messes ----

    /**
     * Reads my memberships from the server (`GET /v1/me`). A mess I'm no longer in is removed
     * from the phone, with its unsent changes (the server would refuse them).
     */
    suspend fun refreshMe(): SyncResult = withContext(io) { refreshMeOn() }

    private suspend fun refreshMeOn(): SyncResult = when (val r = api.me()) {
        is ApiResult.Ok -> {
            reachable(true)
            session.updateUser(r.value.user)
            saveMyMesses(r.value.messes)
            SyncResult.DONE
        }
        is ApiResult.Failed -> if (r.status == 401) signedOut() else SyncResult.FAILED
        is ApiResult.Offline -> {
            reachable(false)
            SyncResult.OFFLINE
        }
    }

    fun saveMyMesses(messes: List<MyMess>) {
        val gone = mutableListOf<String>()
        db.write { tx ->
            val known = tx.query("SELECT id, name FROM my_messes") { c -> c.str("id") to c.str("name") }
            val ids = messes.map { it.id }.toSet()
            for ((id, name) in known) if (id !in ids) {
                forgetMess(tx, id)
                gone += name
            }
            tx.delete("my_messes", null, null)
            messes.forEachIndexed { i, m ->
                tx.insert(
                    "my_messes", null,
                    ContentValues().apply {
                        put("id", m.id)
                        put("name", m.name)
                        put("member_id", m.memberId)
                        put("role", m.role.name)
                        put("sort", i)
                    },
                )
            }
        }
        for (name in gone) _notices.tryEmit(SyncNotice.LeftMess(name))
        restartLive()
    }

    /** Adds one mess to my list at once (after create or join), before /me is read again. */
    fun addMyMess(m: MyMess) {
        db.write { tx ->
            val sort = tx.longValue("SELECT coalesce(max(sort), -1) + 1 FROM my_messes") ?: 0
            tx.insertWithOnConflict(
                "my_messes", null,
                ContentValues().apply {
                    put("id", m.id)
                    put("name", m.name)
                    put("member_id", m.memberId)
                    put("role", m.role.name)
                    put("sort", sort)
                },
                SQLiteDatabase.CONFLICT_REPLACE,
            )
        }
    }

    /** Removes a mess from this phone, with its unsent changes (after I leave it). */
    fun forget(messId: String) {
        db.write { tx -> forgetMess(tx, messId) }
        restartLive()
    }

    private fun forgetMess(tx: SQLiteDatabase, messId: String) {
        MealDb.deleteMess(tx, messId)
        tx.delete("outbox", "mess_id = ?", arrayOf(messId))
        tx.delete("my_messes", "id = ?", arrayOf(messId))
    }

    // ---- outcomes ----

    private fun reachable(yes: Boolean) {
        if (_status.value.reachable != yes) _status.update { it.copy(reachable = yes) }
    }

    private fun signedOut(): SyncResult {
        session.markExpired()
        live?.cancel()
        return SyncResult.SIGNED_OUT
    }

    private fun gone(messId: String): SyncResult {
        var name: String? = null
        db.write { tx ->
            name = tx.query("SELECT name FROM my_messes WHERE id = ?", messId) { c -> c.str("name") }.firstOrNull()
            forgetMess(tx, messId)
        }
        name?.let { _notices.tryEmit(SyncNotice.LeftMess(it)) }
        scope.launch { restartLive() }
        return SyncResult.GONE
    }
}
