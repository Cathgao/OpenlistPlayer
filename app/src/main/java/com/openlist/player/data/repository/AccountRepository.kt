package com.openlist.player.data.repository

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.openlist.player.data.model.Account
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AccountRepository(context: Context) {

    private val prefs = context.getSharedPreferences("openlist_accounts", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val listType = object : TypeToken<List<Account>>() {}.type

    private val _accounts = MutableStateFlow(loadAccounts())
    val accounts: StateFlow<List<Account>> = _accounts.asStateFlow()

    private fun loadAccounts(): List<Account> {
        val json = prefs.getString(KEY_ACCOUNTS, null) ?: return emptyList()
        return try {
            gson.fromJson<List<Account>>(json, listType) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveAccounts(list: List<Account>) {
        prefs.edit().putString(KEY_ACCOUNTS, gson.toJson(list)).apply()
        _accounts.value = list
    }

    fun getAccount(id: String): Account? = _accounts.value.find { it.id == id }

    fun upsertAccount(account: Account) {
        val current = _accounts.value.toMutableList()
        val index = current.indexOfFirst { it.id == account.id }
        if (index >= 0) {
            current[index] = account
        } else {
            current.add(0, account)
        }
        saveAccounts(current)
    }

    fun deleteAccount(id: String) {
        saveAccounts(_accounts.value.filterNot { it.id == id })
    }

    fun updateToken(id: String, token: String, basePath: String? = null) {
        val current = _accounts.value.toMutableList()
        val index = current.indexOfFirst { it.id == id }
        if (index >= 0) {
            val old = current[index]
            current[index] = old.copy(
                token = token,
                basePath = basePath?.ifBlank { "/" } ?: old.basePath,
                lastUsedAt = System.currentTimeMillis()
            )
            saveAccounts(current)
        }
    }

    companion object {
        private const val KEY_ACCOUNTS = "accounts_json"
    }
}
