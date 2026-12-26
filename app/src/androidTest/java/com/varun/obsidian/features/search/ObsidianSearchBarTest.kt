package com.varun.obsidian.features.search

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import com.varun.obsidian.core.components.ObsidianSearchBar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ObsidianSearchBarTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun idle_state_displays_placeholder_and_voice_search_button() {
        composeTestRule.setContent {
            ObsidianSearchBar(
                query = "",
                onQueryChange = {},
                voiceSearchState = VoiceSearchState.Idle
            )
        }

        composeTestRule.onNodeWithText("Search Music, Artists, Albums...").assertExists()
        composeTestRule.onNodeWithContentDescription("Voice Search").assertExists()
    }

    @Test
    fun text_entered_state_displays_clear_button_and_invokes_clear() {
        var cleared = false
        composeTestRule.setContent {
            ObsidianSearchBar(
                query = "Bohemian Rhapsody",
                onQueryChange = {},
                onClearClick = { cleared = true },
                voiceSearchState = VoiceSearchState.Idle
            )
        }

        composeTestRule.onNodeWithText("Bohemian Rhapsody").assertExists()
        composeTestRule.onNodeWithContentDescription("Clear").performClick()
        assertTrue("Clicking clear should invoke onClearClick", cleared)
    }

    @Test
    fun microphone_button_click_triggers_voice_search() {
        var voiceClicked = false

        composeTestRule.setContent {
            ObsidianSearchBar(
                query = "",
                onQueryChange = {},
                onVoiceSearchClick = { voiceClicked = true },
                voiceSearchState = VoiceSearchState.Idle
            )
        }

        composeTestRule.onNodeWithContentDescription("Voice Search").performClick()
        assertTrue("Clicking mic button should invoke onVoiceSearchClick callback", voiceClicked)
    }

    @Test
    fun listening_state_shows_partial_voice_text() {
        composeTestRule.setContent {
            ObsidianSearchBar(
                query = "",
                onQueryChange = {},
                voiceSearchState = VoiceSearchState.Listening("Imagine")
            )
        }

        composeTestRule.onNodeWithText("Imagine").assertExists()
    }

    @Test
    fun processing_state_shows_processing_hint() {
        composeTestRule.setContent {
            ObsidianSearchBar(
                query = "",
                onQueryChange = {},
                voiceSearchState = VoiceSearchState.Processing
            )
        }

        composeTestRule.onNodeWithText("Processing...").assertExists()
    }

    @Test
    fun ime_search_action_submits_query() {
        var submittedQuery = ""

        composeTestRule.setContent {
            ObsidianSearchBar(
                query = "Starboy",
                onQueryChange = {},
                onSearch = { submittedQuery = it },
                voiceSearchState = VoiceSearchState.Idle
            )
        }

        composeTestRule.onNode(hasSetTextAction()).performImeAction()
        assertEquals("Starboy", submittedQuery)
    }
}
