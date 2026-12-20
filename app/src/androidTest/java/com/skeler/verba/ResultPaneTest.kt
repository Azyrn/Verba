package com.skeler.verba

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.platform.app.InstrumentationRegistry
import com.skeler.verba.model.LanguagePair
import com.skeler.verba.model.VerbaModels
import com.skeler.verba.ui.home.ResultPane
import com.skeler.verba.ui.home.TranslationUiState
import com.skeler.verba.ui.theme.VerbaTheme
import org.junit.Rule
import org.junit.Test

class ResultPaneTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun showsPartialTextButOnlyOffersActionsForCompleteTranslations() {
        val state = mutableStateOf(TranslationUiState.Answer("Buenos", 12, complete = false))
        val save = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.action_save)
        compose.setContent {
            VerbaTheme {
                ResultPane(
                    translation = state,
                    pair = LanguagePair.Default,
                    model = VerbaModels.default,
                    isSaved = false,
                    speech = null,
                    onToggleSave = {},
                    onToggleSpeak = {},
                    onRetry = {},
                    onOpenSettings = {},
                )
            }
        }
        compose.onNodeWithText("Buenos").assertIsDisplayed()
        compose.onNodeWithContentDescription(save).assertDoesNotExist()
        compose.runOnIdle { state.value = state.value.copy(text = "Buenos días", complete = true) }
        compose.onNodeWithText("Buenos").assertDoesNotExist()
        compose.onNodeWithText("Buenos días").assertIsDisplayed()
        compose.onNodeWithContentDescription(save).assertIsDisplayed()
    }
}
