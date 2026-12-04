package com.openlist.player.data.model

import java.util.UUID

data class Account(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val serverUrl: String,
    val username: String = "",
    val password: String = "",
    val token: String = "",
    val basePath: String = "/",
    val ignoreSsl: Boolean = false,
    val lastUsedAt: Long = System.currentTimeMillis()
) {
    val isGuest: Boolean
        get() = username.isBlank()

    fun normalizedBaseUrl(): String = serverUrl.trim().trimEnd('/')
}
