package app.socialos

import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.fetchSemanticsNodes
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalAiChatVisibilityTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun chatSurfaceIsVisibleBeforeAnyModelIsImported() {
        val contextPrompt = "Ask about your conversations, people, plans or anything you want to understand."
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodesWithText(contextPrompt, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("PhoenixOS", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText(contextPrompt, useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText(
            "Load your on-device model in Settings to start chatting.",
            useUnmergedTree = true
        ).assertExists()
    }
}
