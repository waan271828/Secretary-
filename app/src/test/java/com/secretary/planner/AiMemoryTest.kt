package com.secretary.planner
import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate

class AiMemoryTest{
    private val day=LocalDate.of(2026,12,10)
    @Test fun roundTripAndDelete(){
        val base=AiMemory(profile=PersonalProfile(priorities="Japan",memory="Read more")).newChat()!!
        val chat=base.active!!.append(AiTurn("Hello","Answer"),123)!!
        val state=base.replace(chat)
        val restored=AiMemory.from(state.json())
        assertEquals(state,restored)
        assertEquals("Hello",restored.active!!.title)
        assertTrue(restored.delete(chat.id).chats.isEmpty())
        assertNull(restored.delete(chat.id).activeId)
    }
    @Test fun profileOnlySharedWhenSelected(){
        val profile=PersonalProfile(memory="PRIVATE")
        assertFalse(AiPlanner.context(State(),setOf(AiScope.TODAY),day,profile).data.toString().contains("PRIVATE"))
        assertTrue(AiPlanner.context(State(),setOf(AiScope.PROFILE),day,profile).data.toString().contains("PRIVATE"))
    }
    @Test fun archiveLimitDoesNotSilentlyDropOldTurns(){
        val chat=SavedAiChat(turns=List(MAX_AI_TURNS){AiTurn("q","a")})
        assertNull(chat.append(AiTurn("new","new")))
        val existing=List(MAX_AI_CHATS){SavedAiChat(updated=System.currentTimeMillis()-it*1000L)}
        val next=AiMemory(chats=existing).newChat()!!
        assertEquals(MAX_AI_CHATS,next.chats.size)
        assertFalse(next.chats.any{it.id==existing.last().id})
        assertTrue(AiMemory(chats=listOf(SavedAiChat(updated=1))).prune(AI_CHAT_TTL+2).chats.isEmpty())
    }
    @Test fun goalRankingDoesNotOverridePriority(){
        val a=Task(id="a",title="Study",date=day,area=Area.STUDY,priority=2,minutes=30)
        val b=Task(id="b",title="Japanese",date=day,area=Area.JAPANESE,priority=2,minutes=30)
        val state=State(tasks=listOf(a,b),goals=listOf(Goal(title="Japanese",target=600,area=Area.JAPANESE,start=day)))
        assertEquals("b",DailyPlanner.create(state,day,480,600,60,8,true).slots.first().task!!.id)
        val urgent=state.copy(tasks=listOf(a.copy(priority=3),b))
        assertEquals("a",DailyPlanner.create(urgent,day,480,600,60,8,true).slots.first().task!!.id)
    }
}
