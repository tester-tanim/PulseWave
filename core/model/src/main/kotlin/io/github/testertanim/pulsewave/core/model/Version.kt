package io.github.testertanim.pulsewave.core.model

/** A release number such as `1.2.3`, also written as `v1.2.3`. */
data class Version(private val parts: List<Int>) : Comparable<Version> {

    /** `1.2` and `1.2.0` are the same. */
    override fun compareTo(other: Version): Int {
        for (index in 0 until maxOf(parts.size, other.parts.size)) {
            val difference = parts.getOrElse(index) { 0 }.compareTo(other.parts.getOrElse(index) { 0 })
            if (difference != 0) return difference
        }
        return 0
    }

    override fun toString() = parts.joinToString(".")

    companion object {
        /** Null for anything else, including test releases such as `1.2.0-beta`. */
        fun parse(text: String): Version? {
            val numbers = text.trim().removePrefix("v").split('.')
            val parts = numbers.map { it.toIntOrNull()?.takeIf { part -> part >= 0 } }
            if (parts.any { it == null }) return null
            return Version(parts.filterNotNull())
        }
    }
}
