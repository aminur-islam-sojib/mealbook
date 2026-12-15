package app.mealbook.core

import app.mealbook.core.model.*
import app.mealbook.core.rules.*
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/** Reads ../shared/fixtures, the same files the server tests use. */
object Fixtures {
    private val root = File(System.getProperty("fixtures") ?: error("run through Gradle: the fixtures path is not set"))

    fun read(path: String): JsonObject = Json.parseToJsonElement(File(root, path).readText()).jsonObject

    fun files(dir: String): List<String> =
        File(root, dir).listFiles { f -> f.name.endsWith(".json") }!!.map { "$dir/${it.name}" }.sorted()

    fun month(o: JsonObject): MonthIn = MonthIn(
        period = o.obj("period").let { DayRange(it.int("startDay"), it.int("endDay")) },
        sharedSplit = SharedSplit.valueOf(o.str("sharedSplit")),
        members = o.list("members").map { MemberIn(it.str("id"), it.str("name"), it.int("joinedDay"), it.intOrNull("leftDay")) },
        meals = o.list("meals").map {
            MealIn(it.str("memberId"), it.int("day"), it.int("qty"), it.int("guestQty"), it.int("weight"), it.bool("locked"))
        },
        costs = o.list("costs").map {
            CostIn(
                id = it.str("id"), day = it.int("day"), kind = CostKind.valueOf(it.str("kind")), amount = it.long("amount"),
                paidBy = it.strOrNull("paidBy"), chargedTo = it.strOrNull("chargedTo"),
                status = EntryStatus.valueOf(it.str("status")), title = it.strOrNull("title") ?: "",
            )
        },
        deposits = o.list("deposits").map {
            DepositIn(it.str("id"), it.str("memberId"), it.int("day"), it.long("amount"), EntryStatus.valueOf(it.str("status")))
        },
        carryIn = o.obj("carryIn").mapValues { it.value.jsonPrimitive.long },
    )

    fun result(o: JsonObject): MonthResult = MonthResult(
        totalBazar = o.long("totalBazar"),
        totalUnits = o.long("totalUnits"),
        totalShared = o.long("totalShared"),
        cashInHand = o.long("cashInHand"),
        mealRatePaisa = o["mealRatePaisa"].let { if (it == null || it is JsonNull) null else it.jsonPrimitive.long },
        warnings = o["warnings"]!!.jsonArray.map { HisabWarning.valueOf(it.jsonPrimitive.content) },
        lines = o.list("lines").map {
            MemberLine(
                it.str("memberId"), it.long("mealUnits"), it.long("mealCost"), it.long("sharedCost"),
                it.long("personalCost"), it.long("credits"), it.long("carryIn"), it.long("balance"),
            )
        },
    )
}

fun JsonObject.obj(k: String): JsonObject = this[k]!!.jsonObject
fun JsonObject.list(k: String): List<JsonObject> = this[k]!!.jsonArray.map { it.jsonObject }
fun JsonObject.str(k: String): String = this[k]!!.jsonPrimitive.content
fun JsonObject.int(k: String): Int = this[k]!!.jsonPrimitive.int
fun JsonObject.long(k: String): Long = this[k]!!.jsonPrimitive.long
fun JsonObject.bool(k: String): Boolean = this[k]!!.jsonPrimitive.content.toBooleanStrict()
fun JsonObject.intOrNull(k: String): Int? = this[k].orNull()?.jsonPrimitive?.int
fun JsonObject.strOrNull(k: String): String? = this[k].orNull()?.jsonPrimitive?.content
private fun JsonElement?.orNull(): JsonElement? = if (this == null || this is JsonNull) null else this
