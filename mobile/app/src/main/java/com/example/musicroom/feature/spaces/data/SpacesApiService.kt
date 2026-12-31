package com.example.musicroom.feature.spaces.data

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query


interface SpacesApiService {


    @GET("spaces")
    suspend fun searchSpaces(
        @Query("q") q: String?,
        @Query("kind") kind: String?,
        @Query("limit") limit: Int,
        @Query("offset") offset: Int,
    ): Response<SpacePage>


    @GET("spaces/mine")
    suspend fun getMySpaces(
        @Query("kind") kind: String?,
        @Query("limit") limit: Int,
        @Query("offset") offset: Int,
    ): Response<SpacePage>

    @GET("spaces/{id}")
    suspend fun getSpace(@Path("id") id: String): Response<Space>

    @POST("spaces")
    suspend fun createSpace(@Body body: CreateSpaceRequest): Response<Space>


    @PATCH("spaces/{id}")
    suspend fun updateSpace(@Path("id") id: String, @Body body: UpdateSpaceRequest): Response<Space>

    @DELETE("spaces/{id}")
    suspend fun deleteSpace(@Path("id") id: String): Response<Unit>

    @GET("spaces/{id}/invitations")
    suspend fun getInvitations(@Path("id") spaceId: String): Response<List<SpaceInvitation>>

    @POST("spaces/{id}/invitations")
    suspend fun inviteToSpace(
        @Path("id") spaceId: String,
        @Body body: InviteToSpaceRequest,
    ): Response<SpaceInvitation>


    @DELETE("spaces/{id}/invitations/{userId}")
    suspend fun removeInvitation(
        @Path("id") spaceId: String,
        @Path("userId") userId: String,
    ): Response<Unit>
}
