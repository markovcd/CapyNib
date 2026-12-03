package io.github.markovcd.capynib.settings

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Keeps whether the dark theme is pure black, in shared preferences. Anything missing or unreadable loads as off. */
class ThemeSettingsStore(private val prefs: SharedPreferences) {
    private val current = MutableStateFlow(load())

    val pureBlack: StateFlow<Boolean> = current.asStateFlow()

    fun save(pureBlack: Boolean) {
        prefs.edit().putBoolean(KEY_PURE_BLACK, pureBlack).apply()
        current.value = pureBlack
    }

    private fun load(): Boolean = prefs.all[KEY_PURE_BLACK] as? Boolean ?: false

    private companion object {
        // Persisted key; never renamed.
        const val KEY_PURE_BLACK = "pure_black"
    }
}
