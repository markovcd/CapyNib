package io.github.markovcd.capynib.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ThemeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun Pure_black_turns_the_dark_theme_black_and_leaves_the_light_theme_alone() {
        val seen = mutableMapOf<Pair<Boolean, Boolean>, Color>()
        compose.setContent {
            for (dark in listOf(false, true)) for (pureBlack in listOf(false, true)) {
                CapynibTheme(darkTheme = dark, pureBlack = pureBlack) { seen[dark to pureBlack] = MaterialTheme.colorScheme.surface }
            }
        }
        compose.waitForIdle()

        assertEquals(
            mapOf(
                (false to false) to LightColors.surface,
                (false to true) to LightColors.surface,
                (true to false) to DarkColors.surface,
                (true to true) to Color.Black,
            ),
            seen,
        )
    }
}
