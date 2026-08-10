package com.aruaru.questhud.reader

enum class ReaderMode(val label: String) {
    VERTICAL("Vertical"),
    HORIZONTAL("Horizontal"),
    DEPTH("Depth"),
    CYLINDER("Cylinder"),
}

fun ReaderMode.next(): ReaderMode = ReaderMode.entries[(ordinal + 1) % ReaderMode.entries.size]
