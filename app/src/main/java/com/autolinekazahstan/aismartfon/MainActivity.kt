package com.autolinekazahstan.aismartfon

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Night = Color(0xFF090711)
private val Panel = Color(0xFF171222)
private val Violet = Color(0xFF9B5CFF)
private val Pink = Color(0xFFFF65C8)
private val Muted = Color(0xFFB8AEC8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AgentTeamApp() }
    }
}

private data class Agent(val name: String, val role: String, val symbol: String, val tint: Color)

@Composable
private fun AgentTeamApp() {
    val agents = listOf(
        Agent("Исследователь", "Поиск информации", "⌕", Color(0xFFFF9B65)),
        Agent("Аналитик", "Данные и выводы", "▥", Color(0xFF61D9D0)),
        Agent("Дизайнер", "Графика и стиль", "✦", Color(0xFFFF75C8)),
        Agent("Маркетолог", "Продвижение", "↗", Color(0xFFFFC56B)),
        Agent("Публикатор", "Публикации и каналы", "➤", Color(0xFF8DABFF)),
        Agent("Программист", "Код и приложения", "{ }", Color(0xFFB58AFF))
    )
    var selected by remember { mutableStateOf("Ассистент") }
    var prompt by remember { mutableStateOf("") }
    var chatOpen by remember { mutableStateOf(false) }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Night, surface = Panel, primary = Violet,
        onBackground = Color.White, onSurface = Color.White
    )) {
        Box(Modifier.fillMaxSize().background(Night)) {
            Column(Modifier.fillMaxSize()) {
                if (chatOpen) {
                    ChatScreen(selected, prompt) { chatOpen = false }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 18.dp)
                    ) {
                        item { HeroHeader(selected) }
                        item {
                            Row(
                                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("Команда", fontSize = 21.sp, fontWeight = FontWeight.Bold)
                                    Text("Твои виртуальные специалисты", color = Muted, fontSize = 12.sp)
                                }
                                Text("Все агенты  ›", color = Pink, fontSize = 12.sp)
                            }
                        }
                        items(agents.chunked(2)) { pair ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                pair.forEach { agent ->
                                    AgentCard(agent, Modifier.weight(1f), selected == agent.name) {
                                        selected = agent.name
                                        chatOpen = true
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                        item {
                            Box(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Brush.horizontalGradient(listOf(Color(0xFF34204E), Color(0xFF21152F))))
                                    .clickable { selected = "Ассистент"; chatOpen = true }
                                    .padding(16.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Groups, null, tint = Pink, modifier = Modifier.size(28.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text("Поручить задачу команде", fontWeight = FontWeight.SemiBold)
                                        Text("Директор распределит работу между агентами", color = Muted, fontSize = 11.sp)
                                    }
                                    Icon(Icons.Default.ChevronRight, null, tint = Pink)
                                }
                            }
                        }
                    }
                }
                PromptBar(prompt, { prompt = it }, {
                    if (prompt.isNotBlank()) chatOpen = true
                })
            }
        }
    }
}

@Composable
private fun HeroHeader(active: String) {
    Box(
        Modifier.fillMaxWidth().height(330.dp)
            .background(Brush.verticalGradient(listOf(Color(0xFF47245F), Color(0xFF241632), Night)))
    ) {
        Box(Modifier.align(Alignment.TopEnd).padding(top = 18.dp, end = 20.dp)
            .size(110.dp).clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0x667E4BFF), Color.Transparent))))
        Column(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("AI SMART TEAM", color = Color(0xFFD9B8FF), fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                    Text("Твоя команда ИИ", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Icon(Icons.Default.NotificationsNone, null, tint = Color.White)
                Spacer(Modifier.width(14.dp))
                Icon(Icons.Default.Settings, null, tint = Color.White)
            }
            Spacer(Modifier.height(12.dp))
            // Avatar placeholder: replace with the final original 3D character artwork.
            Box(
                Modifier.size(178.dp).clip(RoundedCornerShape(34.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFFB77BFF), Color(0xFF653B9C), Color(0xFF2B1A43))))
                    .border(1.dp, Color(0x66E6C6FF), RoundedCornerShape(34.dp)),
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.size(126.dp).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Color(0xFFFFD9E9), Color(0xFFB779B8), Color(0xFF604078)))),
                    contentAlignment = Alignment.Center) {
                    Text("👩🏻‍💼", fontSize = 76.sp)
                }
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 9.dp)
                    .clip(CircleShape).background(Color(0xCC171020)).padding(horizontal = 12.dp, vertical = 5.dp)) {
                    Text("AI • ONLINE", color = Color(0xFFB8FFDC), fontSize = 9.sp, letterSpacing = 1.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(active, color = Color.White, fontSize = 29.sp, fontWeight = FontWeight.ExtraBold)
            Text(if (active == "Ассистент") "Главный помощник команды" else "Твой персональный специалист",
                color = Color(0xFFD7C7E7), fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { Box(Modifier.size(if (it == 0) 18.dp else 5.dp, 5.dp).clip(CircleShape).background(if (it == 0) Pink else Color(0xFF776283))) }
            }
        }
    }
}

@Composable
private fun AgentCard(agent: Agent, modifier: Modifier, active: Boolean, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp))
            .background(if (active) Color(0xFF30203F) else Panel)
            .border(1.dp, if (active) Violet.copy(alpha = .7f) else Color(0xFF30263B), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick).padding(13.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(agent.tint.copy(alpha = .16f)), contentAlignment = Alignment.Center) {
                Text(agent.symbol, color = agent.tint, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFF62D9A2)))
        }
        Spacer(Modifier.height(12.dp))
        Text(agent.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.height(3.dp))
        Text(agent.role, fontSize = 10.sp, color = Muted)
    }
}

@Composable
private fun PromptBar(value: String, onValue: (String) -> Unit, onSend: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Color(0xFF100C18))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = value, onValueChange = onValue,
            modifier = Modifier.weight(1f),
            placeholder = { Text("Поставить задачу...", color = Muted, fontSize = 13.sp) },
            shape = RoundedCornerShape(24.dp), singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Violet, unfocusedBorderColor = Color(0xFF493957),
                focusedTextColor = Color.White, unfocusedTextColor = Color.White
            )
        )
        Spacer(Modifier.width(8.dp))
        IconButton(onClick = { /* voice capture is added in the voice milestone */ },
            modifier = Modifier.size(48.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Pink, Violet)))) {
            Icon(Icons.Default.Mic, "Голосовой ввод", tint = Color.White)
        }
        Spacer(Modifier.width(4.dp))
        IconButton(onClick = onSend, modifier = Modifier.size(42.dp).clip(CircleShape).background(Color(0xFF32223F))) {
            Icon(Icons.Default.Send, "Отправить", tint = Pink)
        }
    }
}

@Composable
private fun ChatScreen(agent: String, firstPrompt: String, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Night)) {
        Row(Modifier.fillMaxWidth().background(Color(0xFF1B1226)).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null, tint = Color.White) }
            Column(Modifier.weight(1f)) {
                Text(agent, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("ИИ-агент • готов к работе", color = Color(0xFF9BE3BF), fontSize = 11.sp)
            }
            Icon(Icons.Default.MoreVert, null, tint = Color.White)
        }
        Column(Modifier.weight(1f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(Violet), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.SmartToy, null, tint = Color.White)
                }
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f).clip(RoundedCornerShape(4.dp, 18.dp, 18.dp, 18.dp)).background(Panel).padding(13.dp)) {
                    Text("Я $agent. Готов принять задачу и подключить нужных специалистов.", color = Color.White, fontSize = 13.sp)
                }
            }
            if (firstPrompt.isNotBlank()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(firstPrompt, color = Color.White, fontSize = 13.sp,
                        modifier = Modifier.widthIn(max = 280.dp).clip(RoundedCornerShape(18.dp, 4.dp, 18.dp, 18.dp))
                            .background(Color(0xFF56327A)).padding(13.dp))
                }
            }
            Text("Результаты и ход выполнения будут отображаться здесь.", color = Muted, fontSize = 11.sp)
        }
    }
}
