package com.openlist.player.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.openlist.player.OpenListApplication
import com.openlist.player.data.model.Account
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class HomeUiState(
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null
)

class HomeViewModel : ViewModel() {

    private val accountRepo = OpenListApplication.instance.accountRepository
    private val openListRepo = OpenListApplication.instance.openListRepository

    val accounts: StateFlow<List<Account>> = accountRepo.accounts

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    fun saveAndVerifyAccount(
        existingId: String?,
        name: String,
        serverUrl: String,
        username: String,
        password: String,
        otpCode: String?,
        ignoreSsl: Boolean,
        onSuccess: () -> Unit
    ) {
        val cleanUrl = serverUrl.trim().trimEnd('/')
        if (!cleanUrl.startsWith("http://", ignoreCase = true) &&
            !cleanUrl.startsWith("https://", ignoreCase = true)
        ) {
            _uiState.value = HomeUiState(errorMessage = "站点地址需以 http:// 或 https:// 开头")
            return
        }

        val siteName = name.trim().ifBlank {
            cleanUrl.removePrefix("https://").removePrefix("http://").substringBefore("/")
        }

        val draft = Account(
            id = existingId ?: java.util.UUID.randomUUID().toString(),
            name = siteName,
            serverUrl = cleanUrl,
            username = username.trim(),
            password = password,
            ignoreSsl = ignoreSsl
        )

        viewModelScope.launch {
            _uiState.value = HomeUiState(isSubmitting = true)
            val result = openListRepo.authenticate(draft, otpCode)
            result.onSuccess { authed ->
                accountRepo.upsertAccount(authed)
                _uiState.value = HomeUiState(isSubmitting = false)
                onSuccess()
            }.onFailure { err ->
                _uiState.value = HomeUiState(
                    isSubmitting = false,
                    errorMessage = err.message ?: "连接或登录失败"
                )
            }
        }
    }

    fun deleteAccount(id: String) {
        accountRepo.deleteAccount(id)
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }
}
