package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.theme.DocPointTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `read docpoint app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("DocPoint", appName)
    }

    @Test
    fun `onboarding skip and home scan flow triggers scan action`() {
        var onboardingFinished = false
        var scanClicked = false

        composeRule.setContent {
            DocPointTheme {
                OnboardingScreen(onFinish = { onboardingFinished = true })
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_skip_button").assertIsDisplayed().performClick()
        assertTrue(onboardingFinished)

        composeRule.setContent {
            DocPointTheme {
                HomeScreen(
                    documents = emptyList(),
                    searchQuery = "",
                    hideThumbnails = false,
                    onSearchQueryChange = {},
                    onScanClick = { scanClicked = true },
                    onImageToTextClick = {},
                    onExamPhotoClick = {},
                    onImportPdfUri = {},
                    onUnlockPdfClick = {},
                    onMergePdfClick = {},
                    onCompressPdfClick = {},
                    onOpenDocument = {},
                    onDocumentMenuAction = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("empty_scan_button").assertIsDisplayed().performClick()
        assertTrue(scanClicked)
    }
}
