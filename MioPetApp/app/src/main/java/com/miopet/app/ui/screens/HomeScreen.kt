package com.miopet.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.miopet.app.core.Engine
import com.miopet.app.core.EntryType
import com.miopet.app.core.F
import com.miopet.app.core.InsightKind
import com.miopet.app.core.ReminderTime
import com.miopet.app.core.fmt
import com.miopet.app.ui.AppViewModel
import com.miopet.app.ui.EmptyState
import com.miopet.app.ui.MioCard
import com.miopet.app.ui.MioColors
import com.miopet.app.ui.PetAvatar
import com.miopet.app.ui.Routes
import com.miopet.app.ui.SectionHeader
import com.miopet.app.ui.Tile
import com.miopet.app.ui.emoji
import com.miopet.app.ui.greeting
import com.miopet.app.ui.quotes
import com.miopet.app.ui.todayDate
import com.miopet.app.ui.zoneId
import java.time.LocalDateTime

@Composable
fun HomeScreen(vm: AppViewModel, nav: NavHostController) {
    val pets by vm.pets.collectAsState()
    val pet by vm.selectedPet.collectAsState()
    val entries by vm.entries.collectAsState()
    val reminders by vm.reminders.collectAsState()
    val doneLogs by vm.doneLogs.collectAsState()
    val food by vm.food.collectAsState()
    val insights by vm.insights.collectAsState()
    val alerts by vm.visibleAlerts.collectAsState()
    val role by vm.myRole.collectAsState()
    val userName by vm.userName.collectAsState()
    val now = LocalDateTime.now(zoneId)
    val today = todayDate()

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        // top bar
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            PawIcon(Modifier.size(30.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("MioPet", style = MaterialTheme.typography.titleLarge, color = MioColors.GreenDark)
                Text("Smart pet care assistant", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
            }
            Box {
                IconButton(onClick = { nav.navigate(Routes.INSIGHTS) }) {
                    Icon(Icons.Filled.Notifications, contentDescription = "Alerts")
                }
                val count = alerts.count { it.kind != InsightKind.LEARNING }
                if (count > 0) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp).size(18.dp).clip(CircleShape).background(MioColors.PinkDark),
                        contentAlignment = Alignment.Center
                    ) { Text(count.toString(), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }

        if (pets == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = MioColors.Green) }
            return@Column
        }
        if (pet == null) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                Text("${greeting(now.hour)}, $userName 👋", style = MaterialTheme.typography.headlineMedium)
                EmptyState(
                    "🐾", "Add your first pet",
                    "Add your dog or cat to start logging meals, walks and health. You can also load demo data from Settings to explore the app.",
                    "Add pet"
                ) { nav.navigate(Routes.petForm()) }
            }
            return@Column
        }
        val p = pet!!
        val canWrite = role?.canWrite == true

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(8.dp))
            Text("${greeting(now.hour)},", style = MaterialTheme.typography.headlineMedium)
            Text("$userName 👋", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(10.dp))

            // pet switcher
            val list = pets.orEmpty()
            if (list.size > 1) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    list.forEach { x ->
                        val sel = x.id == p.id
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { vm.selectPet(x.id) }) {
                            PetAvatar(x, 52.dp, modifier = Modifier.border(if (sel) 3.dp else 0.dp, if (sel) MioColors.Green else Color.Transparent, CircleShape))
                            Text(x.name, style = MaterialTheme.typography.labelMedium, color = if (sel) MioColors.GreenDark else MioColors.Muted)
                        }
                    }
                }
            }

            // quote card
            MioCard(color = MioColors.MintCard, onClick = { nav.navigate(Routes.pet(p.id)) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(quotes[today.dayOfYear % quotes.size], style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text("${p.name} • ${p.species.label}", color = MioColors.GreenDark, style = MaterialTheme.typography.labelLarge)
                    }
                    PetAvatar(p, 84.dp)
                }
            }

            // today's overview
            SectionHeader("Today's Overview", "See all") { nav.navigate(Routes.pet(p.id)) }
            val todayEntries = entries.filter { it.date(zoneId) == today }
            val steps = todayEntries.filter { it.type == EntryType.ACTIVITY }.sumOf { it.num(F.STEPS) ?: 0.0 }
            val minutes = todayEntries.filter { it.type == EntryType.ACTIVITY }.sumOf { it.num(F.MINUTES) ?: 0.0 }
            val meals = todayEntries.count { it.type == EntryType.FEEDING }
            val planned = food?.mealsPerDay?.takeIf { it > 0 }
            val water = todayEntries.filter { it.type == EntryType.WATER }.sumOf { it.num(F.ML) ?: 0.0 }
            val cond = insights?.conditionLabel ?: "Learning"
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Tile("Activity", if (steps > 0) fmt(steps) else fmt(minutes), if (steps > 0) "steps" else "minutes", EntryType.ACTIVITY.emoji(), MioColors.MintCard, Modifier.weight(1f)) {
                    nav.navigate(Routes.record(EntryType.ACTIVITY))
                }
                Tile("Feeding", if (planned != null) "$meals / $planned" else "$meals", "meals", EntryType.FEEDING.emoji(), MioColors.Yellow, Modifier.weight(1f)) {
                    nav.navigate(Routes.record(EntryType.FEEDING))
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Tile("Water", fmt(water), "ml", EntryType.WATER.emoji(), MioColors.Blue, Modifier.weight(1f)) {
                    nav.navigate(Routes.record(EntryType.WATER))
                }
                Tile("Health", cond, "Condition", EntryType.HEALTH.emoji(), MioColors.Pink, Modifier.weight(1f)) {
                    nav.navigate(Routes.INSIGHTS)
                }
            }

            // reminders
            SectionHeader("Upcoming Reminders", "Add") { nav.navigate(Routes.reminderEdit()) }
            val todays = reminders.filter { r -> r.enabled && with(Engine) { r.occursOn(today, zoneId) } }
                .sortedWith(compareBy({ it.hour }, { it.minute }))
            if (todays.isEmpty()) {
                MioCard { Text("No reminders for today. Tap Add to create one.", color = MioColors.Muted) }
            } else {
                todays.take(4).forEach { r ->
                    val done = doneLogs.firstOrNull { it.reminderId == r.id && it.dayKey == today.toString() }
                    MioCard(Modifier.padding(bottom = 8.dp), onClick = { nav.navigate(Routes.reminderEdit(r.id)) }, padding = 12.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).clip(CircleShape).background(MioColors.Mint), contentAlignment = Alignment.Center) { Text(r.type.emoji(), fontSize = 18.sp) }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(r.title, style = MaterialTheme.typography.titleSmall)
                                Text("Today, ${ReminderTime.timeText(r.hour, r.minute)}", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
                            }
                            if (done != null) {
                                Text("✓ ${done.doneByName.ifBlank { "Done" }}", color = MioColors.GreenDark, style = MaterialTheme.typography.labelMedium)
                            } else if (canWrite) {
                                TextButton(onClick = { vm.markDone(p.id, r, true) }) { Text("Already done", color = MioColors.GreenDark, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }
            }

            // smart insight
            SectionHeader("Smart Insight", "View all") { nav.navigate(Routes.INSIGHTS) }
            val shown = alerts.take(3)
            if (shown.isEmpty()) {
                MioCard(color = MioColors.MintCard, onClick = { nav.navigate(Routes.INSIGHTS) }) {
                    Text("Great job! ${p.name}'s routine looks consistent with their usual pattern.", style = MaterialTheme.typography.titleSmall)
                    Text("View details", color = MioColors.GreenDark, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                }
            } else {
                shown.forEach { CompactInsight(it) { nav.navigate(Routes.INSIGHTS) }; Spacer(Modifier.height(8.dp)) }
            }

            // food stock
            val st = Engine.foodStatus(food, entries, System.currentTimeMillis(), zoneId)
            Spacer(Modifier.height(4.dp))
            MioCard(color = MioColors.Yellow, onClick = { nav.navigate(Routes.FOOD) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🥣", fontSize = 26.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Food Stock", style = MaterialTheme.typography.titleSmall)
                        Text(
                            st.daysLeft?.let { "About ${fmt(it)} days left" } ?: "Set up your food bag to get run-out reminders",
                            style = MaterialTheme.typography.bodySmall, color = MioColors.Muted
                        )
                    }
                }
            }

            // assistant
            Spacer(Modifier.height(12.dp))
            MioCard(onClick = { nav.navigate(Routes.ASSISTANT) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🤖", fontSize = 28.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("MioPet Assistant", style = MaterialTheme.typography.titleSmall)
                        Text("Ask about the app, risky foods, or ${p.name}'s records", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
                    }
                }
            }

            // nearby vets & pet food shops
            Spacer(Modifier.height(12.dp))
            MioCard(color = Color.White, onClick = { nav.navigate(Routes.nearby(true)) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("📍", fontSize = 26.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Vets & Pet Food Nearby", style = MaterialTheme.typography.titleSmall)
                        Text("Find clinics and pet shops near you", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("🏥 Vet Clinics", color = Color.White, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(MioColors.Green).clickable { nav.navigate(Routes.nearby(true)) }.padding(horizontal = 12.dp, vertical = 7.dp))
                    Text("🛒 Pet Food & Shops", color = MioColors.GreenDark, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(MioColors.Mint).clickable { nav.navigate(Routes.nearby(false)) }.padding(horizontal = 12.dp, vertical = 7.dp))
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
