package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ByrTab
import com.example.data.model.SessionExpiryNotice
import com.example.data.model.StoredCookie
import com.example.data.model.ThemeMode
import com.example.data.model.UserPreferences
import com.example.data.model.UserSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "byr_reader_prefs")

class PreferencesRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val AMOLED_DARK = booleanPreferencesKey("amoled_dark")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val COOKIES_JSON = stringPreferencesKey("cookies_json")
        val USERNAME = stringPreferencesKey("session_username")
        val NICKNAME = stringPreferencesKey("session_nickname")
        val AVATAR_URL = stringPreferencesKey("session_avatar")
        val LEVEL = stringPreferencesKey("session_level")
        val SCORE = intPreferencesKey("session_score")
        val POST_COUNT = intPreferencesKey("session_post_count")
        val LIFE = intPreferencesKey("session_life")
        val UNREAD_NOTIFICATIONS = intPreferencesKey("session_unread_notifications")
        val SESSION_EXPIRED_USERNAME = stringPreferencesKey("session_expired_username")
        val SESSION_EXPIRED_REASON = stringPreferencesKey("session_expired_reason")
        val SESSION_EXPIRED_AT = longPreferencesKey("session_expired_at")
        val WEBVIEW_USER_AGENT = stringPreferencesKey("webview_user_agent")
        val VISIBLE_TAB_KEYS = stringPreferencesKey("visible_tab_keys")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { ThemeMode.valueOf(it) }.getOrDefault(ThemeMode.SYSTEM)
            } ?: ThemeMode.SYSTEM,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            amoledDark = prefs[Keys.AMOLED_DARK] ?: false,
            fontScale = prefs[Keys.FONT_SCALE] ?: 1.0f
        )
    }

    val visibleTabsFlow: Flow<List<ByrTab>> = context.dataStore.data.map { prefs ->
        ByrTab.parseVisibleTabs(prefs[Keys.VISIBLE_TAB_KEYS])
    }

    val sessionFlow: Flow<UserSession> = context.dataStore.data.map { prefs ->
        val username = prefs[Keys.USERNAME].orEmpty()
        UserSession(
            isLoggedIn = username.isNotBlank(),
            username = username,
            nickname = prefs[Keys.NICKNAME].orEmpty(),
            avatarUrl = prefs[Keys.AVATAR_URL].orEmpty(),
            level = prefs[Keys.LEVEL].orEmpty(),
            score = prefs[Keys.SCORE] ?: 0,
            postCount = prefs[Keys.POST_COUNT] ?: 0,
            life = prefs[Keys.LIFE] ?: 0,
            unreadNotifications = prefs[Keys.UNREAD_NOTIFICATIONS] ?: 0
        )
    }

    val sessionExpiryFlow: Flow<SessionExpiryNotice?> = context.dataStore.data.map { prefs ->
        val reason = prefs[Keys.SESSION_EXPIRED_REASON].orEmpty()
        if (reason.isBlank()) {
            null
        } else {
            SessionExpiryNotice(
                username = prefs[Keys.SESSION_EXPIRED_USERNAME].orEmpty(),
                reason = reason,
                detectedAt = prefs[Keys.SESSION_EXPIRED_AT] ?: 0L
            )
        }
    }

    suspend fun getPreferences(): UserPreferences = preferencesFlow.first()

    suspend fun getSession(): UserSession = sessionFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setAmoledDark(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AMOLED_DARK] = enabled }
    }

    suspend fun setFontScale(scale: Float) {
        context.dataStore.edit { it[Keys.FONT_SCALE] = scale.coerceIn(0.85f, 1.3f) }
    }

    suspend fun saveUserSession(session: UserSession) {
        context.dataStore.edit {
            it[Keys.USERNAME] = session.username
            if (session.nickname.isNotBlank()) {
                it[Keys.NICKNAME] = session.nickname
            }
            if (session.avatarUrl.isNotBlank()) {
                it[Keys.AVATAR_URL] = session.avatarUrl
            }
            if (session.level.isNotBlank()) {
                it[Keys.LEVEL] = session.level
            }
            if (session.score > 0) {
                it[Keys.SCORE] = session.score
            }
            if (session.postCount > 0) {
                it[Keys.POST_COUNT] = session.postCount
            }
            if (session.life > 0) {
                it[Keys.LIFE] = session.life
            }
            it[Keys.UNREAD_NOTIFICATIONS] = session.unreadNotifications.coerceAtLeast(0)
            it.remove(Keys.SESSION_EXPIRED_USERNAME)
            it.remove(Keys.SESSION_EXPIRED_REASON)
            it.remove(Keys.SESSION_EXPIRED_AT)
        }
    }

    suspend fun updateUnreadNotifications(count: Int) {
        context.dataStore.edit {
            it[Keys.UNREAD_NOTIFICATIONS] = count.coerceAtLeast(0)
        }
    }

    suspend fun markSessionExpired(username: String, reason: String) {
        context.dataStore.edit {
            it.remove(Keys.USERNAME)
            it.remove(Keys.COOKIES_JSON)
            it[Keys.SESSION_EXPIRED_USERNAME] = username
            it[Keys.SESSION_EXPIRED_REASON] = reason
            it[Keys.SESSION_EXPIRED_AT] = System.currentTimeMillis()
        }
    }

    suspend fun clearSessionExpired() {
        context.dataStore.edit {
            it.remove(Keys.SESSION_EXPIRED_USERNAME)
            it.remove(Keys.SESSION_EXPIRED_REASON)
            it.remove(Keys.SESSION_EXPIRED_AT)
        }
    }

    suspend fun clearUserSession() {
        context.dataStore.edit {
            it.remove(Keys.USERNAME)
            it.remove(Keys.NICKNAME)
            it.remove(Keys.AVATAR_URL)
            it.remove(Keys.LEVEL)
            it.remove(Keys.SCORE)
            it.remove(Keys.POST_COUNT)
            it.remove(Keys.LIFE)
            it.remove(Keys.UNREAD_NOTIFICATIONS)
            it.remove(Keys.COOKIES_JSON)
            it.remove(Keys.SESSION_EXPIRED_USERNAME)
            it.remove(Keys.SESSION_EXPIRED_REASON)
            it.remove(Keys.SESSION_EXPIRED_AT)
        }
    }

    suspend fun saveCookies(cookies: List<StoredCookie>) {
        val encoded = json.encodeToString(cookies)
        context.dataStore.edit { it[Keys.COOKIES_JSON] = encoded }
    }

    suspend fun loadCookies(): List<StoredCookie> {
        val raw = context.dataStore.data.first()[Keys.COOKIES_JSON].orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<StoredCookie>>(raw) }.getOrDefault(emptyList())
    }

    suspend fun saveWebViewUserAgent(userAgent: String) {
        context.dataStore.edit { it[Keys.WEBVIEW_USER_AGENT] = userAgent }
    }

    suspend fun loadWebViewUserAgent(): String? {
        return context.dataStore.data.first()[Keys.WEBVIEW_USER_AGENT]?.takeIf { it.isNotBlank() }
    }

    suspend fun saveVisibleTabs(tabs: List<ByrTab>) {
        val encoded = ByrTab.encodeVisibleTabs(tabs)
        context.dataStore.edit { it[Keys.VISIBLE_TAB_KEYS] = encoded }
    }

    suspend fun resetVisibleTabs() {
        context.dataStore.edit { it.remove(Keys.VISIBLE_TAB_KEYS) }
    }
}
