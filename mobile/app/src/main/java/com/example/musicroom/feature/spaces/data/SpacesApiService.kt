package com.example.musicroom.feature.spaces.data

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

// kind is a String here: Retrofit turns @Query values into text with toString(),
// it ignores @SerialName, so SpaceKind.EVENT would be sent as "EVENT" (400).
interface SpacesApiService {

    // Public spaces only (mine included). q = null: most recent first
    @GET("spaces")
    suspend fun searchSpaces(
        @Query("q") q: String?,
        @Query("kind") kind: String?,
        @Query("limit") limit: Int,
        @Query("offset") offset: Int,
    ): Response<SpacePage>

    // Spaces I own or I am invited to, public or private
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

    @GET("spaces/{id}/invitations")
    suspend fun getInvitations(@Path("id") spaceId: String): Response<List<SpaceInvitation>>

    @POST("spaces/{id}/invitations")
    suspend fun inviteToSpace(
        @Path("id") spaceId: String,
        @Body body: InviteToSpaceRequest,
    ): Response<SpaceInvitation>

    // 204 No Content: owner removes an invitation, or an invited user leaves
    @DELETE("spaces/{id}/invitations/{userId}")
    suspend fun removeInvitation(
        @Path("id") spaceId: String,
        @Path("userId") userId: String,
    ): Response<Unit>
}
