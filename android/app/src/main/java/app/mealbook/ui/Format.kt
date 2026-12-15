package app.mealbook.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import app.mealbook.R
import app.mealbook.core.Dates
import app.mealbook.core.api.ErrorCodes
import app.mealbook.core.model.Role
import app.mealbook.sync.Api
import app.mealbook.sync.ApiResult

/** "Tue, 15 Dec" / "মঙ্গল, ১৫ ডিসে." */
@Composable
@ReadOnlyComposable
fun dayLabel(day: Int, withYear: Boolean = false): String {
    val d = Dates.ymd(day)
    val week = stringArrayResource(R.array.weekdays_short)[Dates.weekdayFromSaturday(day)]
    val month = stringArrayResource(R.array.months_short)[d.month - 1]
    val text = if (withYear) "$week, ${d.day} $month ${d.year}" else "$week, ${d.day} $month"
    return digits(text)
}

/** Minutes after midnight as a clock time: "9:00 AM" / "সকাল ৯:০০". */
@Composable
@ReadOnlyComposable
fun clockTime(minute: Int): String {
    val h = minute / 60
    val m = minute % 60
    val h12 = if (h % 12 == 0) 12 else h % 12
    val part = when (h) {
        in 4..11 -> R.string.time_morning
        in 12..14 -> R.string.time_noon
        in 15..17 -> R.string.time_afternoon
        in 18..19 -> R.string.time_evening
        else -> R.string.time_night
    }
    return digits(stringResource(R.string.clock_time, stringResource(part), h12.toString(), m.toString().padStart(2, '0'), if (h < 12) "AM" else "PM"))
}

/** When members stop changing a meal: "9:00 AM" or "10:00 PM the day before". */
@Composable
@ReadOnlyComposable
fun cutoffText(cutoffDayOffset: Int, cutoffMinute: Int): String =
    if (cutoffDayOffset < 0) stringResource(R.string.cutoff_day_before, clockTime(cutoffMinute)) else clockTime(cutoffMinute)

@Composable
@ReadOnlyComposable
fun roleName(role: Role): String = stringResource(
    when (role) {
        Role.OWNER -> R.string.role_owner
        Role.MANAGER -> R.string.role_manager
        Role.MEMBER -> R.string.role_member
    },
)

/** The words for a server error code, in the phone's language. Unknown codes get a general line. */
@Composable
@ReadOnlyComposable
fun errorText(code: String): String = stringResource(errorRes(code))

fun errorRes(code: String): Int = when (code) {
    ErrorCodes.FORBIDDEN -> R.string.err_forbidden
    ErrorCodes.NOT_FOUND -> R.string.err_not_found
    ErrorCodes.INVALID -> R.string.err_invalid
    ErrorCodes.CONFLICT -> R.string.err_conflict
    ErrorCodes.MESS_FULL -> R.string.err_mess_full
    ErrorCodes.OWNER_MUST_TRANSFER -> R.string.err_owner_must_transfer
    ErrorCodes.NEEDS_ACCOUNT -> R.string.err_needs_account
    ErrorCodes.RATE_LIMITED -> R.string.err_rate_limited
    ErrorCodes.AFTER_CUTOFF -> R.string.err_after_cutoff
    ErrorCodes.MONTH_CLOSED -> R.string.err_month_closed
    ErrorCodes.OUT_OF_RANGE -> R.string.err_out_of_range
    ErrorCodes.UNAUTHORIZED -> R.string.err_unauthorized
    Api.BAD_ADDRESS -> R.string.err_bad_address
    Api.BAD_RESPONSE -> R.string.err_bad_response
    else -> R.string.err_general
}

/** What went wrong with a call that needed the server there and then. */
@Composable
@ReadOnlyComposable
fun failureText(r: ApiResult<*>): String = when (r) {
    is ApiResult.Ok -> ""
    is ApiResult.Offline -> stringResource(R.string.err_offline)
    is ApiResult.Failed -> errorText(r.error).replaceFirstChar { it.uppercaseChar() }
}

/** "just now", "5 min ago", "3 h ago", or the date. */
@Composable
@ReadOnlyComposable
fun agoText(then: Long, now: Long): String {
    val min = (now - then) / 60_000
    return when {
        min < 1 -> stringResource(R.string.just_now)
        min < 60 -> stringResource(R.string.minutes_ago, num(min))
        min < 24 * 60 -> stringResource(R.string.hours_ago, num(min / 60))
        else -> dayLabel(app.mealbook.core.rules.Cutoff.dhakaDay(then))
    }
}
