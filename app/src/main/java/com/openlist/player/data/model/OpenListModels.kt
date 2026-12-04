package com.openlist.player.data.model

import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName

data class ApiResponse<T>(
    val code: Int,
    val message: String,
    val data: T?
)

data class LoginRequest(
    val username: String,
    val password: String,
    @SerializedName("otp_code") val otpCode: String? = null
)

data class LoginData(
    val token: String
)

data class UserMeData(
    val id: Long = 0,
    val username: String = "",
    @SerializedName("base_path") val basePath: String? = "/",
    val role: Int = 0
)

data class FsListRequest(
    val path: String,
    val password: String = "",
    val page: Int = 1,
    @SerializedName("per_page") val perPage: Int = 0,
    val refresh: Boolean = false
)

data class FsListData(
    val content: List<FsItem>? = emptyList(),
    val total: Long = 0,
    val readme: String? = null,
    val write: Boolean = false,
    val provider: String? = null
)

data class FsItem(
    val name: String,
    val size: Long = 0,
    @SerializedName("is_dir") val isDir: Boolean = false,
    val modified: String? = null,
    val created: String? = null,
    val sign: String? = null,
    val thumb: String? = null,
    val type: Int = 0
)

data class FsGetRequest(
    val path: String,
    val password: String = ""
)

data class FsGetData(
    val name: String = "",
    val size: Long = 0,
    @SerializedName("is_dir") val isDir: Boolean = false,
    val modified: String? = null,
    val sign: String? = null,
    val thumb: String? = null,
    val type: Int = 0,
    @SerializedName("raw_url") val rawUrl: String? = null,
    val url: String? = null,
    val readme: String? = null,
    val provider: String? = null,
    val header: JsonElement? = null
)
