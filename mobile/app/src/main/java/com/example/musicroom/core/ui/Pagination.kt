package com.example.musicroom.core.ui

// Offset pages may overlap if the list changes while scrolling. Keep the first occurrence of each key.
internal inline fun <T> List<T>.appendNew(page: List<T>, id: (T) -> String): List<T> {
    val seen = mapTo(mutableSetOf(), id)
    return this + page.filter { seen.add(id(it)) }
}
