package app.wikitoons.core.metadata

import org.junit.Assert.assertEquals
import org.junit.Test

class SynopsisCleanerTest {
    @Test
    fun `removes trailing alternate titles and publisher link sections`() {
        val raw = "A hunter returns to save his family.<br><br>Associated Names:<br>Solo Leveling<br>나 혼자만 레벨업<br><br>Original Webtoon: KakaoPage"
        assertEquals("A hunter returns to save his family.", SynopsisCleaner.clean(raw))
    }

    @Test
    fun `keeps normal markdown synopsis text`() {
        assertEquals("A [hero](https://example.test) returns.", SynopsisCleaner.clean("A [hero](https://example.test) returns."))
    }
}
