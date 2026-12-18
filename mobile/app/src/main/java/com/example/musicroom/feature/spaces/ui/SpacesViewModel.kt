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

    fun onTabSelected(tab: SpacesTab) {
        state = state.copy(tab = tab)
    }

    fun onQueryChange(value: String) {
        state = state.copy(query = value)
    }

    fun load() {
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
                    is AuthResult.Success -> PublicSpaces.Loaded(query, res.data.items, res.data.total)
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
            val res = repository.searchSpaces(current.query, null, PAGE_SIZE, current.spaces.size)
            state = state.copy(
                publicSpaces = when (res) {
                    is AuthResult.Success -> current.copy(
                        spaces = current.spaces.appendNew(res.data.items),
                        total = res.data.total,
                        loadingMore = false,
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
            val all: MutableList<Space> = mutableListOf()
            var offset = 0
            while (true) {
                when (val res = repository.getMySpaces(null, MINE_PAGE_SIZE, offset)) {
                    is AuthResult.Failure -> {
                        state = state.copy(mySpaces = LoadState.Failed(res.error))
                        return@launch
                    }
                    is AuthResult.Success -> {
                        val page: SpacePage = res.data
                        all.addAll(page.items.filter { s -> all.none { it.id == s.id } })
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

// Offset pagination: if a space was created between two pages, the next page repeats
// one we already have. A duplicate key would crash the LazyColumn, so we skip it.
private fun List<Space>.appendNew(page: List<Space>): List<Space> {
    val known: Set<String> = map { it.id }.toSet()
    return this + page.filter { it.id !in known }
}
