package app.mealbook.core.rules

import java.math.BigInteger

/**
 * Splits [total] paisa between [weights] so the parts add up exactly to [total].
 *
 * Largest remainder: every part first gets floor(total * w / W); the paisa left over go
 * one each to the parts with the biggest remainders, ties going to the earlier index.
 * Must give exactly what server/src/rules/split.ts gives (checked by shared/fixtures).
 */
fun split(total: Long, weights: List<Long>): List<Long> {
    require(total >= 0) { "bad total $total" }
    require(weights.all { it >= 0 }) { "weights must not be negative" }
    if (total == 0L) return List(weights.size) { 0L }
    val sum = weights.sum()
    require(sum > 0) { "cannot split money over zero weight" }

    val t = BigInteger.valueOf(total)
    val w = BigInteger.valueOf(sum)
    val parts = LongArray(weights.size)
    val rems = arrayOfNulls<BigInteger>(weights.size)
    var given = 0L
    weights.forEachIndexed { i, weight ->
        val qr = t.multiply(BigInteger.valueOf(weight)).divideAndRemainder(w)
        parts[i] = qr[0].toLong()
        rems[i] = qr[1]
        given += parts[i]
    }
    var left = total - given
    val order = weights.indices.sortedWith { a, b ->
        val c = rems[b]!!.compareTo(rems[a]!!)
        if (c != 0) c else a.compareTo(b)
    }
    for (i in order) {
        if (left == 0L) break
        parts[i] += 1
        left -= 1
    }
    return parts.toList()
}
