package app.wikitoons.provider.bundle

import org.koitharu.kotatsu.parsers.DirectParsersAccess
import org.koitharu.kotatsu.parsers.ParsersBundle
import org.koitharu.kotatsu.parsers.core.ParsersBundleImpl

object ActiveParsers {
    @OptIn(DirectParsersAccess::class)
    val builtIn: ParsersBundle = ParsersBundleImpl

    @Volatile
    var bundle: ParsersBundle = builtIn
        private set

    @Volatile
    var generation: Int = 0
        private set

    @Synchronized
    fun activate(updated: ParsersBundle) {
        if (bundle === updated) return
        bundle = updated
        generation++
    }

    @Synchronized
    fun deactivate(updated: ParsersBundle) {
        if (bundle !== updated || updated === builtIn) return
        bundle = builtIn
        generation++
    }
}
