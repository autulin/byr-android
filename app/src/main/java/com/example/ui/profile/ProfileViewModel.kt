package com.example.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.BrowseHistoryEntity
import com.example.data.local.FavoriteNodeEntity
import com.example.data.local.FavoriteTopicEntity
import com.example.data.local.PreferencesRepository
import com.example.data.model.SessionExpiryNotice
import com.example.data.model.ThemeMode
import com.example.data.model.UserPreferences
import com.example.data.model.UserSession
import com.example.data.repository.ByrAuthRepository
import com.example.data.repository.ByrTopicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProfileViewModel(
    private val authRepository: ByrAuthRepository,
    private val topicRepository: ByrTopicRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    val session: StateFlow<UserSession> = authRepository.sessionFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSession())

    val sessionExpiryNotice: StateFlow<SessionExpiryNotice?> = authRepository.sessionExpiryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val browseHistory: StateFlow<List<BrowseHistoryEntity>> = topicRepository.observeBrowseHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteTopics: StateFlow<List<FavoriteTopicEntity>> = topicRepository.observeFavoriteTopics()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteNodes: StateFlow<List<FavoriteNodeEntity>> = topicRepository.observeFavoriteBoards()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cachedTopicCount: StateFlow<Int> = topicRepository.observeCachedTopicCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private var isForegroundSyncRunning = false
    private var lastHealthCheckAtMs = 0L

    fun verifySessionOnForeground() {
        if (isForegroundSyncRunning) return
        val now = System.currentTimeMillis()
        if (lastHealthCheckAtMs != 0L && (now - lastHealthCheckAtMs) < HEALTH_CHECK_INTERVAL_MS) {
            return
        }
        isForegroundSyncRunning = true
        viewModelScope.launch {
            try {
                authRepository.verifySessionHealth()
                lastHealthCheckAtMs = System.currentTimeMillis()
            } finally {
                isForegroundSyncRunning = false
            }
        }
    }

    fun dismissSessionExpiryNotice() {
        viewModelScope.launch { authRepository.dismissSessionExpiryNotice() }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setDynamicColor(enabled) }
    }

    fun setAmoledDark(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAmoledDark(enabled) }
    }

    fun setFontScale(scale: Float) {
        viewModelScope.launch { preferencesRepository.setFontScale(scale) }
    }

    fun removeHistoryItem(topicKey: String) {
        viewModelScope.launch { topicRepository.removeBrowseHistory(topicKey) }
    }

    fun clearBrowseHistory() {
        viewModelScope.launch {
            topicRepository.clearBrowseHistory()
            _toastMessage.value = "浏览历史已清空"
        }
    }

    fun clearOfflineCache() {
        viewModelScope.launch {
            topicRepository.clearOfflineCache()
            _toastMessage.value = "本地帖子离线缓存已清理"
        }
    }

    fun logout() {
        viewModelScope.launch {
            authRepository.logout()
            _toastMessage.value = "已安全退出账号"
        }
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    companion object {
        private const val HEALTH_CHECK_INTERVAL_MS = 2L * 60L * 1000L

        fun factory(
            authRepository: ByrAuthRepository,
            topicRepository: ByrTopicRepository,
            preferencesRepository: PreferencesRepository
        ) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ProfileViewModel(
                    authRepository,
                    topicRepository,
                    preferencesRepository
                ) as T
            }
        }
    }
}
