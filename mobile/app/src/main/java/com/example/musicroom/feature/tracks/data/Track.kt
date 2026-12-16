package com.example.musicroom.feature.tracks.data

import kotlinx.serialization.Serializable


@Serializable
data class Track (
    val id: String,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long,
    val coverUrl: String?,
    val license: String?,
    val attribution: String?,

)
