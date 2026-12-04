package com.openlist.player.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import com.openlist.player.OpenListApplication
import com.openlist.player.data.remote.OkHttpClientFactory
import com.openlist.player.util.MediaTypeUtils
import kotlinx.coroutines.runBlocking
import java.io.IOException

/**
 * Resolves `openlist://play?accountId=...&path=...&sign=...&password=...` URIs on demand
 * right before ExoPlayer opens the stream, ensuring fresh `raw_url` and custom headers.
 */
@OptIn(UnstableApi::class)
object OpenListDataSource {

    const val SCHEME = "openlist"

    fun buildOpenListUri(
        accountId: String,
        path: String,
        sign: String? = null,
        password: String = ""
    ): Uri {
        return Uri.Builder()
            .scheme(SCHEME)
            .authority("play")
            .appendQueryParameter("accountId", accountId)
            .appendQueryParameter("path", path)
            .appendQueryParameter("sign", sign ?: "")
            .appendQueryParameter("password", password)
            .build()
    }

    fun createFactory(): DataSource.Factory {
        val httpFactory = OkHttpDataSource.Factory(OkHttpClientFactory.getClient(ignoreSsl = true))
            .setUserAgent("OpenListPlayer/1.0 (Android)")

        return ResolvingDataSource.Factory(httpFactory) { dataSpec: DataSpec ->
            val uri = dataSpec.uri
            if (uri.scheme != SCHEME) {
                return@Factory dataSpec
            }

            val accountId = uri.getQueryParameter("accountId")
                ?: throw IOException("Missing accountId")
            val path = uri.getQueryParameter("path")
                ?: throw IOException("Missing path")
            val sign = uri.getQueryParameter("sign")
            val password = uri.getQueryParameter("password") ?: ""

            val app = OpenListApplication.instance
            val account = app.accountRepository.getAccount(accountId)
                ?: throw IOException("Account not found: $accountId")

            val fsGet = runBlocking {
                app.openListRepository.getFileInfo(account, path, password).getOrNull()
            }
            val resolvedUrl = MediaTypeUtils.resolvePlayableUrl(account, path, fsGet, sign)
            val customHeaders = MediaTypeUtils.extractHeaders(fsGet?.header)

            val mergedHeaders = HashMap<String, String>(dataSpec.httpRequestHeaders)
            customHeaders.forEach { (k, v) -> mergedHeaders[k] = v }

            dataSpec.buildUpon()
                .setUri(Uri.parse(resolvedUrl))
                .setHttpRequestHeaders(mergedHeaders)
                .build()
        }
    }

    fun createLoadControl(): LoadControl {
        return DefaultLoadControl.Builder()
            .setBackBuffer(10_000, true)
            .build()
    }
}
