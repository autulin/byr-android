package com.example.di

import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.network.NetworkClient
import com.example.data.network.PersistentCookieJar
import com.example.data.repository.ByrAuthRepository
import com.example.data.repository.ByrTopicRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val database: AppDatabase = AppDatabase.getInstance(appContext)
    val preferencesRepository: PreferencesRepository = PreferencesRepository(appContext)
    val cookieJar: PersistentCookieJar = PersistentCookieJar(preferencesRepository)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedWebViewUserAgent: String? = null

    @Volatile
    private var webViewUserAgentLoaded = false
    private val userAgentLock = Any()

    init {
        ioScope.launch {
            ensureWebViewUserAgentLoaded()
        }
    }

    private fun ensureWebViewUserAgentLoaded(): String? {
        if (webViewUserAgentLoaded) return cachedWebViewUserAgent
        synchronized(userAgentLock) {
            if (webViewUserAgentLoaded) return cachedWebViewUserAgent
            cachedWebViewUserAgent = runBlocking(Dispatchers.IO) {
                preferencesRepository.loadWebViewUserAgent()
            }
            webViewUserAgentLoaded = true
            return cachedWebViewUserAgent
        }
    }

    fun updateWebViewUserAgent(userAgent: String?) {
        cookieJar.markWebViewActive()
        if (!userAgent.isNullOrBlank()) {
            synchronized(userAgentLock) {
                cachedWebViewUserAgent = userAgent
                webViewUserAgentLoaded = true
            }
            ioScope.launch {
                preferencesRepository.saveWebViewUserAgent(userAgent)
            }
        }
    }

    val webViewUserAgentProvider: () -> String? = { ensureWebViewUserAgentLoaded() }

    val okHttpClient = NetworkClient.createOkHttpClient(cookieJar)

    val authRepository: ByrAuthRepository = ByrAuthRepository(
        okHttpClient = okHttpClient,
        cookieJar = cookieJar,
        preferencesRepository = preferencesRepository,
        webViewUserAgentProvider = webViewUserAgentProvider
    )

    val topicRepository: ByrTopicRepository = ByrTopicRepository(
        okHttpClient = okHttpClient,
        cookieJar = cookieJar,
        topicCacheDao = database.topicCacheDao(),
        historyDao = database.historyDao(),
        favoriteNodeDao = database.favoriteNodeDao(),
        favoriteTopicDao = database.favoriteTopicDao(),
        webViewUserAgentProvider = webViewUserAgentProvider,
        onSessionExpired = { reason -> authRepository.reportSessionExpired(reason) }
    )
}
