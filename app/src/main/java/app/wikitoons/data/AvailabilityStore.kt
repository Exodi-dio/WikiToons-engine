package app.wikitoons.data

import android.content.Context
import java.util.concurrent.TimeUnit

class AvailabilityStore(context: Context) {
    private val preferences = context.getSharedPreferences("title_availability", Context.MODE_PRIVATE)
    private val lifetime = TimeUnit.DAYS.toMillis(3)

    init {
        if (preferences.getInt("version", 0) < 3) {
            preferences.edit().clear().putInt("version", 3).apply()
        }
    }

    fun isHidden(seriesId: String): Boolean {
        val markedAt = preferences.getLong(seriesId, 0)
        return markedAt > 0 && System.currentTimeMillis() - markedAt < lifetime
    }

    fun hide(seriesId: String) {
        preferences.edit().putLong(seriesId, System.currentTimeMillis()).apply()
    }

    fun restore(seriesId: String) {
        preferences.edit().remove(seriesId).apply()
    }
}
