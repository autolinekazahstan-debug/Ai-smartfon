package com.autolinekazahstan.aismartfon

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.animation.core.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.util.Locale
import java.util.UUID

private val Night = Color(0xFF090711)
private val Panel = Color(0xFF171222)
private val Violet = Color(0xFF9B5CFF)
private val Pink = Color(0xFFFF65C8)
private val Muted = Color(0xFFB8AEC8)
private val Green = Color(0xFF65DDA8)

private data class Agent(val id: String, val name: String, val role: String, val emoji: String, val tint: Color, val description: String)
private data class ChatMessage(val fromUser: Boolean, val text: String, val assignedAgentIds: List<String> = emptyList())

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null
    private var agentPresence by mutableStateOf(AgentPresence.IDLE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("ru", "RU")
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        runOnUiThread { agentPresence = AgentPresence.SPEAKING }
                    }
                    override fun onDone(utteranceId: String?) {
                        runOnUiThread { if (agentPresence == AgentPresence.SPEAKING) agentPresence = AgentPresence.IDLE }
                    }
                    override fun onError(utteranceId: String?) {
                        runOnUiThread { if (agentPresence == AgentPresence.SPEAKING) agentPresence = AgentPresence.IDLE }
                    }
                })
            }
        }
        setContent {
            AgentTeamApp(
                agentPresence = agentPresence,
                onPresenceChange = { agentPresence = it },
                onSpeak = { text ->
                    agentPresence = AgentPresence.SPEAKING
                    val result = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "agent_reply")
                    if (result != TextToSpeech.SUCCESS) agentPresence = AgentPresence.IDLE
                }
            )
        }
    }

    override fun onDestroy() {
        agentPresence = AgentPresence.IDLE
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

@Composable
private fun AgentTeamApp(agentPresence: AgentPresence, onPresenceChange: (AgentPresence) -> Unit, onSpeak: (String) -> Unit) {
    val agents = remember { listOf(
        Agent("director", "Ассистент", "Главный ИИ-директор", "🤖", Violet, "Принимает поручения, определяет план и распределяет работу между специалистами."),
        Agent("creator", "Креатор", "Идеи и контент", "🎬", Color(0xFFFF85C8), "Придумывает концепции, сценарии, тексты и контент-планы."),
        Agent("publisher", "Публикатор", "Публикации и каналы", "📣", Color(0xFF8DABFF), "Готовит материалы к публикации через подключённые сервисы."),
        Agent("researcher", "Исследователь", "Поиск информации", "🔎", Color(0xFFFF9B65), "Собирает источники, сравнивает сведения и готовит справки."),
        Agent("analyst", "Аналитик", "Данные и выводы", "📊", Color(0xFF61D9D0), "Разбирает показатели, ищет закономерности и объясняет результаты."),
        Agent("designer", "Дизайнер", "Графика и стиль", "🎨", Color(0xFFFF75C8), "Разрабатывает визуальные концепции, макеты и графические задания."),
        Agent("marketer", "Маркетолог", "Продвижение", "🚀", Color(0xFFFFC56B), "Планирует продвижение, аудитории и рекламные гипотезы."),
        Agent("developer", "Программист", "Код и приложения", "💻", Color(0xFFB58AFF), "Проектирует функции, пишет код и помогает проверять сборки.")
    ) }
    var selected by remember { mutableStateOf(agents.first()) }
    var screen by remember { mutableStateOf("home") }
    var prompt by remember { mutableStateOf("") }
    var messages by remember { mutableStateOf(listOf<ChatMessage>()) }
    var taskRevision by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val memory = remember { AgentMemory(context) }
    val backendStore = remember { AgentBackendSettingsStore(context) }
    var backendConfig by remember { mutableStateOf(runCatching { backendStore.load() }.getOrDefault(AgentBackendConfig())) }
    var backendStatus by remember { mutableStateOf(if (backendConfig.isUsable()) "Сервер настроен" else "Локальный режим") }
    var backendBusy by remember { mutableStateOf(false) }
    val conversationId = remember(selected.id) { UUID.randomUUID().toString() }
    val backendClient = remember(backendConfig) { if (backendConfig.isUsable()) AgentBackendClient(backendConfig) else null }
    DisposableEffect(backendClient) { onDispose { backendClient?.close() } }
    val savedTasks = remember(taskRevision) { memory.readTasks() }
    LaunchedEffect(selected.id) {
        messages = memory.readMessages(selected.id).map { ChatMessage(it.fromUser, it.text, it.assignedAgentIds) }
    }

    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        onPresenceChange(AgentPresence.IDLE)
        val recognized = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!recognized.isNullOrBlank()) prompt = recognized
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            onPresenceChange(AgentPresence.LISTENING)
            launchRussianSpeech(speechLauncher)
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(background = Night, surface = Panel, primary = Violet, onBackground = Color.White, onSurface = Color.White)) {
        Column(Modifier.fillMaxSize().background(Night)) {
            when (screen) {
                "profile" -> ProfileScreen(selected, savedTasks, { screen = "home" }, { screen = "chat" })
                "chat" -> ChatScreen(selected, agents, messages, agentPresence, backendStatus, { screen = "home" }, { screen = "backend" }, onSpeak, Modifier.weight(1f))
                "tasks" -> TaskScreen(savedTasks, agents, { screen = "home" }, { taskId, status -> memory.updateTaskStatus(taskId, status); taskRevision++ })
                "backend" -> BackendSettingsScreen(
                    initial = backendConfig, status = backendStatus, onBack = { screen = "home" },
                    onSave = { config ->
                        backendStore.save(config)
                        backendConfig = config
                        backendStatus = if (config.isUsable()) "Сервер настроен, соединение не проверено" else "Локальный режим"
                        screen = "home"
                    },
                    onCheck = { config ->
                        backendStore.save(config)
                        backendConfig = config
                        if (!config.isUsable()) backendStatus = "Проверь HTTPS-адрес и токен доступа"
                        else {
                            backendStatus = "Проверяю сервер…"
                            val checker = AgentBackendClient(config)
                            checker.checkReadiness { result ->
                                Handler(Looper.getMainLooper()).post {
                                    backendStatus = result.fold(
                                        onSuccess = { it },
                                        onFailure = { "Ошибка соединения: ${it.message ?: "неизвестная ошибка"}" }
                                    )
                                    checker.close()
                                }
                            }
                        }
                    }
                )
                else -> HomeScreen(agents, selected, { selected = it; screen = "profile" }, { selected = it }, { selected = agents.first(); screen = "chat" }, { screen = "tasks" }, { screen = "backend" })
            }
            if (screen == "chat") {
                PromptBar(prompt, { prompt = it }, agentPresence == AgentPresence.LISTENING, {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        onPresenceChange(AgentPresence.LISTENING)
                        launchRussianSpeech(speechLauncher)
                    } else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }, {
                    val text = prompt.trim()
                    if (text.isNotEmpty() && !backendBusy) {
                        // Capture the destination before the asynchronous request starts.
                        // The user may navigate to another specialist while the server is working.
                        val targetAgent = selected
                        val targetAgentId = targetAgent.id
                        val requestConversationId = conversationId
                        val routed = if (targetAgentId == "director") AgentDirector.route(text) else listOf(targetAgentId)
                        memory.saveMessage(targetAgentId, AgentMessage(fromUser = true, text = text))
                        messages = messages + ChatMessage(true, text)
                        prompt = ""
                        if (backendConfig.isUsable() && backendClient != null) {
                            backendBusy = true
                            backendStatus = "Выполняю поручение через ИИ-сервер…"
                            messages = messages + ChatMessage(false, "Директор распределяет задачу между специалистами…", routed)
                            backendClient.run(AgentRunRequest(text, routed, requestConversationId)) { result ->
                                Handler(Looper.getMainLooper()).post {
                                    backendBusy = false
                                    result.fold(
                                        onSuccess = { response ->
                                            val details = response.artifacts.joinToString("\n\n") { item -> "${item.title}\n${item.description}" }
                                            val reply = if (details.isBlank()) response.summary else response.summary + "\n\n" + details
                                            memory.saveMessage(targetAgentId, AgentMessage(fromUser = false, text = reply, assignedAgentIds = routed))
                                            routed.forEach { id -> memory.saveTask(AgentTask(title = text.take(80), description = text, agentId = id)) }
                                            if (selected.id == targetAgentId) {
                                                messages = memory.readMessages(targetAgentId).map { ChatMessage(it.fromUser, it.text, it.assignedAgentIds) }
                                            }
                                            backendStatus = "Сервер доступен • ответ получен"
                                            taskRevision++
                                        },
                                        onFailure = { error ->
                                            val reply = "Сервер не выполнил поручение: ${error.message ?: "ошибка соединения"}. Задача не считается выполненной. Проверь настройки подключения."
                                            memory.saveMessage(targetAgentId, AgentMessage(fromUser = false, text = reply, assignedAgentIds = routed))
                                            if (selected.id == targetAgentId) {
                                                messages = memory.readMessages(targetAgentId).map { ChatMessage(it.fromUser, it.text, it.assignedAgentIds) }
                                            }
                                            backendStatus = "Ошибка сервера • локальный режим"
                                        }
                                    )
                                }
                            }
                        } else {
                            val names = routed.joinToString(", ") { id -> agents.firstOrNull { it.id == id }?.name ?: "Ассистент" }
                            val reply = if (targetAgentId == "director") {
                                "Директор распределил поручение: $names. Сейчас работает локальная маршрутизация. Для ответа настоящих ИИ-моделей подключи HTTPS-сервер в настройках."
                            } else {
                                "Поручение записано для специалиста «${targetAgent.name}». Сейчас доступен локальный режим: удалённый ИИ-сервер не настроен."
                            }
                            memory.saveMessage(targetAgentId, AgentMessage(fromUser = false, text = reply, assignedAgentIds = routed))
                            routed.forEach { id -> memory.saveTask(AgentTask(title = text.take(80), description = text, agentId = id)) }
                            messages = messages + ChatMessage(false, reply, routed)
                        }
                    }
                })
            }
        }
    }
}

private fun launchRussianSpeech(launcher: androidx.activity.result.ActivityResultLauncher<Intent>) {
    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
        putExtra(RecognizerIntent.EXTRA_PROMPT, "Говорите, я слушаю")
    }
    runCatching { launcher.launch(intent) }
}

@Composable
private fun HomeScreen(agents: List<Agent>, selected: Agent, onAgent: (Agent) -> Unit, onAgentFocus: (Agent) -> Unit, onDirector: () -> Unit, onTasks: () -> Unit, onSettings: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 22.dp)) {
        item { HeroHeader(selected, onSettings) }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(18.dp)).background(Color(0xFF21172D))
                .border(1.dp, Color(0x665D3A79), RoundedCornerShape(18.dp))
                .clickable(onClick = onTasks).padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Assignment, null, tint = Pink, modifier = Modifier.size(25.dp))
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("Центр задач", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("История поручений и назначенные специалисты", color = Muted, fontSize = 10.sp)
                }
                Icon(Icons.Default.ChevronRight, null, tint = Pink)
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Команда специалистов", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("Выбери персонажа, чтобы открыть его кабинет", color = Muted, fontSize = 12.sp)
                }
                Text("8 агентов", color = Pink, fontSize = 12.sp)
            }
        }
        item {
            Text("ПЕРСОНАЖИ КОМАНДЫ", color = Pink, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                letterSpacing = 1.8.sp, modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 10.dp))
        }
        item {
            AgentCarousel(agents = agents, selected = selected, onFocus = onAgentFocus, onOpen = onAgent)
        }
        item {
            Row(Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(20.dp))
                .background(Brush.horizontalGradient(listOf(Color(0xFF43245F), Color(0xFF21152F))))
                .clickable(onClick = onDirector).padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Groups, null, tint = Pink, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Поручить задачу директору", fontWeight = FontWeight.SemiBold)
                    Text("Главный ассистент поможет распределить работу", color = Muted, fontSize = 11.sp)
                }
                Icon(Icons.Default.ChevronRight, null, tint = Pink)
            }
        }
        item { Text("ПЕРВЫЙ ЭТАП • ИНТЕРФЕЙС И ГОЛОСОВОЙ ВВОД", color = Color(0xFF8D7D9E), fontSize = 9.sp, letterSpacing = 1.2.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }
    }
}


@Composable
private fun AgentCarousel(
    agents: List<Agent>,
    selected: Agent,
    onFocus: (Agent) -> Unit,
    onOpen: (Agent) -> Unit
) {
    val initialPage = agents.indexOfFirst { it.id == selected.id }.coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { agents.size })

    LaunchedEffect(selected.id) {
        val target = agents.indexOfFirst { it.id == selected.id }
        if (target >= 0 && target != pagerState.currentPage) pagerState.animateScrollToPage(target)
    }
    LaunchedEffect(pagerState.currentPage) {
        agents.getOrNull(pagerState.currentPage)?.let(onFocus)
    }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 38.dp),
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth().height(438.dp)
        ) { page ->
            val agent = agents[page]
            val distance = kotlin.math.abs(
                (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
            ).coerceIn(0f, 1f)
            AgentCard(
                agent = agent,
                modifier = Modifier.fillMaxWidth().graphicsLayer {
                    val direction = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                    rotationY = direction * 24f
                    val scale = 1f - (distance * 0.13f)
                    scaleX = scale
                    scaleY = scale
                    alpha = 1f - (distance * 0.22f)
                    cameraDistance = 22f * density
                    shadowElevation = (1f - distance) * 26f
                    translationZ = (1f - distance) * 18f
                },
                active = selected.id == agent.id,
                onClick = { onOpen(agent) }
            )
        }
        Spacer(Modifier.height(9.dp))
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            agents.forEachIndexed { index, agent ->
                val active = pagerState.currentPage == index
                Box(
                    Modifier.padding(horizontal = 3.dp)
                        .width(if (active) 22.dp else 6.dp)
                        .height(6.dp).clip(CircleShape)
                        .background(if (active) agent.tint else Color(0xFF594A68))
                )
            }
        }
        Spacer(Modifier.height(9.dp))
        Text(
            "СВАЙП ВЛЕВО И ВПРАВО • НАЖМИ, ЧТОБЫ ОТКРЫТЬ КАБИНЕТ",
            color = Muted, fontSize = 9.sp, letterSpacing = 0.7.sp,
            textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 18.dp)
        )
    }
}

@Composable
private fun HeroHeader(active: Agent, onSettings: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(430.dp)
            .background(Brush.verticalGradient(listOf(Color(0xFF6B348A), Color(0xFF321D48), Night)))
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height * .48f)
            drawCircle(active.tint.copy(alpha = .13f), size.minDimension * .43f, center)
            drawCircle(Color(0x22FFFFFF), size.minDimension * .34f, center, style = Stroke(width = 2.dp.toPx()))
            drawCircle(active.tint.copy(alpha = .16f), size.minDimension * .27f, center, style = Stroke(width = 1.dp.toPx()))
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("AI AGENT TEAM", color = Color(0xFFE4C9FF), fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                    Text("Твоя команда ИИ", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                }
                IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, "Настройки сервера", tint = Pink) }
                Surface(color = Color(0x3324D58B), shape = CircleShape) {
                    Text("КОМАНДА", color = Green, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp))
                }
            }
            Spacer(Modifier.height(20.dp))
            AvatarTile(active, 238)
            Spacer(Modifier.height(15.dp))
            Text(active.name, color = Color.White, fontSize = 31.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Text(active.role, color = Color(0xFFE2CFF1), fontSize = 13.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Text("ВИРТУАЛЬНЫЙ СПЕЦИАЛИСТ", color = Pink, fontSize = 9.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text("Листай карточки ниже, чтобы выбрать другого специалиста", color = Muted, fontSize = 11.sp, textAlign = TextAlign.Center)
        }
    }
}


@Composable
private fun TaskScreen(tasks: List<AgentTask>, agents: List<Agent>, onBack: () -> Unit, onStatusChange: (String, String) -> Unit) {
    var selectedFilter by remember { mutableStateOf("Все") }
    val queuedCount = tasks.count { it.status == "В очереди" }
    val activeCount = tasks.count { it.status == "В работе" }
    val doneCount = tasks.count { it.status == "Готово" }
    val visibleTasks = when (selectedFilter) {
        "В очереди" -> tasks.filter { it.status == "В очереди" }
        "В работе" -> tasks.filter { it.status == "В работе" }
        "Готово" -> tasks.filter { it.status == "Готово" }
        else -> tasks
    }
    Column(Modifier.fillMaxSize().background(Night)) {
        Row(Modifier.fillMaxWidth().background(Color(0xFF1B1226)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null, tint = Color.White) }
            Column {
                Text("Центр задач", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("${tasks.size} сохранённых поручений • $activeCount в работе", color = Muted, fontSize = 10.sp)
            }
        }
        if (tasks.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Все", "В очереди", "В работе", "Готово").forEach { filter ->
                    val count = when (filter) {
                        "В очереди" -> queuedCount
                        "В работе" -> activeCount
                        "Готово" -> doneCount
                        else -> tasks.size
                    }
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text("$filter ($count)", fontSize = 10.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        if (tasks.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Default.Assignment, null, tint = Violet, modifier = Modifier.size(54.dp))
                Spacer(Modifier.height(14.dp))
                Text("Пока нет поручений", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Когда директор или специалист получит задачу, она появится здесь.", color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center)
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(visibleTasks.reversed()) { task ->
                    val owner = agents.firstOrNull { it.id == task.agentId }
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .background(Panel).border(1.dp, Color(0xFF382744), RoundedCornerShape(18.dp)).padding(15.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AvatarTile(owner ?: agents.first(), 42, active = task.status == "В работе")
                            Spacer(Modifier.width(8.dp))
                            Text(owner?.name ?: task.agentId, color = Pink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            Text(task.status, color = when (task.status) { "Готово" -> Green; "В работе" -> Pink; else -> Muted }, fontSize = 10.sp)
                        }
                        Spacer(Modifier.height(9.dp))
                        Text(task.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        if (task.description != task.title) {
                            Spacer(Modifier.height(4.dp))
                            Text(task.description, color = Muted, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (task.status != "В работе" && task.status != "Готово") {
                                OutlinedButton(onClick = { onStatusChange(task.id, "В работе") }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)) { Text("В работу", fontSize = 11.sp) }
                            }
                            if (task.status != "Готово") {
                                Button(onClick = { onStatusChange(task.id, "Готово") }, colors = ButtonDefaults.buttonColors(containerColor = Violet), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)) { Text("Завершить", fontSize = 11.sp) }
                            } else {
                                Text("Поручение завершено", color = Green, fontSize = 11.sp, modifier = Modifier.padding(vertical = 9.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AvatarTile(agent: Agent, size: Int, active: Boolean = false, stateLabel: String = if (active) "В РАБОТЕ" else "ГОТОВ") {
    val transition = rememberInfiniteTransition(label = "avatar")
    val pulse by transition.animateFloat(initialValue = if (active) 0.93f else 0.96f, targetValue = if (active) 1.07f else 1.04f,
        animationSpec = infiniteRepeatable(tween(if (active) 950 else 1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breathing")
    val halo by transition.animateFloat(initialValue = 0.16f, targetValue = if (stateLabel == "СЛУШАЮ") 0.82f else if (active) 0.58f else 0.24f,
        animationSpec = infiniteRepeatable(tween(if (stateLabel == "СЛУШАЮ") 520 else if (active) 850 else 1900), RepeatMode.Reverse), label = "halo")
    val blink by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = if (stateLabel == "СЛУШАЮ") 4300 else 3200
                0f at 0
                0f at 2750
                1f at 2820
                0f at 2910
                0f at durationMillis
            }
        ), label = "blink"
    )
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(36.dp))
        .background(Brush.linearGradient(listOf(agent.tint.copy(alpha = .95f), Color(0xFF653B9C), Color(0xFF241532))))
        .border(1.dp, Color(0x66E6C6FF), RoundedCornerShape(36.dp)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height * .43f)
            drawCircle(Color.White.copy(alpha = halo), radius = this.size.minDimension * .43f, center = center, style = Stroke(width = (if (active) 2.2f else 1f).dp.toPx()))
            if (active) drawCircle(agent.tint.copy(alpha = halo * .45f), radius = this.size.minDimension * (.36f + pulse * .025f), center = center, style = Stroke(width = 2.dp.toPx()))
        }
        Canvas(Modifier.size((size * .88f * pulse).dp)) {
            val w = this.size.width
            val h = this.size.height
            val cx = w * .5f
            val headY = h * .36f
            val unit = this.size.minDimension
            val faceW = unit * .34f
            val faceH = unit * .39f
            val skin = when (agent.id) {
                "creator", "marketer" -> Color(0xFFFFD9C7)
                "publisher", "designer" -> Color(0xFFEFC2A8)
                "researcher" -> Color(0xFFDDA987)
                "analyst" -> Color(0xFFF1D0B7)
                "developer" -> Color(0xFFE7B99C)
                else -> Color(0xFFF4CBB5)
            }
            val hair = when (agent.id) {
                "creator" -> Color(0xFF382039)
                "publisher" -> Color(0xFF211827)
                "researcher" -> Color(0xFF8C452D)
                "analyst" -> Color(0xFF263D50)
                "designer" -> Color(0xFF4A2638)
                "marketer" -> Color(0xFFD89A42)
                "developer" -> Color(0xFF20263D)
                else -> Color(0xFF27213B)
            }
            val coat = when (agent.id) {
                "creator" -> Color(0xFF9C3D80)
                "publisher" -> Color(0xFF405C9B)
                "researcher" -> Color(0xFF98512F)
                "analyst" -> Color(0xFF236B70)
                "designer" -> Color(0xFF873B78)
                "marketer" -> Color(0xFF9A6728)
                "developer" -> Color(0xFF414C83)
                else -> Color(0xFF583D83)
            }
            val shoulderPath = androidx.compose.ui.graphics.Path().apply {
                moveTo(w * .08f, h * .98f)
                cubicTo(w * .10f, h * .76f, w * .30f, h * .69f, cx, h * .70f)
                cubicTo(w * .70f, h * .69f, w * .90f, h * .76f, w * .92f, h * .98f)
                close()
            }
            drawPath(shoulderPath, Brush.verticalGradient(listOf(coat.copy(alpha = .72f), coat, Color(0xFF171020))))
            drawPath(androidx.compose.ui.graphics.Path().apply {
                moveTo(cx, h * .73f); lineTo(w * .39f, h * .98f); lineTo(w * .61f, h * .98f); close()
            }, Color(0xFFE8DDF7).copy(alpha = .88f))
            drawRoundRect(Color(0xFF171020).copy(alpha = .55f),
                androidx.compose.ui.geometry.Offset(w * .44f, h * .58f),
                androidx.compose.ui.geometry.Size(w * .12f, h * .18f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(unit * .04f))
            // Neck and ears
            drawRoundRect(skin, androidx.compose.ui.geometry.Offset(cx - faceW * .23f, headY + faceH * .58f),
                androidx.compose.ui.geometry.Size(faceW * .46f, faceH * .52f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(unit * .045f))
            drawCircle(skin, faceW * .13f, androidx.compose.ui.geometry.Offset(cx - faceW * .91f, headY + faceH * .35f))
            drawCircle(skin, faceW * .13f, androidx.compose.ui.geometry.Offset(cx + faceW * .91f, headY + faceH * .35f))
            // Hair silhouette behind the face
            when (agent.id) {
                "creator", "marketer" -> {
                    drawOval(hair, androidx.compose.ui.geometry.Offset(cx - faceW * 1.22f, headY - faceH * .28f),
                        androidx.compose.ui.geometry.Size(faceW * 2.44f, faceH * 2.12f))
                }
                "publisher" -> {
                    drawOval(hair, androidx.compose.ui.geometry.Offset(cx - faceW * 1.18f, headY - faceH * .24f),
                        androidx.compose.ui.geometry.Size(faceW * 2.36f, faceH * 1.94f))
                    for (i in 0..5) drawCircle(hair, faceW * .22f,
                        androidx.compose.ui.geometry.Offset(cx - faceW * .92f + i * faceW * .37f, headY - faceH * .22f + (i % 2) * faceH * .08f))
                }
                "developer" -> {
                    drawRoundRect(hair, androidx.compose.ui.geometry.Offset(cx - faceW * 1.35f, headY - faceH * .48f),
                        androidx.compose.ui.geometry.Size(faceW * 2.7f, faceH * 1.08f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(faceW * .55f))
                    drawPath(androidx.compose.ui.graphics.Path().apply {
                        moveTo(cx - faceW * 1.2f, headY + faceH * .05f)
                        lineTo(cx - faceW * .9f, headY - faceH * .3f)
                        lineTo(cx + faceW * .9f, headY - faceH * .3f)
                        lineTo(cx + faceW * 1.2f, headY + faceH * .05f)
                        close()
                    }, hair)
                }
                else -> {
                    drawOval(hair, androidx.compose.ui.geometry.Offset(cx - faceW * 1.08f, headY - faceH * .32f),
                        androidx.compose.ui.geometry.Size(faceW * 2.16f, faceH * 1.02f))
                }
            }
            // Face with softly shaded jaw
            drawOval(Brush.verticalGradient(listOf(skin.copy(alpha = .96f), skin, skin.copy(alpha = .88f))),
                androidx.compose.ui.geometry.Offset(cx - faceW, headY - faceH * .08f),
                androidx.compose.ui.geometry.Size(faceW * 2f, faceH * 2f))
            // Fringe and individual hair silhouette
            when (agent.id) {
                "creator" -> {
                    drawPath(androidx.compose.ui.graphics.Path().apply {
                        moveTo(cx - faceW, headY + faceH * .2f)
                        cubicTo(cx - faceW * .8f, headY - faceH * .5f, cx - faceW * .1f, headY - faceH * .52f, cx + faceW, headY + faceH * .05f)
                        cubicTo(cx + faceW * .35f, headY - faceH * .02f, cx - faceW * .1f, headY + faceH * .1f, cx - faceW, headY + faceH * .2f)
                        close()
                    }, hair)
                    drawLine(hair.copy(alpha = .8f), androidx.compose.ui.geometry.Offset(cx - faceW * 1.05f, headY + faceH * .4f),
                        androidx.compose.ui.geometry.Offset(cx - faceW * 1.12f, headY + faceH * 1.22f), faceW * .22f)
                    drawLine(hair.copy(alpha = .8f), androidx.compose.ui.geometry.Offset(cx + faceW * .96f, headY + faceH * .38f),
                        androidx.compose.ui.geometry.Offset(cx + faceW * 1.1f, headY + faceH * 1.12f), faceW * .2f)
                }
                "publisher" -> drawPath(androidx.compose.ui.graphics.Path().apply {
                    moveTo(cx - faceW, headY + faceH * .25f)
                    cubicTo(cx - faceW * .65f, headY - faceH * .42f, cx + faceW * .45f, headY - faceH * .5f, cx + faceW, headY + faceH * .22f)
                    lineTo(cx + faceW * .35f, headY + faceH * .02f)
                    lineTo(cx - faceW * .18f, headY + faceH * .18f)
                    close()
                }, hair)
                "researcher" -> drawPath(androidx.compose.ui.graphics.Path().apply {
                    moveTo(cx - faceW, headY + faceH * .18f)
                    cubicTo(cx - faceW * .9f, headY - faceH * .42f, cx + faceW * .55f, headY - faceH * .45f, cx + faceW, headY + faceH * .12f)
                    lineTo(cx + faceW * .25f, headY + faceH * .02f)
                    lineTo(cx - faceW * .2f, headY + faceH * .28f)
                    close()
                }, hair)
                "analyst" -> drawPath(androidx.compose.ui.graphics.Path().apply {
                    moveTo(cx - faceW, headY + faceH * .12f)
                    lineTo(cx - faceW * .78f, headY - faceH * .32f)
                    lineTo(cx + faceW * .2f, headY - faceH * .48f)
                    lineTo(cx + faceW, headY + faceH * .08f)
                    lineTo(cx + faceW * .25f, headY + faceH * .02f)
                    lineTo(cx - faceW * .2f, headY + faceH * .16f)
                    close()
                }, hair)
                "designer" -> {
                    drawOval(hair, androidx.compose.ui.geometry.Offset(cx - faceW * .45f, headY - faceH * .66f),
                        androidx.compose.ui.geometry.Size(faceW * .9f, faceH * .65f))
                    drawPath(androidx.compose.ui.graphics.Path().apply {
                        moveTo(cx - faceW, headY + faceH * .18f)
                        cubicTo(cx - faceW * .4f, headY - faceH * .38f, cx + faceW * .2f, headY - faceH * .15f, cx + faceW, headY + faceH * .2f)
                        lineTo(cx + faceW * .18f, headY + faceH * .08f)
                        lineTo(cx - faceW * .25f, headY + faceH * .25f)
                        close()
                    }, hair)
                }
                "marketer" -> drawPath(androidx.compose.ui.graphics.Path().apply {
                    moveTo(cx - faceW, headY + faceH * .14f)
                    cubicTo(cx - faceW * .5f, headY - faceH * .55f, cx + faceW * .65f, headY - faceH * .4f, cx + faceW, headY + faceH * .12f)
                    lineTo(cx + faceW * .3f, headY + faceH * .02f)
                    lineTo(cx - faceW * .25f, headY + faceH * .22f)
                    close()
                }, hair)
                "developer" -> {
                    drawPath(androidx.compose.ui.graphics.Path().apply {
                        moveTo(cx - faceW * 1.05f, headY + faceH * .15f)
                        lineTo(cx - faceW * .7f, headY - faceH * .36f)
                        lineTo(cx + faceW * .7f, headY - faceH * .36f)
                        lineTo(cx + faceW * 1.05f, headY + faceH * .12f)
                        lineTo(cx + faceW * .25f, headY + faceH * .04f)
                        lineTo(cx - faceW * .25f, headY + faceH * .2f)
                        close()
                    }, hair)
                }
                else -> drawPath(androidx.compose.ui.graphics.Path().apply {
                    moveTo(cx - faceW, headY + faceH * .1f)
                    cubicTo(cx - faceW * .55f, headY - faceH * .5f, cx + faceW * .6f, headY - faceH * .48f, cx + faceW, headY + faceH * .12f)
                    lineTo(cx + faceW * .3f, headY + faceH * .04f)
                    lineTo(cx - faceW * .15f, headY + faceH * .16f)
                    close()
                }, hair)
            }
            // Eyes, brows, nose and expression
            val eyeY = headY + faceH * .78f
            val eyeSpacing = faceW * .43f
            drawLine(hair, androidx.compose.ui.geometry.Offset(cx - eyeSpacing - faceW * .13f, eyeY - faceH * .13f),
                androidx.compose.ui.geometry.Offset(cx - eyeSpacing + faceW * .13f, eyeY - faceH * .16f), unit * .012f)
            drawLine(hair, androidx.compose.ui.geometry.Offset(cx + eyeSpacing - faceW * .13f, eyeY - faceH * .16f),
                androidx.compose.ui.geometry.Offset(cx + eyeSpacing + faceW * .13f, eyeY - faceH * .13f), unit * .012f)
            val eyeHeight = faceH * .09f * (1f - blink * .92f)
            val eyeColor = if (stateLabel == "СЛУШАЮ") Color(0xFF321C48) else Color(0xFF241A26)
            drawOval(eyeColor, androidx.compose.ui.geometry.Offset(cx - eyeSpacing - faceW * .075f, eyeY + (faceH * .09f - eyeHeight) / 2f),
                androidx.compose.ui.geometry.Size(faceW * .15f, eyeHeight.coerceAtLeast(unit * .003f)))
            drawOval(eyeColor, androidx.compose.ui.geometry.Offset(cx + eyeSpacing - faceW * .075f, eyeY + (faceH * .09f - eyeHeight) / 2f),
                androidx.compose.ui.geometry.Size(faceW * .15f, eyeHeight.coerceAtLeast(unit * .003f)))
            if (stateLabel == "СЛУШАЮ") {
                drawCircle(Color(0xFFFFD9FF).copy(alpha = .75f), unit * .018f,
                    androidx.compose.ui.geometry.Offset(cx - eyeSpacing, eyeY + eyeHeight * .5f))
                drawCircle(Color(0xFFFFD9FF).copy(alpha = .75f), unit * .018f,
                    androidx.compose.ui.geometry.Offset(cx + eyeSpacing, eyeY + eyeHeight * .5f))
            }
            drawLine(Color(0x668B5D53), androidx.compose.ui.geometry.Offset(cx, eyeY + faceH * .06f),
                androidx.compose.ui.geometry.Offset(cx - faceW * .035f, eyeY + faceH * .22f), unit * .009f)
            if (stateLabel == "ГОВОРЮ") {
                drawOval(Color(0xFF8D3E58),
                    androidx.compose.ui.geometry.Offset(cx - faceW * .17f, headY + faceH * 1.22f),
                    androidx.compose.ui.geometry.Size(faceW * .34f, faceH * (.055f + pulse * .12f)))
                drawOval(Color(0xFFFFB1C9).copy(alpha = .7f),
                    androidx.compose.ui.geometry.Offset(cx - faceW * .09f, headY + faceH * 1.25f),
                    androidx.compose.ui.geometry.Size(faceW * .18f, faceH * .025f))
            } else {
                drawArc(Color(0xFF9D5269), 15f, 150f, false,
                    androidx.compose.ui.geometry.Offset(cx - faceW * .2f, headY + faceH * 1.22f),
                    androidx.compose.ui.geometry.Size(faceW * .4f, faceH * .19f), style = Stroke(width = unit * .012f))
            }
            // Role-specific accessories and uniform details
            when (agent.id) {
                "researcher", "analyst" -> {
                    val lens = if (agent.id == "analyst") Color(0xFFB8FFF0) else Color(0xFFFFD6A8)
                    drawCircle(lens.copy(alpha = .9f), faceW * .25f, androidx.compose.ui.geometry.Offset(cx - eyeSpacing, eyeY + faceH * .03f), style = Stroke(width = unit * .012f))
                    drawCircle(lens.copy(alpha = .9f), faceW * .25f, androidx.compose.ui.geometry.Offset(cx + eyeSpacing, eyeY + faceH * .03f), style = Stroke(width = unit * .012f))
                    drawLine(lens, androidx.compose.ui.geometry.Offset(cx - faceW * .08f, eyeY + faceH * .03f),
                        androidx.compose.ui.geometry.Offset(cx + faceW * .08f, eyeY + faceH * .03f), unit * .012f)
                }
                "designer" -> {
                    drawCircle(Color(0xFFFFE2A8), unit * .035f, androidx.compose.ui.geometry.Offset(cx + faceW * 1.05f, headY + faceH * .38f))
                    drawLine(Color(0xFFFFE2A8), androidx.compose.ui.geometry.Offset(cx + faceW * 1.05f, headY + faceH * .2f),
                        androidx.compose.ui.geometry.Offset(cx + faceW * 1.05f, headY + faceH * .56f), unit * .012f)
                }
                "marketer" -> {
                    drawCircle(Color(0xFFFFD77A), unit * .04f, androidx.compose.ui.geometry.Offset(cx - faceW * 1.05f, headY + faceH * .55f))
                    drawCircle(Color(0xFFFFD77A), unit * .04f, androidx.compose.ui.geometry.Offset(cx + faceW * 1.05f, headY + faceH * .55f))
                }
                "director" -> {
                    drawCircle(Color(0xFFFFD77A), unit * .07f, androidx.compose.ui.geometry.Offset(cx, headY - faceH * .34f))
                    drawCircle(Color(0xFFFFF0C2), unit * .027f, androidx.compose.ui.geometry.Offset(cx, headY - faceH * .34f))
                }
                "creator" -> {
                    drawRoundRect(Color(0xFFFFD0EC), androidx.compose.ui.geometry.Offset(cx + faceW * .75f, headY - faceH * .18f),
                        androidx.compose.ui.geometry.Size(unit * .035f, unit * .28f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(unit * .02f))
                }
                "publisher" -> {
                    drawCircle(Color(0xFFE6D7FF), unit * .045f, androidx.compose.ui.geometry.Offset(cx - faceW * 1.08f, headY + faceH * .58f))
                    drawCircle(Color(0xFFE6D7FF), unit * .045f, androidx.compose.ui.geometry.Offset(cx + faceW * 1.08f, headY + faceH * .58f))
                }
                "developer" -> {
                    drawLine(Color(0xFFB8C8FF), androidx.compose.ui.geometry.Offset(cx - faceW * .72f, h * .82f),
                        androidx.compose.ui.geometry.Offset(cx + faceW * .72f, h * .82f), unit * .025f)
                    drawCircle(Color(0xFFB8C8FF), unit * .035f, androidx.compose.ui.geometry.Offset(cx, h * .82f))
                }
            }
            // Lapel seams and a small illuminated chest emblem
            drawLine(Color(0x66FFFFFF), androidx.compose.ui.geometry.Offset(cx - faceW * .35f, h * .76f),
                androidx.compose.ui.geometry.Offset(cx - faceW * .08f, h * .98f), unit * .012f)
            drawLine(Color(0x66FFFFFF), androidx.compose.ui.geometry.Offset(cx + faceW * .35f, h * .76f),
                androidx.compose.ui.geometry.Offset(cx + faceW * .08f, h * .98f), unit * .012f)
            drawCircle(agent.tint.copy(alpha = .95f), unit * .035f, androidx.compose.ui.geometry.Offset(cx, h * .86f))
            drawCircle(Color.White.copy(alpha = .85f), unit * .014f, androidx.compose.ui.geometry.Offset(cx, h * .86f))
        }
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 9.dp).clip(CircleShape)
            .background(Color(0xCC171020)).padding(horizontal = 12.dp, vertical = 5.dp)) {
            Text(stateLabel, color = if (stateLabel == "СЛУШАЮ") Color(0xFFFFD4EA) else if (active) Color.White else Color(0xFFB8FFDC), fontSize = 9.sp, letterSpacing = 1.sp)
        }
    }
}

@Composable
private fun AgentCard(agent: Agent, modifier: Modifier, active: Boolean, onClick: () -> Unit) {
    Column(modifier.height(410.dp).clip(RoundedCornerShape(28.dp))
        .background(Brush.verticalGradient(listOf(agent.tint.copy(alpha = .26f), Color(0xFF21152F), Panel)))
        .border(1.dp, if (active) Pink.copy(alpha = .85f) else Color(0xFF493653), RoundedCornerShape(28.dp))
        .clickable(onClick = onClick).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("СПЕЦИАЛИСТ", color = Color(0xFFD9B8FF), fontSize = 9.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(8.dp).clip(CircleShape).background(if (active) Pink else Green))
        }
        Spacer(Modifier.height(18.dp))
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            AvatarTile(agent, 224)
        }
        Spacer(Modifier.height(12.dp))
        Text(agent.name, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        Spacer(Modifier.height(4.dp))
        Text(agent.role, fontSize = 12.sp, color = Muted, maxLines = 1)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().clip(CircleShape).background(Color(0x553F2B52)).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("Открыть кабинет", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Icon(Icons.Default.ArrowForward, null, tint = Pink, modifier = Modifier.size(17.dp))
        }
    }
}

@Composable
private fun ProfileScreen(agent: Agent, tasks: List<AgentTask>, onBack: () -> Unit, onChat: () -> Unit) {
    val specialties = remember(agent.id) {
        when (agent.id) {
            "director" -> listOf("Планирование сложных задач", "Распределение работы", "Контроль общего результата")
            "creator" -> listOf("Идеи и концепции", "Сценарии и тексты", "Контент-планы")
            "publisher" -> listOf("Подготовка публикаций", "Форматирование материалов", "Каналы и рассылки")
            "researcher" -> listOf("Поиск источников", "Сравнение решений", "Сводки исследований")
            "analyst" -> listOf("Таблицы и метрики", "Расчёты и проверки", "Выводы по данным")
            "designer" -> listOf("Визуальные концепции", "Макеты и композиция", "Фирменный стиль")
            "marketer" -> listOf("Рекламные идеи", "Аудитории и позиционирование", "Планы продвижения")
            "developer" -> listOf("Архитектура приложений", "Код и отладка", "Сборки и тестирование")
            else -> listOf("Помощь с задачами", "Голосовое общение", "Работа с историей")
        }
    }
    LazyColumn(Modifier.fillMaxSize().background(Night), contentPadding = PaddingValues(bottom = 28.dp)) {
        item {
            Box(Modifier.fillMaxWidth().height(440.dp)
                .background(Brush.verticalGradient(listOf(agent.tint.copy(alpha = .72f), Color(0xFF281738), Night)))) {
                Canvas(Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height * .48f)
                    drawCircle(agent.tint.copy(alpha = .18f), size.minDimension * .46f, center)
                    drawCircle(Color(0x44FFFFFF), size.minDimension * .36f, center, style = Stroke(width = 2.dp.toPx()))
                }
                Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null, tint = Color.White) }
                        Text("КАБИНЕТ СПЕЦИАЛИСТА", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.4.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    AvatarTile(agent, 250)
                    Spacer(Modifier.height(14.dp))
                    Text(agent.name, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                    Text(agent.role, color = Color(0xFFFFC5EB), fontSize = 14.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    Text("ПЕРСОНАЛЬНЫЙ ИИ-СПЕЦИАЛИСТ", color = Color(0xFFE5C9FF), fontSize = 9.sp, letterSpacing = 1.6.sp)
                }
            }
        }
        item {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                Text("О специалисте", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(agent.description, color = Muted, fontSize = 13.sp, lineHeight = 20.sp)
                Spacer(Modifier.height(18.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF120E1B)).border(1.dp, Color(0x334F3A68), RoundedCornerShape(22.dp)).padding(16.dp)) {
                    Text("ЗОНЫ ОТВЕТСТВЕННОСТИ", color = Pink, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                    Spacer(Modifier.height(11.dp))
                    specialties.forEachIndexed { index, specialty ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(23.dp).clip(CircleShape).background(agent.tint.copy(alpha = .2f)), contentAlignment = Alignment.Center) {
                                Text((index + 1).toString(), color = agent.tint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(specialty, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                    .background(Panel).border(1.dp, Color(0xFF493653), RoundedCornerShape(22.dp)).padding(17.dp)) {
                    Text("РАБОЧИЙ ПРОФИЛЬ", color = Pink, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                    Spacer(Modifier.height(13.dp))
                    ProfileCapability("Специализация", agent.role)
                    Spacer(Modifier.height(10.dp))
                    ProfileCapability("Режим", AgentWorkStatus.label(tasks, agent.id))
                    Spacer(Modifier.height(10.dp))
                    ProfileCapability("Поручения", AgentWorkStatus.count(tasks, agent.id).toString())
                    Spacer(Modifier.height(10.dp))
                    ProfileCapability("Каналы", "Голос и текст")
                }
                Spacer(Modifier.height(18.dp))
                Button(onClick = onChat, colors = ButtonDefaults.buttonColors(containerColor = Violet),
                    shape = RoundedCornerShape(30.dp), modifier = Modifier.fillMaxWidth().height(58.dp)) {
                    Icon(Icons.Default.Mic, null); Spacer(Modifier.width(9.dp))
                    Text("Начать общение", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                Text("Голосовой ввод использует системное распознавание Android", color = Muted, fontSize = 10.sp,
                    modifier = Modifier.fillMaxWidth().padding(top = 9.dp), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun ProfileCapability(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Text(value, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
    }
}

@Composable
private fun BackendSettingsScreen(
    initial: AgentBackendConfig,
    status: String,
    onBack: () -> Unit,
    onSave: (AgentBackendConfig) -> Unit,
    onCheck: (AgentBackendConfig) -> Unit
) {
    var url by remember(initial) { mutableStateOf(initial.baseUrl) }
    var token by remember(initial) { mutableStateOf(initial.accessToken) }
    var enabled by remember(initial) { mutableStateOf(initial.enabled) }
    Column(Modifier.fillMaxSize().background(Night).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null, tint = Color.White) }
            Text("Подключение ИИ-сервера", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        Text("Укажи HTTPS-адрес backend и отдельный токен доступа приложения. Ключ Groq или другого ИИ-провайдера сюда вводить нельзя: он хранится только на сервере.", color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(value = url, onValueChange = { url = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("HTTPS-адрес сервера") }, placeholder = { Text("https://your-server.example.com") },
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Violet, unfocusedBorderColor = Color(0xFF493957), focusedTextColor = Color.White, unfocusedTextColor = Color.White))
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(value = token, onValueChange = { token = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Токен доступа приложения") },
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Violet, unfocusedBorderColor = Color(0xFF493957), focusedTextColor = Color.White, unfocusedTextColor = Color.White))
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Использовать удалённый сервер", color = Color.White, fontWeight = FontWeight.SemiBold)
                Text("Если выключено, приложение остаётся в локальном режиме", color = Muted, fontSize = 11.sp)
            }
            Switch(checked = enabled, onCheckedChange = { enabled = it })
        }
        Spacer(Modifier.height(18.dp))
        Text("Состояние: $status", color = if (status.contains("доступен")) Green else Pink, fontSize = 12.sp)
        Spacer(Modifier.height(18.dp))
        Button(onClick = { onCheck(AgentBackendConfig(url, enabled, token)) },
            enabled = enabled && url.isNotBlank() && token.isNotBlank(), modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Violet)) { Text("Проверить соединение") }
        Spacer(Modifier.height(9.dp))
        OutlinedButton(onClick = { onSave(AgentBackendConfig(url, enabled, token)) }, modifier = Modifier.fillMaxWidth()) { Text("Сохранить настройки") }
        Spacer(Modifier.height(12.dp))
        Text("Токен хранится в зашифрованном хранилище Android Keystore. Передача идёт только по HTTPS.", color = Muted, fontSize = 10.sp)
    }
}

@Composable
private fun ChatScreen(agent: Agent, agents: List<Agent>, messages: List<ChatMessage>, agentPresence: AgentPresence, backendStatus: String, onBack: () -> Unit, onSettings: () -> Unit, onSpeak: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().background(Night)) {
        val context = LocalContext.current
        Row(Modifier.fillMaxWidth().background(Color(0xFF1B1226)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null, tint = Color.White) }
            AvatarTile(agent, 46, active = agentPresence != AgentPresence.IDLE, stateLabel = agentPresence.label)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(agent.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(
                    when (agentPresence) {
                        AgentPresence.LISTENING -> "Слушаю голосовую команду…"
                        AgentPresence.SPEAKING -> "Говорю…"
                        AgentPresence.IDLE -> backendStatus
                    },
                    color = if (agentPresence == AgentPresence.IDLE) Muted else Pink,
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }
            IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, "Настройки сервера", tint = Pink) }
            IconButton(onClick = { onSpeak("Привет. Я " + agent.name + ". " + agent.description) }) { Icon(Icons.Default.VolumeUp, null, tint = Pink) }
            IconButton(onClick = { TelegramBridge.shareText(context, messages.joinToString("\n") { (if (it.fromUser) "Вы: " else agent.name + ": ") + it.text }) }) {
                Icon(Icons.Default.Share, "Поделиться", tint = Pink)
            }
        }
        if (messages.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                AvatarTile(agent, 132)
                Spacer(Modifier.height(20.dp))
                Text("Я " + agent.name, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(agent.description, color = Muted, textAlign = TextAlign.Center, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                Spacer(Modifier.height(18.dp))
                Text("Отправь текст или надиктуй первое поручение.", color = Pink, fontSize = 12.sp)
            }
        } else {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(messages) { message ->
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (message.fromUser) Alignment.End else Alignment.Start) {
                        Text(message.text, color = Color.White, fontSize = 13.sp, modifier = Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(18.dp))
                            .background(if (message.fromUser) Color(0xFF56327A) else Panel).padding(14.dp))
                        if (!message.fromUser && message.assignedAgentIds.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Column(Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFF21172D)).border(1.dp, Color(0x665D3A79), RoundedCornerShape(18.dp)).padding(13.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.AccountTree, null, tint = Pink, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(7.dp))
                                    Text("МАРШРУТ ПОРУЧЕНИЯ", color = Pink, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                                }
                                Spacer(Modifier.height(9.dp))
                                message.assignedAgentIds.forEach { id ->
                                    val assigned = agents.firstOrNull { it.id == id }
                                    if (assigned != null) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
                                            AvatarTile(assigned, 34)
                                            Spacer(Modifier.width(9.dp))
                                            Column {
                                                Text(assigned.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                                Text(assigned.role, color = Muted, fontSize = 10.sp)
                                            }
                                        }
                                    }
                                }
                                Text("Специалист включён в обработку этого поручения.",
                                    color = Muted, fontSize = 9.sp, lineHeight = 13.sp, modifier = Modifier.padding(top = 7.dp))
                            }
                        }
                    }
                }
                item {
                    Surface(color = Color(0xFF30233D), shape = RoundedCornerShape(14.dp)) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Info, null, tint = Pink, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("История диалога и поручений сохраняется в приложении.", color = Muted, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PromptBar(value: String, onValue: (String) -> Unit, isListening: Boolean, onVoice: () -> Unit, onSend: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(Color(0xFF100C18)).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(value = value, onValueChange = onValue, modifier = Modifier.weight(1f),
            placeholder = { Text("Поставить задачу...", color = Muted, fontSize = 13.sp) },
            shape = RoundedCornerShape(24.dp), singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Violet, unfocusedBorderColor = Color(0xFF493957), focusedTextColor = Color.White, unfocusedTextColor = Color.White))
        Spacer(Modifier.width(7.dp))
        IconButton(onClick = onVoice, modifier = Modifier.size(48.dp).clip(CircleShape)
            .background(if (isListening) Brush.linearGradient(listOf(Color(0xFFE14F83), Color(0xFFB92F68))) else Brush.linearGradient(listOf(Pink, Violet)))) {
            Icon(Icons.Default.Mic, "Голосовой ввод", tint = Color.White)
        }
        Spacer(Modifier.width(3.dp))
        IconButton(onClick = onSend, modifier = Modifier.size(42.dp).clip(CircleShape).background(Color(0xFF32223F))) {
            Icon(Icons.Default.Send, "Отправить", tint = Pink)
        }
    }
}
