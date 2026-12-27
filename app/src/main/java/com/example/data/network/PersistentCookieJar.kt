package com.example.data.network

import android.webkit.CookieManager
import com.example.data.local.PreferencesRepository
import com.example.data.model.StoredCookie
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap

class PersistentCookieJar(
    private val preferencesRepository: PreferencesRepository
) : CookieJar {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cookieStore = ConcurrentHashMap<String, Cookie>()

    @Volatile
    private var loaded = false

    @Volatile
    private var webViewActiveInProcess = false

    fun markWebViewActive() {
        webViewActiveInProcess = true
    }

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val stored = runBlocking(Dispatchers.IO) { preferencesRepository.loadCookies() }
            val now = System.currentTimeMillis()
            var hadDuplicates = false
            stored.filter { it.expiresAt > now && it.value.isNotEmpty() }.forEach { sc ->
                val builder = Cookie.Builder()
                    .name(sc.name)
                    .value(sc.value)
                    .path(sc.path)
                    .expiresAt(sc.expiresAt)
                if (sc.hostOnly) builder.hostOnlyDomain(sc.domain) else builder.domain(sc.domain)
                if (sc.secure) builder.secure()
                if (sc.httpOnly) builder.httpOnly()
                val cookie = runCatching { builder.build() }.getOrNull()
                if (cookie != null) {
                    if (removeSiblingDomainDuplicates(cookie)) {
                        hadDuplicates = true
                    }
                    cookieStore[cookieKey(cookie)] = cookie
                }
            }
            loaded = true
            if (hadDuplicates) {
                persistAsync()
            }
        }
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        ensureLoaded()
        val now = System.currentTimeMillis()
        val currentlyLoggedIn = getLoggedInUsername() != null
        val isGuestCookieBatch = cookies.any { cookie ->
            isByrDomain(cookie.domain) &&
                isUserIdCookieName(cookie.name) &&
                cookie.value.equals("guest", ignoreCase = true)
        }
        var changed = false
        cookies.forEach { cookie ->
            if (currentlyLoggedIn && isByrDomain(cookie.domain)) {
                // Prevent anonymous/public endpoints (e.g. RSS, widgets, guest redirects) from
                // clobbering an active user's UTMPUSERID, UTMPKEY, UTMPNUM, or PASSWORD cookies
                if (isGuestCookieBatch && isByrAuthCookieName(cookie.name)) {
                    return@forEach
                }
                if (isUserIdCookieName(cookie.name) && cookie.value.equals("guest", ignoreCase = true)) {
                    return@forEach
                }
                // Never allow a transient response to wipe the auto-login PASSWORD cookie;
                // only explicit logout (clearAll) should remove it.
                if (isPasswordCookieName(cookie.name) && (cookie.expiresAt < now || cookie.value.isEmpty())) {
                    return@forEach
                }
            }
            val key = cookieKey(cookie)
            if (cookie.expiresAt < now || cookie.value.isEmpty()) {
                if (cookieStore.remove(key) != null) changed = true
                if (removeSiblingDomainDuplicates(cookie)) changed = true
            } else {
                removeSiblingDomainDuplicates(cookie)
                cookieStore[key] = cookie
                changed = true
            }
        }
        if (changed) {
            persistAsync()
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        ensureLoaded()
        val now = System.currentTimeMillis()
        val matched = mutableListOf<Cookie>()
        val expiredKeys = mutableListOf<String>()
        cookieStore.forEach { (key, cookie) ->
            if (cookie.expiresAt < now) {
                expiredKeys.add(key)
            } else if (cookie.matches(url) || matchesSiblingByrHost(cookie, url)) {
                matched.add(cookie)
            }
        }
        if (expiredKeys.isNotEmpty()) {
            expiredKeys.forEach { cookieStore.remove(it) }
            persistAsync()
        }
        val deduped = LinkedHashMap<String, Cookie>(matched.size)
        matched.forEach { cookie ->
            val existing = deduped[cookie.name]
            val currentExact = cookie.matches(url)
            val existingExact = existing?.matches(url) == true
            if (existing == null ||
                (currentExact && !existingExact) ||
                (currentExact == existingExact && cookie.hostOnly && !existing.hostOnly) ||
                (currentExact == existingExact && cookie.domain.length > existing.domain.length)
            ) {
                deduped[cookie.name] = cookie
            }
        }
        return deduped.values.toList()
    }

    private fun matchesSiblingByrHost(cookie: Cookie, url: HttpUrl): Boolean {
        if (!isByrDomain(url.host) || !isByrDomain(cookie.domain)) return false
        if (cookie.secure && !url.isHttps) return false
        return url.encodedPath.startsWith(cookie.path)
    }

    fun getLoggedInUsername(): String? {
        ensureLoaded()
        val now = System.currentTimeMillis()
        val userCookie = cookieStore.values.firstOrNull { cookie ->
            cookie.expiresAt > now &&
                isByrDomain(cookie.domain) &&
                isUserIdCookieName(cookie.name) &&
                cookie.value.isNotBlank() &&
                !cookie.value.equals("guest", ignoreCase = true)
        } ?: return null
        return runCatching { URLDecoder.decode(userCookie.value, "UTF-8") }
            .getOrDefault(userCookie.value)
            .trim()
            .takeIf { it.isNotBlank() && !it.equals("guest", ignoreCase = true) }
    }

    fun hasPasswordCookie(): Boolean {
        ensureLoaded()
        val now = System.currentTimeMillis()
        return cookieStore.values.any { cookie ->
            cookie.expiresAt > now &&
                isByrDomain(cookie.domain) &&
                cookie.value.isNotBlank() &&
                isPasswordCookieName(cookie.name)
        }
    }

    fun hasAuthCookie(): Boolean {
        ensureLoaded()
        val now = System.currentTimeMillis()
        val hasRealUser = getLoggedInUsername() != null
        val hasPasswordOrKey = cookieStore.values.any { cookie ->
            cookie.expiresAt > now &&
                isByrDomain(cookie.domain) &&
                cookie.value.isNotBlank() &&
                (isPasswordCookieName(cookie.name) || isKeyCookieName(cookie.name))
        }
        return hasRealUser && hasPasswordOrKey
    }

    fun importFromWebView(url: String = "https://bbs.byr.cn", force: Boolean = false): Boolean {
        if (!force && !webViewActiveInProcess) return false
        ensureLoaded()
        val urlsToCheck = linkedSetOf(
            url,
            "https://bbs.byr.cn",
            "https://bbs.byr.cn/n/",
            "https://m.byr.cn",
            "https://byr.cn"
        )
        val parsedPairs = LinkedHashMap<String, String>()
        urlsToCheck.forEach { target ->
            val rawHeader = runCatching { CookieManager.getInstance().getCookie(target) }.getOrNull()
            if (!rawHeader.isNullOrBlank()) {
                rawHeader.split(";").map { it.trim() }.filter { it.contains("=") }.forEach { pair ->
                    val idx = pair.indexOf('=')
                    val name = pair.substring(0, idx).trim()
                    val value = pair.substring(idx + 1).trim()
                    if (name.isNotBlank() && value.isNotBlank()) {
                        parsedPairs[name] = value
                    }
                }
            }
        }
        if (parsedPairs.isEmpty()) return false

        val currentlyLoggedIn = getLoggedInUsername() != null
        val webViewIsGuest = parsedPairs.entries.any { (name, value) ->
            isUserIdCookieName(name) && value.equals("guest", ignoreCase = true)
        }
        if (currentlyLoggedIn && webViewIsGuest) {
            return false
        }

        val oneYearFromNow = System.currentTimeMillis() + 365L * 24L * 3600L * 1000L
        var changed = false
        parsedPairs.forEach { (name, value) ->
            val existingSameValue = cookieStore.values.any {
                it.name == name && it.value == value && isByrDomain(it.domain)
            }
            val cookie = runCatching {
                Cookie.Builder()
                    .name(name)
                    .value(value)
                    .domain("byr.cn")
                    .path("/")
                    .expiresAt(oneYearFromNow)
                    .build()
            }.getOrNull() ?: return@forEach

            val removedDup = removeSiblingDomainDuplicates(cookie)
            val prev = cookieStore.put(cookieKey(cookie), cookie)
            if (!existingSameValue || removedDup || prev == null || prev.value != value) {
                changed = true
            }
        }
        if (changed) {
            persistAsync()
        }
        return changed
    }

    fun clearAll() {
        cookieStore.clear()
        loaded = true
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        scope.launch {
            preferencesRepository.saveCookies(emptyList())
        }
    }

    private fun isByrDomain(domain: String): Boolean {
        val d = domain.lowercase().trimStart('.')
        return d == "byr.cn" || d.endsWith(".byr.cn")
    }

    private fun isByrAuthCookieName(name: String): Boolean {
        return isUserIdCookieName(name) ||
            isPasswordCookieName(name) ||
            isKeyCookieName(name) ||
            isNumCookieName(name)
    }

    private fun isUserIdCookieName(name: String): Boolean {
        val normalized = runCatching { URLDecoder.decode(name, "UTF-8") }.getOrDefault(name).lowercase()
        return normalized == "nforum[utmpuserid]" || normalized == "utmpuserid" || normalized == "login-user"
    }

    private fun isPasswordCookieName(name: String): Boolean {
        val normalized = runCatching { URLDecoder.decode(name, "UTF-8") }.getOrDefault(name).lowercase()
        return normalized == "nforum[password]" || normalized == "password"
    }

    private fun isKeyCookieName(name: String): Boolean {
        val normalized = runCatching { URLDecoder.decode(name, "UTF-8") }.getOrDefault(name).lowercase()
        return normalized == "nforum[utmpkey]" || normalized == "utmpkey"
    }

    private fun isNumCookieName(name: String): Boolean {
        val normalized = runCatching { URLDecoder.decode(name, "UTF-8") }.getOrDefault(name).lowercase()
        return normalized == "nforum[utmpnum]" || normalized == "utmpnum"
    }

    private fun removeSiblingDomainDuplicates(cookie: Cookie): Boolean {
        if (!isByrDomain(cookie.domain)) return false
        var removed = false
        val iterator = cookieStore.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val existing = entry.value
            if (existing.name == cookie.name &&
                existing.path == cookie.path &&
                isByrDomain(existing.domain) &&
                existing.domain != cookie.domain
            ) {
                iterator.remove()
                removed = true
            }
        }
        return removed
    }

    suspend fun persistNow() {
        ensureLoaded()
        preferencesRepository.saveCookies(snapshotCookies())
    }

    private fun snapshotCookies(): List<StoredCookie> =
        cookieStore.values.map { c ->
            StoredCookie(
                name = c.name,
                value = c.value,
                domain = c.domain,
                path = c.path,
                expiresAt = c.expiresAt,
                secure = c.secure,
                httpOnly = c.httpOnly,
                hostOnly = c.hostOnly
            )
        }

    private fun persistAsync() {
        val snapshot = snapshotCookies()
        scope.launch {
            preferencesRepository.saveCookies(snapshot)
        }
    }

    private fun cookieKey(cookie: Cookie): String = "${cookie.domain}|${cookie.path}|${cookie.name}"

    companion object {
        fun hasByrAuthCookieHeader(rawCookieHeader: String?): Boolean {
            if (rawCookieHeader.isNullOrBlank()) return false
            var userId = ""
            var hasAuthSecret = false
            rawCookieHeader.split(";").map { it.trim() }.filter { it.contains("=") }.forEach { pair ->
                val idx = pair.indexOf('=')
                val rawName = pair.substring(0, idx).trim()
                val value = pair.substring(idx + 1).trim()
                val name = runCatching { URLDecoder.decode(rawName, "UTF-8") }.getOrDefault(rawName).lowercase()
                when (name) {
                    "nforum[utmpuserid]", "utmpuserid", "login-user" -> {
                        if (value.isNotBlank() && !value.equals("guest", ignoreCase = true)) {
                            userId = value
                        }
                    }
                    "nforum[password]", "password", "nforum[utmpkey]", "utmpkey" -> {
                        if (value.isNotBlank()) hasAuthSecret = true
                    }
                }
            }
            return userId.isNotBlank() && hasAuthSecret
        }
    }
}
