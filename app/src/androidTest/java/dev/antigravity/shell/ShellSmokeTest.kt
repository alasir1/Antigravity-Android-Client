package dev.antigravity.shell

import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.view.View
import android.widget.ScrollView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.PerformException
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.espresso.util.HumanReadables
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.Matcher
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented smoke tests for the chrome-free settings sheet and local diagnostics.
 * Run with `./gradlew connectedDebugAndroidTest` on an emulator or device.
 */
@RunWith(AndroidJUnit4::class)
class ShellSmokeTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun prefs() = context.getSharedPreferences("antigravity_shell", Context.MODE_PRIVATE)

    @Before
    fun clearPrefs() {
        prefs().edit().clear().commit()
    }

    @After
    fun resetPrefs() {
        prefs().edit().clear().commit()
    }

    private fun settingsIntent(): Intent =
        Intent(context, MainActivity::class.java)
            .setAction("dev.antigravity.shell.ACTION_OPEN_SETTINGS")

    private fun waitUntil(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (!condition()) {
            if (SystemClock.uptimeMillis() > deadline) {
                throw AssertionError("Condition not met within ${timeoutMs}ms")
            }
            SystemClock.sleep(50)
        }
    }

    private fun scrollIntoView(): ViewAction = object : ViewAction {
        override fun getConstraints(): Matcher<View> = isAssignableFrom(View::class.java)

        override fun getDescription(): String = "scroll view into its ancestor ScrollView"

        override fun perform(uiController: UiController, view: View) {
            var parent = view.parent
            while (parent != null && parent !is ScrollView) parent = parent.parent
            if (parent == null) {
                throw PerformException.Builder()
                    .withActionDescription(description)
                    .withViewDescription(HumanReadables.describe(view))
                    .withCause(IllegalStateException("No ScrollView ancestor"))
                    .build()
            }
            val scrollView = parent as ScrollView
            val rect = Rect()
            view.getDrawingRect(rect)
            scrollView.offsetDescendantRectToMyCoords(view, rect)
            scrollView.requestChildRectangleOnScreen(view, rect, true)
            uiController.loopMainThreadUntilIdle()
        }
    }

    @Test
    fun settingsSheet_showsControlsAndPersistsToggles() {
        ActivityScenario.launch<MainActivity>(settingsIntent()).use {
            onView(withText("Settings")).check(matches(isDisplayed()))
            onView(withText("Desktop site")).check(matches(isDisplayed()))

            onView(withContentDescription("Desktop site")).perform(click())
            waitUntil { prefs().getBoolean("desktop_site", false) }

            onView(withContentDescription("Desktop site")).perform(click())
            waitUntil { !prefs().getBoolean("desktop_site", true) }

            onView(withText("AMOLED black")).perform(scrollIntoView(), click())
            waitUntil { prefs().getBoolean("amoled_black", false) }

            onView(withText("AMOLED black")).perform(scrollIntoView(), click())
            waitUntil { !prefs().getBoolean("amoled_black", true) }
        }
    }

    @Test
    fun settingsSheet_diagnosticsShowsVersionsAndLocalEvents() {
        ShellApplication.recordEvent(context, "smoke-test event marker")
        ActivityScenario.launch<MainActivity>(settingsIntent()).use {
            onView(withText("Diagnostics & bug report")).perform(scrollIntoView(), click())

            onView(withText("Diagnostics")).check(matches(isDisplayed()))
            onView(withText(containsString("WebView:"))).check(matches(isDisplayed()))
            onView(withText(containsString("Recent events:"))).check(matches(isDisplayed()))
            onView(withText(containsString("smoke-test event marker"))).check(matches(isDisplayed()))
            pressBack()
        }
    }

    @Test
    fun settingsSheet_clearDataRequiresConfirmation() {
        ActivityScenario.launch<MainActivity>(settingsIntent()).use {
            onView(withText("Clear site data")).perform(scrollIntoView(), click())
            onView(withText("Clear site data?")).check(matches(isDisplayed()))
            pressBack()
        }
    }
}
