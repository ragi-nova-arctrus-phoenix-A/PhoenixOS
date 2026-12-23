package app.socialos

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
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
        composeRule.onAllNodesWithText("PhoenixOS", useUnmergedTree = true).get(0).assertIsDisplayed()
        composeRule.onNodeWithText(contextPrompt, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            "Add the AI file supplied with PhoenixOS to start chatting.",
            useUnmergedTree = true
        ).performScrollTo().assertIsDisplayed()
        assertTrue(\n            composeRule.onAllNodesWithText("Reply suggestions", useUnmergedTree = true)\n                .fetchSemanticsNodes().isEmpty()\n        )
    }
}
