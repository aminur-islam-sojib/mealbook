@file:OptIn(ExperimentalSerializationApi::class)

package app.mealbook.core.api

import app.mealbook.core.model.CostKind
import app.mealbook.core.model.SharedSplit
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

// The changes a phone sends (ARCHITECTURE section 8.1). Each payload matches its zod schema
// in server/src/ops/op-schemas.ts; shared/api/examples/ops-*.json has one of each.

sealed interface Op

enum class DepositMethod { CASH, BKASH, NAGAD, ROCKET, BANK, OTHER }

/** What Approve and Reject point at. */
enum class EntryKind { COST, DEPOSIT }

@Serializable
data class SetMeal(val memberId: String, val day: Int, val mealTypeId: String, val qty: Int, val guestQty: Int = 0) : Op

@Serializable
data class SetMealsRange(val memberId: String, val fromDay: Int, val toDay: Int, val mealTypeIds: List<String>, val qty: Int) : Op

@Serializable
data class SetDefault(val memberId: String, val mealTypeId: String, val qty: Int) : Op

@Serializable
data class AddCost(
    val id: String,
    val day: Int,
    val kind: CostKind,
    val amount: Long,
    val title: String,
    val note: String = "",
    /** null = paid from the mess fund. */
    val paidByMemberId: String?,
    /** PERSONAL only: who is charged. */
    val chargedMemberId: String? = null,
) : Op

@Serializable
data class EditCost(
    val id: String,
    val day: Int,
    val kind: CostKind,
    val amount: Long,
    val title: String,
    val note: String = "",
    val paidByMemberId: String?,
    val chargedMemberId: String? = null,
) : Op

@Serializable
data class DeleteCost(val id: String) : Op

@Serializable
data class AddDeposit(
    val id: String,
    val day: Int,
    val memberId: String,
    /** Negative = a refund. */
    val amount: Long,
    val method: DepositMethod,
    val note: String = "",
) : Op

@Serializable
data class EditDeposit(
    val id: String,
    val day: Int,
    val memberId: String,
    val amount: Long,
    val method: DepositMethod,
    val note: String = "",
) : Op

@Serializable
data class DeleteDeposit(val id: String) : Op

@Serializable
data class Approve(val entity: EntryKind, val id: String) : Op

@Serializable
data class Reject(val entity: EntryKind, val id: String) : Op

@Serializable
data class SetDuty(val day: Int, val memberId: String) : Op

@Serializable
data class ClearDuty(val day: Int, val memberId: String) : Op

@Serializable
data class AddMemberWithoutApp(
    /** Made by the phone, so the member exists on this phone at once, even offline. */
    val id: String,
    val name: String,
    /** Default: today on the server. */
    @EncodeDefault(EncodeDefault.Mode.NEVER) val joinedDay: Int? = null,
) : Op

@Serializable
data class RenameMember(val memberId: String, val name: String) : Op

@Serializable
data class AddMealType(val id: String, val name: String, val weight: Int, val cutoffDayOffset: Int, val cutoffMinute: Int) : Op

@Serializable
data class EditMealType(
    val mealTypeId: String,
    val name: String,
    val weight: Int,
    val cutoffDayOffset: Int,
    val cutoffMinute: Int,
    val sort: Int,
    val active: Boolean,
) : Op

@Serializable
data class EditMessSettings(val name: String, val sharedSplit: SharedSplit, val monthStartDay: Int) : Op

/** Op names on the wire, and their JSON. */
object Ops {
    /** The name the server knows the op by. An exhaustive `when`, so a new op can't be forgotten here. */
    fun typeOf(op: Op): String = when (op) {
        is SetMeal -> "SetMeal"
        is SetMealsRange -> "SetMealsRange"
        is SetDefault -> "SetDefault"
        is AddCost -> "AddCost"
        is EditCost -> "EditCost"
        is DeleteCost -> "DeleteCost"
        is AddDeposit -> "AddDeposit"
        is EditDeposit -> "EditDeposit"
        is DeleteDeposit -> "DeleteDeposit"
        is Approve -> "Approve"
        is Reject -> "Reject"
        is SetDuty -> "SetDuty"
        is ClearDuty -> "ClearDuty"
        is AddMemberWithoutApp -> "AddMemberWithoutApp"
        is RenameMember -> "RenameMember"
        is AddMealType -> "AddMealType"
        is EditMealType -> "EditMealType"
        is EditMessSettings -> "EditMessSettings"
    }

    private val serializers: Map<String, KSerializer<out Op>> = mapOf(
        "SetMeal" to SetMeal.serializer(),
        "SetMealsRange" to SetMealsRange.serializer(),
        "SetDefault" to SetDefault.serializer(),
        "AddCost" to AddCost.serializer(),
        "EditCost" to EditCost.serializer(),
        "DeleteCost" to DeleteCost.serializer(),
        "AddDeposit" to AddDeposit.serializer(),
        "EditDeposit" to EditDeposit.serializer(),
        "DeleteDeposit" to DeleteDeposit.serializer(),
        "Approve" to Approve.serializer(),
        "Reject" to Reject.serializer(),
        "SetDuty" to SetDuty.serializer(),
        "ClearDuty" to ClearDuty.serializer(),
        "AddMemberWithoutApp" to AddMemberWithoutApp.serializer(),
        "RenameMember" to RenameMember.serializer(),
        "AddMealType" to AddMealType.serializer(),
        "EditMealType" to EditMealType.serializer(),
        "EditMessSettings" to EditMessSettings.serializer(),
    )

    /** Every op type, in the server's order. */
    val TYPES: List<String> = serializers.keys.toList()

    @Suppress("UNCHECKED_CAST")
    fun encode(op: Op): JsonElement =
        ApiJson.encodeToJsonElement(serializers.getValue(typeOf(op)) as KSerializer<Op>, op)

    /** Null for a type this app doesn't know. */
    fun decode(type: String, payload: JsonElement): Op? =
        serializers[type]?.let { ApiJson.decodeFromJsonElement(it, payload) }

    fun envelope(opId: String, op: Op): OpEnvelope = OpEnvelope(opId, typeOf(op), encode(op))
}
