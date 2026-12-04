package app.wikitoons

import android.app.Application
import app.wikitoons.provider.bundle.ParsersUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient

class WikiToonsApplication : Application() {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        ParsersUpdater(this, OkHttpClient(), applicationScope).start()
    }
}
