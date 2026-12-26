package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppSettingsRepository
import com.example.model.TargetBackend
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun appSettingsRepository_persistsSafUriAndTarget() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = AppSettingsRepository(context)
        val initial = repo.loadSettings()
        repo.saveSettings(
            initial.copy(
                targetBackend = TargetBackend.TERMUX,
                pcHost = "10.0.0.5:9000"
            )
        )
        repo.saveModelsFolderUri("content://com.android.externalstorage.documents/tree/primary%3AModels")

        val reloaded = repo.loadSettings()
        assertEquals(TargetBackend.TERMUX, reloaded.targetBackend)
        assertEquals("10.0.0.5:9000", reloaded.pcHost)
        assertEquals(
            "content://com.android.externalstorage.documents/tree/primary%3AModels",
            reloaded.modelsFolderUri
        )
    }

    @Test
    fun navigationTabs_displayChatModelsAndSettings() {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.onNodeWithTag("chat_command_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("toggle_target_chip").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_tab_models").performClick()
        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.onNodeWithTag("choose_folder_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("Выбрать папку").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_tab_settings").performClick()
        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.onNodeWithTag("settings_group_ai_core").performClick()
        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.onNodeWithTag("settings_experimental_spoiler").assertIsDisplayed()
        composeTestRule.onAllNodes(hasScrollAction())[0].performTouchInput { swipeUp() }
        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.onNodeWithTag("settings_selftest_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("open_selftest_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_experimental_spoiler").performClick()
        composeTestRule.mainClock.advanceTimeBy(500L)
        composeTestRule.onAllNodes(hasScrollAction())[0].performTouchInput { swipeUp() }
        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.onNodeWithTag("settings_ambient_core_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ambient_opt_in_banner").assertIsDisplayed()
    }
}
