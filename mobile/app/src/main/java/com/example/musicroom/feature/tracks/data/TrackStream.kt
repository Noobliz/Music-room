package com.example.musicroom.feature.tracks.data

import kotlinx.serialization.Serializable

@Serializable
data class TrackStream (
    val url: String,
    val expiresAt: String,
)