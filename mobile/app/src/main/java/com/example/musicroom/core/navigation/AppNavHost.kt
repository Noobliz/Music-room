package com.example.musicroom.core.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
import com.example.musicroom.feature.tracks.ui.SearchTracksViewModel
import com.example.musicroom.feature.tracks.ui.catalogDestination

// The logged-in part of the app. Called only while a user is logged in:
// on logout it leaves the composition and its back stack is dropped with it.
// Each feature adds its own destinations (fun NavGraphBuilder.xxx in feature/*/ui/*Navigation.kt).
@Composable
fun AppNavHost(
    user: AuthUser,
    profileViewModel: ProfileViewModel,
    editProfileViewModel: EditProfileViewModel,
    linkedAccountsViewModel: LinkedAccountsViewModel,
    friendsViewModel: FriendsViewModel,
    userSearchViewModel: UserSearchViewModel,
    userProfileViewModel: UserProfileViewModel,
    searchTracksViewModel: SearchTracksViewModel,
    audioPlayer: AudioPlayer,
    onScreenOpened: (String) -> Unit,
    onLogoutClick: () -> Unit,
    onChangeAvatarClick: () -> Unit,
    onLinkGoogleClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    ReportOpenedScreens(navController, onScreenOpened)
    NavHost(
        navController = navController,
        startDestination = HomeRoute,
        modifier = modifier,
    ) {
        composable<HomeRoute> {
            HomeScreen(
                user = user,
                onLogoutClick = onLogoutClick,
                onProfileClick = { navController.navigate(ProfileRoute) },
                onFriendsClick = { navController.navigate(FriendsRoute) },
                onCatalogClick = { navController.navigate(CatalogRoute) },
                onSpacesClick = { navController.navigate(SpacesRoute) },
                onLinkedAccountsClick = { navController.navigate(LinkedAccountsRoute) },
                onUserSearchClick = { navController.navigate(UserSearchRoute) },
            )
        }
        profileDestinations(navController, profileViewModel, editProfileViewModel, onChangeAvatarClick)
        linkedAccountsDestination(navController, linkedAccountsViewModel, onLinkGoogleClick)
        friendsDestinations(navController, friendsViewModel, userSearchViewModel, userProfileViewModel)
        catalogDestination(navController, searchTracksViewModel, onTrackClick = { audioPlayer.play(it) })
        spacesDestinations(navController)
    }
}
