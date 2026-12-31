package com.example.musicroom.feature.auth.data

import com.example.musicroom.feature.playlist.data.Playlist

sealed interface AuthError {
    data object EmailNotVerified : AuthError
    data object InvalidOrExpiredLink : AuthError
    data object UsernameTaken : AuthError
    data object InvalidCredentials : AuthError
    data object RateLimited : AuthError
    data class Validation(val fields: List<FieldError>) : AuthError
    data object Network : AuthError
    data class Unknown(val httpCode: Int?) : AuthError

    data object InvalidIdToken : AuthError

    data object IdentityAlreadyLinked : AuthError

    data object LastIdentity : AuthError

    data object IdentityNotFound : AuthError

    data object IdentityNotDeletable : AuthError

    data object NoGoogleAccount : AuthError

    data object ProfileNotFound : AuthError

    data object PayloadTooLarge: AuthError

    data object UnsupportedMediaType: AuthError

    // Friends
    data object CannotFriendSelf : AuthError

    data object AlreadyFriends : AuthError

    data object FriendRequestExists : AuthError

    data object FriendRequestNotFound : AuthError

    data object FriendNotFound : AuthError

    // Spaces
    data object SpaceNotFound : AuthError

    data object SpaceActionForbidden : AuthError

    data object NotSpaceOwner : AuthError

    data object CannotInviteSelf : AuthError

    data object InviteeNotFriend : AuthError

    data object AlreadyInvited : AuthError

    data object SpaceInvitationNotFound : AuthError

    // Playlist: `current` is the state sent by the server with the 409
    data class PlaylistConflict(val current: Playlist) : AuthError

    data class TrackAlreadyInPlaylist(val current: Playlist) : AuthError

    data object TrackNotFound : AuthError

}
