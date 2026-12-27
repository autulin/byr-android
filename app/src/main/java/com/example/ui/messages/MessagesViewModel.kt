package com.example.ui.messages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.ByrMailDetail
import com.example.data.model.ByrMailItem
import com.example.data.model.ByrMessageTab
import com.example.data.model.ByrReferItem
import com.example.data.repository.ByrAuthRepository
import com.example.data.repository.ByrTopicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MessagesUiState(
    val selectedTab: ByrMessageTab = ByrMessageTab.REPLY,
    val referItemsByTab: Map<ByrMessageTab, List<ByrReferItem>> = emptyMap(),
    val referPageByTab: Map<ByrMessageTab, Int> = emptyMap(),
    val referHasNextByTab: Map<ByrMessageTab, Boolean> = emptyMap(),
    val loadedTabs: Set<ByrMessageTab> = emptySet(),
    val mailItems: List<ByrMailItem> = emptyList(),
    val mailPage: Int = 1,
    val mailHasNext: Boolean = false,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isMarkingAllRead: Boolean = false,
    val errorMessage: String? = null,
    val feedbackMessage: String? = null,
    val selectedMailPreview: ByrMailItem? = null,
    val activeMailDetail: ByrMailDetail? = null,
    val isLoadingMailDetail: Boolean = false,
    val mailDetailError: String? = null,
    val mailReplyInput: String = "",
    val isSendingMailReply: Boolean = false
) {
    val currentRefers: List<ByrReferItem>
        get() = referItemsByTab[selectedTab].orEmpty()

    val currentHasNext: Boolean
        get() = if (selectedTab == ByrMessageTab.MAIL) {
            mailHasNext
        } else {
            referHasNextByTab[selectedTab] ?: false
        }

    val currentTabHasUnread: Boolean
        get() = if (selectedTab == ByrMessageTab.MAIL) {
            mailItems.any { it.isUnread }
        } else {
            currentRefers.any { it.isUnread }
        }
}

class MessagesViewModel(
    private val topicRepository: ByrTopicRepository,
    private val authRepository: ByrAuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(MessagesUiState())
    val uiState: StateFlow<MessagesUiState> = _uiState.asStateFlow()

    fun ensureInitialLoad(isLoggedIn: Boolean) {
        if (!isLoggedIn) return
        val tab = _uiState.value.selectedTab
        if (tab !in _uiState.value.loadedTabs && !_uiState.value.isLoading) {
            loadTab(tab = tab, page = 1, isRefresh = false)
        }
    }

    fun selectTab(tab: ByrMessageTab, isLoggedIn: Boolean) {
        _uiState.update { it.copy(selectedTab = tab, errorMessage = null) }
        if (isLoggedIn && tab !in _uiState.value.loadedTabs) {
            loadTab(tab = tab, page = 1, isRefresh = false)
        }
    }

    fun refreshCurrentTab() {
        loadTab(tab = _uiState.value.selectedTab, page = 1, isRefresh = true)
    }

    fun loadNextPage() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.currentHasNext) return
        val nextPage = if (state.selectedTab == ByrMessageTab.MAIL) {
            state.mailPage + 1
        } else {
            (state.referPageByTab[state.selectedTab] ?: 1) + 1
        }
        loadTab(tab = state.selectedTab, page = nextPage, isRefresh = false, append = true)
    }

    private fun loadTab(
        tab: ByrMessageTab,
        page: Int,
        isRefresh: Boolean,
        append: Boolean = false
    ) {
        viewModelScope.launch {
            val hasExisting = if (tab == ByrMessageTab.MAIL) {
                _uiState.value.mailItems.isNotEmpty()
            } else {
                _uiState.value.referItemsByTab[tab].orEmpty().isNotEmpty()
            }
            _uiState.update {
                it.copy(
                    isLoading = !append && !hasExisting,
                    isRefreshing = isRefresh && hasExisting,
                    isLoadingMore = append,
                    errorMessage = null
                )
            }

            if (tab == ByrMessageTab.MAIL) {
                topicRepository.fetchMailInbox(page = page).fold(
                    onSuccess = { paged ->
                        _uiState.update { state ->
                            val merged = if (append) {
                                (state.mailItems + paged.items).distinctBy { it.index }
                            } else {
                                paged.items
                            }
                            state.copy(
                                mailItems = merged,
                                mailPage = paged.page,
                                mailHasNext = paged.hasNextPage,
                                loadedTabs = state.loadedTabs + tab,
                                isLoading = false,
                                isRefreshing = false,
                                isLoadingMore = false,
                                errorMessage = null
                            )
                        }
                    },
                    onFailure = { err ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                isLoadingMore = false,
                                errorMessage = err.message ?: "站内信加载失败，请稍后重试"
                            )
                        }
                    }
                )
            } else {
                topicRepository.fetchReferMessages(type = tab.apiType, page = page).fold(
                    onSuccess = { paged ->
                        _uiState.update { state ->
                            val existing = state.referItemsByTab[tab].orEmpty()
                            val merged = if (append) {
                                (existing + paged.items).distinctBy {
                                    if (it.index >= 0) "${it.type}:${it.index}" else "${it.boardName}:${it.topicId}:${it.timeText}"
                                }
                            } else {
                                paged.items
                            }
                            state.copy(
                                referItemsByTab = state.referItemsByTab + (tab to merged),
                                referPageByTab = state.referPageByTab + (tab to paged.page),
                                referHasNextByTab = state.referHasNextByTab + (tab to paged.hasNextPage),
                                loadedTabs = state.loadedTabs + tab,
                                isLoading = false,
                                isRefreshing = false,
                                isLoadingMore = false,
                                errorMessage = null
                            )
                        }
                    },
                    onFailure = { err ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                isLoadingMore = false,
                                errorMessage = err.message ?: "消息列表加载失败，请稍后重试"
                            )
                        }
                    }
                )
            }
        }
    }

    fun openReferItem(
        item: ByrReferItem,
        onNavigate: (boardName: String, topicId: Int, title: String, boardTitle: String) -> Unit
    ) {
        markReferRead(item)
        if (item.boardName.isNotBlank() && item.topicId > 0) {
            onNavigate(item.boardName, item.topicId, item.title, item.boardTitle)
            return
        }
        viewModelScope.launch {
            val resolved = topicRepository.resolveReferTarget(item)
            if (resolved != null) {
                onNavigate(resolved.first, resolved.second, item.title, item.boardTitle)
            } else {
                _uiState.update { it.copy(feedbackMessage = "无法定位原帖，可能已被删除") }
            }
        }
    }

    fun markReferRead(item: ByrReferItem) {
        val tab = _uiState.value.selectedTab
        if (item.isUnread) {
            _uiState.update { state ->
                val updated = state.referItemsByTab[tab].orEmpty().map { existing ->
                    val same = if (item.index >= 0) {
                        existing.index == item.index
                    } else {
                        existing.boardName == item.boardName && existing.topicId == item.topicId && existing.timeText == item.timeText
                    }
                    if (same) existing.copy(isUnread = false) else existing
                }
                state.copy(referItemsByTab = state.referItemsByTab + (tab to updated))
            }
            viewModelScope.launch {
                topicRepository.markReferRead(item.type, item.index)
                authRepository.refreshSession()
            }
        }
    }

    fun markAllCurrentTabRead() {
        val state = _uiState.value
        val tab = state.selectedTab
        if (tab == ByrMessageTab.MAIL || state.isMarkingAllRead) return

        viewModelScope.launch {
            _uiState.update { it.copy(isMarkingAllRead = true) }
            topicRepository.markAllRefersRead(tab.apiType).fold(
                onSuccess = {
                    _uiState.update { current ->
                        val cleared = current.referItemsByTab[tab].orEmpty().map { it.copy(isUnread = false) }
                        current.copy(
                            referItemsByTab = current.referItemsByTab + (tab to cleared),
                            isMarkingAllRead = false,
                            feedbackMessage = "已将「${tab.label}」全部标为已读"
                        )
                    }
                    authRepository.refreshSession()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isMarkingAllRead = false,
                            feedbackMessage = err.message ?: "标记已读失败"
                        )
                    }
                }
            )
        }
    }

    fun openMail(mail: ByrMailItem) {
        _uiState.update { state ->
            val updatedMails = state.mailItems.map {
                if (it.index == mail.index) it.copy(isUnread = false) else it
            }
            state.copy(
                mailItems = updatedMails,
                selectedMailPreview = mail.copy(isUnread = false),
                activeMailDetail = null,
                isLoadingMailDetail = true,
                mailDetailError = null,
                mailReplyInput = "",
                isSendingMailReply = false
            )
        }
        viewModelScope.launch {
            topicRepository.fetchMailDetail(
                index = mail.index,
                fallbackTitle = mail.title,
                fallbackSender = mail.sender,
                fallbackTime = mail.timeText
            ).fold(
                onSuccess = { detail ->
                    _uiState.update {
                        it.copy(
                            activeMailDetail = detail,
                            isLoadingMailDetail = false,
                            mailDetailError = null
                        )
                    }
                    if (mail.isUnread) {
                        authRepository.refreshSession()
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingMailDetail = false,
                            mailDetailError = err.message ?: "无法读取该站内信内容"
                        )
                    }
                }
            )
        }
    }

    fun dismissMailDetail() {
        _uiState.update {
            it.copy(
                selectedMailPreview = null,
                activeMailDetail = null,
                isLoadingMailDetail = false,
                mailDetailError = null,
                mailReplyInput = "",
                isSendingMailReply = false
            )
        }
    }

    fun updateMailReplyInput(text: String) {
        _uiState.update { it.copy(mailReplyInput = text) }
    }

    fun submitMailReply() {
        val state = _uiState.value
        val detail = state.activeMailDetail ?: return
        val content = state.mailReplyInput.trim()
        val recipient = detail.sender.ifBlank { state.selectedMailPreview?.sender.orEmpty() }.trim()
        if (recipient.isBlank() || content.isBlank() || state.isSendingMailReply) return

        val replySubject = if (detail.title.startsWith("Re:", ignoreCase = true)) {
            detail.title
        } else {
            "Re: ${detail.title}"
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSendingMailReply = true) }
            topicRepository.sendMail(
                recipient = recipient,
                title = replySubject,
                content = content,
                replyMailIndex = detail.index
            ).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            mailReplyInput = "",
                            isSendingMailReply = false,
                            feedbackMessage = "已回复 @$recipient 的站内信"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSendingMailReply = false,
                            feedbackMessage = err.message ?: "站内信回复发送失败"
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
            topicRepository: ByrTopicRepository,
            authRepository: ByrAuthRepository
        ) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MessagesViewModel(topicRepository, authRepository) as T
            }
        }
    }
}
