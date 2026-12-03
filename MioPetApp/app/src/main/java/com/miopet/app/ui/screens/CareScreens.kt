package com.miopet.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.miopet.app.core.Engine
import com.miopet.app.core.Reminder
import com.miopet.app.core.ReminderTime
import com.miopet.app.core.ReminderType
import com.miopet.app.core.Repeat
import com.miopet.app.core.Role
import com.miopet.app.core.dateOf
import com.miopet.app.core.fmt
import com.miopet.app.core.startOfDayMillis
import com.miopet.app.ui.AppViewModel
import com.miopet.app.ui.Banner
import com.miopet.app.ui.Chip
import com.miopet.app.ui.ChipRow
import com.miopet.app.ui.ConfirmDialog
import com.miopet.app.ui.DateField
import com.miopet.app.ui.DropdownField
import com.miopet.app.ui.EmptyState
import com.miopet.app.ui.Field
import com.miopet.app.ui.Label
import com.miopet.app.ui.MioCard
import com.miopet.app.ui.MioColors
import com.miopet.app.ui.NumField
import com.miopet.app.ui.PrimaryButton
import com.miopet.app.ui.Routes
import com.miopet.app.ui.Screen
import com.miopet.app.ui.SecondaryButton
import com.miopet.app.ui.SectionHeader
import com.miopet.app.ui.TimeField
import com.miopet.app.ui.emoji
import com.miopet.app.ui.fmtNum
import com.miopet.app.ui.todayDate
import com.miopet.app.ui.zoneId
import com.miopet.app.util.Qr

// ================================================================ reminders

@Composable
fun RemindersScreen(vm: AppViewModel, nav: NavHostController) {
    val pet by vm.selectedPet.collectAsState()
    val reminders by vm.reminders.collectAsState()
    val doneLogs by vm.doneLogs.collectAsState()
    val role by vm.myRole.collectAsState()
    val canWrite = role?.canWrite == true
    val today = todayDate()

    Screen("Reminders", onBack = { nav.popBackStack() }) {
        val p = pet
        if (p == null) {
            EmptyState("🐾", "No pet selected", "Add a pet to set reminders.", "Add pet") { nav.navigate(Routes.petForm()) }
            return@Screen
        }
        Text("For ${p.name}", color = MioColors.Muted)
        Spacer(Modifier.height(8.dp))
        if (canWrite) {
            PrimaryButton("Add reminder", { nav.navigate(Routes.reminderEdit()) })
        } else {
            Banner("View-only access: you can see reminders but not change them.")
        }
        Spacer(Modifier.height(12.dp))
        if (reminders.isEmpty()) {
            EmptyState("⏰", "No reminders yet", "Add reminders for feeding, medicine, walks, grooming or vet visits.")
        }
        reminders.sortedWith(compareBy({ it.hour }, { it.minute })).forEach { r ->
            val dueToday = with(Engine) { r.occursOn(today, zoneId) }
            val done = doneLogs.firstOrNull { it.reminderId == r.id && it.dayKey == today.toString() }
            MioCard(Modifier.padding(bottom = 10.dp), onClick = { nav.navigate(Routes.reminderEdit(r.id)) }, padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(MioColors.Mint), contentAlignment = Alignment.Center) {
                        Text(r.type.emoji(), fontSize = 20.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${ReminderTime.timeText(r.hour, r.minute)} • ${ReminderTime.repeatText(r)}",
                            style = MaterialTheme.typography.bodySmall, color = MioColors.Muted
                        )
                        if (r.assignedToName.isNotBlank()) Text("Assigned to ${r.assignedToName}", style = MaterialTheme.typography.labelSmall, color = MioColors.Muted)
                        if (!r.enabled) Text("Turned off", style = MaterialTheme.typography.labelSmall, color = MioColors.WarnDark)
                    }
                    if (canWrite) {
                        Switch(
                            checked = r.enabled,
                            onCheckedChange = { vm.saveReminder(p.id, r.copy(enabled = it)) },
                            colors = SwitchDefaults.colors(checkedTrackColor = MioColors.Green)
                        )
                    }
                }
                if (r.enabled && dueToday) {
                    Spacer(Modifier.height(6.dp))
                    if (done != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("✓ Done by ${done.doneByName.ifBlank { "someone" }} today", color = MioColors.GreenDark, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                            if (canWrite) TextButton(onClick = { vm.markDone(p.id, r, false) }) { Text("Undo", color = MioColors.Muted) }
                        }
                    } else if (canWrite) {
                        TextButton(onClick = { vm.markDone(p.id, r, true) }) {
                            Text("Already done", color = MioColors.GreenDark, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

private val WEEKDAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

@Composable
fun ReminderEditScreen(vm: AppViewModel, nav: NavHostController, reminderId: String?) {
    val pet by vm.selectedPet.collectAsState()
    val reminders by vm.reminders.collectAsState()
    val role by vm.myRole.collectAsState()
    val id = reminderId?.takeIf { it.isNotBlank() }
    val editing = id?.let { rid -> reminders.firstOrNull { it.id == rid } }
    val canWrite = role?.canWrite == true

    var loaded by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(ReminderType.FEEDING) }
    var hour by remember { mutableStateOf(8) }
    var minute by remember { mutableStateOf(0) }
    var repeat by remember { mutableStateOf(Repeat.DAILY) }
    var weekdays by remember { mutableStateOf(setOf<Int>()) }
    var onceDate by remember { mutableStateOf(startOfDayMillis(todayDate(), zoneId)) }
    var interval by remember { mutableStateOf("") }
    var assigned by remember { mutableStateOf("Anyone") }
    var enabled by remember { mutableStateOf(true) }
    var triedSave by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(editing?.id) {
        val e = editing
        if (e != null && !loaded) {
            loaded = true
            title = e.title; type = e.type; hour = e.hour; minute = e.minute; repeat = e.repeat
            weekdays = e.weekdays; e.onceDate?.let { onceDate = it }
            interval = e.doseIntervalHours?.toString() ?: ""
            assigned = e.assignedToName.ifBlank { "Anyone" }
            enabled = e.enabled
        }
    }

    val intervalV = interval.toIntOrNull()
    val titleErr = if (title.isBlank()) "Enter a name for the reminder" else null
    val weekErr = if (repeat == Repeat.WEEKLY && weekdays.isEmpty()) "Choose at least one day" else null
    val intervalErr = if (interval.isNotBlank() && (intervalV == null || intervalV < 1 || intervalV > 48)) "Enter 1 to 48 hours" else null
    val dateErr = if (repeat == Repeat.ONCE && dateOf(onceDate, zoneId).isBefore(todayDate())) "Choose today or a later date" else null

    val formReady = pet != null && !(id != null && editing == null) && canWrite
    Screen(
        if (id == null) "Add Reminder" else "Edit Reminder", onBack = { nav.popBackStack() },
        bottomBar = if (formReady) ({
            PrimaryButton("Save", {
                triedSave = true
                val ok = title.isNotBlank() && !(repeat == Repeat.WEEKLY && weekdays.isEmpty()) &&
                    (interval.isBlank() || (intervalV != null && intervalV in 1..48)) &&
                    !(repeat == Repeat.ONCE && dateOf(onceDate, zoneId).isBefore(todayDate()))
                val p = pet
                if (ok && p != null) {
                    val r = (editing ?: Reminder()).copy(
                        petId = p.id, title = title.trim(), type = type, hour = hour, minute = minute, repeat = repeat,
                        weekdays = if (repeat == Repeat.WEEKLY) weekdays else emptySet(),
                        onceDate = if (repeat == Repeat.ONCE) onceDate else null,
                        doseIntervalHours = if (type == ReminderType.MEDICATION) intervalV else null,
                        assignedToName = if (assigned == "Anyone") "" else assigned,
                        enabled = enabled
                    )
                    vm.saveReminder(p.id, r)
                    nav.popBackStack()
                }
            })
        }) else null
    ) {
        val p = pet
        if (p == null) {
            EmptyState("🐾", "No pet selected", "Select a pet first.")
            return@Screen
        }
        if (id != null && editing == null) {
            EmptyState("🔍", "Reminder not found", "It may have been deleted.")
            return@Screen
        }
        if (!canWrite) {
            Banner("View-only access: you cannot change reminders.")
            Spacer(Modifier.height(8.dp))
        }
        Text("For ${p.name}", color = MioColors.Muted)
        Label("Type")
        ChipRow(ReminderType.entries.map { it.label }, type.label, { s -> ReminderType.entries.firstOrNull { it.label == s }?.let { type = it } })
        Spacer(Modifier.height(8.dp))
        Field(
            title, { title = it },
            if (type == ReminderType.MEDICATION) "Medicine name" else "Reminder name",
            placeholder = when (type) {
                ReminderType.FEEDING -> "e.g. Morning meal"
                ReminderType.MEDICATION -> "e.g. Joint tablet"
                ReminderType.WALK -> "e.g. Evening walk"
                ReminderType.GROOMING -> "e.g. Brush coat"
                ReminderType.VET -> "e.g. Vaccination"
            },
            error = titleErr.takeIf { triedSave }
        )
        Spacer(Modifier.height(8.dp))
        TimeField(hour, minute, { h, m -> hour = h; minute = m })

        Label("Repeat")
        ChipRow(Repeat.entries.map { it.label }, repeat.label, { s -> Repeat.entries.firstOrNull { it.label == s }?.let { repeat = it } })
        if (repeat == Repeat.WEEKLY) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                WEEKDAYS.forEachIndexed { i, d ->
                    val n = i + 1
                    Chip(d, n in weekdays) { weekdays = if (n in weekdays) weekdays - n else weekdays + n }
                }
            }
            weekErr?.takeIf { triedSave }?.let { Text(it, color = MioColors.PinkDark, style = MaterialTheme.typography.bodySmall) }
        }
        if (repeat == Repeat.ONCE) {
            Spacer(Modifier.height(8.dp))
            DateField(onceDate, { onceDate = it }, "Date")
            dateErr?.takeIf { triedSave }?.let { Text(it, color = MioColors.PinkDark, style = MaterialTheme.typography.bodySmall) }
        }
        if (type == ReminderType.MEDICATION) {
            Spacer(Modifier.height(8.dp))
            NumField(interval, { interval = it.filter { c -> c.isDigit() } }, "Hours between doses (optional)", suffix = "h", error = intervalErr.takeIf { triedSave })
            Text("Used to warn if the same medicine is logged twice too soon.", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
        }

        Label("Who looks after this?")
        val names = listOf("Anyone") + p.memberNames.values.distinct().sorted()
        DropdownField("", names, if (assigned in names) assigned else "Anyone", { assigned = it })

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Reminder is on", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Switch(checked = enabled, onCheckedChange = { enabled = it }, colors = SwitchDefaults.colors(checkedTrackColor = MioColors.Green))
        }

        if (canWrite) {
            if (editing != null) {
                Spacer(Modifier.height(12.dp))
                SecondaryButton("Delete reminder", { confirmDelete = true }, danger = true)
            }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            "Delete this reminder?", "It will stop notifying everyone in the Care Circle.", "Delete", danger = true,
            onConfirm = {
                confirmDelete = false
                val p = pet
                if (p != null && editing != null) vm.deleteReminder(p.id, editing)
                nav.popBackStack()
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

// ================================================================ care circle

@Composable
fun CareCircleScreen(vm: AppViewModel, nav: NavHostController) {
    val pet by vm.selectedPet.collectAsState()
    val user by vm.user.collectAsState()
    val role by vm.myRole.collectAsState()
    var email by remember { mutableStateOf("") }
    var inviteRole by remember { mutableStateOf(Role.EDITOR) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var removeUid by remember { mutableStateOf<String?>(null) }
    val isOwner = role == Role.OWNER

    Screen("Care Circle", onBack = { nav.popBackStack() }) {
        val p = pet
        if (p == null) {
            EmptyState("🐾", "No pet selected", "Add a pet first.", "Add pet") { nav.navigate(Routes.petForm()) }
            return@Screen
        }
        Text("Family and friends who look after ${p.name}.", color = MioColors.Muted)
        Spacer(Modifier.height(10.dp))
        Banner("Editors can log records and mark reminders done. Viewers can only look. Only the owner can change the circle.", MioColors.Mint, MioColors.GreenDark)
        SectionHeader("Members")
        p.members.entries.sortedBy { if (it.value == Role.OWNER) 0 else 1 }.forEach { (uid, r) ->
            val isMe = uid == user?.uid
            MioCard(Modifier.padding(bottom = 8.dp), padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).clip(CircleShape).background(MioColors.MintCard), contentAlignment = Alignment.Center) {
                        Text((p.memberNames[uid] ?: "?").take(1).uppercase(), fontWeight = FontWeight.Bold, color = MioColors.GreenDark)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text((p.memberNames[uid] ?: "Member") + if (isMe) " (you)" else "", style = MaterialTheme.typography.titleSmall)
                        Text(r.label, style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
                    }
                    if (isOwner && r != Role.OWNER) {
                        DropdownField("", listOf(Role.EDITOR.label, Role.VIEWER.label), r.label, { s -> vm.changeRole(p.id, uid, Role.from(s)) })
                        TextButton(onClick = { removeUid = uid }) { Text("Remove", color = MioColors.PinkDark) }
                    }
                }
            }
        }
        if (isOwner) {
            SectionHeader("Invite someone")
            MioCard {
                Text("They need a MioPet account first. Enter the email they registered with.", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
                Spacer(Modifier.height(8.dp))
                Field(email, { email = it; error = null }, "Their email", keyboard = KeyboardType.Email, error = error)
                Label("Role")
                ChipRow(listOf(Role.EDITOR.label, Role.VIEWER.label), inviteRole.label, { s -> inviteRole = Role.from(s) })
                Spacer(Modifier.height(12.dp))
                PrimaryButton(if (busy) "Adding..." else "Add to Care Circle", {
                    if (!busy) {
                        busy = true
                        vm.addMember(p.id, email, inviteRole) { err ->
                            busy = false
                            if (err == null) {
                                email = ""
                                vm.messages.tryEmit("Added to the Care Circle")
                            } else error = err
                        }
                    }
                })
            }
        } else {
            Spacer(Modifier.height(8.dp))
            Text("Ask ${p.memberNames[p.ownerId] ?: "the owner"} if you need a different role.", color = MioColors.Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
    removeUid?.let { uid ->
        val p = pet
        ConfirmDialog(
            "Remove ${p?.memberNames?.get(uid) ?: "this member"}?", "They will no longer see this pet's records.", "Remove", danger = true,
            onConfirm = { removeUid = null; if (p != null) vm.removeMember(p.id, uid) },
            onDismiss = { removeUid = null }
        )
    }
}

// ================================================================ emergency card

@Composable
fun EmergencyCardScreen(vm: AppViewModel, nav: NavHostController) {
    val ctx = LocalContext.current
    val pet by vm.selectedPet.collectAsState()
    Screen("Emergency Card", onBack = { nav.popBackStack() }) {
        val p = pet
        if (p == null) {
            EmptyState("🐾", "No pet selected", "Add a pet first.", "Add pet") { nav.navigate(Routes.petForm()) }
            return@Screen
        }
        val lines = listOfNotNull(
            "MioPet Emergency Card",
            "Pet: ${p.name} (${p.species.label}${if (p.breed.isNotBlank()) ", ${p.breed}" else ""})",
            p.birthYear?.let { "Born: $it" },
            p.weightKg?.let { "Weight: ${fmt(it)} kg" },
            p.allergies.takeIf { it.isNotBlank() }?.let { "Allergies/conditions: $it" },
            p.ownerPhone.takeIf { it.isNotBlank() }?.let { "Owner phone: $it" },
            p.vetName.takeIf { it.isNotBlank() }?.let { "Vet: $it" },
            p.vetPhone.takeIf { it.isNotBlank() }?.let { "Vet phone: $it" }
        )
        val qrText = lines.joinToString("\n")
        val bmp = remember(qrText) { Qr.bitmap(qrText, 600).asImageBitmap() }

        MioCard(color = MioColors.Pink) {
            Text("Emergency Card", style = MaterialTheme.typography.titleLarge, color = MioColors.PinkDark)
            Spacer(Modifier.height(4.dp))
            Text("Show this to a vet, neighbour or pet-sitter. Scanning the code shows the same details as text.", style = MaterialTheme.typography.bodySmall, color = MioColors.Ink)
        }
        Spacer(Modifier.height(12.dp))
        MioCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                com.miopet.app.ui.PetAvatar(p, 64.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(p.name, style = MaterialTheme.typography.headlineMedium)
                    Text(listOf(p.species.label, p.breed).filter { it.isNotBlank() }.joinToString(", "), color = MioColors.Muted)
                }
            }
            Spacer(Modifier.height(12.dp))
            InfoLine("Allergies / conditions", p.allergies.ifBlank { "None added" })
            InfoLine("Owner phone", p.ownerPhone.ifBlank { "Not added" })
            InfoLine("Vet / clinic", p.vetName.ifBlank { "Not added" })
            InfoLine("Vet phone", p.vetPhone.ifBlank { "Not added" })
            p.weightKg?.let { InfoLine("Weight", "${fmt(it)} kg") }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Image(bitmap = bmp, contentDescription = "QR code with emergency details", modifier = Modifier.size(220.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        if (p.vetPhone.isNotBlank()) {
            PrimaryButton("Call vet", {
                try {
                    ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + p.vetPhone.filter { it.isDigit() || it == '+' })))
                } catch (e: Exception) {
                    vm.messages.tryEmit("No phone app found")
                }
            })
            Spacer(Modifier.height(10.dp))
        }
        PrimaryButton("\uD83C\uDFE5 Find nearest vet", { nav.navigate(Routes.nearby(true)) })
        Spacer(Modifier.height(10.dp))
        SecondaryButton("Share as text", {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, qrText)
            }
            ctx.startActivity(Intent.createChooser(send, "Share emergency card").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })
        if (vm.myRole.collectAsState().value == Role.OWNER) {
            Spacer(Modifier.height(10.dp))
            SecondaryButton("Edit details", { nav.navigate(Routes.petForm(p.id)) })
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "In an emergency contact a vet or local emergency animal clinic immediately. MioPet does not give medical advice.",
            style = MaterialTheme.typography.bodySmall, color = MioColors.Muted
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Column(Modifier.padding(vertical = 5.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MioColors.Muted)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
