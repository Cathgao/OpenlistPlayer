package com.openlist.player.data.remote

import com.openlist.player.data.model.ApiResponse
import com.openlist.player.data.model.FsGetData
import com.openlist.player.data.model.FsGetRequest
import com.openlist.player.data.model.FsListData
import com.openlist.player.data.model.FsListRequest
import com.openlist.player.data.model.LoginData
import com.openlist.player.data.model.LoginRequest
import com.openlist.player.data.model.UserMeData
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST

interface OpenListApiService {

    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): ApiResponse<LoginData>

    @GET("api/me")
    suspend fun me(@Header("Authorization") token: String): ApiResponse<UserMeData>

    @POST("api/fs/list")
    suspend fun fsList(
        @Header("Authorization") token: String?,
        @Body request: FsListRequest
    ): ApiResponse<FsListData>

    @POST("api/fs/get")
    suspend fun fsGet(
        @Header("Authorization") token: String?,
        @Body request: FsGetRequest
    ): ApiResponse<FsGetData>
}
