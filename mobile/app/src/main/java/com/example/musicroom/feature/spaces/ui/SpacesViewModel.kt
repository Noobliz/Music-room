package com.example.musicroom.feature.spaces.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.musicroom.MusicRoomApp
import com.example.musicroom.core.ui.appendNew
import com.example.musicroom.feature.auth.data.AuthResult
import com.example.musicroom.feature.friends.ui.LoadState
import com.example.musicroom.feature.spaces.data.Space
import com.example.musicroom.feature.spaces.data.SpacePage
import com.example.musicroom.feature.spaces.data.SpacesRepository
import com.example.musicroom.feature.spaces.ui.SpacesState.PublicSpaces
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class SpacesViewModel(
    private val repository: SpacesRepository,
) : ViewModel() {
    var state: SpacesState by mutableStateOf(SpacesState())
        private set

    // Ongoing requests: cancelled when a new one starts, so an old answer never overwrites a newer one
    private var publicJob: Job? = null
    private var mineJob: Job? = null
    private var needsRefresh = true

    fun onTabSelected(tab: SpacesTab) {
        state = state.copy(tab = tab)
    }

    fun onQueryChange(value: String) {
        state = state.copy(query = value)
    }

    // Keep loaded pages on rotation. Creating or visiting a space can change either list.
    fun refreshOnReturn() {
        needsRefresh = true
    }

    fun loadIfNeeded() {
        if (needsRefresh) load()
    }

    fun load() {
        needsRefresh = false
        searchPublic()
        loadMine()
    }

    fun searchPublic() {
        publicJob?.cancel()
        val query: String? = state.query.trim().ifBlank { null }
        state = state.copy(publicSpaces = PublicSpaces.Loading)
        publicJob = viewModelScope.launch {
            val res: AuthResult<SpacePage> = repository.searchSpaces(query, null, PAGE_SIZE, 0)
            state = state.copy(
                publicSpaces = when (res) {
                    is AuthResult.Success -> PublicSpaces.Loaded(
                        query, res.data.items.distinctBy { it.id }, res.data.total,
                        nextOffset = res.data.items.size,
                    )
                    is AuthResult.Failure -> PublicSpaces.Failed(res.error)
                }
            )
        }
    }

    fun loadMorePublic() {
        val current = state.publicSpaces
        if (current !is PublicSpaces.Loaded || current.loadingMore || !current.hasMore) return
        state = state.copy(publicSpaces = current.copy(loadingMore = true, loadMoreError = null))
        publicJob = viewModelScope.launch {
            val res = repository.searchSpaces(current.query, null, PAGE_SIZE, current.nextOffset)
            state = state.copy(
                publicSpaces = when (res) {
                    is AuthResult.Success -> current.copy(
                        spaces = current.spaces.appendNew(res.data.items) { it.id },
                        total = res.data.total,
                        nextOffset = if (res.data.items.isEmpty()) res.data.total
                            else current.nextOffset + res.data.items.size,
                        loadingMore = false,
                        loadMoreError = null,
                    )
                    is AuthResult.Failure -> current.copy(loadingMore = false, loadMoreError = res.error)
                }
            )
        }
    }

    // A user has few spaces of their own: we read every page so that the two tabs
    // (owned / invited) are complete, the API has no filter on myRole.
    fun loadMine() {
        mineJob?.cancel()
        state = state.copy(mySpaces = LoadState.Loading)
        mineJob = viewModelScope.launch {
            val all = mutableListOf<Space>()
            val seen = mutableSetOf<String>()
            var offset = 0
            while (true) {
                when (val res = repository.getMySpaces(null, MINE_PAGE_SIZE, offset)) {
                    is AuthResult.Failure -> {
                        state = state.copy(mySpaces = LoadState.Failed(res.error))
                        return@launch
                    }
                    is AuthResult.Success -> {
                        val page: SpacePage = res.data
                        page.items.filterTo(all) { seen.add(it.id) }
                        offset += page.items.size
                        if (page.items.isEmpty() || offset >= page.total) break
                    }
                }
            }
            state = state.copy(mySpaces = LoadState.Loaded(all))
        }
    }

    companion object {
        private const val PAGE_SIZE = 20
        private const val MINE_PAGE_SIZE = 50 // max allowed by the API

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app: MusicRoomApp = this[APPLICATION_KEY] as MusicRoomApp
                SpacesViewModel(app.spacesRepository)
            }
        }
    }
}
