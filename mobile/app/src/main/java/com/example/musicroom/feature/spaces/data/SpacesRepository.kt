package com.example.musicroom.feature.spaces.data

import com.example.musicroom.core.network.safeApiCall
import com.example.musicroom.feature.auth.data.AuthResult
import kotlinx.serialization.json.Json

class SpacesRepository(
    private val api: SpacesApiService,
    private val json: Json,
) {

    suspend fun searchSpaces(q: String?, kind: SpaceKind?, limit: Int, offset: Int): AuthResult<SpacePage> =
        safeApiCall(json) { api.searchSpaces(q, kind?.toQuery(), limit, offset) }

    suspend fun getMySpaces(kind: SpaceKind?, limit: Int, offset: Int): AuthResult<SpacePage> =
        safeApiCall(json) { api.getMySpaces(kind?.toQuery(), limit, offset) }

    suspend fun getSpace(id: String): AuthResult<Space> =
        safeApiCall(json) { api.getSpace(id) }

    suspend fun createSpace(request: CreateSpaceRequest): AuthResult<Space> =
        safeApiCall(json) { api.createSpace(request) }

    suspend fun updateSpace(id: String, request: UpdateSpaceRequest): AuthResult<Space> =
        safeApiCall(json) { api.updateSpace(id, request) }

    suspend fun deleteSpace(id: String): AuthResult<Unit> =
        safeApiCall(json, emptyBody = Unit) { api.deleteSpace(id) }

    suspend fun getInvitations(spaceId: String): AuthResult<List<SpaceInvitation>> =
        safeApiCall(json) { api.getInvitations(spaceId) }

    suspend fun invite(spaceId: String, userId: String): AuthResult<SpaceInvitation> =
        safeApiCall(json) { api.inviteToSpace(spaceId, InviteToSpaceRequest(userId = userId)) }

    suspend fun removeInvitation(spaceId: String, userId: String): AuthResult<Unit> =
        safeApiCall(json, emptyBody = Unit) { api.removeInvitation(spaceId, userId) }
}

// "event" / "playlist": same value as the @SerialName of SpaceKind
private fun SpaceKind.toQuery(): String = name.lowercase()
