package app.mealbook.core.api

// The tables a phone copies from the server (ARCHITECTURE section 6), column by column, by the
// names sync pages use (server/src/sync/sync.service.ts). The app makes its SQLite tables from
// this list and writes sync rows with it. SyncTablesTest checks every row in the sync examples
// has exactly these fields, so the server and the phone can't drift apart.

enum class ColumnType {
    /** Text, ids and enums. */
    TEXT,

    /** Whole numbers: days, paisa, versions, epoch millis. */
    INTEGER,

    /** true / false, kept as 1 / 0. */
    BOOLEAN,

    /** A JSON value kept as its text (the activity log's before and after). */
    JSON,
}

data class Column(
    /** The field name in a sync row (camelCase). */
    val field: String,
    val type: ColumnType,
) {
    /** The SQLite column name (snake_case). */
    val sql: String = field.replace(Regex("([a-z0-9])([A-Z])"), "$1_$2").lowercase()
}

data class SyncTable(
    /** The name in a sync page, e.g. "mealTypes". */
    val key: String,
    /** The SQLite table, e.g. "meal_types". */
    val sql: String,
    val columns: List<Column>,
    /** The field that holds the mess id: "messId", or "id" for the messes table itself. */
    val messField: String = "messId",
    /** Unique column groups (SQLite names), as on the server. `INSERT OR REPLACE` relies on them. */
    val unique: List<List<String>> = emptyList(),
    /** Extra indexes (SQLite names), for the screens' queries. */
    val indexes: List<List<String>> = emptyList(),
) {
    val messColumn: String get() = columns.first { it.field == messField }.sql
}

object SyncTables {
    private fun text(vararg names: String) = names.map { Column(it, ColumnType.TEXT) }
    private fun int(vararg names: String) = names.map { Column(it, ColumnType.INTEGER) }
    private fun bool(vararg names: String) = names.map { Column(it, ColumnType.BOOLEAN) }

    /** version, updatedAt, updatedBy, deleted: on every copied table except the activity log. */
    private val synced = int("version", "updatedAt") + text("updatedBy") + bool("deleted")

    val all: List<SyncTable> = listOf(
        SyncTable(
            "messes", "messes",
            text("id", "name", "sharedSplit") + int("monthStartDay", "createdAt") + synced,
            messField = "id",
        ),
        SyncTable(
            "members", "members",
            text("id", "messId", "name", "role") + int("joinedDay", "leftDay") + bool("hasApp") + synced,
        ),
        SyncTable(
            "mealTypes", "meal_types",
            text("id", "messId", "name") + int("weight", "cutoffDayOffset", "cutoffMinute", "sort") +
                bool("active") + int("lockFromDay") + synced,
        ),
        SyncTable(
            "mealDefaults", "meal_defaults",
            text("id", "messId", "memberId", "mealTypeId") + int("qty") + synced,
            unique = listOf(listOf("member_id", "meal_type_id")),
        ),
        SyncTable(
            "meals", "meals",
            text("id", "messId", "memberId") + int("day") + text("mealTypeId") + int("qty", "guestQty", "weight") +
                bool("locked") + synced,
            unique = listOf(listOf("member_id", "day", "meal_type_id")),
            indexes = listOf(listOf("mess_id", "day")),
        ),
        SyncTable(
            "mealLocks", "meal_locks",
            text("id", "messId") + int("day") + text("mealTypeId") + int("lockedAt") + synced,
            unique = listOf(listOf("mess_id", "day", "meal_type_id")),
        ),
        SyncTable(
            "periods", "periods",
            text("id", "messId") + int("startDay", "endDay") + text("status", "managerMemberId") + int("closedAt") +
                text("closedBy") + synced,
        ),
        SyncTable(
            "costs", "costs",
            text("id", "messId") + int("day") + text("kind") + int("amount") +
                text("title", "note", "paidByMemberId", "chargedMemberId", "status", "createdBy") + int("createdAt") + synced,
            indexes = listOf(listOf("mess_id", "day")),
        ),
        SyncTable(
            "deposits", "deposits",
            text("id", "messId") + int("day") + text("memberId") + int("amount") +
                text("method", "note", "status", "createdBy") + int("createdAt") + synced,
            indexes = listOf(listOf("mess_id", "day")),
        ),
        SyncTable(
            "duties", "duties",
            text("id", "messId") + int("day") + text("memberId") + synced,
            unique = listOf(listOf("mess_id", "day", "member_id")),
        ),
        SyncTable(
            "periodResults", "period_results",
            text("id", "messId", "periodId", "memberId") +
                int("mealUnits", "mealCost", "sharedCost", "personalCost", "credits", "carryIn", "balance") + synced,
            unique = listOf(listOf("period_id", "member_id")),
        ),
        SyncTable(
            "activity", "activity",
            text("id", "messId", "actorMemberId", "action", "entity", "entityId") +
                listOf(Column("before", ColumnType.JSON), Column("after", ColumnType.JSON)) + int("at", "version"),
            indexes = listOf(listOf("mess_id", "at")),
        ),
    )

    val byKey: Map<String, SyncTable> = all.associateBy { it.key }
}
