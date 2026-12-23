package app.oglauncher.home

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Passes only if Compose, Hilt and Room all work together on a device. */
@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun showsThatTheDatabaseIsReady() {
        val ready = rule.activity.getString(R.string.setup_ready)
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasText(ready)).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
