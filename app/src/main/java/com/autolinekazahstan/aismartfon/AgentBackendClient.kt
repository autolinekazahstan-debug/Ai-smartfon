package com.autolinekazahstan.aismartfon

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection

/**
 * HTTPS transport for the remote AI Agent Team runtime.
 * The access token authenticates the app to its backend; model-provider credentials
 * must never be placed in this Android configuration.
 * Callback is invoked on the worker thread. UI callers must switch to the main thread.
 */
class AgentBackendClient(
    private val config: AgentBackendConfig,
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
) : AutoCloseable {

    fun checkReadiness(callback: (Result<String>) -> Unit) {
        if (!config.isUsable()) {
            callback(Result.failure(IllegalStateException("Сначала укажи HTTPS-адрес и токен доступа")))
            return
        }
        executor.execute {
            val result = runCatching {
                val endpoint = config.baseUrl.trimEnd('/') + "/ready"
                val connection = (URL(endpoint).openConnection() as? HttpsURLConnection)
                    ?: throw IOException("Разрешены только HTTPS-соединения")
                try {
                    connection.requestMethod = "GET"
                    connection.connectTimeout = CONNECT_TIMEOUT_MS
                    connection.readTimeout = 10_000
                    connection.instanceFollowRedirects = false
                    if (connection.responseCode !in 200..299) {
                        throw IOException("Проверка готовности сервера завершилась с HTTP ${connection.responseCode}")
                    }
                    val body = connection.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                    val readiness = JSONObject(body)
                    val checks = readiness.optJSONObject("checks") ?: JSONObject()
                    when (readiness.optString("status")) {
                        "ready" -> "Сервер и ИИ-провайдер готовы"
                        "not_ready" -> {
                            val appAuth = checks.optBoolean("app_auth", false)
                            val modelProvider = checks.optBoolean("model_provider", false)
                            when {
                                !appAuth -> "Сервер запущен, но не настроена авторизация приложения"
                                !modelProvider -> "Сервер запущен, но ИИ-провайдер не настроен"
                                else -> "Сервер запущен, но пока не готов выполнять задания"
                            }
                        }
                        else -> throw IOException("Сервер вернул неизвестный статус готовности")
                    }
                } finally {
                    connection.disconnect()
                }
            }
            callback(result)
        }
    }

    fun run(request: AgentRunRequest, callback: (Result<AgentRunResult>) -> Unit) {
        if (!config.isUsable()) {
            callback(Result.failure(IllegalStateException("HTTPS-сервер ИИ-команды или доступ не настроен")))
            return
        }
        if (request.prompt.isBlank() || request.agentIds.isEmpty() || request.conversationId.isBlank()) {
            callback(Result.failure(IllegalArgumentException("Не заполнены обязательные поля задания")))
            return
        }

        executor.execute {
            val result = runCatching { executeRequest(request) }
            callback(result)
        }
    }

    private fun executeRequest(request: AgentRunRequest): AgentRunResult {
        val endpoint = config.baseUrl.trimEnd('/') + "/v1/agent-runs"
        val connection = (URL(endpoint).openConnection() as? HttpsURLConnection)
            ?: throw IOException("Разрешены только HTTPS-соединения")

        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.doOutput = true
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Authorization", "Bearer ${config.accessToken}")
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json")

            val payload = JSONObject()
                .put("prompt", request.prompt)
                .put("agentIds", JSONArray(request.agentIds))
                .put("conversationId", request.conversationId)
                .toString()
            connection.outputStream.use {
                it.write(payload.toByteArray(StandardCharsets.UTF_8))
            }

            val statusCode = connection.responseCode
            if (statusCode !in 200..299) {
                throw IOException("Сервер ИИ-команды вернул HTTP $statusCode")
            }
            val body = connection.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            return parseResult(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun parseResult(body: String): AgentRunResult {
        val json = JSONObject(body)
        val artifactsJson = json.optJSONArray("artifacts") ?: JSONArray()
        val artifacts = (0 until artifactsJson.length()).mapNotNull { index ->
            val item = artifactsJson.optJSONObject(index) ?: return@mapNotNull null
            val rawUrl = item.optString("url").takeIf { it.isNotBlank() && it != "null" }
            val safeUrl = rawUrl?.takeIf { value ->
                runCatching {
                    val uri = java.net.URI(value)
                    uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
                }.getOrDefault(false)
            }
            AgentArtifact(
                title = item.optString("title", "Материал"),
                description = item.optString("description"),
                type = item.optString("type", "file"),
                url = safeUrl
            )
        }
        return AgentRunResult(
            status = json.optString("status", "completed"),
            summary = json.optString("summary"),
            artifacts = artifacts
        )
    }

    override fun close() {
        executor.shutdownNow()
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 300_000
    }
}
