package com.basoncao.plantai

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test

class PlantAiUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun onboardingSkippableAndFiveTabsSwitchable() {
        // First launch shows onboarding; skip it when present.
        val skip = composeRule.onAllNodesWithText("Bỏ qua")
        if (skip.fetchSemanticsNodes().isNotEmpty()) {
            skip[0].performClick()
        }
        composeRule.onNodeWithText("Khám phá cây").assertIsDisplayed()

        // Raised center scan button opens Identify.
        composeRule.onNodeWithContentDescription("Nhận diện").performClick()
        composeRule.onNodeWithText("Bộ phận chụp").assertIsDisplayed()

        composeRule.onNodeWithText("Vườn của tôi").performClick()
        composeRule.onNodeWithText("  Thêm cây").assertIsDisplayed()

        composeRule.onNodeWithText("Khám phá").performClick()
        composeRule.onNodeWithText("  Tìm trên GBIF").assertIsDisplayed()

        composeRule.onNodeWithText("Cài đặt").performClick()
        composeRule.onNodeWithText("Cập nhật ứng dụng")
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Kiểm tra cập nhật").assertIsDisplayed()

        composeRule.onNodeWithText("Trang chủ").performClick()
        composeRule.onNodeWithText("Khám phá cây").assertIsDisplayed()
    }
}
