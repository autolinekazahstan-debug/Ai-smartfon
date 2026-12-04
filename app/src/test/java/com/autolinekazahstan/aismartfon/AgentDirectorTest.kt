package com.autolinekazahstan.aismartfon

import org.junit.Assert.assertEquals
import org.junit.Test

class AgentDirectorTest {
    @Test
    fun routesContentRequestsToCreator() {
        assertEquals(listOf("creator"), AgentDirector.route("Придумай идею для видео"))
    }

    @Test
    fun routesResearchRequestsToResearcher() {
        assertEquals(listOf("researcher"), AgentDirector.route("Найди источники и изучи тему"))
    }

    @Test
    fun routesDesignRequestsToDesigner() {
        assertEquals(listOf("designer"), AgentDirector.route("Сделай дизайн логотипа"))
    }

    @Test
    fun routesDevelopmentRequestsToDeveloper() {
        assertEquals(listOf("developer"), AgentDirector.route("Исправь ошибку в Android приложении"))
    }

    @Test
    fun routesMultiDomainRequestsToMultipleAgentsInStableOrder() {
        assertEquals(
            listOf("creator", "publisher", "researcher"),
            AgentDirector.route("Подготовь текст, отправь в Telegram и найди источники")
        )
    }

    @Test
    fun routesUnknownRequestsToDirector() {
        assertEquals(listOf("director"), AgentDirector.route("Привет, как дела?"))
    }
}


class AgentWorkStatusTest {
    private fun task(id: String, status: String) = AgentTask(
        title = "Задача $id",
        description = "Проверка статуса",
        agentId = id,
        status = status
    )

    @Test
    fun reportsWorkingWhenAnyAssignedTaskIsInProgress() {
        val tasks = listOf(task("designer", "В очереди"), task("designer", "В работе"))
        assertEquals("В работе", AgentWorkStatus.label(tasks, "designer"))
    }

    @Test
    fun reportsQueuedWhenNoTaskIsInProgress() {
        assertEquals("Есть поручения", AgentWorkStatus.label(listOf(task("creator", "В очереди")), "creator"))
    }

    @Test
    fun reportsCompletedWhenAllAssignedTasksAreDone() {
        assertEquals("Завершил задачи", AgentWorkStatus.label(listOf(task("analyst", "Готово")), "analyst"))
    }

    @Test
    fun reportsWaitingWhenAgentHasNoTasks() {
        assertEquals("Ожидает поручение", AgentWorkStatus.label(emptyList(), "publisher"))
    }

    @Test
    fun countsOnlyTasksAssignedToRequestedAgent() {
        val tasks = listOf(task("designer", "Готово"), task("creator", "В очереди"), task("designer", "В работе"))
        assertEquals(2, AgentWorkStatus.count(tasks, "designer"))
    }
}

class AgentPresenceTest {
    @Test
    fun idleAgentShowsAvailableState() {
        assertEquals("НА СВЯЗИ", AgentPresence.IDLE.label)
    }

    @Test
    fun listeningStateHasDistinctLabel() {
        assertEquals("СЛУШАЮ", AgentPresence.LISTENING.label)
    }

    @Test
    fun speakingStateHasDistinctLabel() {
        assertEquals("ГОВОРЮ", AgentPresence.SPEAKING.label)
    }
}
