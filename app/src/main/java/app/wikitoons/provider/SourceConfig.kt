package app.wikitoons.provider

import android.content.Context
import org.koitharu.kotatsu.parsers.config.ConfigKey
import org.koitharu.kotatsu.parsers.config.MangaSourceConfig
import org.koitharu.kotatsu.parsers.model.MangaSource

class SourceConfig(context: Context, source: MangaSource) : MangaSourceConfig {
    private val preferences = context.getSharedPreferences("source_${source.name}", Context.MODE_PRIVATE)

    @Suppress("UNCHECKED_CAST")
    override fun <T> get(key: ConfigKey<T>): T = when (key) {
        is ConfigKey.Domain -> preferences.getString(key.key, key.defaultValue)?.trim()
            ?.takeIf { it.isNotEmpty() } ?: key.defaultValue
        else -> key.defaultValue
    } as T
}
