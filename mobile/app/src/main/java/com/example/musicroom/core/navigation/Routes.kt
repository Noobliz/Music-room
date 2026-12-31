package com.example.musicroom.core.navigation
import com.example.musicroom.feature.friends.data.Relationship
import kotlinx.serialization.Serializable


@Serializable
data object HomeRoute

@Serializable
data object ProfileRoute

@Serializable
data object FriendsRoute

@Serializable
data class UserProfileRoute(val userId: String, val relationship: Relationship, val requestId: String? = null)

@Serializable
data object CatalogRoute

@Serializable
data object SpacesRoute

@Serializable
data object CreateSpaceRoute

@Serializable
data class SpaceDetailRoute(val spaceId: String)

// Opened from SpaceDetailRoute only: it uses the ViewModel of that entry
@Serializable
data object EditSpaceRoute

@Serializable
data class PlaylistRoute(val spaceId: String)

// Opened from PlaylistRoute only: it uses the ViewModel of that entry
@Serializable
data object AddTracksRoute

@Serializable
data object LinkedAccountsRoute

@Serializable
data object EditProfileRoute

@Serializable
data object UserSearchRoute

