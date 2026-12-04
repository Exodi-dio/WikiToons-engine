package app.wikitoons.core.match

import java.text.Normalizer
import java.util.Locale

object TitleNormalizer {
    fun normalize(value: String): String {
        val accentsRemoved = Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
        return accentsRemoved
            .lowercase(Locale.ROOT)
            .replace("&", " and ")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
    }

    fun similarity(left: String, right: String): Float {
        val a = normalize(left)
        val b = normalize(right)
        if (a == b) return 1f
        if (a.isEmpty() || b.isEmpty()) return 0f

        var previous = IntArray(b.length + 1) { it }
        for ((index, char) in a.withIndex()) {
            val current = IntArray(b.length + 1)
            current[0] = index + 1
            for (column in 1..b.length) {
                val substitution = previous[column - 1] + if (char == b[column - 1]) 0 else 1
                current[column] = minOf(current[column - 1] + 1, previous[column] + 1, substitution)
            }
            previous = current
        }
        val distance = previous[b.length]
        return 1f - distance.toFloat() / maxOf(a.length, b.length)
    }
}
