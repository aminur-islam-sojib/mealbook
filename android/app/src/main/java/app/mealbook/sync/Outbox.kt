package app.mealbook.sync

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import app.mealbook.core.Ids
import app.mealbook.core.api.AddCost
import app.mealbook.core.api.AddDeposit
import app.mealbook.core.api.AddMealType
import app.mealbook.core.api.AddMemberWithoutApp
import app.mealbook.core.api.ApiJson
import app.mealbook.core.api.Approve
import app.mealbook.core.api.ClearDuty
import app.mealbook.core.api.DeleteCost
import app.mealbook.core.api.DeleteDeposit
import app.mealbook.core.api.EditCost
import app.mealbook.core.api.EditDeposit
import app.mealbook.core.api.EditMealType
import app.mealbook.core.api.EditMessSettings
import app.mealbook.core.api.Op
import app.mealbook.core.api.OpEnvelope
import app.mealbook.core.api.Ops
import app.mealbook.core.api.Reject
import app.mealbook.core.api.RenameMember
import app.mealbook.core.api.SetDefault
import app.mealbook.core.api.SetDuty
import app.mealbook.core.api.SetMeal
import app.mealbook.core.api.SetMealsRange
import app.mealbook.core.rules.Cutoff
import app.mealbook.data.MealDb
import app.mealbook.data.long
import app.mealbook.data.longValue
import app.mealbook.data.query
import app.mealbook.data.str
import app.mealbook.data.strOrNull
import kotlinx.serialization.json.JsonElement

/** A change waiting in the outbox. */
data class PendingOp(val seq: Long, val opId: String, val messId: String, val type: String, val payload: JsonElement, val entityId: String?) {
    val envelope: OpEnvelope get() = OpEnvelope(opId, type, payload)
}

/**
 * Changes made on this phone (ARCHITECTURE section 8.2). A change is written to the phone's
 * copy and added to the outbox in one transaction, so the screen shows it at once, online or
 * not. The SyncEngine sends the outbox in order and deletes each op the server answers.
 */
class Outbox(private val db: MealDb, private val now: () -> Long = System::currentTimeMillis) {
    /** Called after every change, so the SyncEngine sends it soon. */
    var onChange: (messId: String) -> Unit = {}

    /** Makes a change on this phone and queues it for the server. Returns the op's id. */
    fun send(messId: String, op: Op): String {
        val opId = Ids.newId()
        db.write { tx ->
            LocalOps.apply(tx, messId, op, now())
            tx.insertOrThrow(
                "outbox", null,
                ContentValues().apply {
                    put("op_id", opId)
                    put("mess_id", messId)
                    put("type", Ops.typeOf(op))
                    put("payload", Ops.encode(op).toString())
                    put("entity_id", LocalOps.entityId(op))
                    put("created_at", now())
                },
            )
        }
        onChange(messId)
        return opId
    }

    fun pending(messId: String, limit: Int = 200): List<PendingOp> = db.read { pending(it, messId, limit) }

    fun count(messId: String? = null): Int = db.read {
        (if (messId == null) it.longValue("SELECT count(*) FROM outbox") else it.longValue("SELECT count(*) FROM outbox WHERE mess_id = ?", messId))?.toInt() ?: 0
    }

    /** Rows with a change not sent yet: they get a small "not sent yet" mark. */
    fun pendingEntities(messId: String): Set<String> = db.read {
        it.query("SELECT DISTINCT entity_id FROM outbox WHERE mess_id = ? AND entity_id IS NOT NULL", messId) { c -> c.str("entity_id") }.toSet()
    }

    fun messesWithPending(): List<String> = db.read { it.query("SELECT DISTINCT mess_id FROM outbox") { c -> c.str("mess_id") } }

    companion object {
        fun pending(tx: SQLiteDatabase, messId: String, limit: Int = Int.MAX_VALUE): List<PendingOp> = tx.query(
            "SELECT * FROM outbox WHERE mess_id = ? ORDER BY seq LIMIT $limit", messId,
        ) { c ->
            PendingOp(c.long("seq"), c.str("op_id"), c.str("mess_id"), c.str("type"), ApiJson.parseToJsonElement(c.str("payload")), c.strOrNull("entity_id"))
        }

        fun remove(tx: SQLiteDatabase, opIds: Collection<String>) {
            for (id in opIds) tx.delete("outbox", "op_id = ?", arrayOf(id))
        }

        /**
         * Applies the ops still waiting on top of fresh server rows, so a change not sent yet
         * doesn't flicker back to the old value after a sync (ARCHITECTURE section 8.3).
         */
        fun replay(tx: SQLiteDatabase, messId: String, now: Long) {
            for (p in pending(tx, messId)) {
                val op = Ops.decode(p.type, p.payload) ?: continue
                LocalOps.apply(tx, messId, op, now)
            }
        }
    }
}

/**
 * What each op does to the phone's copy, the same as the server will do. Phase 2 covers the
 * members ops; meals, money and settings join with their screens in Phases 3 to 5. Until then
 * those ops only wait in the outbox, and the next sync brings the server's result.
 */
object LocalOps {
    fun apply(tx: SQLiteDatabase, messId: String, op: Op, now: Long) {
        when (op) {
            is AddMemberWithoutApp -> tx.insertWithOnConflict(
                "members", null,
                ContentValues().apply {
                    put("id", op.id)
                    put("mess_id", messId)
                    put("name", op.name.trim())
                    put("role", "MEMBER")
                    put("joined_day", op.joinedDay ?: Cutoff.dhakaDay(now))
                    putNull("left_day")
                    put("has_app", 0)
                    put("version", 0)
                    put("updated_at", now)
                    put("deleted", 0)
                },
                SQLiteDatabase.CONFLICT_IGNORE,
            )
            is RenameMember -> tx.update(
                "members",
                ContentValues().apply { put("name", op.name.trim()) },
                "id = ? AND mess_id = ?",
                arrayOf(op.memberId, messId),
            )
            else -> Unit
        }
    }

    /** The row an op changes, for the "not sent yet" mark. */
    fun entityId(op: Op): String? = when (op) {
        is AddMemberWithoutApp -> op.id
        is RenameMember -> op.memberId
        is SetMeal -> "${op.memberId}/${op.day}/${op.mealTypeId}"
        is SetMealsRange -> op.memberId
        is SetDefault -> "${op.memberId}/${op.mealTypeId}"
        is AddCost -> op.id
        is EditCost -> op.id
        is DeleteCost -> op.id
        is AddDeposit -> op.id
        is EditDeposit -> op.id
        is DeleteDeposit -> op.id
        is Approve -> op.id
        is Reject -> op.id
        is SetDuty -> "${op.day}/${op.memberId}"
        is ClearDuty -> "${op.day}/${op.memberId}"
        is AddMealType -> op.id
        is EditMealType -> op.mealTypeId
        is EditMessSettings -> null
    }
}
