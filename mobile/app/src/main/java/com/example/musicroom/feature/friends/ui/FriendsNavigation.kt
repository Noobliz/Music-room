package com.example.musicroom.feature.friends.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.example.musicroom.core.navigation.FriendsRoute
import com.example.musicroom.core.navigation.UserProfileRoute
import com.example.musicroom.core.navigation.UserSearchRoute
import com.example.musicroom.core.navigation.navigateFrom
import com.example.musicroom.feature.friends.data.Friend
import com.example.musicroom.feature.friends.data.FriendRequest
import com.example.musicroom.feature.friends.data.Relationship

fun NavGraphBuilder.friendsDestinations(
    navController: NavController,
    friendsViewModel: FriendsViewModel,
    userSearchViewModel: UserSearchViewModel,
    userProfileViewModel: UserProfileViewModel,
) {
    composable<FriendsRoute> { entry ->
        // Launched every time this screen comes back to the top (back from a profile too)
        LaunchedEffect(Unit) { friendsViewModel.load() }
        FriendsScreen(
            state = friendsViewModel.state,
            onTabSelected = { friendsViewModel.onTabSelected(it) },
            onRefreshClick = { friendsViewModel.load() },
            onFriendClick = { f: Friend ->
                navController.navigateFrom(entry, UserProfileRoute(f.user.id, Relationship.FRIEND))
            },
            onRemoveFriendClick = { f: Friend -> friendsViewModel.removeFriend(f.user.id) },
            onReceivedRequestClick = { r: FriendRequest ->
                navController.navigateFrom(entry, UserProfileRoute(r.user.id, Relationship.REQUEST_RECEIVED, r.id))
            },
            onSentRequestClick = { r: FriendRequest ->
                navController.navigateFrom(entry, UserProfileRoute(r.user.id, Relationship.REQUEST_SENT, r.id))
            },
            onAcceptClick = { r: FriendRequest -> friendsViewModel.acceptRequest(r.id) },
            onDeclineClick = { r: FriendRequest -> friendsViewModel.deleteRequest(r.id) },
            onCancelClick = { r: FriendRequest -> friendsViewModel.deleteRequest(r.id) },
            onBackClick = dropUnlessResumed { navController.navigateUp() },
        )
    }
    composable<UserSearchRoute> { entry ->
        LaunchedEffect(Unit) { userSearchViewModel.refresh() }
        UserSearchScreen(
            state = userSearchViewModel.state,
            onQueryChange = { userSearchViewModel.onQueryChange(it) },
            onSearchClick = { userSearchViewModel.search() },
            onUserClick = { found ->
                navController.navigateFrom(entry, UserProfileRoute(found.id, found.relationship, found.requestId))
            },
            onBackClick = dropUnlessResumed { navController.navigateUp() },
        )
    }
    composable<UserProfileRoute> { backStackEntry ->
        // The parameters travel with the screen, inside its entry of the back stack
        val route: UserProfileRoute = backStackEntry.toRoute()
        LaunchedEffect(route) {
            userProfileViewModel.load(route.userId, route.relationship, route.requestId)
        }
        UserProfileScreen(
            state = userProfileViewModel.state,
            onRetryClick = { userProfileViewModel.load(route.userId, route.relationship, route.requestId) },
            onBackClick = dropUnlessResumed { navController.navigateUp() },
            onAddClick = { userProfileViewModel.sendRequest() },
            onAcceptClick = { userProfileViewModel.acceptRequest() },
            onDeclineClick = { userProfileViewModel.deleteRequest() },
            onCancelClick = { userProfileViewModel.deleteRequest() },
            onRemoveClick = { userProfileViewModel.removeFriend() },
        )
    }
}
