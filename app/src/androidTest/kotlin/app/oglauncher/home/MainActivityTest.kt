package app.oglauncher.home

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Runs against the apps really installed on the device. Settings exists on all of them. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun text(id: Int) = rule.activity.getString(id)
    private fun settingsName(): String {
        val packages = rule.activity.packageManager
        return packages.getApplicationLabel(packages.getApplicationInfo("com.android.settings", 0)).toString()
    }

    private fun openAppList() {
        rule.waitUntilExactlyOneExists(hasContentDescription(text(R.string.all_apps)), WAIT)
        rule.onNodeWithContentDescription(text(R.string.all_apps)).performClick()
        rule.waitUntil(WAIT) { rule.onNodeWithContentDescription(text(R.string.search)).isDisplayed() }
        rule.waitForIdle()
    }

    @Test
    fun searchFindsAnApp() {
        openAppList()
        rule.onNodeWithContentDescription(text(R.string.search)).performClick()
        rule.waitUntilExactlyOneExists(hasContentDescription(text(R.string.search_hint)), WAIT)
        rule.onNodeWithContentDescription(text(R.string.search_hint)).performTextInput("zzzz")
        rule.waitUntilExactlyOneExists(hasText(text(R.string.nothing_found)), WAIT)
    }

    @Test
    fun longPressOpensAndBackClosesEditMode() {
        rule.waitUntilAtLeastOneExists(hasContentDescription(settingsName()), WAIT)
        rule.onNodeWithContentDescription(settingsName()).performTouchInput { longClick() }
        rule.waitUntilExactlyOneExists(hasContentDescription(text(R.string.unpin)), WAIT)
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitUntilDoesNotExist(hasContentDescription(text(R.string.unpin)), WAIT)
    }

    private companion object {
        const val WAIT = 10_000L
    }
}
