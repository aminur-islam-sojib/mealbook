package app.mealbook.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.mealbook.core.api.AddMemberWithoutApp
import app.mealbook.core.api.ErrorCodes
import app.mealbook.core.api.RenameMember
import app.mealbook.core.api.SyncTables
import app.mealbook.core.api.User
import app.mealbook.data.MealDb
import app.mealbook.data.Members
import app.mealbook.data.MemberRow
import app.mealbook.data.Messes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SyncEngineTest {
    private val mess = "00000000-0000-4000-8000-0000000000aa"
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val db = MealDb(ctx, null)
    private val session = Session(ctx, "test-session").apply { save("token-1", User("u1", "Sajib")) }
    private val server = FakeServer(mess)
    private var scheduled = 0
    private var clock = 1_800_000_000_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val engine = SyncEngine(
        db = db,
        api = Api({ "http://server.test" }, { session.token }, server),
        session = session,
        currentMess = { mess },
        scope = scope,
        clock = { clock },
        scheduleBackground = { scheduled++ },
        io = Dispatchers.Unconfined,
    )
    private val outbox = Outbox(db) { clock }
    private val notices = mutableListOf<SyncNotice>()

    init {
        scope.launch { engine.notices.toList(notices) }
        engine.saveMyMesses(server.me.messes)
        server.addMember("m-sajib", "Sajib", role = "MANAGER")
    }

    @After fun tearDown() {
        scope.cancel()
        db.close()
    }

    private fun member(id: String): MemberRow? = db.read { Members.get(it, mess, id) }
    private fun memberVersion(id: String): Long? = db.read {
        it.rawQuery("SELECT version FROM members WHERE id = ?", arrayOf(id)).use { c -> if (c.moveToFirst()) c.getLong(0) else null }
    }

    @Test fun aChangeShowsAtOnceAndTheServerRowReplacesItAfterSync() = runBlocking<Unit> {
        outbox.send(mess, AddMemberWithoutApp("m-rahim", "Rahim"))
        assertEquals("Rahim", member("m-rahim")?.name)
        assertEquals(0L, memberVersion("m-rahim"))
        assertEquals(setOf("m-rahim"), outbox.pendingEntities(mess))

        assertEquals(SyncResult.DONE, engine.syncOnce(mess))
        assertEquals(0, outbox.count())
        assertTrue(memberVersion("m-rahim")!! > 0)
        assertFalse(member("m-rahim")!!.hasApp)
        assertEquals(server.version, engine.sinceOf(mess))
        assertTrue(engine.status.value.reachable)
    }

    @Test fun otherPhonesChangesArriveAndTheMessNameFollowsRenames() = runBlocking<Unit> {
        engine.syncOnce(mess)
        server.addMember("m-karim", "Karim")
        server.put("messes", mess, mapOf("name" to "Blue Mess"))
        engine.pull(mess, 0)
        assertEquals("Karim", member("m-karim")?.name)
        assertEquals("Blue Mess", db.read { Messes.view(it, mess) }?.name)
        assertEquals("Blue Mess", db.read { Messes.mine(it) }.single().name)
    }

    @Test fun offlineKeepsTheChangeAndAsksForTheBackgroundJob() = runBlocking<Unit> {
        server.offline = true
        outbox.send(mess, AddMemberWithoutApp("m-rahim", "Rahim"))
        assertEquals(SyncResult.OFFLINE, engine.send(mess))
        assertEquals(1, outbox.count())
        assertFalse(engine.status.value.reachable)
        assertFalse(engine.syncInBackground())
        assertTrue(scheduled >= 1)

        server.offline = false
        assertTrue(engine.syncInBackground())
        assertEquals(0, outbox.count())
        assertNotNull(server.row("members", "m-rahim"))
        assertTrue(engine.status.value.reachable)
    }

    @Test fun aChangeNotSentYetStaysOnTopOfFreshServerRows() = runBlocking<Unit> {
        engine.syncOnce(mess)
        server.offline = true
        outbox.send(mess, RenameMember("m-sajib", "Sajib Ahmed"))
        server.offline = false
        // Another phone renames the mess meanwhile; pulling must not undo my waiting rename.
        server.put("messes", mess, mapOf("name" to "Blue Mess"))
        server.put("members", "m-sajib", mapOf("role" to "MANAGER"))
        engine.pull(mess, 0)
        assertEquals("Sajib Ahmed", member("m-sajib")?.name)
        assertTrue("m-sajib" in outbox.pendingEntities(mess))

        engine.syncOnce(mess)
        assertEquals("Sajib Ahmed", server.row("members", "m-sajib")!!["name"]!!.jsonPrimitive.content)
        assertEquals(0, outbox.count())
    }

    @Test fun aRefusedChangeIsUndoneAndReported() = runBlocking<Unit> {
        engine.syncOnce(mess)
        server.refuse = { type, _ -> if (type == "RenameMember") ErrorCodes.FORBIDDEN else null }
        outbox.send(mess, RenameMember("m-sajib", "Not allowed"))
        outbox.send(mess, AddMemberWithoutApp("m-rahim", "Rahim"))
        assertEquals("Not allowed", member("m-sajib")?.name)

        assertEquals(SyncResult.DONE, engine.send(mess))
        assertEquals(0, outbox.count())
        assertEquals("Sajib", member("m-sajib")?.name) // the full re-sync put the server's name back
        assertEquals("Rahim", member("m-rahim")?.name) // the change after it still went through
        assertEquals(listOf(SyncNotice.Refused(mess, "RenameMember", ErrorCodes.FORBIDDEN)), notices)
    }

    @Test fun anExpiredSessionKeepsTheDataAndTheOutbox() = runBlocking<Unit> {
        engine.syncOnce(mess)
        outbox.send(mess, AddMemberWithoutApp("m-rahim", "Rahim"))
        server.failWith = 401 to ErrorCodes.UNAUTHORIZED
        assertEquals(SyncResult.SIGNED_OUT, engine.syncOnce(mess))
        assertTrue(session.expired.value)
        assertNull(session.token)
        assertEquals("u1", session.lastUserId)
        assertEquals(1, outbox.count())
        assertEquals("Sajib", member("m-sajib")?.name)
    }

    @Test fun whenIAmNoLongerInTheMessItLeavesThePhone() = runBlocking<Unit> {
        engine.syncOnce(mess)
        outbox.send(mess, AddMemberWithoutApp("m-rahim", "Rahim"))
        server.failWith = 404 to ErrorCodes.NOT_FOUND
        assertEquals(SyncResult.GONE, engine.syncOnce(mess))
        assertNull(member("m-sajib"))
        assertEquals(0, outbox.count())
        assertTrue(db.read { Messes.mine(it) }.isEmpty())
        assertEquals(listOf(SyncNotice.LeftMess("Green Mess")), notices)
    }

    @Test fun refreshMeDropsAMessIAmNoLongerIn() = runBlocking<Unit> {
        engine.syncOnce(mess)
        server.me = server.me.copy(messes = emptyList())
        assertEquals(SyncResult.DONE, engine.refreshMe())
        assertTrue(db.read { Messes.mine(it) }.isEmpty())
        assertNull(member("m-sajib"))
        assertEquals(listOf(SyncNotice.LeftMess("Green Mess")), notices)
    }

    @Test fun pullsEveryPage() = runBlocking<Unit> {
        for (i in 1..7) server.addMember("m-$i", "Member $i")
        server.pageSize = 3
        assertEquals(SyncResult.DONE, engine.pull(mess, 0))
        assertEquals(8, db.read { Members.list(it, mess) }.size)
        assertEquals(server.version, engine.sinceOf(mess))
        val syncs = server.requests.filter { "/sync" in it.url }
        assertEquals(3, syncs.size)
        assertTrue(syncs.last().url.endsWith("since=6"))
    }

    @Test fun aLongPollAsksTheServerToWait() = runBlocking<Unit> {
        engine.pull(mess, 20)
        val r = server.requests.single { "/sync" in it.url }
        assertTrue(r.url.endsWith("since=0&wait=20"))
        assertEquals(35_000, r.readTimeoutMs)
    }

    @Test fun theServerClockIsUsedForCutoffs() = runBlocking<Unit> {
        server.serverTime = clock + 90_000 // the phone's clock is 1.5 minutes slow
        engine.pull(mess, 0)
        assertEquals(90_000, engine.serverOffsetMs)
        assertEquals(clock + 90_000, engine.now())
    }

    @Test fun anOlderCopyOfARowNeverOverwritesANewerOne() {
        val table = SyncTables.byKey.getValue("members")
        fun row(name: String, version: Long) = buildJsonObject {
            put("id", "m-x")
            put("messId", mess)
            put("name", name)
            put("role", "MEMBER")
            put("joinedDay", 20800)
            put("hasApp", true)
            put("version", version)
            put("deleted", false)
        }
        db.write { MealDb.applyRow(it, table, row("New", 10)) }
        db.write { MealDb.applyRow(it, table, row("Old", 9)) }
        assertEquals("New", member("m-x")?.name)
        db.write { MealDb.applyRow(it, table, row("Newer", 11)) }
        assertEquals("Newer", member("m-x")?.name)
    }
}
