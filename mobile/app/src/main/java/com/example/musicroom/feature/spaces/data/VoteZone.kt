package com.example.musicroom.feature.spaces.data

import kotlinx.serialization.Serializable

// Place and time slot of an event in location_time mode.
// startsAt / endsAt are local times of the event (2026-12-31T16:00:00), not UTC.
@Serializable
data class VoteZone(
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int,
    val startsAt: String,
    val endsAt: String,
    val timeZone: String,
)
