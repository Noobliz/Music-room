package com.example.musicroom.feature.tracks.ui


fun formatDuration(ms: Long): String {
    val totalSeconds: Long = ms.coerceAtLeast(0) / 1000
    val minutes: Long = totalSeconds / 60
    val seconds: Long = totalSeconds % 60
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}
