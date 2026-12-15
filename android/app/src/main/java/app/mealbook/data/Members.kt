package app.mealbook.data

import android.database.sqlite.SQLiteDatabase
import app.mealbook.core.model.Role

data class MemberRow(
    val id: String,
    val name: String,
    val role: Role,
    val joinedDay: Int,
    /** The last day they were in the mess; null while they still are. */
    val leftDay: Int?,
    /** False for a member added without the app (their meals are set by a manager). */
    val hasApp: Boolean,
    /** A change to this member is waiting to be sent. */
    val pending: Boolean,
) {
    fun isActiveOn(day: Int) = day >= joinedDay && (leftDay == null || day <= leftDay)
}

/** Reads members from the phone's copy. Pass the database from [MealDb.read]. */
object Members {
    /** Owner first, then managers, then members, each by name; people who left go last. */
    fun list(db: SQLiteDatabase, messId: String, pending: Set<String> = emptySet()): List<MemberRow> =
        db.query("SELECT * FROM members WHERE mess_id = ?", messId) { c -> row(c, pending) }
            .sortedWith(compareBy<MemberRow>({ it.leftDay != null }, { it.role.ordinal }, { it.name.lowercase() }))

    fun get(db: SQLiteDatabase, messId: String, memberId: String, pending: Set<String> = emptySet()): MemberRow? =
        db.query("SELECT * FROM members WHERE mess_id = ? AND id = ?", messId, memberId) { c -> row(c, pending) }.firstOrNull()

    private fun row(c: android.database.Cursor, pending: Set<String>): MemberRow {
        val id = c.str("id")
        return MemberRow(
            id = id,
            name = c.str("name"),
            role = Role.valueOf(c.str("role")),
            joinedDay = c.int("joined_day"),
            leftDay = c.intOrNull("left_day"),
            hasApp = c.bool("has_app"),
            pending = id in pending,
        )
    }
}
