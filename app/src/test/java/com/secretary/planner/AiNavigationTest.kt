package com.secretary.planner

import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],application=CaptureTestApp::class,qualifiers="w411dp-h891dp")
class AiNavigationTest {
    @get:Rule val ui=createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test fun leavingChatKeepsRequestAndReviewAlive() = exerciseChat(false)
    @Test fun optedInEditsApplyOnceWhileAway() = exerciseChat(true)

    @Test fun translateAllUsesTitleOnlyMode() = exerciseChat(true,true)

    @Test fun timerCommandsStillRequireReview() = exerciseChat(true,command=true)

    @Test fun nowAfterTranslationOffersFullTitleTranslation() = exerciseChat(true,true,retry=true)

    private fun exerciseChat(automatic:Boolean,translate:Boolean=false,command:Boolean=false,retry:Boolean=false) {
        val archive=object:AiArchive {
            @Volatile var saved=AiMemory()
            override fun load()=saved
            override fun save(expected:AiMemory,next:AiMemory):Boolean {
                if(saved!=expected)return false
                saved=AiMemory.from(next.json())
                return true
            }
        }
        if(retry){
            val base=AiMemory().newChat()!!
            archive.saved=base.replace(base.active!!.append(AiTurn("not all of them changed","I can translate recurring task titles into English."))!!)
        }
        val answer=CompletableDeferred<String>()
        fun respond(result:String) {
            ui.runOnIdle { assertTrue(answer.complete(result)) }
        }
        val activity=ui.activity
        val prefs=activity.getSharedPreferences("secretary-ai-context",0)
        if(automatic)prefs.edit().putBoolean("autoApplyTasks:demo",true).commit()
        var visible by mutableStateOf(true)
        var asking by mutableStateOf(false)
        var applied=emptySet<Int>()
        var calls=0
        val tasks=List(24){Task(id="id$it",title="Original $it",date=LocalDate.now())}
        val state=State(tasks=tasks)
        val session=AiSharedSession()
        ui.runOnUiThread {
            activity.setContent {
                RetainedAiPanel(visible) {
                    AiWorkspace(visible,"demo",state,emptyList(),"demo",{},false,asking,{asking=it},{},
                        {_,_,_->answer.await()},{_,selected->calls++;applied=selected;true},{},
                        remember{FocusTimer(activity)},remember{DayFocus(activity)},emptySet(),false,{false},
                        false,{},session,archive,
                        // The in-memory archive needs no worker thread. Robolectric's
                        // Compose frame clock can resume on the completing thread.
                        ioDispatcher=kotlinx.coroutines.Dispatchers.Main.immediate)
                }
            }
        }
        ui.waitUntil(60000){ui.onAllNodes(hasSetTextAction() and isEnabled()).fetchSemanticsNodes().isNotEmpty()}
        if(command){
            ui.onNode(hasSetTextAction()).performTextInput("Start focus")
            ui.onNodeWithContentDescription("Send").performClick()
            respond("""{"answer":"Ready","actions":[{"type":"command","name":"startFocus","taskIds":["id0"]}]}""")
            ui.waitUntil(15000){!asking && archive.saved.active?.turns?.size==1}
            ui.runOnIdle {assertEquals(0,calls)}
            ui.onNodeWithText("Review proposed changes (1)").performClick()
            ui.onNodeWithText("startFocus",substring=true).assertExists()
            ui.onNodeWithText("Apply selected").performClick()
            ui.runOnIdle {assertEquals(1,calls);assertEquals(setOf(0),applied)}
            return
        }
        if(translate){
            ui.onNode(hasSetTextAction()).performTextInput(if(retry)"now" else "translate all my tasks to English")
            ui.onNodeWithContentDescription("Send").performClick()
            ui.onNodeWithText("Translate").performClick()
            respond(org.json.JSONObject(tasks.indices.associate{it.toString() to "English $it"}).toString())
            ui.waitUntil(15000){!asking && calls==1}
            ui.runOnIdle {assertEquals(tasks.indices.toSet(),applied)}
            return
        }
        ui.onNode(hasSetTextAction()).performTextInput("Translate my tasks")
        ui.onNodeWithContentDescription("Send").performClick()
        ui.runOnIdle {visible=false}
        ui.onNodeWithText("Secretary AI").assertDoesNotExist()
        ui.waitUntil(10000){archive.saved.active?.pending=="Translate my tasks"}
        val edits=tasks.mapIndexed{i,t->"""{"type":"update","id":"${t.id}","title":"Translated $i"}"""}
        respond("""{"answer":"Ready","actions":[${edits.joinToString()}]}""")
        ui.waitUntil(10000){!asking}
        assertEquals(listOf(AiTurn("Translate my tasks","Ready")),archive.saved.active?.turns)
        assertEquals("",archive.saved.active?.pending)
        if(automatic){
            ui.runOnIdle {assertEquals(tasks.indices.toSet(),applied);visible=true}
            ui.onNodeWithText("Applied changes: 24").assertExists()
            ui.onNodeWithText("Review proposed changes (24)").assertDoesNotExist()
            ui.runOnIdle {assertEquals(1,calls)}
            return
        }
        assertTrue(applied.isEmpty())
        ui.runOnIdle {visible=true}
        ui.onNodeWithText("Review proposed changes (24)").performClick()
        ui.onNodeWithText("24 / 24").assertExists()
        ui.onNodeWithText("Clear all").performClick()
        ui.onNodeWithText("Apply selected").assertIsNotEnabled()
        ui.onNodeWithText("Select all").performClick()
        ui.onNodeWithText("Apply selected").performClick()
        ui.runOnIdle {assertEquals(tasks.indices.toSet(),applied)}
    }
}
