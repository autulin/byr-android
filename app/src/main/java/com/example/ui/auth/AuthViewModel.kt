package com.example.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.ByrAuthRepository
import kotlinx.coroutines.launch

class AuthViewModel(
    private val authRepository: ByrAuthRepository
) : ViewModel() {

    fun syncFromWebView(onComplete: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            authRepository.syncSessionFromWebView().fold(
                onSuccess = {
                    onComplete(true, null)
                },
                onFailure = { err ->
                    onComplete(false, err.message ?: "未检测到登录状态")
                }
            )
        }
    }

    companion object {
        fun factory(authRepository: ByrAuthRepository) =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AuthViewModel(authRepository) as T
                }
            }
    }
}
