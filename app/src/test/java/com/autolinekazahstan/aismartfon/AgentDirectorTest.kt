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
