package com.autolinekazahstan.aismartfon

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class AgentTask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val description: String,
    val agentId: String,
    val status: String = "В очереди",
    val createdAt: Long = System.currentTimeMillis()
)

data class AgentMessage(
    val id: String = UUID.randomUUID().toString(),
    val fromUser: Boolean,
    val text: String,
    val createdAt: Long = System.currentTimeMillis(),
    val assignedAgentIds: List<String> = emptyList()
)

/**
 * Lightweight on-device memory. Stores conversation history and task cards locally.
 * No credentials or private API keys are stored here.
 */
class AgentMemory(context: Context) {
    private val prefs = context.getSharedPreferences("agent_team_memory", Context.MODE_PRIVATE)

    fun saveMessage(agentId: String, message: AgentMessage) {
        val all = readMessages(agentId).toMutableList()
        all.add(message)
        val json = JSONArray()
        all.takeLast(250).forEach {
            json.put(JSONObject().put("id", it.id).put("user", it.fromUser)
                .put("text", it.text).put("createdAt", it.createdAt).put("assignedAgentIds", JSONArray().apply { it.assignedAgentIds.forEach { id -> put(id) } }))
        }
        prefs.edit().putString("messages_$agentId", json.toString()).apply()
    }

    fun readMessages(agentId: String): List<AgentMessage> {
        val raw = prefs.getString("messages_$agentId", null) ?: return emptyList()
        return runCatching {
            val json = JSONArray(raw)
            (0 until json.length()).map { i ->
                val item = json.getJSONObject(i)
                AgentMessage(item.optString("id"), item.optBoolean("user"),
                    item.optString("text"), item.optLong("createdAt"), item.optJSONArray("assignedAgentIds")?.let { ids -> (0 until ids.length()).map { index -> ids.optString(index) } } ?: emptyList())
            }
        }.getOrDefault(emptyList())
    }

    fun saveTask(task: AgentTask) {
        val tasks = readTasks().filterNot { it.id == task.id } + task
        val json = JSONArray()
        tasks.takeLast(300).forEach {
            json.put(JSONObject().put("id", it.id).put("title", it.title)
                .put("description", it.description).put("agentId", it.agentId)
                .put("status", it.status).put("createdAt", it.createdAt))
        }
        prefs.edit().putString("tasks", json.toString()).apply()
    }

    fun updateTaskStatus(taskId: String, status: String) {
        val task = readTasks().firstOrNull { it.id == taskId } ?: return
        saveTask(task.copy(status = status))
    }

    fun readTasks(): List<AgentTask> {
        val raw = prefs.getString("tasks", null) ?: return emptyList()
        return runCatching {
            val json = JSONArray(raw)
            (0 until json.length()).map { i ->
                val item = json.getJSONObject(i)
                AgentTask(item.optString("id"), item.optString("title"),
                    item.optString("description"), item.optString("agentId"),
                    item.optString("status"), item.optLong("createdAt"))
            }
        }.getOrDefault(emptyList())
    }
}

/**
 * Deterministic local dispatcher for offline routing. This is not an LLM:
 * replace/augment it with a secured backend model endpoint in the next integration phase.
 */
object AgentDirector {
    fun route(prompt: String): List<String> {
        val text = prompt.lowercase()
        val routes = linkedSetOf<String>()
        if (listOf("пост", "контент", "сценар", "текст", "иде", "статья", "видео").any(text::contains)) routes += "creator"
        if (listOf("опубликов", "telegram", "телеграм", "канал", "отправ").any(text::contains)) routes += "publisher"
        if (listOf("найди", "исслед", "источник", "сравни", "информац", "изучи").any(text::contains)) routes += "researcher"
        if (listOf("анал", "таблиц", "метрик", "статист", "рассчитай", "данн").any(text::contains)) routes += "analyst"
        if (listOf("дизайн", "картин", "логотип", "макет", "изображ").any(text::contains)) routes += "designer"
        if (listOf("реклам", "продвиж", "маркет", "аудитор").any(text::contains)) routes += "marketer"
        if (listOf("код", "прилож", "программ", "ошибк", "apk", "андроид").any(text::contains)) routes += "developer"
        if (routes.isEmpty()) routes += "director"
        return routes.toList()
    }
}


/**
 * Derives a specialist's visible workload state from locally saved tasks.
 * This describes task bookkeeping only; it does not imply that an AI worker is executing.
 */
object AgentWorkStatus {
    fun label(tasks: List<AgentTask>, agentId: String): String {
        val assigned = tasks.filter { it.agentId == agentId }
        return when {
            assigned.any { it.status == "В работе" } -> "В работе"
            assigned.any { it.status == "В очереди" } -> "Есть поручения"
            assigned.any { it.status == "Готово" } -> "Завершил задачи"
            else -> "Ожидает поручение"
        }
    }

    fun count(tasks: List<AgentTask>, agentId: String): Int =
        tasks.count { it.agentId == agentId }
}

/** Real UI presence states driven by Android speech callbacks, not decorative timers. */
enum class AgentPresence(val label: String) {
    IDLE("НА СВЯЗИ"),
    LISTENING("СЛУШАЮ"),
    SPEAKING("ГОВОРЮ")
}
