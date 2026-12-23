package io.github.markovcd.capynib.reminder

import android.content.ComponentName
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ReminderReceiverTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun Only_the_system_and_the_app_itself_reach_the_reminder_receiver() {
        val receiver = context.packageManager.getReceiverInfo(ComponentName(context, ReminderReceiver::class.java), 0)

        assertFalse(receiver.exported)
    }
}
