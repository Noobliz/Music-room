package com.example.musicroom.feature.tracks.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import com.example.musicroom.feature.tracks.data.TracksRepository
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.musicroom.MusicRoomApp
import com.example.musicroom.core.ui.appendNew
import com.example.musicroom.feature.auth.data.AuthResult
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import com.example.musicroom.feature.tracks.data.TrackPage
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class SearchTracksViewModel(
    private val repository: TracksRepository
) : ViewModel() {
    var state: SearchTracksState by mutableStateOf<SearchTracksState>(SearchTracksState())
        private set

    // ongoing request, we cancel it when a new request starts, to not have change of state belonging to an old one
    private var job: Job? = null

    init {
        search()
    }

    fun onQueryChange(value: String) {
        state = state.copy(query = value)
    }

    fun search() {
        job?.cancel()
        val query: String? = state.query.trim().ifBlank { null }
        state = state.copy(result = SearchTracksState.SearchResult.FirstLoading)
        job = viewModelScope.launch {
            val res: AuthResult<TrackPage> = repository.getTracks(query, PAGE_SIZE, 0)
            state = when (res) {
                is AuthResult.Success -> {
                    val page = res.data
                    if (page.items.isEmpty()) {
                        state.copy(result = SearchTracksState.SearchResult.NoResult)
                    } else {
                        state.copy(
                            result = SearchTracksState.SearchResult.Loaded(
                                query = query,
                                tracks = page.items.distinctBy { it.id },
                                total = page.total,
                                nextOffset = page.items.size,
                            )
                        )
                    }
                }

                is AuthResult.Failure -> state.copy(
                    result = SearchTracksState.SearchResult.Failed(res.error)
                )
            }

        }
    }

    fun loadMore() {
        val current = state.result
        if (current !is SearchTracksState.SearchResult.Loaded) return
        if (current.loadMore is SearchTracksState.LoadMoreState.LoadingOffset) return
        if (!current.hasMore) return

        state =
            state.copy(result = current.copy(loadMore = SearchTracksState.LoadMoreState.LoadingOffset))

        job = viewModelScope.launch {
            val res = repository.getTracks(
                current.query,
                PAGE_SIZE,
                offset = current.nextOffset,
            )
            state = when (res) {
                is AuthResult.Success -> state.copy(
                    result = current.copy(
                        tracks = current.tracks.appendNew(res.data.items) { it.id },
                        total = res.data.total,
                        nextOffset = if (res.data.items.isEmpty()) res.data.total
                            else current.nextOffset + res.data.items.size,
                        loadMore = SearchTracksState.LoadMoreState.Idle,
                    )
                )

                is AuthResult.Failure -> state.copy(
                    result = current.copy(
                        loadMore = SearchTracksState.LoadMoreState.OffsetFailed(res.error),
                    )
                )
            }
        }
    }


    companion object {
        private const val PAGE_SIZE = 20

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app: MusicRoomApp = this[APPLICATION_KEY] as MusicRoomApp
                SearchTracksViewModel(app.tracksRepository)
            }
        }
    }
}

