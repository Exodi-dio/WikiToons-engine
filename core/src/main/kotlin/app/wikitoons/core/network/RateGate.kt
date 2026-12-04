package app.wikitoons.core.network

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class RateGate(private val intervalMs: Long) {
    private val mutex = Mutex()
    private var lastRequestAt = 0L

    suspend fun acquire() {
        mutex.withLock {
            val now = System.nanoTime() / 1_000_000
            val wait = intervalMs - (now - lastRequestAt)
            if (lastRequestAt != 0L && wait > 0) delay(wait)
            lastRequestAt = System.nanoTime() / 1_000_000
        }
    }
}
