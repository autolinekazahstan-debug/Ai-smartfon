package com.autolinekazahstan.aismartfon

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentBackendConfigTest {
    @Test
    fun acceptsEnabledHttpsEndpoint() {
        assertTrue(AgentBackendConfig("https://api.example.com", true).isUsable())
    }

    @Test
    fun rejectsDisabledEndpoint() {
        assertFalse(AgentBackendConfig("https://api.example.com", false).isUsable())
    }

    @Test
    fun rejectsPlainHttpEndpoint() {
        assertFalse(AgentBackendConfig("http://api.example.com", true).isUsable())
    }

    @Test
    fun rejectsEndpointWithEmbeddedCredentials() {
        assertFalse(AgentBackendConfig("https://user:secret@api.example.com", true).isUsable())
    }

    @Test
    fun rejectsEndpointWithQueryOrFragment() {
        assertFalse(AgentBackendConfig("https://api.example.com?token=secret", true).isUsable())
        assertFalse(AgentBackendConfig("https://api.example.com#fragment", true).isUsable())
    }

    @Test
    fun rejectsMalformedEndpoint() {
        assertFalse(AgentBackendConfig("not-a-url", true).isUsable())
    }
}
