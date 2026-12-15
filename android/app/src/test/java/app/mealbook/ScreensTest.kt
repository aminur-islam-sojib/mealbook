package app.mealbook

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import app.mealbook.core.api.RenameMember
import app.mealbook.core.api.User
import app.mealbook.core.model.Role
import app.mealbook.sync.FakeServer
import app.mealbook.sync.HttpResponse
import java.io.File
import kotlinx.coroutines.runBlocking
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

/** The Phase 2 screens on a phone the size of the Vivo Y11 (360 × 760 dp), with a fake server. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h760dp-xhdpi")
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val app = ApplicationProvider.getApplicationContext<MealBookApp>()
    private val mess = "00000000-0000-4000-8000-0000000000aa"
    private val server = FakeServer(mess).apply {
        me = me.copy(messes = me.messes.map { it.copy(role = Role.OWNER) })
        addMember("m-sajib", "Sajib", role = "OWNER")
        addMember("m-karim", "Karim", role = "MANAGER")
        addMember("m-rahim", "Rahim", hasApp = false)
        listOf(Triple("Breakfast", 50, -1 to 1320), Triple("Lunch", 100, 0 to 540), Triple("Dinner", 100, 0 to 960)).forEachIndexed { i, (name, weight, cutoff) ->
            put(
                "mealTypes", "mt-$i",
                mapOf("name" to name, "weight" to weight, "cutoffDayOffset" to cutoff.first, "cutoffMinute" to cutoff.second, "sort" to i, "active" to true, "lockFromDay" to 0),
            )
        }
        extra = { method, path, _ ->
            when {
                method == "POST" && path == "/v1/auth/google" ->
                    HttpResponse(200, """{"token":"t-karim","user":{"id":"u2","name":"Karim","email":"karim@example.com","photoUrl":null}}""")
                method == "POST" && path.endsWith("/invites") ->
                    HttpResponse(200, """{"code":"K7Q2M9XA","expiresAt":1900000000000,"claimMemberId":null,"usesLeft":20}""")
                else -> null
            }
        }
    }

    init {
        app.transport = server
        app.network.set(true) // Robolectric reports no network
    }

    private fun snap(name: String) {
        rule.waitForIdle()
        saveShot(rule.onRoot(), name)
    }

    private fun waitForText(text: String) = rule.waitUntil(5_000) { rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    /** Signed in as Sajib, the Owner of Green Mess, with the mess synced. */
    private fun signedInAsOwner() {
        app.session.save("t-sajib", User("u1", "Sajib", "sajib@example.com"))
        app.engine.saveMyMesses(server.me.messes)
        runBlocking { app.engine.syncOnce(mess) }
        waitForText("Breakfast")
    }

    @Test fun signInScreenOffersTestSignInAndTheServerAddress() {
        rule.onNodeWithText("Sign in").assertIsDisplayed()
        rule.onNodeWithText("Sign in for testing").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Server address").performScrollTo().assertIsDisplayed()
        snap("signin")
    }

    @Test fun testSignInLeadsToCreateOrJoin() {
        server.me = server.me.copy(user = User("u2", "Karim"), messes = emptyList())
        rule.onNodeWithContentDescription("Your name").performTextInput("Karim")
        rule.onNodeWithContentDescription("Email").performTextInput("karim@example.com")
        rule.onNodeWithText("Sign in for testing").performScrollTo().performClick()
        waitForText("Hello, Karim")
        rule.onNodeWithText("Create a mess").assertIsDisplayed()
        rule.onNodeWithText("Join a mess").assertIsDisplayed()
        snap("start")
        rule.onNodeWithText("Join a mess").performClick()
        rule.onNodeWithContentDescription("Paste the message, or type the code")
            .performTextInput("Join our mess \"Green Mess\" on MealBook.\nCode: K7Q2-M9XA (works until Tue, 22 Dec)")
        rule.onNodeWithText("Code found: K7Q2-M9XA").assertIsDisplayed()
        snap("join")
    }

    @Test fun createMessScreen() {
        server.me = server.me.copy(messes = emptyList())
        app.session.save("t-sajib", User("u1", "Sajib"))
        waitForText("Create a mess")
        rule.onNodeWithText("Create a mess").performClick()
        rule.onNodeWithText("3 meals").assertIsDisplayed()
        rule.onNodeWithText("By days present").performClick()
        rule.onNodeWithText("Someone away for half the month pays half a share.").assertIsDisplayed()
        snap("create")
    }

    @Test fun homeShowsTodaysMealsAndTheMembers() {
        signedInAsOwner()
        rule.onNodeWithText("Breakfast").assertIsDisplayed()
        rule.onNodeWithText("0.5 meal").assertIsDisplayed()
        rule.onNodeWithText("Members (3)").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Sajib, Karim, Rahim").assertIsDisplayed()
        snap("home")
    }

    @Test fun membersShowRolesAndAnOfflineAddWaitsToBeSent() {
        signedInAsOwner()
        rule.onNodeWithText("See all").performScrollTo().performClick()
        rule.onNodeWithText("Owner").assertIsDisplayed()
        rule.onNodeWithText("You").assertIsDisplayed()
        rule.onNodeWithText("No app").assertIsDisplayed()
        server.offline = true
        rule.onNodeWithContentDescription("Add someone without the app").performClick()
        rule.onNodeWithContentDescription("Their name").performTextInput("Jamal")
        rule.onNodeWithText("Add").performClick()
        rule.onNodeWithText("Jamal").assertIsDisplayed()
        waitForText("Not sent yet")
        waitForText("Can't reach the server")
        snap("members-offline")
        server.offline = false
        runBlocking { app.engine.syncOnce(mess) }
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Not sent yet")).fetchSemanticsNodes().isEmpty() }
    }

    @Test fun theOwnerCanChangeRolesAndRemove() {
        signedInAsOwner()
        rule.onNodeWithText("See all").performScrollTo().performClick()
        rule.onNodeWithText("Karim").performClick()
        rule.onNodeWithText("Make Member").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Hand over ownership").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Remove from the mess").performScrollTo().performClick()
        rule.onNodeWithText("Their last day").performScrollTo().assertIsDisplayed()
        snap("member")
    }

    @Test fun inviteShowsTheCodeAndTheMessageToShare() {
        signedInAsOwner()
        rule.onNodeWithText("Invite someone").performScrollTo().performClick()
        waitForText("K7Q2-M9XA")
        rule.onNodeWithText("Share").assertIsDisplayed()
        snap("invite")
    }

    @Test fun signingOutWarnsAboutChangesNotSent() {
        signedInAsOwner()
        server.offline = true
        app.outbox.send(mess, RenameMember("m-rahim", "Rahim Uddin"))
        waitForText("Can't reach the server") // the strip moves the page down: wait for it first
        rule.onNodeWithContentDescription("Menu").performClick()
        rule.onNodeWithText("Sign out").performScrollTo().performClick()
        rule.onNodeWithText("1 change is not sent yet", substring = true).performScrollTo().assertIsDisplayed()
        snap("menu")
    }

    @Test @Config(qualifiers = "+night") fun homeInTheDark() {
        signedInAsOwner()
        snap("home-dark")
    }

    @Test @Config(qualifiers = "+bn") fun homeInBangla() {
        signedInAsOwner()
        rule.onNodeWithText("আজকের মিল").assertIsDisplayed()
        rule.onNodeWithText("সদস্য (৩)").performScrollTo().assertIsDisplayed()
        snap("home-bn")
    }
}
