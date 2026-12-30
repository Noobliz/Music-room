package com.example.musicroom

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.example.musicroom.feature.friends.ui.LoadState
import com.example.musicroom.feature.spaces.data.SpaceRole
import com.example.musicroom.feature.spaces.ui.SpaceDetailScreen
import com.example.musicroom.feature.spaces.ui.SpaceDetailState
import com.example.musicroom.feature.spaces.ui.SpacesScreen
import com.example.musicroom.feature.spaces.ui.SpacesState
import com.example.musicroom.feature.spaces.ui.SpacesTab
import com.example.musicroom.feature.spaces.ui.previewSpace
import com.example.musicroom.feature.tracks.data.Track
import com.example.musicroom.feature.tracks.ui.SearchTracksScreen
import com.example.musicroom.feature.tracks.ui.SearchTracksState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CompactScreensTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun lastTrackIsPlayableWithLittleSpaceAboveThePlayer() {
        val tracks = (1..200).map { Track("$it", "Song $it", "Artist", null, 1000, null, null, null) }
        var selected: Track? = null
        compose.setContent {
            Box(Modifier.height(240.dp)) {
                SearchTracksScreen(
                    state = SearchTracksState(result = SearchTracksState.SearchResult.Loaded(null, tracks, 200)),
                    onQueryChange = {}, onSearchClick = {}, onLoadMore = {}, onTrackClick = { selected = it },
                    onBackClick = {},
                )
            }
        }
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Song 200"))
        compose.onNodeWithText("Song 200").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(tracks.last(), selected) }
    }

    @Test
    fun publicSpacesRemainReachableBelowTabsAndSearch() {
        val space = previewSpace("1", "Test room", SpaceRole.OWNER)
        compose.setContent {
            Box(Modifier.height(240.dp)) {
                SpacesScreen(
                    state = SpacesState(publicSpaces = SpacesState.PublicSpaces.Loaded(null, listOf(space), 1)),
                    onTabSelected = {}, onQueryChange = {}, onSearchClick = {}, onLoadMorePublic = {},
                    onRefreshClick = {}, onCreateClick = {}, onSpaceClick = {}, onBackClick = {},
                )
            }
        }
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(space.name))
        compose.onNodeWithText(space.name).assertIsDisplayed()
    }

    @Test
    fun publicScrollPositionSurvivesRecreationButDoesNotHideTheFirstOwnedSpace() {
        val shared = (1..15).map { previewSpace("$it", "Public $it", SpaceRole.OWNER) }
        val privateRoom = previewSpace("16", "Private", SpaceRole.OWNER)
        val tab = mutableStateOf(SpacesTab.PUBLIC)
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            Box(Modifier.height(480.dp)) {
                SpacesScreen(
                    state = SpacesState(
                        tab = tab.value,
                        publicSpaces = SpacesState.PublicSpaces.Loaded(null, shared, shared.size),
                        mySpaces = LoadState.Loaded(listOf(privateRoom) + shared),
                    ),
                    onTabSelected = { tab.value = it }, onQueryChange = {}, onSearchClick = {},
                    onLoadMorePublic = {}, onRefreshClick = {}, onCreateClick = {},
                    onSpaceClick = {}, onBackClick = {},
                )
            }
        }
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(shared.last().name))
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText(shared.last().name).assertIsDisplayed()
        compose.runOnIdle { tab.value = SpacesTab.MINE }
        compose.onNodeWithText(privateRoom.name).assertIsDisplayed()
    }

    @Test
    fun longDescriptionStillAllowsInvitingOnlyAfterInvitationsLoad() {
        val space = previewSpace("1", "Room", SpaceRole.OWNER).copy(description = "Text ".repeat(100))
        val state = mutableStateOf(SpaceDetailState(space = LoadState.Loaded(space), invitations = LoadState.Loading))
        var clicks = 0
        compose.setContent {
            Box(Modifier.height(240.dp)) {
                SpaceDetailScreen(
                    state = state.value, onRetryClick = {}, onInviteClick = { clicks++ },
                    onInviteFriend = {}, onCloseInviteDialog = {}, onRemoveInvitation = {},
                    onDeleteClick = {}, onBackClick = {},
                )
            }
        }
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Inviter un ami"))
        compose.onNodeWithText("Inviter un ami").assertIsNotEnabled()
        compose.runOnIdle { state.value = state.value.copy(invitations = LoadState.Loaded(emptyList())) }
        compose.onNodeWithText("Inviter un ami").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, clicks) }
    }
}
