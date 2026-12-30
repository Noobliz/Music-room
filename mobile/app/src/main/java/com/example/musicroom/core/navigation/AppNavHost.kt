package com.example.musicroom.core.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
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
            NavHost(navController, startDestination = HomeRoute, modifier = modifier) {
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
            }
        }
    }
}
