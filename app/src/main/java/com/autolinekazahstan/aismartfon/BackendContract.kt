package com.autolinekazahstan.aismartfon

import java.net.URI

/**
 * Configuration for the optional remote agent runtime.
 * accessToken is an app-to-backend credential, never a model-provider key.
 * Provider credentials stay on the server.
 */
data class AgentBackendConfig(
    val baseUrl: String = "",
    val enabled: Boolean = false,
    val accessToken: String = ""
) {
    fun isUsable(): Boolean = runCatching {
        val uri = URI(baseUrl.trim())
        enabled &&
            !accessToken.isBlank() &&
            uri.scheme.equals("https", ignoreCase = true) &&
            !uri.host.isNullOrBlank() &&
            uri.userInfo == null &&
            uri.query == null &&
            uri.fragment == null
    }.getOrDefault(false)
}

data class AgentRunRequest(
    val prompt: String,
    val agentIds: List<String>,
    val conversationId: String
)

data class AgentRunResult(
    val status: String,
    val summary: String,
    val artifacts: List<AgentArtifact> = emptyList()
)

data class AgentArtifact(
    val title: String,
    val description: String,
    val type: String,
    val url: String? = null
)
