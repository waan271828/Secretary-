package com.secretary.planner

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],application=StartupGuideTestApp::class,qualifiers="w411dp-h891dp")
class StartupGuideTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()

    @Test fun finishesOnceAndReplaysFromSettings() {
        ui.waitUntil(90000){ui.onAllNodesWithText("Welcome to Secretary").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Next").performClick()
        ui.onNodeWithText("Plan a realistic day").assertExists()
        ui.onNodeWithText("Back").performClick()
        ui.onNodeWithText("Welcome to Secretary").assertExists()
        repeat(4){ui.onNodeWithText("Next").performClick()}
        ui.onNodeWithText("Get started").performClick()
        val prefs=DeviceFeatures.prefs(ui.activity)
        assertFalse(StartupGuideState.shouldShow(prefs))
        ui.onNodeWithContentDescription("Settings").performClick()
        ui.onNodeWithText("Startup guide").performScrollTo().performClick()
        ui.onNodeWithText("Welcome to Secretary").assertExists()
        ui.onNodeWithText("Skip").performClick()
        ui.onNodeWithText("Replay the introduction").assertExists()
        assertFalse(StartupGuideState.shouldShow(prefs))
    }

    @Test fun initializationDistinguishesNewAndExistingInstallations() {
        val p=ui.activity.getSharedPreferences("onboarding-test",0)
        p.edit().clear().commit()
        StartupGuideState.initialize(p)
        assertTrue(StartupGuideState.shouldShow(p))
        p.edit().putBoolean("mainIconMigrated",true).commit()
        StartupGuideState.initialize(p)
        assertTrue(StartupGuideState.shouldShow(p))
        StartupGuideState.finish(p)
        StartupGuideState.initialize(p)
        assertFalse(StartupGuideState.shouldShow(p))
        p.edit().clear().putBoolean("mainIconMigrated",true).commit()
        StartupGuideState.initialize(p)
        assertFalse(StartupGuideState.shouldShow(p))
    }
}
class StartupGuideTestApp : android.app.Application(), androidx.work.Configuration.Provider {
    override val workManagerConfiguration=androidx.work.Configuration.Builder().build()
    override fun onCreate(){
        super.onCreate()
        DeviceFeatures.prefs(this).edit().putBoolean("morningRoutine",false).commit()
    }
}
