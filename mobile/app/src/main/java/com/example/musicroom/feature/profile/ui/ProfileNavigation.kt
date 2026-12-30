package com.example.musicroom.feature.profile.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.withResumed
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.example.musicroom.core.navigation.EditProfileRoute
import com.example.musicroom.core.navigation.ProfileRoute

fun NavGraphBuilder.profileDestinations(
    navController: NavController,
    profileViewModel: ProfileViewModel,
    editProfileViewModel: EditProfileViewModel,
    onChangeAvatarClick: () -> Unit,
) {
    composable<ProfileRoute> {
        // launched everytime this screen comes back to the top of the pile
        LaunchedEffect(Unit) { profileViewModel.load() }
        ProfileScreen(
            state = profileViewModel.state,
            onRetryClick = { profileViewModel.load() },
            onEditClick = dropUnlessResumed {
                val current = profileViewModel.state
                if (current is ProfileState.Loaded) {
                    editProfileViewModel.start(current.profile)
                    navController.navigate(EditProfileRoute) { launchSingleTop = true }
                }
            },
            onBackClick = dropUnlessResumed { navController.navigateUp() },
            onChangeAvatarClick = onChangeAvatarClick,
            onDeleteAvatarClick = { profileViewModel.deleteAvatar() },
        )
    }
    composable<EditProfileRoute> { entry ->
        val editState = editProfileViewModel.state
        LaunchedEffect(editState.saved) {
            if (editState.saved) entry.withResumed {
                editProfileViewModel.reset()
                navController.navigateUp()
            }
        }
        EditProfileScreen(
            state = editState,
            onCancelClick = dropUnlessResumed { navController.navigateUp() },
            onUsernameChange = { editProfileViewModel.onUsernameChange(it) },
            onBioChange = { editProfileViewModel.onBioChange(it) },
            onGenreToggle = { editProfileViewModel.onGenreToggle(it) },
            onFullNameChange = { editProfileViewModel.onFullNameChange(it) },
            onBirthDateChange = { editProfileViewModel.onBirthDateChange(it) },
            onSaveClick = { editProfileViewModel.save() },
        )
    }
}
