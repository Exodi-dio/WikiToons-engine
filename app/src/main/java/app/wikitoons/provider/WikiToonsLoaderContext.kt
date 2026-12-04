package app.wikitoons.provider

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Base64
import app.wikitoons.provider.bundle.ActiveParsers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import org.koitharu.kotatsu.parsers.MangaLoaderContext
import org.koitharu.kotatsu.parsers.ParsersBundle
import org.koitharu.kotatsu.parsers.bitmap.Bitmap
import org.koitharu.kotatsu.parsers.config.MangaSourceConfig
import org.koitharu.kotatsu.parsers.model.MangaSource
import java.util.Locale

class WikiToonsLoaderContext(
    private val androidContext: Context,
    override val httpClient: OkHttpClient,
    override val cookieJar: AppCookieJar,
) : MangaLoaderContext() {
    override val parsers: ParsersBundle
        get() = ActiveParsers.bundle

    override suspend fun evaluateJs(script: String): String? {
        throw UnsupportedOperationException("JavaScript evaluation is not available")
    }

    override suspend fun evaluateJs(baseUrl: String, script: String, timeout: Long): String? {
        throw UnsupportedOperationException("JavaScript evaluation is not available")
    }

    override fun getDefaultUserAgent(): String =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    override fun getConfig(source: MangaSource): MangaSourceConfig = SourceConfig(androidContext, source)

    override fun encodeBase64(data: ByteArray): String = Base64.encodeToString(data, Base64.NO_WRAP)

    override fun decodeBase64(data: String): ByteArray = Base64.decode(data, Base64.DEFAULT)

    override fun getPreferredLocales(): List<Locale> = listOf(Locale.ENGLISH)

    override fun redrawImageResponse(response: Response, redraw: (image: Bitmap) -> Bitmap): Response {
        val decoded = BitmapFactory.decodeStream(response.body.byteStream())
            ?: throw IllegalArgumentException("Unsupported page image")
        return BitmapWrapper.create(decoded).use { source ->
            (redraw(source) as BitmapWrapper).use { result ->
                val buffer = Buffer()
                result.compressTo(buffer.outputStream())
                response.newBuilder()
                    .body(buffer.asResponseBody("image/png".toMediaType()))
                    .build()
            }
        }
    }

    override fun createBitmap(width: Int, height: Int): Bitmap = BitmapWrapper.create(width, height)
}
