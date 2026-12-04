package app.wikitoons.provider.bundle

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import app.wikitoons.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.buffer
import okio.sink
import org.koitharu.kotatsu.parsers.ParsersApi
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class ParsersUpdater(
    context: Context,
    private val httpClient: OkHttpClient,
    private val scope: CoroutineScope,
) {
    private val appContext = context.applicationContext
    private val state: SharedPreferences = appContext.getSharedPreferences("parsers_bundle", Context.MODE_PRIVATE)
    private val mutex = Mutex()
    private val isSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
    private val store by lazy {
        ParserBundleStore(
            root = File(appContext.codeCacheDir, "parsers"),
            trustedKeys = ParsersManifest.readKeys(BuildConfig.PARSERS_BUNDLE_KEY),
            parent = checkNotNull(javaClass.classLoader),
        )
    }

    fun start() {
        if (!isSupported) return
        scope.launch {
            restoreKept()
            check()
        }
    }

    suspend fun checkNow(): Boolean = check(minAge = 0)

    suspend fun afterParserFailure(failedGeneration: Int): Boolean {
        if (ActiveParsers.generation != failedGeneration) return true
        return check(minAge = TimeUnit.MINUTES.toMillis(5))
    }

    private suspend fun check(minAge: Long = TimeUnit.HOURS.toMillis(1)): Boolean {
        if (!isSupported) return false
        return try {
            withContext(Dispatchers.IO) {
                mutex.withLock {
                    val age = System.currentTimeMillis() - state.getLong(KEY_LAST_CHECK, 0)
                    if (minAge > 0 && age in 0 until minAge) return@withLock false
                    state.edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
                    update()
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Parser update skipped", error)
            false
        }
    }

    private fun update(): Boolean {
        val envelope = fetchManifest() ?: return false
        val manifest = store.readManifest(envelope)
        if (manifest.api != ParsersApi.VERSION || manifest.minSdk > Build.VERSION.SDK_INT ||
            manifest.version <= ActiveParsers.bundle.version || isRejected(manifest.version)
        ) return false

        val download = store.newDownloadFile()
        try {
            fetchArchive(manifest, download)
            store.install(envelope, download)
        } finally {
            download.delete()
        }
        val updated = try {
            store.load(manifest.version)
        } catch (error: Throwable) {
            reject(manifest.version)
            throw IOException("Cannot load parser bundle ${manifest.revision}", error)
        }
        state.edit().putLong(KEY_ACTIVE, manifest.version).apply()
        ActiveParsers.activate(updated)
        store.deleteAllExcept(manifest.version)
        return true
    }

    private fun restoreKept() {
        val version = state.getLong(KEY_ACTIVE, 0)
        if (version <= ActiveParsers.builtIn.version || isRejected(version) || !store.has(version)) return
        try {
            ActiveParsers.activate(store.load(version))
            store.deleteAllExcept(version)
        } catch (error: Throwable) {
            Log.w(TAG, "Using built-in parsers", error)
            reject(version)
            ActiveParsers.deactivate(ActiveParsers.bundle)
        }
    }

    private fun fetchManifest(): ByteArray? {
        val request = Request.Builder()
            .url("${BuildConfig.PARSERS_BUNDLE_URL.trimEnd('/')}/parsers-v${ParsersApi.VERSION}.json")
            .cacheControl(CacheControl.FORCE_NETWORK)
            .build()
        httpClient.newBuilder().callTimeout(10, TimeUnit.SECONDS).build().newCall(request).execute().use {
            if (!it.isSuccessful) return null
            val source = it.body.source()
            source.request(ParsersManifest.MAX_ENVELOPE_SIZE + 1L)
            if (source.buffer.size > ParsersManifest.MAX_ENVELOPE_SIZE) throw IOException("Manifest is too large")
            return source.buffer.readByteArray()
        }
    }

    private fun fetchArchive(manifest: ParsersManifest, target: File) {
        val request = Request.Builder()
            .url("${BuildConfig.PARSERS_BUNDLE_URL.trimEnd('/')}/${manifest.file}")
            .cacheControl(CacheControl.Builder().noStore().build())
            .build()
        httpClient.newBuilder().callTimeout(120, TimeUnit.SECONDS).build().newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Parser archive returned HTTP ${response.code}")
            val source = response.body.source()
            target.sink().buffer().use { sink ->
                var total = 0L
                while (true) {
                    val read = source.read(sink.buffer, 64 * 1024L)
                    if (read < 0) break
                    total += read
                    if (total > manifest.size) throw IOException("Parser archive exceeds its signed size")
                    sink.emitCompleteSegments()
                }
            }
        }
    }

    private fun isRejected(version: Long): Boolean = state.getStringSet(KEY_REJECTED, emptySet())
        .orEmpty().contains(version.toString())

    private fun reject(version: Long) {
        val rejected = state.getStringSet(KEY_REJECTED, emptySet()).orEmpty() + version.toString()
        state.edit().putStringSet(KEY_REJECTED, rejected).remove(KEY_ACTIVE).apply()
    }

    private companion object {
        const val TAG = "WikiToonsParsers"
        const val KEY_ACTIVE = "active"
        const val KEY_LAST_CHECK = "last_check"
        const val KEY_REJECTED = "rejected"
    }
}
