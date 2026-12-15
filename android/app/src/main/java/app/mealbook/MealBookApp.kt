package app.mealbook

import android.app.Application
import app.mealbook.data.MealDb
import app.mealbook.data.Messes
import app.mealbook.data.Settings
import app.mealbook.sync.Account
import app.mealbook.sync.Api
import app.mealbook.sync.Network
import app.mealbook.sync.Outbox
import app.mealbook.sync.Session
import app.mealbook.sync.SyncEngine
import app.mealbook.sync.SyncJob
import app.mealbook.sync.Transport
import app.mealbook.sync.UrlConnectionTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Holds what the whole app shares: settings, the phone's database, the session and sync. */
class MealBookApp : Application() {
    /** Work that outlives a screen: sync, and the background job's run. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var settings: Settings
        private set
    lateinit var db: MealDb
        private set
    lateinit var session: Session
        private set
    lateinit var api: Api
        private set
    lateinit var outbox: Outbox
        private set
    lateinit var network: Network
        private set
    lateinit var engine: SyncEngine
        private set
    lateinit var account: Account
        private set

    /** How requests reach the server. Tests swap in a fake. */
    @Volatile var transport: Transport = UrlConnectionTransport

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this, getString(R.string.default_server_url))
        db = MealDb(this)
        session = Session(this)
        api = Api(baseUrl = { settings.values.value.serverUrl }, token = { session.token }, transport = { transport.send(it) })
        engine = SyncEngine(
            db = db,
            api = api,
            session = session,
            currentMess = { db.read { Messes.current(it, settings.values.value.currentMessId)?.id } },
            scope = scope,
            scheduleBackground = { SyncJob.schedule(this) },
        )
        outbox = Outbox(db, engine::now).apply { onChange = { engine.kick() } }
        network = Network(this).apply { onBack = { engine.kick(); engine.restartLive(now = true) } }
        account = Account(db, api, session, settings, engine)
        if (session.token != null) scope.launch { engine.refreshMe() }
    }

    /** MainActivity tells us when the app is on screen: the live pull runs only then. */
    fun setForeground(on: Boolean) {
        engine.setForeground(on)
        if (on && session.token != null) scope.launch { engine.refreshMe() }
    }
}
