package com.secretary.planner

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class LightFrameTest {
    @get:Rule val ui=createComposeRule()

    @Test fun welcomeFoldsOnlyAboveDockAndRestoresOnCancelledDismiss() {
        var ime by mutableIntStateOf(0)
        ui.setContent {
            CompositionLocalProvider(LocalDockPadding provides PaddingValues(bottom=84.dp)) {
                Column {
                    Box(Modifier.testTag("suggestions").foldWithKeyboard(WindowInsets(bottom=ime.dp))
                        .size(160.dp, 180.dp))
                }
            }
        }
        for (height in listOf(0, 1, 64, 84, 85, 122, 165, 100, 84, 0)) {
            ui.runOnIdle { ime=height }
            ui.onNodeWithTag("suggestions").assertHeightIsEqualTo((180-(height-84).coerceAtLeast(0)).dp)
        }
    }

    @Test fun movingLightAndFractureDrawDistinctFramesWithoutChangingLayout() {
        val day=LocalDate.now()
        val choice=NowTask(Task(title="Morning reading",date=day,minutes=30),day,false)
        var cut by mutableStateOf(false)
        var focus by mutableStateOf(false)
        // Use the Compose clock even on CI images with system animations disabled.
        ui.mainClock.autoAdvance=false
        ui.setContent {
            MaterialTheme(colorScheme=secretaryScheme(true,"blue"),typography=SecretaryTypography) {
                Box(Modifier.fillMaxSize().testTag("frame").colorWash(animated=true).padding(16.dp)) {
                    Box(Modifier.align(Alignment.Center).testTag("card").iceCut(cut,animated=true)){
                        DoNowCard(choice,false,{},{cut=true},{},null)
                    }
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().litInput(focus).height(56.dp))
                }
            }
        }
        fun frame(ms:Long, name:String=""):android.graphics.Bitmap {
            ui.mainClock.advanceTimeBy(ms)
            ui.waitForIdle()
            val bitmap=ui.onNodeWithTag("frame").captureToImage().asAndroidBitmap()
            if(name.isNotEmpty() && InstrumentationRegistry.getArguments().getString("captureScreens")=="true"){
                val device=UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
                device.executeShellCommand("mkdir -p /data/local/tmp/secretary-screens")
                device.executeShellCommand("screencap -p /data/local/tmp/secretary-screens/cut-$name.png")
            }
            return bitmap
        }
        val start=frame(900)
        val drift=frame(3552)
        fun upperGutter(b:android.graphics.Bitmap) =
            android.graphics.Bitmap.createBitmap(b, 0, b.height/6, b.width/6, b.height/6)
        assertFalse("Light must reach the upper menu away from the AI field",
            upperGutter(start).sameAs(upperGutter(drift)))
        val initial=ui.onNodeWithTag("card").fetchSemanticsNode().boundsInRoot
        ui.runOnUiThread { focus=true }
        val focused=frame(432,"1")
        assertFalse("Input must update",drift.sameAs(focused))
        fun center(image:android.graphics.Bitmap)=android.graphics.Bitmap.createBitmap(image,
            initial.center.x.toInt()-50,initial.center.y.toInt()-24,100,48)
        ui.onNodeWithText("Done").performClick()
        val blade=frame(96,"2")
        val fragments=frame(160,"3")
        val rest=frame(320,"4")
        assertFalse("Slice must cross the surface",center(focused).sameAs(center(blade)))
        assertFalse("Facets must disperse",center(blade).sameAs(center(fragments)))
        assertFalse("Card must clear",center(fragments).sameAs(center(rest)))
        assertEquals(initial,ui.onNodeWithTag("card").fetchSemanticsNode().boundsInRoot)
        val x=initial.center.x.toInt()
        val y=initial.center.y.toInt()
        assertNotEquals("Surface must be gone after settling",focused.getPixel(x,y),rest.getPixel(x,y))
    }
}
