package com.example.musicroom.feature.tracks.data

import kotlinx.serialization.Serializable

@Serializable
data class TrackPage (
    val items: List<Track>,
    val total: Int,
    val limit: Int,
    val offset: Int
)
