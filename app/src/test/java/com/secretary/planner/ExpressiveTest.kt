package com.secretary.planner

import android.content.Context
import android.view.HapticFeedbackConstants as H
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35], manifest=Config.NONE)
class ExpressiveTest {
    private val app: Context = RuntimeEnvironment.getApplication()

    @Test fun allPalettesKeepTextReadable() {
        fun contrast(a: Color, b: Color): Float {
            val x = a.luminance()
            val y = b.luminance()
            return (maxOf(x,y) + .05f) / (minOf(x,y) + .05f)
        }
        for (dark in listOf(true,false)) for (p in secretaryPalettes) {
            val theme = secretaryScheme(dark, p.id)
            assertEquals(p,theme.spectrum())
            val pairs = listOf(p.fill to p.onFill, theme.tertiary to theme.onTertiary,
                theme.tertiary to theme.background, theme.primary to theme.onPrimary, theme.primaryContainer to theme.onPrimaryContainer,
                theme.tertiaryContainer to theme.onTertiaryContainer, theme.onSurface to theme.background,
                theme.onSurfaceVariant to theme.surfaceContainerLow, theme.primary to theme.background)
            for ((a,b) in pairs) assertTrue("Poor contrast in ${p.id}, dark=$dark, $a vs $b", contrast(a,b) >= 4.5f)
        }
    }

    @Test fun savedAccentsAndNewPalettesRemainDistinct() {
        assertEquals(setOf("blue","teal","rose","violet","graphite","forest","star","sunrise","lava"),
            secretaryPalettes.map { it.id }.toSet())
        assertEquals(9,secretaryPalettes.map { it.fill }.distinct().size)
        assertEquals(secretaryPalettes.first(),secretaryScheme(false,"unknown").spectrum())
    }

    @Test fun hapticsRespectModesAndUseCompatibleEffects() {
        Cue.entries.forEach { assertNull(feedbackCode(it, FeedbackMode.Off)) }
        assertNull(feedbackCode(Cue.Step, FeedbackMode.Essential))
        assertEquals(H.CONFIRM, feedbackCode(Cue.Confirm, FeedbackMode.Essential))
        assertEquals(H.GESTURE_THRESHOLD_ACTIVATE, feedbackCode(Cue.Arm, FeedbackMode.Full))
        assertNotEquals(feedbackCode(Cue.Start, FeedbackMode.Full),feedbackCode(Cue.Stop, FeedbackMode.Full))
    }

    @Test @Config(sdk=[26])
    fun oldAndroidUsesSupportedCuesOnly() {
        assertEquals(H.CLOCK_TICK, feedbackCode(Cue.Arm, FeedbackMode.Full))
        assertNull(feedbackCode(Cue.Disarm, FeedbackMode.Full))
        assertEquals(H.VIRTUAL_KEY, feedbackCode(Cue.Confirm, FeedbackMode.Full))
        assertEquals(H.LONG_PRESS, feedbackCode(Cue.Reject, FeedbackMode.Full))
    }

    @Test fun corruptTimerIsSafeAtLaunchAndReload() {
        val prefs=app.getSharedPreferences("secretary-focus",0)
        prefs.edit().putInt("cycle",0).putInt("focus",-2).putLong("remaining",Long.MAX_VALUE).commit()
        val timer=FocusTimer(app)
        assertEquals(4,timer.cycle)
        assertEquals(1500L,timer.remaining)
        prefs.edit().putInt("cycle",13).putString("phase","SHORT").putInt("short",0).commit()
        timer.reload()
        assertEquals(4,timer.cycle)
        assertEquals(300L,timer.remaining)
    }

    @Test fun invalidBackupFailsBeforeReplacingAnySettings() {
        val prefs=DeviceFeatures.prefs(app)
        prefs.edit().putString("touchFeedback","Essential").commit()
        val data=JSONObject(PlannerBackup.export(app,State())).getJSONObject("device")
        assertEquals("Essential",data.getJSONObject("settings").getString("touchFeedback"))
        data.getJSONObject("settings").put("touchFeedback","Full")
        data.getJSONObject("focus").put("cycle",13)
        assertTrue(runCatching{PlannerBackup.restore(app,data)}.isFailure)
        assertEquals("Essential",prefs.getString("touchFeedback",null))
    }

    @Test fun undoKeepsSyncMetadataAndRejectsNewerProgress() {
        val day=LocalDate.of(2026,12,1)
        val before=Task(title="Read",date=day,repeat=Repeat.DAILY,details=TaskDetails(habit=true,extra=Extras(target=5))).withCount(day,5)
        val after=before.toggle(day)
        val fresh=after.copy(source=mapOf("revision" to "2"))
        assertEquals(before.copy(source=fresh.source),fresh.undoToggle(before,after))
        assertNull(fresh.withCount(day,2).undoToggle(before,after))
        assertNull(fresh.copy(title="New title").undoToggle(before,after))
    }
}
