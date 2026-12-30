package com.example.musicroom.feature.spaces.ui

import com.example.musicroom.feature.auth.data.AuthError
import com.example.musicroom.feature.friends.ui.LoadState
import com.example.musicroom.feature.spaces.data.Space
import com.example.musicroom.feature.spaces.data.SpaceRole

enum class SpacesTab { PUBLIC, MINE, INVITED }

data class SpacesState(
    val tab: SpacesTab = SpacesTab.PUBLIC,
    val query: String = "",
    val publicSpaces: PublicSpaces = PublicSpaces.Loading,
    // GET /spaces/mine: the spaces I own AND the ones I am invited to, split by myRole below
    val mySpaces: LoadState<List<Space>> = LoadState.Loading,
) {
    val owned: LoadState<List<Space>> get() = mySpaces.filterByRole(SpaceRole.OWNER)
    val invited: LoadState<List<Space>> get() = mySpaces.filterByRole(SpaceRole.INVITED)

    sealed interface PublicSpaces {
        data object Loading : PublicSpaces
        data class Loaded(
            val query: String?,
            val spaces: List<Space>,
            val total: Int,
            val loadingMore: Boolean = false,
            val loadMoreError: AuthError? = null,
            val nextOffset: Int = spaces.size,
        ) : PublicSpaces {
            val hasMore: Boolean get() = nextOffset < total
        }
        data class Failed(val error: AuthError) : PublicSpaces
    }
}

private fun LoadState<List<Space>>.filterByRole(role: SpaceRole): LoadState<List<Space>> =
    when (this) {
        is LoadState.Loaded -> LoadState.Loaded(data.filter { it.myRole == role })
        else -> this
    }
