package app.mealbook.core

import java.util.UUID

object Ids {
    /** A new random id (UUID v4, lowercase), made on the phone so rows can be created offline. */
    fun newId(): String = UUID.randomUUID().toString()
}

/** Invite codes: 8 characters from an alphabet without look-alikes (no 0, 1, I, L, O). */
object InviteCodes {
    const val ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"
    const val LENGTH = 8

    private fun isCode(word: String) = word.length == LENGTH && word.all { it in ALPHABET }

    /**
     * Finds the code in whatever the person typed or pasted: the code alone ("k7q2 m9xa"), or a
     * whole shared message. In a message, the word after "code" or "কোড" wins, then a word with
     * a digit in it (a plain English word can look like a code), then any code-like word.
     */
    fun find(text: String): String? {
        val upper = text.uppercase()
        val squeezed = upper.filter { !it.isWhitespace() && it != '-' }
        if (isCode(squeezed)) return squeezed
        val words = upper.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        // A code may be written in two halves, as the app shows it: "K7Q2-M9XA" or "K7Q2 M9XA".
        fun halvesAt(i: Int): String? =
            if (i + 1 < words.size && words[i].length == LENGTH / 2 && words[i + 1].length == LENGTH / 2) words[i] + words[i + 1] else null
        val afterLabel = words.indices.firstNotNullOfOrNull { i ->
            if ((words[i] == "CODE" || words[i] == "কোড") && i + 1 < words.size) listOfNotNull(words[i + 1], halvesAt(i + 1)).firstOrNull(::isCode) else null
        }
        if (afterLabel != null) return afterLabel
        val candidates = words.filter(::isCode) + words.indices.mapNotNull(::halvesAt).filter(::isCode)
        return candidates.firstOrNull { w -> w.any { it.isDigit() } } ?: candidates.firstOrNull()
    }

    /** How the app shows a code: two halves, easier to read out ("K7Q2-M9XA"). */
    fun display(code: String): String = code.chunked(LENGTH / 2).joinToString("-")
}
