package app.mealbook.data

import android.database.sqlite.SQLiteDatabase
import app.mealbook.core.model.Role
import app.mealbook.core.model.SharedSplit

/** One of my messes, for the mess switcher. */
data class MyMessItem(val id: String, val name: String, val memberId: String, val role: Role)

/** The mess Home shows, with my place in it. */
data class MessView(
    val id: String,
    val name: String,
    val sharedSplit: SharedSplit,
    val monthStartDay: Int,
    val memberId: String,
    /** From my member row when it has synced (it follows role changes), else from /me. */
    val role: Role,
    /** False until the first sync of this mess has finished. */
    val synced: Boolean,
)

data class MealTypeRow(
    val id: String,
    val name: String,
    /** In hundredths: 100 = one meal, 50 = half. */
    val weight: Int,
    val cutoffDayOffset: Int,
    val cutoffMinute: Int,
    val sort: Int,
    val active: Boolean,
)

/** Reads about messes from the phone's copy. Pass the database from [MealDb.read]. */
object Messes {
    /** My messes, in the order the server lists them; the synced name wins (it follows renames). */
    fun mine(db: SQLiteDatabase): List<MyMessItem> = db.query(
        """SELECT mm.id, coalesce(m.name, mm.name) AS name, mm.member_id, coalesce(me.role, mm.role) AS role
           FROM my_messes mm
           LEFT JOIN messes m ON m.id = mm.id
           LEFT JOIN members me ON me.id = mm.member_id
           ORDER BY mm.sort""",
    ) { c -> MyMessItem(c.str("id"), c.str("name"), c.str("member_id"), Role.valueOf(c.str("role"))) }

    /** The mess to show: the one chosen in settings if I'm still in it, else my first. */
    fun current(db: SQLiteDatabase, chosen: String): MyMessItem? = mine(db).let { list -> list.firstOrNull { it.id == chosen } ?: list.firstOrNull() }

    fun view(db: SQLiteDatabase, messId: String): MessView? {
        val my = mine(db).firstOrNull { it.id == messId } ?: return null
        val row = db.query("SELECT name, shared_split, month_start_day FROM messes WHERE id = ?", messId) { c ->
            Triple(c.str("name"), c.str("shared_split"), c.int("month_start_day"))
        }.firstOrNull()
        return MessView(
            id = messId,
            name = row?.first ?: my.name,
            sharedSplit = row?.second?.let { SharedSplit.valueOf(it) } ?: SharedSplit.EQUAL,
            monthStartDay = row?.third ?: 1,
            memberId = my.memberId,
            role = my.role,
            synced = row != null,
        )
    }

    /** The mess's meal types in order; switched-off ones only when asked. */
    fun mealTypes(db: SQLiteDatabase, messId: String, includeOff: Boolean = false): List<MealTypeRow> = db.query(
        "SELECT * FROM meal_types WHERE mess_id = ?" + (if (includeOff) "" else " AND active = 1") + " ORDER BY sort, name",
        messId,
    ) { c ->
        MealTypeRow(
            c.str("id"), c.str("name"), c.int("weight"), c.int("cutoff_day_offset"), c.int("cutoff_minute"), c.int("sort"), c.bool("active"),
        )
    }

    /** Meal types the server has locked for [day] (the lock job ran after the cutoff). */
    fun lockedOn(db: SQLiteDatabase, messId: String, day: Int): Set<String> =
        db.query("SELECT meal_type_id FROM meal_locks WHERE mess_id = ? AND day = ?", messId, day.toString()) { c -> c.str("meal_type_id") }.toSet()
}
