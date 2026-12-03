package io.github.markovcd.capynib.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ThemeSettingsStoreTest {
    private val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("theme-test", Context.MODE_PRIVATE)

    @Test
    fun Pure_black_reads_back_once_saved() {
        ThemeSettingsStore(prefs).save(true)

        assertEquals(true, ThemeSettingsStore(prefs).pureBlack.value)
    }

    @Test
    fun Nothing_saved_or_unreadable_means_the_usual_dark_theme() {
        assertEquals(false, ThemeSettingsStore(prefs).pureBlack.value)

        prefs.edit().putString("pure_black", "yes").commit()

        assertEquals(false, ThemeSettingsStore(prefs).pureBlack.value)
    }
}
