package com.example.musicroom

import com.example.musicroom.feature.auth.data.AuthError
import com.example.musicroom.feature.auth.data.AuthResult.Failure
import com.example.musicroom.feature.auth.data.AuthResult.Success
import com.example.musicroom.feature.friends.ui.LoadState
import com.example.musicroom.feature.spaces.data.SpacePage
import com.example.musicroom.feature.spaces.data.SpaceRole
import com.example.musicroom.feature.spaces.data.SpacesRepository
import com.example.musicroom.feature.spaces.ui.SpacesState.PublicSpaces
import com.example.musicroom.feature.spaces.ui.SpacesViewModel
import com.example.musicroom.feature.spaces.ui.previewSpace
import com.example.musicroom.feature.tracks.data.Track
import com.example.musicroom.feature.tracks.data.TrackPage
import com.example.musicroom.feature.tracks.data.TracksRepository
import com.example.musicroom.feature.tracks.ui.SearchTracksState.SearchResult
import com.example.musicroom.feature.tracks.ui.SearchTracksViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PaginationTest {
    @get:Rule val main = MainDispatcherRule()

    @Test
    fun overlappingPagesKeepUniqueKeysAndAdvanceByRowsReadEvenAfterRetry() = runTest {
        val tracks = (1..41).map { Track("$it", "Song $it", "Artist", null, 1000, null, null, null) }
        val repo = mockk<TracksRepository>()
        coEvery { repo.getTracks(null, 20, 0) } returns Success(TrackPage(tracks.take(20), 41, 20, 0))
        coEvery { repo.getTracks(null, 20, 20) } returns Failure(AuthError.Network) andThen
            Success(TrackPage(tracks.subList(19, 39), 42, 20, 20))
        coEvery { repo.getTracks(null, 20, 40) } returns Success(TrackPage(tracks.takeLast(2), 42, 20, 40))

        val vm = SearchTracksViewModel(repo)
        runCurrent()
        repeat(3) { vm.loadMore() }
        runCurrent()
        coVerify(exactly = 1) { repo.getTracks(null, 20, 20) }
        vm.loadMore()
        runCurrent()
        assertEquals(tracks.take(39), (vm.state.result as SearchResult.Loaded).tracks)
        vm.loadMore()
        runCurrent()
        val result = vm.state.result as SearchResult.Loaded
        assertEquals(tracks, result.tracks)
        assertFalse(result.hasMore)
    }

    @Test
    fun returningFromDetailRefreshesButRotationKeepsBothListsAndTheCurrentPage() = runTest {
        val owned = (1..50).map { previewSpace("$it", "Space $it", SpaceRole.OWNER) }
        val invited = previewSpace("51", "Private", SpaceRole.INVITED)
        val repo = mockk<SpacesRepository>()
        coEvery { repo.getMySpaces(null, 50, 0) } returns Success(SpacePage(owned, 52, 50, 0))
        coEvery { repo.getMySpaces(null, 50, 50) } returns Success(SpacePage(listOf(owned.last(), invited), 52, 50, 50))
        coEvery { repo.searchSpaces(null, null, 20, 0) } returns Success(SpacePage(owned.take(20), 50, 20, 0))
        coEvery { repo.searchSpaces(null, null, 20, 20) } returns Success(SpacePage(owned.subList(20, 40), 50, 20, 20))
        val vm = SpacesViewModel(repo)
        vm.loadIfNeeded()
        runCurrent()
        vm.loadMorePublic()
        runCurrent()
        vm.loadIfNeeded()
        runCurrent()
        assertEquals(owned.take(40), (vm.state.publicSpaces as PublicSpaces.Loaded).spaces)
        assertEquals(LoadState.Loaded(owned), vm.state.owned)
        assertEquals(LoadState.Loaded(listOf(invited)), vm.state.invited)
        vm.refreshOnReturn()
        vm.loadIfNeeded()
        runCurrent()
        coVerify(exactly = 2) { repo.getMySpaces(null, 50, 0) }
        coVerify(exactly = 2) { repo.searchSpaces(null, null, 20, 0) }
    }

    @Test
    fun successfulRetryClearsTheErrorSoTheNextPageLoadsAutomatically() = runTest {
        val spaces = (1..41).map { previewSpace("$it", "Space $it", SpaceRole.NONE) }
        val repo = mockk<SpacesRepository>()
        coEvery { repo.searchSpaces(null, null, 20, 0) } returns Success(SpacePage(spaces.take(20), 41, 20, 0))
        coEvery { repo.searchSpaces(null, null, 20, 20) } returns Failure(AuthError.Network) andThen
            Success(SpacePage(spaces.subList(20, 40), 41, 20, 20))
        val vm = SpacesViewModel(repo)
        vm.searchPublic()
        runCurrent()
        vm.loadMorePublic()
        runCurrent()
        assertEquals(AuthError.Network, (vm.state.publicSpaces as PublicSpaces.Loaded).loadMoreError)
        vm.loadMorePublic()
        runCurrent()
        val result = vm.state.publicSpaces as PublicSpaces.Loaded
        assertNull(result.loadMoreError)
        assertEquals(40, result.nextOffset)
    }

    @Test
    fun duplicateOnlyPageDoesNotLoopOnTheSamePublicSpaces() = runTest {
        val spaces = (1..20).map { previewSpace("$it", "Space $it", SpaceRole.NONE) }
        val repo = mockk<SpacesRepository>()
        coEvery { repo.searchSpaces(null, null, 20, 0) } returns Success(SpacePage(spaces, 40, 20, 0))
        coEvery { repo.searchSpaces(null, null, 20, 20) } returns Success(SpacePage(spaces, 40, 20, 20))
        val vm = SpacesViewModel(repo)
        vm.searchPublic()
        runCurrent()
        vm.loadMorePublic()
        runCurrent()
        val result = vm.state.publicSpaces as PublicSpaces.Loaded
        assertEquals(spaces, result.spaces)
        assertFalse(result.hasMore)
    }
}
