package app.wikitoons.provider

import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.model.ParserMangaSource
import java.io.IOException

class ParserHeadersInterceptor : Interceptor {
    lateinit var context: WikiToonsLoaderContext

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val source = request.tag(MangaSource::class.java) as? ParserMangaSource
        val parser = source?.let { context.parsers.newParser(it, context) }
        val headers = request.headers.newBuilder()
        parser?.getRequestHeaders()?.forEach { (name, value) ->
            if (headers[name] == null) headers.add(name, value)
        }
        if (headers["User-Agent"] == null) headers["User-Agent"] = context.getDefaultUserAgent()
        if (parser != null && headers["Referer"] == null) headers["Referer"] = "https://${parser.domain}/"
        val updated = request.newBuilder().headers(headers.build()).build()
        if (parser == null) return chain.proceed(updated)
        return try {
            parser.intercept(ProxyChain(chain, updated))
        } catch (error: IOException) {
            throw error
        } catch (error: Exception) {
            throw IOException("Parser request failed: ${error.message}", error)
        }
    }

    private class ProxyChain(
        private val delegate: Interceptor.Chain,
        private val updated: Request,
    ) : Interceptor.Chain by delegate {
        override fun request(): Request = updated
    }
}
