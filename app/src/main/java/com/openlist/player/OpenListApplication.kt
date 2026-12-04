package com.openlist.player

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.openlist.player.data.remote.OkHttpClientFactory
import com.openlist.player.data.repository.AccountRepository
import com.openlist.player.data.repository.OpenListRepository
import com.openlist.player.player.AudioPlayerManager
import android.os.Build

class OpenListApplication : Application(), ImageLoaderFactory {

    lateinit var accountRepository: AccountRepository
        private set

    lateinit var openListRepository: OpenListRepository
        private set

    lateinit var audioPlayerManager: AudioPlayerManager
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        accountRepository = AccountRepository(this)
        openListRepository = OpenListRepository(accountRepository)
        audioPlayerManager = AudioPlayerManager(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient { OkHttpClientFactory.getClient(ignoreSsl = true) }
            .components {
                if (Build.VERSION.SDK_INT >= 28) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .crossfade(true)
            .build()
    }

    companion object {
        lateinit var instance: OpenListApplication
            private set
    }
}
