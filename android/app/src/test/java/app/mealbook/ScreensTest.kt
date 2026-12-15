package app.mealbook

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * With MEALBOOK_SHOTS set (MEALBOOK_SHOTS=1 ./gradlew :app:testDebugUnitTest), saves a picture
 * of the screen to app/build/screenshots, to look at the layout without a phone.
 */
fun saveShot(root: SemanticsNodeInteraction, name: String) {
    if (System.getenv("MEALBOOK_SHOTS") == null) return
    val dir = File("build/screenshots").apply { mkdirs() }
    File(dir, "$name.png").outputStream().use {
        root.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
    }
}

/** The Phase 0 screens on a phone the size of the Vivo Y11 (360 × 760 dp). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h760dp-xhdpi")
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun snap(name: String) {
        rule.waitForIdle()
        saveShot(rule.onRoot(), name)
    }

    private fun back() = rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

    @Test fun checkScreenShowsTheWorkedExample() {
        rule.onNodeWithText("৳50.00").assertIsDisplayed()
        rule.onNodeWithText("Bazar ৳12,000 ÷ 240 meals").assertIsDisplayed()
        snap("check-top")
        // Rahim and Sajib both get ৳250 back.
        rule.onAllNodesWithText("+৳250", useUnmergedTree = true).assertCountEquals(2)
        rule.onNodeWithText("−৳1,000", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("+৳500", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("Balances add up to cash in hand").performScrollTo().assertIsDisplayed()
        snap("check-balances")
        rule.onNodeWithText("S4 · App size", useUnmergedTree = true).performScrollTo()
        snap("check-spikes")
    }

    @Test fun opensEverySpike() {
        rule.onNodeWithText("S1 · Google sign-in", useUnmergedTree = true).performScrollTo().performClick()
        rule.onNodeWithText("Sign in with Google", useUnmergedTree = true).assertExists()
        snap("s1-signin")
        back()

        rule.onNodeWithText("S2 · Server ping", useUnmergedTree = true).performScrollTo().performClick()
        rule.onNodeWithText("Ping 5 times", useUnmergedTree = true).assertExists()
        snap("s2-ping")
        back()

        rule.onNodeWithText("S3 · Meal sheet 30 × 31", useUnmergedTree = true).performScrollTo().performClick()
        rule.onNodeWithText("Member 1").assertExists()
        rule.onNodeWithText("Member 30").assertDoesNotExist() // off screen: the list is lazy
        snap("s3-sheet")
        back()

        rule.onNodeWithText("Theme and parts", useUnmergedTree = true).performScrollTo().performClick()
        rule.onNodeWithText("Waiting approval").performScrollTo().assertIsDisplayed()
        snap("gallery")
    }

    @Test fun darkTheme() {
        rule.onNodeWithText("Theme and parts", useUnmergedTree = true).performScrollTo().performClick()
        rule.onNodeWithText("Dark").performClick()
        snap("gallery-dark")
        back()
        rule.onNodeWithText("৳50.00").assertIsDisplayed()
        snap("check-dark")
    }
}

/** The same screen in Bangla: Bangla words and Bangla digits. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "b+bn-w360dp-h760dp-xhdpi")
class BanglaScreensTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun checkScreenInBangla() {
        rule.onNodeWithText("৳৫০.০০").assertIsDisplayed()
        rule.onNodeWithText("মিল রেট").assertIsDisplayed()
        rule.onAllNodesWithText("+৳২৫০", useUnmergedTree = true).assertCountEquals(2)
        rule.onNodeWithText("দিবে", useUnmergedTree = true).assertExists()
        rule.waitForIdle()
        saveShot(rule.onRoot(), "check-bangla")
    }
}
