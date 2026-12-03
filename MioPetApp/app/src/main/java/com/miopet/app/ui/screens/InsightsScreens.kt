package com.miopet.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.miopet.app.core.BaselineStatus
import com.miopet.app.core.Insight
import com.miopet.app.core.InsightKind
import com.miopet.app.core.fmt
import com.miopet.app.ui.AppViewModel
import com.miopet.app.ui.Banner
import com.miopet.app.ui.EmptyState
import com.miopet.app.ui.MioCard
import com.miopet.app.ui.MioColors
import com.miopet.app.ui.Routes
import com.miopet.app.ui.Screen
import com.miopet.app.ui.SecondaryButton
import com.miopet.app.ui.SectionHeader
import kotlin.math.abs

private data class InsightStyle(val emoji: String, val bg: Color, val fg: Color)

private fun styleFor(i: Insight): InsightStyle = when (i.kind) {
    InsightKind.ALERT -> InsightStyle("⚠️", MioColors.Warn, MioColors.WarnDark)
    InsightKind.REMINDER -> InsightStyle("⏰", MioColors.Warn, MioColors.WarnDark)
    InsightKind.STOCK -> InsightStyle("🥣", MioColors.Yellow, MioColors.Ink)
    InsightKind.PATTERN -> InsightStyle("🔎", MioColors.Purple, MioColors.Ink)
    InsightKind.LEARNING -> InsightStyle("🌱", MioColors.Mint, MioColors.GreenDark)
}

@Composable
private fun RuleChip(text: String, bg: Color = Color.White, fg: Color = MioColors.Muted) {
    Text(
        text, color = fg, style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

/** Small card used on the Home screen. */
@Composable
fun CompactInsight(i: Insight, onClick: () -> Unit) {
    val st = styleFor(i)
    MioCard(color = st.bg, onClick = onClick, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(st.emoji, fontSize = 22.sp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(i.title, style = MaterialTheme.typography.titleSmall, color = MioColors.Ink)
                Text(i.message, style = MaterialTheme.typography.bodySmall, color = MioColors.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            RuleChip(i.ruleId)
        }
    }
}

@Composable
private fun InsightCard(vm: AppViewModel, i: Insight, feedback: String) {
    val st = styleFor(i)
    var open by remember(i.key) { mutableStateOf(false) }
    MioCard(Modifier.padding(bottom = 12.dp), color = st.bg) {
        Row(verticalAlignment = Alignment.Top) {
            Text(st.emoji, fontSize = 24.sp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(i.title, style = MaterialTheme.typography.titleMedium, color = MioColors.Ink)
                Spacer(Modifier.height(4.dp))
                Text(i.message, style = MaterialTheme.typography.bodyMedium, color = MioColors.Ink)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RuleChip("Rule ${i.ruleId}")
            i.confidence?.let { RuleChip("Confidence: ${it.label}") }
        }
        Text(
            if (open) "Hide details" else "Why am I seeing this?",
            color = MioColors.GreenDark, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(top = 10.dp).clickable { open = !open }.padding(vertical = 4.dp)
        )
        if (open) {
            Column(Modifier.padding(top = 4.dp).clip(RoundedCornerShape(12.dp)).background(Color.White).padding(12.dp)) {
                i.details.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = MioColors.Ink, modifier = Modifier.padding(vertical = 2.dp)) }
            }
        }
        if (i.kind != InsightKind.LEARNING) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FeedbackButton("Helpful", feedback == "helpful", Modifier.weight(1f)) { vm.alertFeedback(i.key, "helpful") }
                FeedbackButton("Not helpful", feedback == "not_helpful", Modifier.weight(1f)) { vm.alertFeedback(i.key, "not_helpful") }
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { vm.hideAlert(i.key, 24) }) { Text("Snooze 24h", color = MioColors.GreenDark) }
                TextButton(onClick = { vm.hideAlert(i.key, 24 * 7) }) { Text("Snooze 7 days", color = MioColors.GreenDark) }
                TextButton(onClick = { vm.hideAlert(i.key, 24) }) { Text("Dismiss", color = MioColors.Muted) }
            }
            Text(
                "Feedback is only stored. It does not change the rules. Dismissed alerts stay hidden for 24 hours.",
                style = MaterialTheme.typography.labelSmall, color = MioColors.Muted
            )
        }
    }
}

@Composable
private fun FeedbackButton(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Text(
        (if (selected) "✓ " else "") + text,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        color = if (selected) Color.White else MioColors.GreenDark,
        style = MaterialTheme.typography.labelLarge,
        modifier = modifier.clip(RoundedCornerShape(50))
            .background(if (selected) MioColors.Green else Color.White)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
    )
}

/** Alerts (patternsOnly = false) or Patterns (patternsOnly = true). */
@Composable
fun InsightsScreen(vm: AppViewModel, nav: NavHostController, patternsOnly: Boolean) {
    val pet by vm.selectedPet.collectAsState()
    val alerts by vm.visibleAlerts.collectAsState()
    val patterns by vm.visiblePatterns.collectAsState()
    val insights by vm.insights.collectAsState()
    val states by vm.alertStates.collectAsState()
    val name = pet?.name ?: "your pet"
    val list = if (patternsOnly) patterns else alerts
    val allCount = if (patternsOnly) insights?.patterns?.size ?: 0 else insights?.alerts?.size ?: 0
    val hidden = allCount - list.size

    Screen(if (patternsOnly) "Patterns" else "Insights", onBack = { nav.popBackStack() }) {
        if (pet == null) {
            EmptyState("🐾", "No pet selected", "Add a pet to see insights.", "Add pet") { nav.navigate(Routes.petForm()) }
            return@Screen
        }
        Banner(
            if (patternsOnly) "Patterns only describe what was logged. They never say that one thing caused another."
            else "MioPet compares $name only with $name's own usual pattern. These are not diagnoses.",
            MioColors.Mint, MioColors.GreenDark
        )
        Spacer(Modifier.height(12.dp))
        if (list.isEmpty()) {
            if (patternsOnly) {
                EmptyState(
                    "🔎", "No patterns yet",
                    "Add a context tag (like Visitors, Rain or Fireworks) when you log something. If a behaviour often follows the same tag, it will show up here. At least 3 occasions in 30 days are needed."
                )
            } else {
                EmptyState("✅", "No active alerts", "Nothing is different from $name's usual pattern right now. Keep logging daily so MioPet can keep comparing.")
            }
        } else {
            list.forEach { InsightCard(vm, it, states.firstOrNull { s -> s.key == it.key }?.feedback ?: "") }
        }
        if (hidden > 0) {
            Text(
                "$hidden hidden (snoozed or dismissed). Tap to restore.",
                color = MioColors.GreenDark, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(vertical = 8.dp).clickable { vm.restoreHidden() }
            )
        }
        if (!patternsOnly) {
            SectionHeader("$name's usual pattern")
            val rows = insights?.baselines.orEmpty().filter { it.status != BaselineStatus.INSUFFICIENT }
            if (rows.isEmpty()) {
                MioCard { Text("Not enough logs yet to show a usual pattern. Log for about 8 days (at least 5 days before the latest 3).", color = MioColors.Muted) }
            } else {
                MioCard {
                    rows.forEachIndexed { idx, b ->
                        if (idx > 0) Spacer(Modifier.height(12.dp))
                        val dev = b.deviationPct ?: 0.0
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(b.metric.label, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Usual ${fmt(b.baseline ?: 0.0)} ${b.metric.unit}  →  recent ${fmt(b.recent ?: 0.0)} ${b.metric.unit}",
                                    style = MaterialTheme.typography.bodySmall, color = MioColors.Muted
                                )
                            }
                            RuleChip(
                                (if (dev >= 0) "+" else "-") + fmt(abs(dev)) + "%",
                                if (b.status == BaselineStatus.ALERT) MioColors.Warn else MioColors.Mint,
                                if (b.status == BaselineStatus.ALERT) MioColors.WarnDark else MioColors.GreenDark
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            SecondaryButton("See patterns", { nav.navigate(Routes.PATTERNS) })
        }
    }
}
