package com.safescan.scanner.detection

import android.content.Context

/** Small durable local state used to reject replayed/expired signed feed releases. */
class SignatureUpdateState(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    val lastVersion: Long get() = preferences.getLong(KEY_VERSION, 0L)
    val lastGeneratedAt: Long get() = preferences.getLong(KEY_GENERATED, 0L)
    val lastSuccessfulAt: Long get() = preferences.getLong(KEY_SUCCESS, 0L)

    fun recordSuccess(
        version: Long,
        generatedAt: Long,
        now: Long,
        allowSameVersionRepair: Boolean = false
    ) {
        check(version > lastVersion || (allowSameVersionRepair && version == lastVersion)) {
            "Feed version must increase unless repairing the installed source."
        }
        check(generatedAt >= lastGeneratedAt) { "Feed generation time cannot move backwards." }
        check(preferences.edit()
            .putLong(KEY_VERSION, version)
            .putLong(KEY_GENERATED, generatedAt)
            .putLong(KEY_SUCCESS, now)
            .commit()) { "Could not persist signature update state." }
    }

    companion object {
        private const val PREFERENCES = "signature_update_state"
        private const val KEY_VERSION = "version"
        private const val KEY_GENERATED = "generated_at"
        private const val KEY_SUCCESS = "successful_at"
    }
}
