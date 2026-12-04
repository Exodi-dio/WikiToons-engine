package app.wikitoons.provider

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

class AppCookieJar : CookieJar {
    private val cookies = HashMap<CookieKey, Cookie>()

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val expired = cookies.filterValues { it.expiresAt < now }.keys
        expired.forEach(cookies::remove)
        return cookies.values.filter { it.matches(url) }
    }

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        cookies.forEach { cookie ->
            val key = CookieKey(cookie.domain, cookie.path, cookie.name)
            if (cookie.expiresAt < System.currentTimeMillis()) this.cookies.remove(key)
            else this.cookies[key] = cookie
        }
    }

    private data class CookieKey(val domain: String, val path: String, val name: String)
}
