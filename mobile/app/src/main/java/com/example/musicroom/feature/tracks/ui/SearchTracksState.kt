package com.example.musicroom.feature.tracks.ui

import com.example.musicroom.feature.auth.data.AuthError
import com.example.musicroom.feature.tracks.data.Track


data class SearchTracksState(
    val query: String = "",
    val result: SearchResult = SearchResult.Idle
) {

    sealed interface SearchResult {
        data object Idle: SearchResult
        data object FirstLoading: SearchResult
        data object NoResult: SearchResult
        data class Loaded(val query: String?,
                          val tracks: List<Track>,
                          val total: Int,
                          val loadMore: LoadMoreState = LoadMoreState.Idle,
                          val nextOffset: Int = tracks.size,
        ): SearchResult {
            val hasMore: Boolean get() = nextOffset < total
        }
        data class Failed(val error: AuthError): SearchResult

    }
    sealed interface LoadMoreState {
        data object Idle: LoadMoreState
        data object LoadingOffset: LoadMoreState
        data class OffsetFailed(val error: AuthError): LoadMoreState
    }
}
