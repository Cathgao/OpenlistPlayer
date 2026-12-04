package com.openlist.player.ui.browser

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.openlist.player.OpenListApplication
import com.openlist.player.data.model.Account
import com.openlist.player.data.model.FsItem
import com.openlist.player.data.repository.OpenListException
import com.openlist.player.util.MediaCategory
import com.openlist.player.util.MediaTypeUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class SortOrder {
    NAME_ASC,
    SIZE_DESC,
    MODIFIED_DESC
}

data class BrowserUiState(
    val account: Account? = null,
    val currentPath: String = "/",
    val items: List<FsItem> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val isGridView: Boolean = false,
    val sortOrder: SortOrder = SortOrder.NAME_ASC,
    val searchQuery: String = "",
    val needPasswordForPath: String? = null
)

class BrowserViewModel : ViewModel() {

    private val accountRepo = OpenListApplication.instance.accountRepository
    private val openListRepo = OpenListApplication.instance.openListRepository

    private val _uiState = MutableStateFlow(BrowserUiState())
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    private val folderPasswords = mutableMapOf<String, String>()
    private var loadJob: Job? = null

    fun init(accountId: String) {
        val account = accountRepo.getAccount(accountId) ?: return
        val startPath = account.basePath.ifBlank { "/" }
        val current = _uiState.value
        val sameConnection = current.account?.let {
            it.id == account.id &&
                it.serverUrl == account.serverUrl &&
                it.username == account.username &&
                it.password == account.password &&
                it.token == account.token &&
                it.basePath == account.basePath &&
                it.ignoreSsl == account.ignoreSsl
        } == true
        if (sameConnection && (current.items.isNotEmpty() || current.isLoading)) {
            if (current.account != account) {
                _uiState.value = current.copy(account = account)
            }
            return
        }
        loadJob?.cancel()
        folderPasswords.clear()
        _uiState.value = BrowserUiState(
            account = account,
            currentPath = startPath,
            isLoading = true
        )
        loadDirectory(startPath)
    }

    fun loadDirectory(path: String, refresh: Boolean = false, passwordOverride: String? = null) {
        val account = _uiState.value.account ?: return
        val password = passwordOverride ?: folderPasswords[path] ?: ""

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                currentPath = path,
                isLoading = true,
                errorMessage = null,
                needPasswordForPath = null
            )

            val result = openListRepo.listFiles(account, path, password = password, refresh = refresh)
            result.onSuccess { data ->
                if (password.isNotEmpty()) {
                    folderPasswords[path] = password
                }
                val rawList = data.content ?: emptyList()
                _uiState.value = _uiState.value.copy(
                    items = sortItems(rawList, _uiState.value.sortOrder),
                    isLoading = false,
                    errorMessage = null
                )
            }.onFailure { err ->
                val isNeedPwd = err is OpenListException &&
                    (err.code == 403 || err.message.contains("password", ignoreCase = true))
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = err.message ?: "加载目录失败",
                    needPasswordForPath = if (isNeedPwd) path else null
                )
            }
        }
    }

    fun submitFolderPassword(path: String, password: String) {
        loadDirectory(path, refresh = false, passwordOverride = password)
    }

    fun dismissPasswordPrompt() {
        _uiState.value = _uiState.value.copy(needPasswordForPath = null)
    }

    fun navigateUp(): Boolean {
        val state = _uiState.value
        val basePath = state.account?.basePath?.ifBlank { "/" } ?: "/"
        if (state.currentPath == basePath || state.currentPath == "/") {
            return false
        }
        val parent = MediaTypeUtils.parentPath(state.currentPath)
        loadDirectory(parent)
        return true
    }

    fun toggleGridView() {
        _uiState.value = _uiState.value.copy(isGridView = !_uiState.value.isGridView)
    }

    fun setSortOrder(order: SortOrder) {
        _uiState.value = _uiState.value.copy(
            sortOrder = order,
            items = sortItems(_uiState.value.items, order)
        )
    }

    fun setSearchQuery(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
    }

    fun getCurrentFolderPassword(): String = folderPasswords[_uiState.value.currentPath] ?: ""

    fun getAudioItemsInCurrentDir(): List<FsItem> {
        return _uiState.value.items.filter { MediaTypeUtils.categorize(it) == MediaCategory.AUDIO }
    }

    fun getImageItemsInCurrentDir(): List<FsItem> {
        return _uiState.value.items.filter { MediaTypeUtils.categorize(it) == MediaCategory.IMAGE }
    }

    private fun sortItems(items: List<FsItem>, order: SortOrder): List<FsItem> {
        return items.sortedWith(compareBy<FsItem> { !it.isDir }.thenComparator { a, b ->
            when (order) {
                SortOrder.NAME_ASC -> a.name.compareTo(b.name, ignoreCase = true)
                SortOrder.SIZE_DESC -> b.size.compareTo(a.size)
                SortOrder.MODIFIED_DESC -> (b.modified ?: "").compareTo(a.modified ?: "")
            }
        })
    }
}
