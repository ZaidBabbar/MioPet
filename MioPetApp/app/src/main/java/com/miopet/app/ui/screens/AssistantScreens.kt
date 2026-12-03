package com.miopet.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.miopet.app.data.ChatMsg
import com.miopet.app.core.SafetyData
import com.miopet.app.ui.AppViewModel
import com.miopet.app.ui.Banner
import com.miopet.app.ui.ChipRow
import com.miopet.app.ui.ConfirmDialog
import com.miopet.app.ui.EmptyState
import com.miopet.app.ui.Field
import com.miopet.app.ui.Label
import com.miopet.app.ui.MioCard
import com.miopet.app.ui.MioColors
import com.miopet.app.ui.PrimaryButton
import com.miopet.app.ui.Routes
import com.miopet.app.ui.Screen
import com.miopet.app.ui.SecondaryButton
import com.miopet.app.ui.SectionHeader
import com.miopet.app.ui.dateTimeShort

// ================================================================ assistant

@Composable
fun AssistantScreen(vm: AppViewModel, nav: NavHostController) {
    val chat by vm.chat.collectAsState()
    val thinking by vm.aiThinking.collectAsState()
    val pet by vm.selectedPet.collectAsState()
    var input by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(chat.size, thinking) {
        if (chat.isNotEmpty()) listState.animateScrollToItem(chat.size + 1)
    }

    fun send(text: String) {
        val t = text.trim()
        if (t.isNotEmpty()) {
            vm.ask(t)
            input = ""
        }
    }

    Screen(
        "Assistant", onBack = null, scroll = false,
        actions = {
            if (chat.isNotEmpty()) TextButton(onClick = { confirmClear = true }) { Text("Clear", color = MioColors.Muted) }
        }
    ) {
        Column(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), state = listState, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Bubble(
                        ChatMsg(
                            fromUser = false,
                            text = "Hi! I'm the MioPet assistant" + (pet?.let { " for ${it.name}" } ?: "") +
                                ". I answer from reviewed information and your own records, and for other pet-care questions I can use AI. I am not a vet and cannot diagnose.",
                            bullets = listOf(
                                "Ask: \"When did ${pet?.name ?: "my pet"} last eat?\"",
                                "Ask: \"Can my dog eat grapes?\"",
                                "Ask: \"How do I stop my puppy biting?\""
                            )
                        ),
                        nav
                    )
                }
                items(chat, key = { it.id.ifBlank { it.timestamp.toString() + it.fromUser } }) { m -> Bubble(m, nav) }
                if (thinking) item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                        Text(
                            "Thinking...", color = MioColors.Muted, style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White).padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
                item { Spacer(Modifier.height(4.dp)) }
            }
            Column(Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 12.dp, vertical = 8.dp)) {
                ChipRow(
                    listOf("Appetite Tips", "Normal Behaviour?", "Health Advice"), null,
                    { s -> if (s != null) send(s) }
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Field(input, { input = it }, "Ask me anything", placeholder = "Type or tap the mic", dictate = true) }
                    Spacer(Modifier.size(8.dp))
                    Box(
                        Modifier.size(52.dp).clip(CircleShape).background(MioColors.Green).clickable { send(input) },
                        contentAlignment = Alignment.Center
                    ) { Text("➤", color = Color.White, fontSize = 20.sp) }
                }
                Text(
                    if (com.miopet.app.util.GeminiApi.available) com.miopet.app.core.AiPolicy.NOTICE else "Reviewed answers only. For anything urgent contact a vet.",
                    style = MaterialTheme.typography.labelSmall, color = MioColors.Muted, modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
    if (confirmClear) {
        ConfirmDialog(
            "Clear the conversation?", "This deletes your chat history with the assistant.", "Clear", danger = true,
            onConfirm = { confirmClear = false; vm.clearChat() },
            onDismiss = { confirmClear = false }
        )
    }
}

@Composable
private fun Bubble(m: ChatMsg, nav: NavHostController) {
    val mine = m.fromUser
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier
                .widthIn(max = 300.dp)
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = if (mine) 18.dp else 4.dp, bottomEnd = if (mine) 4.dp else 18.dp))
                .background(if (mine) MioColors.Green else Color.White)
                .padding(12.dp)
        ) {
            Text(m.text, color = if (mine) Color.White else MioColors.Ink, style = MaterialTheme.typography.bodyMedium)
            if (m.bullets.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                m.bullets.forEach {
                    Text("• $it", color = if (mine) Color.White else MioColors.Ink, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp))
                }
            }
            m.ruleId?.let {
                Spacer(Modifier.height(6.dp))
                Text(if (it == "AI") "AI answer (Gemini)" else "Rule $it", style = MaterialTheme.typography.labelSmall, color = MioColors.GreenDark, fontWeight = FontWeight.Bold)
            }
            if (m.offerContact) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Contact Us",
                    color = MioColors.Green, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { nav.navigate(Routes.CONTACT) }.padding(vertical = 4.dp)
                )
            }
        }
    }
}

// ================================================================ contact us

private val FAQ_TITLES = mapOf(
    "add_pet" to "How do I add a pet?",
    "edit_delete_pet" to "How do I edit or delete a pet?",
    "edit_delete_record" to "How do I edit or delete a record?",
    "add_record" to "How do I log something?",
    "reminders" to "How do reminders work?",
    "care_circle" to "What is the Care Circle?",
    "report" to "What is Vet Visit Prep?",
    "food" to "How does Food Stock work?",
    "voice" to "How does voice logging work?",
    "alerts" to "Why am I seeing an alert?",
    "privacy" to "Where is my data stored?",
    "demo" to "How do I try demo data?",
    "contact" to "How do I reach the team?"
)

@Composable
fun ContactScreen(vm: AppViewModel, nav: NavHostController) {
    val support by vm.support.collectAsState()
    var subject by remember { mutableStateOf("Question") }
    var text by remember { mutableStateOf("") }
    var triedSend by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(setOf<String>()) }

    Screen("Contact Us", onBack = { nav.popBackStack() }) {
        Text("Questions, bugs or ideas? Send a message to the MioPet team.", color = MioColors.Muted)
        Spacer(Modifier.height(8.dp))
        Banner("For an urgent pet problem please contact a vet or emergency clinic. The team cannot give medical advice.")
        Label("Topic")
        ChipRow(listOf("Question", "Bug", "Feedback", "Other"), subject, { it?.let { s -> subject = s } })
        Spacer(Modifier.height(8.dp))
        Field(
            text, { text = it }, "Your message", singleLine = false, minLines = 4, dictate = true,
            error = if (triedSend && text.isBlank()) "Write a message first" else if (triedSend && text.trim().length < 5) "Please add a little more detail" else null
        )
        Spacer(Modifier.height(8.dp))
        PrimaryButton("Send message", {
            triedSend = true
            if (text.trim().length >= 5) {
                vm.sendSupport(subject, text.trim())
                text = ""; triedSend = false
            }
        })

        SectionHeader("Your messages")
        if (support.isEmpty()) {
            MioCard { Text("You have not sent any messages yet.", color = MioColors.Muted) }
        }
        support.forEach { s ->
            MioCard(Modifier.padding(bottom = 8.dp), padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.subject, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text(
                        s.status, style = MaterialTheme.typography.labelMedium,
                        color = if (s.reply.isNotBlank()) MioColors.GreenDark else MioColors.WarnDark
                    )
                }
                Text(dateTimeShort(s.timestamp), style = MaterialTheme.typography.labelSmall, color = MioColors.Muted)
                Spacer(Modifier.height(4.dp))
                Text(s.text, style = MaterialTheme.typography.bodyMedium)
                if (s.reply.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MioColors.Mint).padding(10.dp)) {
                        Text("Reply from the team", style = MaterialTheme.typography.labelMedium, color = MioColors.GreenDark)
                        Text(s.reply, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        SectionHeader("Common questions")
        SafetyData.faq.filter { it.id in FAQ_TITLES }.forEach { f ->
            val expanded = f.id in open
            MioCard(
                Modifier.padding(bottom = 8.dp),
                onClick = { open = if (expanded) open - f.id else open + f.id },
                padding = 14.dp
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(FAQ_TITLES[f.id] ?: f.id, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text(if (expanded) "−" else "+", style = MaterialTheme.typography.titleMedium, color = MioColors.Green)
                }
                if (expanded) {
                    Spacer(Modifier.height(6.dp))
                    Text(f.answer, style = MaterialTheme.typography.bodyMedium, color = MioColors.Ink)
                }
            }
        }
    }
}
