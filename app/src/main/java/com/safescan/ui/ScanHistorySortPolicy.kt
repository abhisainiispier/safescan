package com.safescan.ui

/** Stable, deterministic ordering for scan history without changing stored records. */
internal object ScanHistorySortPolicy {
    fun <T> sort(
        items: List<T>,
        mode: String,
        startedAt: (T) -> Long,
        threats: (T) -> Int,
        needsReview: (T) -> Boolean
    ): List<T> = when (mode) {
        "OLDEST" -> items.sortedWith(compareBy<T> { startedAt(it) })
        "THREATS" -> items.sortedWith(
            compareByDescending<T> { threats(it) }.thenByDescending { startedAt(it) }
        )
        "REVIEW" -> items.sortedWith(
            compareByDescending<T> { needsReview(it) }.thenByDescending { startedAt(it) }
        )
        else -> items.sortedWith(compareByDescending<T> { startedAt(it) })
    }
}
