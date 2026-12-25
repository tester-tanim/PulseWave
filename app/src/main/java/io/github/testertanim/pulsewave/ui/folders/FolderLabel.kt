package io.github.testertanim.pulsewave.ui.folders

private val INTERNAL = Regex("^/storage/emulated/\\d+")
private val CARD = Regex("^/storage/([^/]+)")

/** Turns a storage path into words: "Internal storage/Music". */
fun folderLabel(path: String, internal: String, card: (String) -> String): String {
    INTERNAL.find(path)?.let { return internal + path.substring(it.range.last + 1) }
    CARD.find(path)?.let { return card(it.groupValues[1]) + path.substring(it.range.last + 1) }
    return path
}
