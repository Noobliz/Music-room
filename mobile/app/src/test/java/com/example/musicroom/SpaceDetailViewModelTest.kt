package com.example.musicroom

import androidx.lifecycle.viewModelScope
import com.example.musicroom.core.realtime.RealtimeClient
import com.example.musicroom.core.realtime.RealtimeErrorData
import com.example.musicroom.core.realtime.RealtimeEvent
import com.example.musicroom.feature.auth.data.AuthError
import com.example.musicroom.feature.auth.data.AuthResult.Failure
import com.example.musicroom.feature.auth.data.AuthResult.Success
import com.example.musicroom.feature.friends.data.Friend
import com.example.musicroom.feature.friends.data.FriendUser
import com.example.musicroom.feature.friends.data.FriendsRepository
import com.example.musicroom.feature.friends.ui.LoadState
import com.example.musicroom.feature.spaces.data.SpaceInvitation
import com.example.musicroom.feature.spaces.data.SpaceRole
import com.example.musicroom.feature.spaces.data.SpacesRepository
import com.example.musicroom.feature.spaces.ui.SpaceDetailViewModel
import com.example.musicroom.feature.spaces.ui.previewSpace
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verifyOrder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SpaceDetailViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val spaces = mockk<SpacesRepository>()
    private val friends = mockk<FriendsRepository>()
    private val events = MutableSharedFlow<RealtimeEvent>()
    private val realtime = mockk<RealtimeClient>(relaxUnitFun = true) {
        every { events } returns this@SpaceDetailViewModelTest.events
    }
    private val space = previewSpace("room", "Initial", SpaceRole.INVITED)
    private val vm by lazy { SpaceDetailViewModel(spaces, friends, realtime) }

    @After
    fun cleanUp() = vm.viewModelScope.cancel()

    @Test
    fun retryAfterRevocationSubscribesAgainAndReceivesRename() = runTest {
        coEvery { spaces.getSpace(space.id) } returns Success(space)
        vm.load(space.id)
        runCurrent()
        events.emit(RealtimeEvent.SpaceAccessRevoked(space.id, 1))
        runCurrent()
        assertEquals(LoadState.Failed(AuthError.SpaceNotFound), vm.state.space)
        vm.load(space.id)
        runCurrent()
        verifyOrder {
            realtime.subscribe(space.id)
            realtime.unsubscribe(space.id)
            realtime.subscribe(space.id)
        }
        val renamed = space.copy(name = "Renamed", version = 2)
        events.emit(RealtimeEvent.SpaceUpdated(renamed, 2))
        runCurrent()
        assertEquals(LoadState.Loaded(renamed), vm.state.space)
    }

    @Test
    fun reconnectDoesNotRestartAnUpToDateGetWhenTheSubscriptionIsAcknowledged() = runTest {
        val pending = CompletableDeferred<Unit>()
        coEvery { spaces.getSpace(space.id) } returns Success(space) coAndThen {
            pending.await()
            Success(space.copy(version = 3))
        }
        vm.load(space.id)
        runCurrent()
        events.emit(RealtimeEvent.Reconnected)
        runCurrent()
        events.emit(RealtimeEvent.Subscribed(space.id, 3))
        runCurrent()
        pending.complete(Unit)
        runCurrent()
        coVerify(exactly = 2) { spaces.getSpace(space.id) }
        assertEquals(LoadState.Loaded(space.copy(version = 3)), vm.state.space)
    }

    @Test
    fun newerSubscriptionVersionDuringReconnectRequiresAnotherGet() = runTest {
        val pending = CompletableDeferred<Unit>()
        val latest = space.copy(version = 3, name = "Latest")
        coEvery { spaces.getSpace(space.id) } returns Success(space) coAndThen {
            pending.await()
            Success(space.copy(version = 2))
        } andThen Success(latest)
        vm.load(space.id)
        runCurrent()
        events.emit(RealtimeEvent.Reconnected)
        runCurrent()
        events.emit(RealtimeEvent.Subscribed(space.id, 3))
        runCurrent()
        pending.complete(Unit)
        runCurrent()
        assertEquals(LoadState.Loaded(latest), vm.state.space)
    }

    @Test
    fun lostAccessDuringReconnectWinsOverLateGet() = runTest {
        val pending = CompletableDeferred<Unit>()
        coEvery { spaces.getSpace(space.id) } returns Success(space) coAndThen {
            pending.await()
            Success(space)
        }
        vm.load(space.id)
        runCurrent()
        events.emit(RealtimeEvent.Reconnected)
        runCurrent()
        events.emit(RealtimeEvent.ServerError(RealtimeErrorData("SPACE_NOT_FOUND", "Missing"), space.id))
        pending.complete(Unit)
        runCurrent()
        assertEquals(LoadState.Failed(AuthError.SpaceNotFound), vm.state.space)
    }

    @Test
    fun restNotFoundAfterReconnectAlsoReleasesTheSubscription() = runTest {
        coEvery { spaces.getSpace(space.id) } returnsMany listOf(
            Success(space), Failure(AuthError.SpaceNotFound), Success(space),
        )
        vm.load(space.id)
        runCurrent()
        events.emit(RealtimeEvent.Reconnected)
        runCurrent()
        vm.load(space.id)
        runCurrent()
        verifyOrder {
            realtime.subscribe(space.id)
            realtime.unsubscribe(space.id)
            realtime.subscribe(space.id)
        }
    }

    @Test
    fun invitationsMustBeKnownBeforeOpeningAndAlreadyInvitedFriendsAreExcluded() = runTest {
        val invited = FriendUser("a", "Alice", null)
        val available = FriendUser("b", "Bob", null)
        val pending = CompletableDeferred<Unit>()
        coEvery { spaces.getSpace(space.id) } returns Success(space.copy(myRole = SpaceRole.OWNER))
        coEvery { spaces.getInvitations(space.id) } coAnswers {
            pending.await()
            Success(listOf(SpaceInvitation(invited, "2026-01-01")))
        }
        coEvery { friends.getFriends() } returns Success(listOf(invited, available).map { Friend(it, "2025-01-01") })
        vm.load(space.id)
        runCurrent()
        vm.openInviteDialog()
        runCurrent()
        assertNull(vm.state.invitableFriends)
        pending.complete(Unit)
        runCurrent()
        vm.openInviteDialog()
        runCurrent()
        assertEquals(LoadState.Loaded(listOf(available)), vm.state.invitableFriends)
    }
}
