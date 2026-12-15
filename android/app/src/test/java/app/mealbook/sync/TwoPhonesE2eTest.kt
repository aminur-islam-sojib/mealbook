package app.mealbook.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.mealbook.core.Ids
import app.mealbook.core.InviteCodes
import app.mealbook.core.api.AddMemberWithoutApp
import app.mealbook.core.api.ErrorCodes
import app.mealbook.core.api.Preset
import app.mealbook.core.api.RenameMember
import app.mealbook.core.model.Role
import app.mealbook.core.model.SharedSplit
import app.mealbook.data.MealDb
import app.mealbook.data.Members
import app.mealbook.data.Messes
import app.mealbook.data.Settings
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Phase 2's "done when", against the real server: two phones join the same mess and see each
 * other's changes within 2 s; with one in airplane mode, changes made on both end up the same.
 *
 * Skipped unless a server is given (with DEV_LOGIN on):
 *   MEALBOOK_SERVER=http://127.0.0.1:3000 ./gradlew :app:testDebugUnitTest --tests '*TwoPhones*'
 * Each run signs in 4 times and joins twice: start the server with RATE_LIMIT_AUTH=1000, or
 * its limit of 10 a minute stops a second run within the minute.
 */
@RunWith(RobolectricTestRunner::class)
class TwoPhonesE2eTest {
    private val url: String? = System.getProperty("mealbook.server")?.takeIf { it.isNotBlank() }
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val run = System.nanoTime().toString(36)
    private val phones = mutableListOf<Phone>()

    /** One phone: its own database, session, settings and sync engine, and an airplane-mode switch. */
    inner class Phone(name: String) {
        val settings = Settings(ctx, url!!, "settings-$name")
        val db = MealDb(ctx, null)
        val session = Session(ctx, "session-$name")
        @Volatile var airplane = false
        private val transport = Transport { r -> if (airplane) throw IOException("airplane mode") else UrlConnectionTransport.send(r) }
        val api = Api({ settings.values.value.serverUrl }, { session.token }, transport)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val engine = SyncEngine(
            db, api, session,
            currentMess = { db.read { Messes.current(it, settings.values.value.currentMessId)?.id } },
            scope = scope,
        )
        val outbox = Outbox(db, engine::now).apply { onChange = { engine.kick() } }
        val account = Account(db, api, session, settings, engine)
        val notices = mutableListOf<SyncNotice>()

        init {
            scope.launch { engine.notices.toList(notices) }
            phones += this
        }

        fun members(messId: String) = db.read { Members.list(it, messId) }.map { listOf(it.id, it.name, it.role, it.leftDay, it.hasApp) }

        fun airplaneOff() {
            airplane = false
            engine.kick()
            engine.restartLive(now = true) // what Network.onBack does
        }
    }

    @Before fun needsServer() = assumeTrue("set MEALBOOK_SERVER to run", url != null)

    @After fun tearDown() = phones.forEach {
        it.scope.cancel()
        it.db.close()
    }

    /** Waits for [ok] (checked every 20 ms) and returns how long it took. */
    private suspend fun waitFor(what: String, timeoutMs: Long = 5_000, ok: () -> Boolean): Long {
        val start = System.nanoTime()
        while (!ok()) {
            val ms = (System.nanoTime() - start) / 1_000_000
            if (ms > timeoutMs) throw AssertionError("$what: not after $ms ms")
            delay(20)
        }
        return (System.nanoTime() - start) / 1_000_000
    }

    /** Sajib makes a mess on phone A; Karim joins on phone B from the shared message. */
    private suspend fun twoPhonesInOneMess(): Triple<Phone, Phone, String> {
        val a = Phone("a")
        val b = Phone("b")
        a.account.devSignIn("Sajib", "sajib-$run@example.test").let { assertTrue("$it", it is ApiResult.Ok) }
        b.account.devSignIn("Karim", "karim-$run@example.test").let { assertTrue("$it", it is ApiResult.Ok) }
        val mess = (a.account.createMess("Test Mess $run", Preset.THREE_MEALS, "en", SharedSplit.EQUAL) as ApiResult.Ok).value
        assertEquals(3, a.db.read { Messes.mealTypes(it, mess.id) }.size)

        a.engine.setForeground(true)
        delay(300) // A is now waiting in a long poll
        val invite = (a.account.invite(mess.id) as ApiResult.Ok).value
        val shared = "Join my mess \"Test Mess\" on MealBook. Code: ${InviteCodes.display(invite.code)}"
        val code = InviteCodes.find(shared)
        assertEquals(invite.code, code)
        assertTrue(b.account.join(code!!) is ApiResult.Ok)
        b.engine.setForeground(true)

        val ms = waitFor("A sees Karim join", 2_000) { a.members(mess.id).any { it[1] == "Karim" } }
        println("A saw Karim join after $ms ms")
        assertEquals(a.members(mess.id), b.members(mess.id))
        return Triple(a, b, mess.id)
    }

    @Test fun twoPhonesSeeEachOthersChangesWithinTwoSeconds() = runBlocking<Unit> {
        val (a, b, mess) = twoPhonesInOneMess()

        // A manager adds someone without the app: it shows on A at once, on B within 2 s.
        a.outbox.send(mess, AddMemberWithoutApp(Ids.newId(), "Rahim"))
        val rahim = a.members(mess).single { it[1] == "Rahim" }[0] as String
        var ms = waitFor("B sees Rahim", 2_000) { b.members(mess).any { it[1] == "Rahim" } }
        println("B saw Rahim after $ms ms")

        // Karim is a member: renaming is for managers. The server refuses and B's copy goes back.
        b.outbox.send(mess, RenameMember(rahim, "Rahim Uddin"))
        waitFor("B's refused rename is undone") { b.outbox.count() == 0 && b.members(mess).any { it[0] == rahim && it[1] == "Rahim" } }
        assertEquals(listOf(SyncNotice.Refused(mess, "RenameMember", ErrorCodes.FORBIDDEN)), b.notices)

        // Sajib makes Karim a manager; now the rename goes through and reaches A.
        assertTrue(a.account.setRole(mess, b.members(mess).single { it[1] == "Karim" }[0] as String, Role.MANAGER) is ApiResult.Ok)
        waitFor("B sees it is a manager", 2_000) { b.db.read { Messes.view(it, mess) }?.role == Role.MANAGER }
        b.outbox.send(mess, RenameMember(rahim, "Rahim Uddin"))
        ms = waitFor("A sees the rename", 2_000) { a.members(mess).any { it[1] == "Rahim Uddin" } }
        println("A saw the rename after $ms ms")
        waitFor("both agree") { a.members(mess) == b.members(mess) }
    }

    @Test fun afterAirplaneModeBothPhonesAgree() = runBlocking<Unit> {
        val (a, b, mess) = twoPhonesInOneMess()
        val karim = b.members(mess).single { it[1] == "Karim" }[0] as String
        assertTrue(a.account.setRole(mess, karim, Role.MANAGER) is ApiResult.Ok)
        a.outbox.send(mess, AddMemberWithoutApp(Ids.newId(), "Rahim"))
        waitFor("B has Rahim") { b.members(mess).any { it[1] == "Rahim" } }
        val rahim = b.members(mess).single { it[1] == "Rahim" }[0] as String

        // A goes into airplane mode and keeps working.
        a.airplane = true
        b.outbox.send(mess, RenameMember(rahim, "Rahim (B)")) // B renames first…
        waitFor("B's rename is sent") { b.outbox.count() == 0 }
        a.outbox.send(mess, RenameMember(rahim, "Rahim (A)")) // …A renames later, offline
        a.outbox.send(mess, AddMemberWithoutApp(Ids.newId(), "Jamal"))
        b.outbox.send(mess, AddMemberWithoutApp(Ids.newId(), "Babul"))
        delay(1_000)
        assertEquals(2, a.outbox.count())
        assertTrue(a.members(mess).any { it[1] == "Rahim (A)" })
        assertTrue(a.members(mess).none { it[1] == "Babul" })
        assertTrue(b.members(mess).none { it[1] == "Jamal" })

        // Network back: the outbox goes, both pull, and both phones end up the same.
        a.airplaneOff()
        val ms = waitFor("both phones agree", 5_000) { a.outbox.count() == 0 && a.members(mess) == b.members(mess) && a.members(mess).size == 5 }
        println("Phones agreed $ms ms after airplane mode ended")
        val names = a.members(mess).map { it[1] }.toSet()
        assertEquals(setOf("Sajib", "Karim", "Rahim (A)", "Jamal", "Babul"), names) // the later rename wins
    }
}
