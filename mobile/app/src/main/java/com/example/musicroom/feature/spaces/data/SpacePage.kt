package com.example.musicroom.feature.spaces.data

import kotlinx.serialization.Serializable

@Serializable
data class SpacePage(
    val items: List<Space>,
    val total: Int,
    val limit: Int,
    val offset: Int,
)
