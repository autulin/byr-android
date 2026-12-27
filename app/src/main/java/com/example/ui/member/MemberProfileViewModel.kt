package com.example.ui.member

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.MemberProfile
import com.example.data.repository.ByrTopicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MemberProfileUiState(
    val username: String,
    val initialAvatarUrl: String = "",
    val profile: MemberProfile? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val feedbackMessage: String? = null,
    val showMailComposer: Boolean = false,
    val mailTitle: String = "",
    val mailContent: String = "",
    val isSendingMail: Boolean = false
)

class MemberProfileViewModel(
    private val username: String,
    initialAvatarUrl: String,
    private val topicRepository: ByrTopicRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        MemberProfileUiState(
            username = username,
            initialAvatarUrl = initialAvatarUrl
        )
    )
    val uiState: StateFlow<MemberProfileUiState> = _uiState.asStateFlow()

    init {
        loadProfile(isRefresh = false)
    }

    fun loadProfile(isRefresh: Boolean = true) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = it.profile == null,
                    isRefreshing = isRefresh && it.profile != null,
                    errorMessage = null
                )
            }
            topicRepository.fetchMemberProfile(username).fold(
                onSuccess = { profile ->
                    _uiState.update { state ->
                        state.copy(
                            profile = profile,
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = err.message ?: "加载用户资料失败"
                        )
                    }
                }
            )
        }
    }

    fun openMailComposer() {
        _uiState.update { it.copy(showMailComposer = true) }
    }

    fun dismissMailComposer() {
        _uiState.update {
            it.copy(
                showMailComposer = false,
                isSendingMail = false
            )
        }
    }

    fun updateMailTitle(title: String) {
        _uiState.update { it.copy(mailTitle = title) }
    }

    fun updateMailContent(content: String) {
        _uiState.update { it.copy(mailContent = content) }
    }

    fun sendMail() {
        val state = _uiState.value
        val recipient = state.profile?.username ?: state.username
        val content = state.mailContent.trim()
        if (recipient.isBlank() || content.isBlank() || state.isSendingMail) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSendingMail = true) }
            topicRepository.sendMail(
                recipient = recipient,
                title = state.mailTitle.trim().ifBlank { "站内信" },
                content = content
            ).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            showMailComposer = false,
                            mailTitle = "",
                            mailContent = "",
                            isSendingMail = false,
                            feedbackMessage = "站内信已发送给 @$recipient"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSendingMail = false,
                            feedbackMessage = err.message ?: "站内信发送失败"
                        )
                    }
                }
            )
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    companion object {
        fun factory(
            username: String,
            initialAvatarUrl: String,
            repo: ByrTopicRepository
        ) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MemberProfileViewModel(username, initialAvatarUrl, repo) as T
            }
        }
    }
}
