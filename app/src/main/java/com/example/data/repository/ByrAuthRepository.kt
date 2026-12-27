package com.example.data.repository

import com.example.data.local.PreferencesRepository
import com.example.data.model.SessionExpiryNotice
import com.example.data.model.UserSession
import com.example.data.network.ByrHtmlParser
import com.example.data.network.NetworkClient
import com.example.data.network.PersistentCookieJar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

class ByrAuthRepository(
    private val okHttpClient: OkHttpClient,
    private val cookieJar: PersistentCookieJar,
    private val preferencesRepository: PreferencesRepository,
    private val webViewUserAgentProvider: () -> String? = { null }
) {

    val sessionFlow: Flow<UserSession> = preferencesRepository.sessionFlow
    val sessionExpiryFlow: Flow<SessionExpiryNotice?> = preferencesRepository.sessionExpiryFlow

    fun hasAuthCookie(): Boolean = cookieJar.hasAuthCookie()

    suspend fun syncSessionFromWebView(): Result<UserSession> = withContext(Dispatchers.IO) {
        runCatching {
            cookieJar.importFromWebView(NetworkClient.BYR_BASE_URL, force = true)
            cookieJar.persistNow()
            val session = refreshSession().getOrThrow()
            if (!session.isLoggedIn) {
                throw IllegalStateException("尚未检测到有效登录状态，请在网页内完成北邮人论坛账号登录")
            }
            cookieJar.persistNow()
            session
        }
    }

    suspend fun verifySessionHealth(): Boolean = withContext(Dispatchers.IO) {
        val storedSession = preferencesRepository.getSession()
        if (!storedSession.isLoggedIn) {
            // Attempt silent recovery if valid cookies still exist in OkHttp store or WebView CookieManager
            if (!cookieJar.hasAuthCookie()) {
                cookieJar.importFromWebView(NetworkClient.BYR_BASE_URL, force = true)
            }
            if (!cookieJar.hasAuthCookie()) return@withContext false

            val recovered = probeAndRecoverSession()
            if (recovered != null) {
                cookieJar.persistNow()
                preferencesRepository.saveUserSession(recovered)
                return@withContext true
            }
            return@withContext false
        }

        if (!cookieJar.hasAuthCookie()) {
            cookieJar.importFromWebView(NetworkClient.BYR_BASE_URL, force = true)
            if (cookieJar.hasAuthCookie()) {
                cookieJar.persistNow()
            } else {
                reportSessionExpired("本地登录凭证已过期")
                return@withContext false
            }
        }

        val probe = runCatching { fetchSessionJson() }.getOrNull() ?: return@withContext true
        val parsed = ByrHtmlParser.parseSessionJson(probe.body)
        if (parsed != null && parsed.isLoggedIn) {
            preferencesRepository.saveUserSession(parsed)
            return@withContext true
        }

        if (parsed != null && !parsed.isLoggedIn) {
            // First try syncing fresh cookies from WebView and triggering nForum cookie auto-login
            // (GET https://bbs.byr.cn/ allows nForum to renew UTMPKEY from nforum[PASSWORD]).
            cookieJar.importFromWebView(NetworkClient.BYR_BASE_URL, force = true)
            val recovered = probeAndRecoverSession()
            if (recovered != null) {
                cookieJar.persistNow()
                preferencesRepository.saveUserSession(recovered)
                return@withContext true
            }
            reportSessionExpired("北邮人论坛网页登录已失效")
            return@withContext false
        }

        true
    }

    private fun probeAndRecoverSession(): UserSession? {
        if (!cookieJar.hasAuthCookie()) return null
        val firstProbe = runCatching { fetchSessionJson() }.getOrNull()
        val firstParsed = firstProbe?.let { ByrHtmlParser.parseSessionJson(it.body) }
        if (firstParsed != null && firstParsed.isLoggedIn) {
            return firstParsed
        }

        // Trigger nForum auto-login cookie refresh when PASSWORD cookie is present
        if (cookieJar.hasPasswordCookie()) {
            runCatching { warmUpByrAutoLogin() }
            val retryProbe = runCatching { fetchSessionJson() }.getOrNull()
            val retryParsed = retryProbe?.let { ByrHtmlParser.parseSessionJson(it.body) }
            if (retryParsed != null && retryParsed.isLoggedIn) {
                return retryParsed
            }
        }
        return null
    }

    private fun warmUpByrAutoLogin() {
        val ua = webViewUserAgentProvider()?.takeIf { it.isNotBlank() }
        val builder = Request.Builder()
            .url(NetworkClient.BYR_BASE_URL)
            .header("Referer", NetworkClient.BYR_BASE_URL)
            .get()
        if (!ua.isNullOrBlank()) {
            builder.header("User-Agent", ua)
        }
        okHttpClient.newCall(builder.build()).execute().close()
    }

    suspend fun refreshSession(): Result<UserSession> = withContext(Dispatchers.IO) {
        runCatching {
            val probe = runCatching { fetchSessionJson() }.getOrNull()
            val parsed = probe?.let { ByrHtmlParser.parseSessionJson(it.body) }
            if (parsed != null && parsed.isLoggedIn) {
                preferencesRepository.saveUserSession(parsed)
                return@runCatching parsed
            }

            // Fallback: verify using username stored in nforum[UTMPUSERID] cookie via /user/query/{id}.json
            val cookieUser = cookieJar.getLoggedInUsername()
            if (!cookieUser.isNullOrBlank()) {
                val querySession = fetchUserQueryAsSession(cookieUser)
                if (querySession != null) {
                    preferencesRepository.saveUserSession(querySession)
                    return@runCatching querySession
                }
                val minimal = UserSession(isLoggedIn = true, username = cookieUser)
                preferencesRepository.saveUserSession(minimal)
                return@runCatching minimal
            }

            UserSession(isLoggedIn = false)
        }
    }

    suspend fun reportSessionExpired(reason: String) = withContext(Dispatchers.IO) {
        val currentSession = preferencesRepository.getSession()
        if (currentSession.isLoggedIn) {
            preferencesRepository.markSessionExpired(
                username = currentSession.username,
                reason = reason
            )
        }
    }

    suspend fun dismissSessionExpiryNotice() = withContext(Dispatchers.IO) {
        preferencesRepository.clearSessionExpired()
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${NetworkClient.BYR_BASE_URL}user/ajax_logout.json")
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Referer", NetworkClient.BYR_BASE_URL)
                .post(FormBody.Builder().build())
                .build()
            okHttpClient.newCall(req).execute().close()
        }
        cookieJar.clearAll()
        preferencesRepository.clearUserSession()
    }

    private data class SessionProbe(
        val code: Int,
        val body: String
    )

    private fun fetchSessionJson(): SessionProbe {
        val ua = webViewUserAgentProvider()?.takeIf { it.isNotBlank() }
        val builder = Request.Builder()
            .url("${NetworkClient.BYR_BASE_URL}user/ajax_session.json")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .header("Referer", NetworkClient.BYR_BASE_URL)
            .get()
        if (!ua.isNullOrBlank()) {
            builder.header("User-Agent", ua)
        }
        return okHttpClient.newCall(builder.build()).execute().use { resp ->
            SessionProbe(code = resp.code, body = NetworkClient.readDecodedBody(resp))
        }
    }

    private fun fetchUserQueryAsSession(username: String): UserSession? {
        return runCatching {
            val req = Request.Builder()
                .url("${NetworkClient.BYR_BASE_URL}user/query/$username.json")
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Accept", "application/json, text/javascript, */*; q=0.01")
                .header("Referer", NetworkClient.BYR_BASE_URL)
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = NetworkClient.readDecodedBody(resp)
                val profile = ByrHtmlParser.parseMemberProfileJson(username, body) ?: return@use null
                UserSession(
                    isLoggedIn = true,
                    username = profile.username,
                    nickname = profile.nickname,
                    avatarUrl = profile.avatarUrl,
                    level = profile.level,
                    score = profile.score,
                    postCount = profile.postCount,
                    life = profile.life
                )
            }
        }.getOrNull()
    }
}
