package com.secretary.planner

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],application=CaptureTestApp::class,qualifiers="w411dp-h891dp")
class CaptureFlowTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()

    @Test fun captureTomorrowAndOpenWeek(){
        ui.waitUntil(90000){ui.onAllNodesWithText("Quick add").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Quick add").performClick()
        ui.onNode(hasSetTextAction()).performTextInput("Read tomorrow 14:00 25m")
        ui.onNodeWithText("Read").assertExists()
        ui.onNodeWithText("Save").performClick()
        ui.waitForIdle()
        val task=Store(ui.activity).load().tasks.single{it.title=="Read"}
        assertEquals(LocalDate.now().plusDays(1),task.date)
        assertEquals(LocalTime.of(14,0),task.time)
        assertEquals(25,task.minutes)
        ui.onNodeWithText("Week").performScrollTo().performClick()
        ui.onNodeWithText("Week & timeline").assertExists()
    }
}

// Robolectric does not run the merged AndroidX Startup provider on this test path.
class CaptureTestApp : android.app.Application(), androidx.work.Configuration.Provider {
    override val workManagerConfiguration = androidx.work.Configuration.Builder().build()
    override fun onCreate() {
        super.onCreate()
        // Navigation tests exercise unrelated screens; suppress the daily auto-launch.
        DeviceFeatures.prefs(this).edit().putBoolean(StartupGuideState.KEY, true).putBoolean("morningRoutine", false).commit()
    }
}
