package app.socialos

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalAiChatVisibilityTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun chatSurfaceIsVisibleBeforeAnyModelIsImported() {
        val contextPrompt = "Ask about your conversations, people, plans or anything you want to understand."
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("PhoenixOS", useUnmergedTree = true).onFirst().assertIsDisplayed()
        composeRule.onNodeWithText(contextPrompt, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText(
            "Load your on-device model in Settings to start chatting.",
            useUnmergedTree = true
        ).assertIsDisplayed()
    }
}
