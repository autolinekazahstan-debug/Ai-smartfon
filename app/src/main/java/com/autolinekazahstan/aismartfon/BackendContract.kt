package com.autolinekazahstan.aismartfon

/**
 * Backend contract for the real multi-agent runtime.
 *
 * Configure a HTTPS endpoint on a server you control. Model-provider credentials must
 * remain server-side and must never be embedded in the Android APK.
 */
data class AgentBackendConfig(
    val baseUrl: String = "",
    val enabled: Boolean = false
) {
    fun isUsable(): Boolean = enabled && baseUrl.startsWith("https://")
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
