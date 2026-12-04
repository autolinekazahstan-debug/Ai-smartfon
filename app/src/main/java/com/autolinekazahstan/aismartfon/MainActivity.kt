package com.autolinekazahstan.aismartfon

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.util.Locale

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
                "chat" -> ChatScreen(selected, agents, messages, agentPresence, { screen = "home" }, onSpeak, Modifier.weight(1f))
                "tasks" -> TaskScreen(savedTasks, agents, { screen = "home" }, { taskId, status -> memory.updateTaskStatus(taskId, status); taskRevision++ })
                else -> HomeScreen(agents, selected, { selected = it; screen = "profile" }, { selected = agents.first(); screen = "chat" }, { screen = "tasks" })
            }
            if (screen == "chat") {
                PromptBar(prompt, { prompt = it }, agentPresence == AgentPresence.LISTENING, {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        onPresenceChange(AgentPresence.LISTENING)
                        launchRussianSpeech(speechLauncher)
                    } else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }, {
                    val text = prompt.trim()
                    if (text.isNotEmpty()) {
                        memory.saveMessage(selected.id, AgentMessage(fromUser = true, text = text))
                        val routed = if (selected.id == "director") AgentDirector.route(text) else listOf(selected.id)
                        val routedNames = routed.joinToString(", ") { id -> agents.firstOrNull { it.id == id }?.name ?: "Ассистент" }
                        val reply = if (selected.id == "director") {
                            "Директор распределил поручение: $routedNames. Локальная маршрутизация работает. Для генерации и реального выполнения подключается защищённый ИИ-сервер."
                        } else {
                            "Поручение передано специалисту «" + selected.name + "». Локальная память сохранит диалог; генерация результата появится после подключения ИИ-сервера."
                        }
                        memory.saveMessage(selected.id, AgentMessage(fromUser = false, text = reply, assignedAgentIds = routed))
                        routed.forEach { id -> memory.saveTask(AgentTask(title = text.take(80), description = text, agentId = id)) }
                        messages = messages + ChatMessage(true, text) + ChatMessage(false, reply, routed)
                        prompt = ""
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
private fun HomeScreen(agents: List<Agent>, selected: Agent, onAgent: (Agent) -> Unit, onDirector: () -> Unit, onTasks: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 22.dp)) {
        item { HeroHeader(selected) }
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
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(agents) { agent ->
                    AgentCard(agent, Modifier.width(270.dp), selected.id == agent.id) { onAgent(agent) }
                }
            }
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
private fun HeroHeader(active: Agent) {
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
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(36.dp))
        .background(Brush.linearGradient(listOf(agent.tint.copy(alpha = .95f), Color(0xFF653B9C), Color(0xFF241532))))
        .border(1.dp, Color(0x66E6C6FF), RoundedCornerShape(36.dp)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height * .43f)
            drawCircle(Color.White.copy(alpha = halo), radius = this.size.minDimension * .43f, center = center, style = Stroke(width = (if (active) 2.2f else 1f).dp.toPx()))
            if (active) drawCircle(agent.tint.copy(alpha = halo * .45f), radius = this.size.minDimension * (.36f + pulse * .025f), center = center, style = Stroke(width = 2.dp.toPx()))
        }
        Canvas(Modifier.size((size * .82f * pulse).dp)) {
            val cx = this.size.width / 2f
            val cy = this.size.height * .43f
            val unit = this.size.minDimension
            val head = unit * .255f
            drawOval(agent.tint.copy(alpha = .9f), Offset(cx - unit * .39f, cy + head * .72f), androidx.compose.ui.geometry.Size(unit * .78f, unit * .48f))
            drawOval(Color(0xFF241532), Offset(cx - unit * .23f, cy + head * .7f), androidx.compose.ui.geometry.Size(unit * .46f, unit * .5f))
            drawCircle(Color(0xFF241532), radius = head * 1.16f, center = Offset(cx, cy - head * .02f))
            drawCircle(Color(0x44FFFFFF), radius = head * 1.48f, center = Offset(cx, cy), style = Stroke(width = unit * .012f))
            drawOval(Color(0xFFFFD9C8), Offset(cx - head * .82f, cy - head * .82f), androidx.compose.ui.geometry.Size(head * 1.64f, head * 1.9f))
            drawArc(agent.tint, 180f, 180f, false, Offset(cx - head * 1.02f, cy - head * 1.12f), androidx.compose.ui.geometry.Size(head * 2.04f, head * 1.42f), style = Stroke(width = head * .34f))
            drawOval(Color(0xFF241532), Offset(cx - head * .96f, cy - head * .25f), androidx.compose.ui.geometry.Size(head * .3f, head * .95f))
            drawOval(Color(0xFF241532), Offset(cx + head * .66f, cy - head * .25f), androidx.compose.ui.geometry.Size(head * .3f, head * .95f))
            drawCircle(Color(0xFF241532), radius = head * .075f, center = Offset(cx - head * .31f, cy - head * .02f))
            drawCircle(Color(0xFF241532), radius = head * .075f, center = Offset(cx + head * .31f, cy - head * .02f))
            drawArc(Color(0xFF9B536D), 15f, 150f, false, Offset(cx - head * .25f, cy + head * .24f), androidx.compose.ui.geometry.Size(head * .5f, head * .32f), style = Stroke(width = head * .055f))
            drawCircle(Color(0x88FFFFFF), radius = head * .07f, center = Offset(cx - head * .55f, cy - head * .55f))
            // Distinct visual signatures keep each specialist recognizable in the shared character style.
            when (agent.id) {
                "director" -> {
                    drawCircle(Color(0xFFFFD77A), radius = head * .13f, center = Offset(cx, cy - head * .78f))
                    drawCircle(Color(0xFFFFF0C2), radius = head * .055f, center = Offset(cx, cy - head * .78f))
                }
                "creator" -> {
                    drawLine(Color(0xFFFFD0EC), Offset(cx + head * .68f, cy - head * .78f), Offset(cx + head * 1.12f, cy - head * .18f), head * .13f)
                    drawCircle(Color(0xFFFFB4DE), radius = head * .09f, center = Offset(cx + head * 1.08f, cy - head * .16f))
                }
                "publisher" -> {
                    drawArc(Color(0xFFE6D7FF), 205f, 130f, false,
                        Offset(cx - head * 1.24f, cy - head * .55f),
                        androidx.compose.ui.geometry.Size(head * 2.48f, head * 1.65f), style = Stroke(width = head * .12f))
                    drawCircle(Color(0xFFE6D7FF), radius = head * .16f, center = Offset(cx + head * 1.02f, cy + head * .02f))
                }
                "researcher", "analyst" -> {
                    val lensColor = if (agent.id == "analyst") Color(0xFFB8FFF0) else Color(0xFFFFD6A8)
                    drawCircle(lensColor, head * .29f, Offset(cx - head * .31f, cy - head * .02f), style = Stroke(width = head * .065f))
                    drawCircle(lensColor, head * .29f, Offset(cx + head * .31f, cy - head * .02f), style = Stroke(width = head * .065f))
                    drawLine(lensColor, Offset(cx - head * .04f, cy - head * .02f), Offset(cx + head * .04f, cy - head * .02f), head * .055f)
                }
                "designer" -> {
                    drawCircle(Color(0xFFFFE2A8), head * .12f, Offset(cx + head * .82f, cy - head * .55f))
                    drawLine(Color(0xFFFFE2A8), Offset(cx + head * .82f, cy - head * .78f), Offset(cx + head * .82f, cy - head * .32f), head * .045f)
                    drawLine(Color(0xFFFFE2A8), Offset(cx + head * .59f, cy - head * .55f), Offset(cx + head * 1.05f, cy - head * .55f), head * .045f)
                }
                "marketer" -> {
                    drawArc(Color(0xFFFFE0A3), 210f, 115f, false,
                        Offset(cx - head * 1.08f, cy - head * 1.18f),
                        androidx.compose.ui.geometry.Size(head * 2.16f, head * 1.7f), style = Stroke(width = head * .11f))
                }
                "developer" -> {
                    drawArc(Color(0xFFB8C8FF), 205f, 135f, false,
                        Offset(cx - head * 1.25f, cy - head * .5f),
                        androidx.compose.ui.geometry.Size(head * 2.5f, head * 1.7f), style = Stroke(width = head * .13f))
                    drawLine(Color(0xFFB8C8FF), Offset(cx + head * 1.08f, cy + head * .12f), Offset(cx + head * .55f, cy + head * .34f), head * .055f)
                }
            }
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
private fun ChatScreen(agent: Agent, agents: List<Agent>, messages: List<ChatMessage>, agentPresence: AgentPresence, onBack: () -> Unit, onSpeak: (String) -> Unit, modifier: Modifier = Modifier) {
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
                        AgentPresence.IDLE -> "Готов к поручению • локальный прототип"
                    },
                    color = if (agentPresence == AgentPresence.IDLE) Muted else Pink,
                    fontSize = 10.sp
                )
            }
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
                                Text("Назначение выполнено локальным маршрутизатором. Генерация результата ещё не подключена.",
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
                            Text("Это прототип интерфейса. Реальное выполнение задач подключается следующим этапом.", color = Muted, fontSize = 10.sp)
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
