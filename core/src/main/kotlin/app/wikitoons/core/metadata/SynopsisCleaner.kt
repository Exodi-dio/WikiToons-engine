package app.wikitoons.core.metadata

object SynopsisCleaner {
    private val trailingHeading = Regex(
        "(?im)^\\s*(?:associated names?|alternative names?|alternate names?|other names?|original names?|original (?:webtoon|web novel|novel)|official translations?|translations?|links?|japanese|korean|chinese)(?:\\s*:.*)?$",
    )
    private val referenceLink = Regex("(?im)^\\s*\\[[^]]+]:\\s*https?://\\S+\\s*$")

    fun clean(raw: String): String {
        var text = raw.replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</p\\s*>"), "\n\n")
            .replace(Regex("<[^>]+>"), "")
            .replace(Regex("!\\[[^]]*]\\([^)]+\\)"), "")
            .replace(Regex("\\[([^]]+)]\\([^)]+\\)"), "$1")
            .replace("**", "")
            .replace("__", "")
            .replace(Regex("\\[/?(?:b|i|u|spoiler)(?:=[^]]+)?]", RegexOption.IGNORE_CASE), "")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&rsquo;", "'")
            .replace("&amp;", "&")
            .replace("&nbsp;", " ")
            .trim()

        val lines = text.lines().filterNot { referenceLink.matches(it) }
        val cut = lines.indexOfFirst { trailingHeading.matches(it) || it.trim() == "---" }
        if (cut >= 0) text = lines.take(cut).joinToString("\n") else text = lines.joinToString("\n")
        text = text.replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
        if (text.length <= 1800) return text

        val shortened = text.take(1800)
        val sentenceEnd = shortened.lastIndexOfAny(charArrayOf('.', '!', '?'))
        return (if (sentenceEnd > 900) shortened.take(sentenceEnd + 1) else shortened.trimEnd()) + "…"
    }
}
