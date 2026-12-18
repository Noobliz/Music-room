package com.example.musicroom.feature.spaces.ui

import com.example.musicroom.feature.spaces.data.SpaceAccessMode
import com.example.musicroom.feature.spaces.data.SpaceKind
import com.example.musicroom.feature.spaces.data.SpaceVisibility

// Texts shown to the user for the enums of the API (pure UI functions)

fun SpaceKind.label(): String =
    when (this) {
        SpaceKind.EVENT -> "Événement"
        SpaceKind.PLAYLIST -> "Playlist"
    }

fun SpaceVisibility.label(): String =
    when (this) {
        SpaceVisibility.PUBLIC -> "Public"
        SpaceVisibility.PRIVATE -> "Privé"
    }

fun SpaceAccessMode.label(): String =
    when (this) {
        SpaceAccessMode.EVERYONE -> "Ouvert à tous"
        SpaceAccessMode.INVITED_ONLY -> "Invités seulement"
        SpaceAccessMode.LOCATION_TIME -> "Lieu et horaire"
    }
