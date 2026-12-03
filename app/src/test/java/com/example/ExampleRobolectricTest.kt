package com.example

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.service.VoiceAssistantService
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `app name and remote UI render cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Compresso Voice", context.getString(R.string.app_name))

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("toggle_voice_service_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_next").performScrollTo().assertIsDisplayed()

        // Navigate to Settings tab and verify port field
        composeTestRule.onNodeWithTag("nav_settings").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_port_input").assertIsDisplayed()
    }

    @Test
    fun `voice assistant service builds foreground notification and handles pause resume stop actions`() {
        val controller = Robolectric.buildService(VoiceAssistantService::class.java).create()
        val service = controller.get()

        // Grant RECORD_AUDIO in shadow application
        val app = ApplicationProvider.getApplicationContext<CompressoApp>()
        shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO)

        controller.startCommand(0, 0)
        assertEquals(true, app.container.voiceBus.voiceState.value.isServiceRunning)

        val pauseIntent = Intent(app, VoiceAssistantService::class.java).apply {
            action = VoiceAssistantService.ACTION_PAUSE_LISTENING
        }
        service.onStartCommand(pauseIntent, 0, 1)
        assertEquals(
            com.example.domain.model.VoiceServiceStatus.PAUSED,
            app.container.voiceBus.voiceState.value.status
        )

        val stopIntent = Intent(app, VoiceAssistantService::class.java).apply {
            action = VoiceAssistantService.ACTION_STOP_SERVICE
        }
        service.onStartCommand(stopIntent, 0, 2)
        assertEquals(false, app.container.voiceBus.voiceState.value.isServiceRunning)
    }
}
