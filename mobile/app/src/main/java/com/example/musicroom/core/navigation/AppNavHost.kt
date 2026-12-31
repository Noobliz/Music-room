package com.example.musicroom.core.navigation

import android.view.ViewConfiguration
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.musicroom.core.player.AudioPlayer
import com.example.musicroom.feature.auth.data.AuthUser
import com.example.musicroom.feature.auth.ui.LinkedAccountsViewModel
import com.example.musicroom.feature.auth.ui.linkedAccountsDestination
import com.example.musicroom.feature.friends.ui.FriendsViewModel
import com.example.musicroom.feature.friends.ui.UserProfileViewModel
import com.example.musicroom.feature.friends.ui.UserSearchViewModel
import com.example.musicroom.feature.friends.ui.friendsDestinations
import com.example.musicroom.feature.home.ui.HomeScreen
import com.example.musicroom.feature.playlist.ui.playlistDestinations
import com.example.musicroom.feature.profile.ui.EditProfileViewModel
import com.example.musicroom.feature.profile.ui.ProfileViewModel
import com.example.musicroom.feature.profile.ui.profileDestinations
import com.example.musicroom.feature.spaces.ui.spacesDestinations
import com.example.musicroom.feature.tracks.ui.catalogDestination

@Composable
internal fun NavController.singleTopClick(route: Any): () -> Unit =
    dropUnlessResumed { navigate(route) { launchSingleTop = true } }

internal fun NavController.navigateFrom(source: NavBackStackEntry, route: Any) {
    if (source === currentBackStackEntry && source.lifecycle.currentState == Lifecycle.State.RESUMED) {
        navigate(route)
    }
}

// A second tap can hit a row or text field underneath the button that opened the screen.
@Composable
private fun Modifier.preventTapThrough(navController: NavController): Modifier {
    val slop = ViewConfiguration.get(LocalContext.current).scaledDoubleTapSlop
    return pointerInput(navController, slop) {
        var lastEntry: NavBackStackEntry? = null
        var lastPosition = Offset.Zero
        var lastUpTime = 0L
        awaitEachGesture {
            val down = awaitFirstDown(pass = PointerEventPass.Initial)
            val entry = navController.currentBackStackEntry
            if (
                lastEntry != null && lastEntry !== entry &&
                down.uptimeMillis - lastUpTime <= viewConfiguration.doubleTapTimeoutMillis &&
                (down.position - lastPosition).getDistance() <= slop
            ) {
                down.consume()
                waitForUpOrCancellation(PointerEventPass.Initial)?.consume()
                return@awaitEachGesture
            }
            val up = waitForUpOrCancellation(PointerEventPass.Initial) ?: return@awaitEachGesture
            lastEntry = entry
            lastPosition = down.position
            lastUpTime = up.uptimeMillis
        }
    }
}

@Composable
fun AppNavHost(
    user: AuthUser,
    profileViewModel: ProfileViewModel,
    editProfileViewModel: EditProfileViewModel,
    linkedAccountsViewModel: LinkedAccountsViewModel,
    friendsViewModel: FriendsViewModel,
    userSearchViewModel: UserSearchViewModel,
    userProfileViewModel: UserProfileViewModel,
    audioPlayer: AudioPlayer,
    onLogoutClick: () -> Unit,
    onChangeAvatarClick: () -> Unit,
    onLinkGoogleClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    key(user.id) {
        // Keep the stack across rotations, but clear all its ViewModels when the session leaves.
        val sessionOwner = rememberViewModelStoreOwner()
        val navController = rememberNavController()
        CompositionLocalProvider(LocalViewModelStoreOwner provides sessionOwner) {
            NavHost(
                navController = navController,
                startDestination = HomeRoute,
                modifier = modifier.preventTapThrough(navController),
            ) {
                composable<HomeRoute> {
                    HomeScreen(
                        user = user,
                        onLogoutClick = dropUnlessResumed { onLogoutClick() },
                        onProfileClick = navController.singleTopClick(ProfileRoute),
                        onFriendsClick = navController.singleTopClick(FriendsRoute),
                        onCatalogClick = navController.singleTopClick(CatalogRoute),
                        onSpacesClick = navController.singleTopClick(SpacesRoute),
                        onLinkedAccountsClick = navController.singleTopClick(LinkedAccountsRoute),
                        onUserSearchClick = navController.singleTopClick(UserSearchRoute),
                    )
                }
                profileDestinations(navController, profileViewModel, editProfileViewModel, onChangeAvatarClick)
                linkedAccountsDestination(navController, linkedAccountsViewModel, onLinkGoogleClick)
                friendsDestinations(navController, friendsViewModel, userSearchViewModel, userProfileViewModel)
                catalogDestination(navController, sessionOwner, onTrackClick = { audioPlayer.play(it) })
                spacesDestinations(navController)
                playlistDestinations(navController)
            }
        }
    }
}
