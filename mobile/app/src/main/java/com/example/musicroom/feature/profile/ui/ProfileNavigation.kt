package com.example.musicroom.feature.profile.ui

import androidx.compose.runtime.LaunchedEffect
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
            onEditClick = {
                val current = profileViewModel.state
                if (current is ProfileState.Loaded) {
                    editProfileViewModel.start(current.profile)
                    navController.navigate(EditProfileRoute)
                }
            },
            onBackClick = { navController.navigateUp() },
            onChangeAvatarClick = onChangeAvatarClick,
            onDeleteAvatarClick = { profileViewModel.deleteAvatar() },
        )
    }
    composable<EditProfileRoute> {
        val editState = editProfileViewModel.state
        LaunchedEffect(editState.saved) {
            if (editState.saved) {
                editProfileViewModel.reset()
                navController.navigateUp()
            }
        }
        EditProfileScreen(
            state = editState,
            onCancelClick = { navController.navigateUp() },
            onUsernameChange = { editProfileViewModel.onUsernameChange(it) },
            onBioChange = { editProfileViewModel.onBioChange(it) },
            onGenreToggle = { editProfileViewModel.onGenreToggle(it) },
            onFullNameChange = { editProfileViewModel.onFullNameChange(it) },
            onBirthDateChange = { editProfileViewModel.onBirthDateChange(it) },
            onSaveClick = { editProfileViewModel.save() },
        )
    }
}
