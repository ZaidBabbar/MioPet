package com.miopet.app.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.miopet.app.core.Entry
import com.miopet.app.core.SafetyData
import com.miopet.app.core.Thresholds
import com.miopet.app.core.fmt
import com.miopet.app.ui.AppViewModel
import com.miopet.app.ui.Banner
import com.miopet.app.ui.ConfirmDialog
import com.miopet.app.ui.Field
import com.miopet.app.ui.MioCard
import com.miopet.app.ui.MioColors
import com.miopet.app.ui.PrimaryButton
import com.miopet.app.ui.Routes
import com.miopet.app.ui.Screen
import com.miopet.app.ui.SecondaryButton
import com.miopet.app.ui.SectionHeader
import com.miopet.app.ui.entryTitle
import com.miopet.app.ui.entryValue
import com.miopet.app.ui.zoneId
import java.io.File
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

// ================================================================ profile (menu tab)

@Composable
fun ProfileScreen(vm: AppViewModel, nav: NavHostController) {
    val name by vm.userName.collectAsState()
    val user by vm.user.collectAsState()
    var confirmLogout by remember { mutableStateOf(false) }

    Screen("Profile", onBack = null) {
        MioCard(color = MioColors.MintCard) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(60.dp).clip(CircleShape).background(MioColors.Green), contentAlignment = Alignment.Center) {
                    Text(name.take(1).uppercase().ifBlank { "?" }, color = androidx.compose.ui.graphics.Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(name.ifBlank { "Friend" }, style = MaterialTheme.typography.titleLarge)
                    Text(user?.email ?: "", style = MaterialTheme.typography.bodySmall, color = MioColors.GreenDark)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        MenuRow("🐾", "My Pets", "Add, edit or delete pets") { nav.navigate(Routes.PETS) }
        MenuRow("📊", "Reports", "Charts and Vet Visit Prep PDF") { nav.navigate(Routes.REPORTS) }
        MenuRow("⏰", "Reminders", "Feeding, medicine, walks, vet") { nav.navigate(Routes.REMINDERS) }
        MenuRow("👪", "Care Circle", "Share care with family") { nav.navigate(Routes.CIRCLE) }
        MenuRow("🎙️", "Voice Notes", "Record and send voice messages") { nav.navigate(Routes.VOICE_NOTES) }
        MenuRow("🥣", "Food Stock", "How many days of food are left") { nav.navigate(Routes.FOOD) }
        MenuRow("🥗", "Food Guide", "Healthy & unsafe foods, how much to feed") { nav.navigate(Routes.FOOD_GUIDE) }
        MenuRow("📍", "Nearby vets & pet shops", "Clinics and pet food near you") { nav.navigate(Routes.nearby()) }
        MenuRow("🆘", "Emergency Card", "Vet details and QR code") { nav.navigate(Routes.EMERGENCY) }
        MenuRow("💡", "Insights", "Alerts and patterns") { nav.navigate(Routes.INSIGHTS) }
        MenuRow("✉️", "Contact Us", "Message the team, common questions") { nav.navigate(Routes.CONTACT) }
        MenuRow("⚙️", "Settings", "Name, notifications, demo data, export") { nav.navigate(Routes.SETTINGS) }
        MenuRow("📖", "How MioPet decides", "Every rule explained") { nav.navigate(Routes.RULES) }
        Spacer(Modifier.height(8.dp))
        SecondaryButton("Log out", { confirmLogout = true })
    }
    if (confirmLogout) {
        ConfirmDialog(
            "Log out?", "Your data stays safe in your account.", "Log out",
            onConfirm = { confirmLogout = false; vm.signOut() },
            onDismiss = { confirmLogout = false }
        )
    }
}

@Composable
private fun MenuRow(emoji: String, title: String, subtitle: String, onClick: () -> Unit) {
    MioCard(Modifier.padding(bottom = 8.dp), onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(MioColors.Mint), contentAlignment = Alignment.Center) { Text(emoji, fontSize = 20.sp) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
            }
            Text("›", style = MaterialTheme.typography.titleLarge, color = MioColors.Muted)
        }
    }
}

// ================================================================ settings

@Composable
fun SettingsScreen(vm: AppViewModel, nav: NavHostController) {
    val ctx = LocalContext.current
    val name by vm.userName.collectAsState()
    val user by vm.user.collectAsState()
    val pet by vm.selectedPet.collectAsState()
    val pets by vm.pets.collectAsState()
    val entries by vm.entries.collectAsState()
    var nameField by remember { mutableStateOf("") }
    var nameLoaded by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(name) {
        if (!nameLoaded && name.isNotBlank()) {
            nameField = name
            nameLoaded = true
        }
    }
    val hasDemo = pets.orEmpty().any { it.isDemo }

    Screen("Settings", onBack = { nav.popBackStack() }) {
        SectionHeader("Account")
        MioCard {
            Field(nameField, { nameField = it }, "Your name")
            Text(user?.email ?: "", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
            PrimaryButton("Save name", {
                if (nameField.isBlank()) vm.messages.tryEmit("Name cannot be empty") else vm.updateName(nameField.trim())
            })
        }

        SectionHeader("Notifications")
        MioCard {
            Text("Reminders and low-food alerts are sent as notifications on this phone. If you do not receive them, check that notifications are allowed for MioPet.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(10.dp))
            SecondaryButton("Open notification settings", {
                try {
                    ctx.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                } catch (e: Exception) {
                    vm.messages.tryEmit("Could not open settings")
                }
            })
        }

        SectionHeader("Demo data")
        MioCard {
            Text("Add a demo dog (Milo) and cat (Luna) with 30 days of sample logs to try insights, reports and reminders. Demo pets are labelled and can be removed any time.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(10.dp))
            PrimaryButton("Load demo data", { confirm = "loadDemo" })
            Spacer(Modifier.height(10.dp))
            SecondaryButton("Load 60-day test pets (6 pets)", { confirm = "loadTest" })
            if (hasDemo) {
                Spacer(Modifier.height(10.dp))
                SecondaryButton("Remove demo data", { confirm = "removeDemo" }, danger = true)
            }
        }

        SectionHeader("Your data")
        MioCard {
            Text(
                if (pet == null) "Add a pet to export its records." else "Export all ${entries.size} records of ${pet?.name} as a CSV file you can open in Excel or Google Sheets.",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(10.dp))
            SecondaryButton("Export records (CSV)", {
                val p = pet
                if (p == null) vm.messages.tryEmit("No pet selected")
                else try {
                    shareCsv(ctx, p.name, entries)
                } catch (e: Exception) {
                    vm.messages.tryEmit("Could not export: ${e.message}")
                }
            })
        }

        SectionHeader("About")
        MioCard(onClick = { nav.navigate(Routes.RULES) }) {
            Text("How MioPet decides", style = MaterialTheme.typography.titleSmall)
            Text("See every rule, threshold and safety source.", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
        }
        Spacer(Modifier.height(8.dp))
        Text("MioPet 1.0. Final-year project. Not a medical device.", style = MaterialTheme.typography.labelMedium, color = MioColors.Muted)

        SectionHeader("Danger zone")
        SecondaryButton("Delete my account", { confirm = "deleteAccount" }, danger = true)
        Text("Deletes your login and the pets you own. This cannot be undone.", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted, modifier = Modifier.padding(top = 6.dp))
    }

    when (confirm) {
        "loadDemo" -> ConfirmDialog(
            "Load demo data?", "This adds two demo pets with sample records to your account.", "Load",
            onConfirm = { confirm = null; vm.loadDemo() }, onDismiss = { confirm = null }
        )
        "loadTest" -> ConfirmDialog(
            "Load test pets?",
            "This adds 6 pets with 60 days of SYNTHETIC records each (about 2,500 records in total) so you can see every alert on your phone. The pets are labelled \"Test:\" and are not real animals. Use Remove demo data to delete them.",
            "Load",
            onConfirm = { confirm = null; vm.loadTestSet() }, onDismiss = { confirm = null }
        )
        "removeDemo" -> ConfirmDialog(
            "Remove demo data?", "The demo pets and their records will be deleted. Your own pets are not touched.", "Remove", danger = true,
            onConfirm = { confirm = null; vm.removeDemo() }, onDismiss = { confirm = null }
        )
        "deleteAccount" -> ConfirmDialog(
            "Delete your account?", "Your login, your pets and all their records, reminders and food stock will be permanently deleted.", "Delete forever", danger = true,
            onConfirm = {
                confirm = null
                vm.deleteAccount { err -> if (err != null) vm.messages.tryEmit(err) }
            },
            onDismiss = { confirm = null }
        )
    }
}

private fun csvCell(s: String): String = "\"" + s.replace("\"", "\"\"") + "\""

private fun shareCsv(ctx: Context, petName: String, entries: List<Entry>) {
    val dir = File(ctx.cacheDir, "reports").apply { mkdirs() }
    val file = File(dir, "MioPet_${petName.replace(Regex("[^A-Za-z0-9]"), "_")}_records.csv")
    val dateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
    val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    val sb = StringBuilder("Date,Time,Type,Title,Details,Context,Logged by\n")
    entries.sortedBy { it.timestamp }.forEach { e ->
        val z = Instant.ofEpochMilli(e.timestamp).atZone(zoneId)
        sb.append(
            listOf(
                dateFmt.format(z), timeFmt.format(z), e.type.label, entryTitle(e), entryValue(e),
                e.contextTag ?: "", e.loggedByName
            ).joinToString(",") { csvCell(it) }
        ).append('\n')
    }
    file.writeText(sb.toString(), Charsets.UTF_8)
    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "MioPet records for $petName")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(send, "Export records").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

// ================================================================ how MioPet decides

@Composable
fun RulesScreen(vm: AppViewModel, nav: NavHostController) {
    Screen("How MioPet decides", onBack = { nav.popBackStack() }) {
        Banner(
            "MioPet is not a diagnosis tool. It only compares what you logged recently with your own pet's earlier logs, and every alert shows its numbers.",
            MioColors.Mint, MioColors.GreenDark
        )
        SectionHeader("Usual pattern (baseline)")
        MioCard {
            Text(
                "For each measure (activity, appetite, energy, water, food) MioPet takes the middle value (median) of the previous " +
                    "${Thresholds.BASELINE_WINDOW} logged days. It needs at least ${Thresholds.MIN_BASELINE_VALUES} logged days spread over " +
                    "${Thresholds.MIN_SPAN_DAYS} days before it compares anything. The latest ${Thresholds.RECENT_COUNT} days are compared with that usual value.",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Confidence: Low with 5 to 9 logged days, Medium with 10 to 19, High with 20 or more in the last ${Thresholds.LOOKBACK_DAYS} days.",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        SectionHeader("Rules")
        RuleCard("L-01", "Still learning", "Shown while there is not enough data for a fair comparison. No alerts are raised during learning.")
        RuleCard(
            "B-01", "Change from usual",
            "Alert if the latest ${Thresholds.RECENT_COUNT} days differ from the usual value by ${fmt(Thresholds.DEVIATION_PCT)}% or more, " +
                "in the same direction on at least ${Thresholds.SAME_DIRECTION_DAYS} of those days."
        )
        RuleCard("R-01", "Low activity and appetite together", "Alert if activity and appetite are both clearly lower than usual (30% or more below, or an appetite score of 2 or below) for ${Thresholds.RECENT_COUNT} days in a row.")
        RuleCard("R-02", "Scratching", "Alert if scratching is logged ${Thresholds.SCRATCH_COUNT} or more times in ${Thresholds.SCRATCH_DAYS} days.")
        RuleCard("R-03", "Missed medication", "Alert if a medication reminder is more than ${Thresholds.MED_GRACE_HOURS} hours late, nobody has ticked \"Already done\" and no medication entry has been logged.")
        RuleCard(
            "P-01", "Patterns with context",
            "If a behaviour was logged within 24 hours after the same context tag on at least ${Thresholds.PATTERN_MIN_OCCASIONS} occasions and at least " +
                "${(Thresholds.PATTERN_MIN_RATE * 100).toInt()}% of the time, MioPet points it out. This is a pattern, not a cause."
        )
        RuleCard(
            "D-01", "Possible double entry",
            "A warning (never a block) if a similar record was already logged recently, by you or someone in the Care Circle: feeding within ${Thresholds.DUP_FEEDING_HOURS} hours, " +
                "medication within its dose interval (or ${Thresholds.DUP_MED_DEFAULT_HOURS} hours), anything else within ${Thresholds.DUP_OTHER_HOURS} hour."
        )
        RuleCard(
            "F-01", "Food running low",
            "Days left = remaining food divided by daily use. Reminders at ${fmt(Thresholds.FOOD_LOW_DAYS)} and ${fmt(Thresholds.FOOD_CRITICAL_DAYS)} days left. Estimate only."
        )
        RuleCard("S-01", "Safety lookup", "The assistant checks a short reviewed list of risky foods and items. Each answer shows its source and review date.")
        RuleCard("K-01", "Urgent words", "If a message contains words such as seizure, collapse, poisoning or not breathing, the assistant tells you to contact a vet or emergency clinic straight away.")

        SectionHeader("Alert behaviour")
        MioCard {
            Text(
                "After you dismiss an alert it stays hidden for ${Thresholds.COOLDOWN_HOURS} hours. You can also snooze it for 24 hours or 7 days, and tell MioPet if it was helpful.",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        SectionHeader("Safety list sources")
        SafetyData.items.forEach { i ->
            MioCard(Modifier.padding(bottom = 6.dp), padding = 12.dp) {
                Text(i.name, style = MaterialTheme.typography.titleSmall)
                Text("${i.species}. Source: ${i.source}. Reviewed ${i.reviewedOn}.", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("MioPet does not diagnose illness, recommend medicine or give doses. Always ask a vet.", style = MaterialTheme.typography.labelMedium, color = MioColors.Muted)
    }
}

@Composable
private fun RuleCard(id: String, title: String, text: String) {
    MioCard(Modifier.padding(bottom = 8.dp), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                id, color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).background(MioColors.Green).padding(horizontal = 8.dp, vertical = 3.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(title, style = MaterialTheme.typography.titleSmall)
        }
        Spacer(Modifier.height(6.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
