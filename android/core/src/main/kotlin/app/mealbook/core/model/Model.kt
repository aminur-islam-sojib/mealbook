package app.mealbook.core.model

// Plain data for the hisab rules. Money is whole paisa (Long), days are epoch days,
// meal weights are hundredths (50 = 0.5 meal, 100 = 1 meal). Mirrors server/src/rules/model.ts.

enum class Role { OWNER, MANAGER, MEMBER }

enum class CostKind { BAZAR, SHARED, PERSONAL }

enum class EntryStatus { PENDING, APPROVED, REJECTED }

enum class SharedSplit { EQUAL, BY_DAYS }

enum class HisabWarning { BAZAR_WITHOUT_MEALS, SHARED_WITHOUT_MEMBERS }

data class DayRange(val startDay: Int, val endDay: Int)

data class MemberIn(val id: String, val name: String, val joinedDay: Int, val leftDay: Int?)

data class MealIn(
    val memberId: String,
    val day: Int,
    val qty: Int,
    val guestQty: Int,
    val weight: Int,
    val locked: Boolean,
)

data class CostIn(
    val id: String,
    val day: Int,
    val kind: CostKind,
    val amount: Long,
    /** null = paid from the mess fund; a member id = paid from that member's own pocket. */
    val paidBy: String?,
    /** Only for PERSONAL costs: the member who is charged. */
    val chargedTo: String?,
    val status: EntryStatus,
    val title: String = "",
)

data class DepositIn(
    val id: String,
    val memberId: String,
    val day: Int,
    /** Negative = money given back to the member (a refund). */
    val amount: Long,
    val status: EntryStatus,
)

data class MonthIn(
    val period: DayRange,
    val sharedSplit: SharedSplit,
    val members: List<MemberIn>,
    val meals: List<MealIn>,
    val costs: List<CostIn>,
    val deposits: List<DepositIn>,
    /** Balance brought in from the previous month, by member id. Missing = 0. */
    val carryIn: Map<String, Long>,
)

data class MemberLine(
    val memberId: String,
    val mealUnits: Long,
    val mealCost: Long,
    val sharedCost: Long,
    val personalCost: Long,
    val credits: Long,
    val carryIn: Long,
    val balance: Long,
)

data class MonthResult(
    val totalBazar: Long,
    val totalUnits: Long,
    val totalShared: Long,
    val cashInHand: Long,
    /** Paisa per full meal, rounded half up; null when nobody ate. */
    val mealRatePaisa: Long?,
    val warnings: List<HisabWarning>,
    val lines: List<MemberLine>,
)
