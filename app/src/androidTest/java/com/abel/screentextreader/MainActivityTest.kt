package com.abel.screentextreader

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.hamcrest.Matchers.not
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {

    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    @Test
    fun mainScreenDisplaysExpectedControlsAndInitialState() {
        onView(withId(R.id.tvAppTitle))
            .check(matches(isDisplayed()))
            .check(matches(withText(R.string.app_name)))

        onView(withId(R.id.tvAppSubtitle))
            .check(matches(isDisplayed()))
            .check(matches(withText(R.string.app_subtitle)))

        onView(withId(R.id.btnSelectImage))
            .check(matches(isDisplayed()))
            .check(matches(isEnabled()))
            .check(matches(withText(R.string.btn_select_image)))

        onView(withId(R.id.layoutPreviewPlaceholder))
            .check(matches(isDisplayed()))

        onView(withId(R.id.tvExtractedLabel))
            .check(matches(isDisplayed()))
            .check(matches(withText(R.string.section_extracted_text)))

        onView(withId(R.id.tvStatus))
            .check(matches(withText(R.string.status_ready)))

        onView(withId(R.id.btnCopyText))
            .check(matches(not(isEnabled())))

        onView(withId(R.id.btnClear))
            .check(matches(not(isEnabled())))
    }
}
