package com.openlist.player.data.repository

import com.openlist.player.data.model.Account
import com.openlist.player.data.model.FsGetData
import com.openlist.player.data.model.FsGetRequest
import com.openlist.player.data.model.FsListData
import com.openlist.player.data.model.FsListRequest
import com.openlist.player.data.model.LoginRequest
import com.openlist.player.data.remote.OkHttpClientFactory
import com.openlist.player.data.remote.OpenListApiService
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.ConcurrentHashMap

class OpenListException(val code: Int, override val message: String) : Exception(message)

class OpenListRepository(private val accountRepository: AccountRepository) {

    private val apiCache = ConcurrentHashMap<String, OpenListApiService>()

    private fun apiFor(account: Account): OpenListApiService {
        val key = "${account.normalizedBaseUrl()}|${account.ignoreSsl}"
        return apiCache.getOrPut(key) {
            val baseUrl = account.normalizedBaseUrl() + "/"
            Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(OkHttpClientFactory.getClient(account.ignoreSsl))
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(OpenListApiService::class.java)
        }
    }

    suspend fun authenticate(account: Account, otpCode: String? = null): Result<Account> {
        return runCatching {
            val api = apiFor(account)
            if (account.isGuest) {
                val res = api.fsList(null, FsListRequest(path = "/"))
                if (res.code != 200) {
                    throw OpenListException(res.code, res.message.ifBlank { "访客访问失败 (${res.code})" })
                }
                account.copy(token = "", basePath = "/", lastUsedAt = System.currentTimeMillis())
            } else {
                val loginRes = api.login(LoginRequest(account.username, account.password, otpCode?.takeIf { it.isNotBlank() }))
                if (loginRes.code != 200 || loginRes.data == null) {
                    throw OpenListException(loginRes.code, loginRes.message.ifBlank { "登录失败 (${loginRes.code})" })
                }
                val token = loginRes.data.token
                var basePath = "/"
                runCatching {
                    val meRes = api.me(token)
                    if (meRes.code == 200 && !meRes.data?.basePath.isNullOrBlank()) {
                        basePath = meRes.data!!.basePath!!
                    }
                }
                account.copy(
                    token = token,
                    basePath = basePath,
                    lastUsedAt = System.currentTimeMillis()
                )
            }
        }
    }

    suspend fun listFiles(
        account: Account,
        path: String,
        password: String = "",
        refresh: Boolean = false
    ): Result<FsListData> {
        return runCatching {
            val latest = accountRepository.getAccount(account.id) ?: account
            val api = apiFor(latest)
            var res = api.fsList(
                token = latest.token.takeIf { it.isNotBlank() },
                request = FsListRequest(path = path, password = password, refresh = refresh)
            )
            if (res.code == 401 && !latest.isGuest) {
                val reauthed = authenticate(latest).getOrThrow()
                accountRepository.updateToken(latest.id, reauthed.token, reauthed.basePath)
                res = api.fsList(
                    token = reauthed.token.takeIf { it.isNotBlank() },
                    request = FsListRequest(path = path, password = password, refresh = refresh)
                )
            }
            if (res.code != 200 || res.data == null) {
                throw OpenListException(res.code, res.message.ifBlank { "获取目录失败 (${res.code})" })
            }
            res.data
        }
    }

    suspend fun getFileInfo(
        account: Account,
        path: String,
        password: String = ""
    ): Result<FsGetData> {
        return runCatching {
            val latest = accountRepository.getAccount(account.id) ?: account
            val api = apiFor(latest)
            var res = api.fsGet(
                token = latest.token.takeIf { it.isNotBlank() },
                request = FsGetRequest(path = path, password = password)
            )
            if (res.code == 401 && !latest.isGuest) {
                val reauthed = authenticate(latest).getOrThrow()
                accountRepository.updateToken(latest.id, reauthed.token, reauthed.basePath)
                res = api.fsGet(
                    token = reauthed.token.takeIf { it.isNotBlank() },
                    request = FsGetRequest(path = path, password = password)
                )
            }
            if (res.code != 200 || res.data == null) {
                throw OpenListException(res.code, res.message.ifBlank { "获取文件信息失败 (${res.code})" })
            }
            res.data
        }
    }
}
