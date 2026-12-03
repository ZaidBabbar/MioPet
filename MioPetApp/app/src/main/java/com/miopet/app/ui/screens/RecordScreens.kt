package com.miopet.app.ui.screens

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.miopet.app.core.Entry
import com.miopet.app.core.EntryType
import com.miopet.app.core.F
import com.miopet.app.core.Options
import com.miopet.app.core.VoiceDraft
import com.miopet.app.core.VoiceParser
import com.miopet.app.core.fmt
import com.miopet.app.ui.AppViewModel
import com.miopet.app.ui.Banner
import com.miopet.app.ui.ChipRow
import com.miopet.app.ui.ConfirmDialog
import com.miopet.app.ui.DateField
import com.miopet.app.ui.EmojiBadge
import com.miopet.app.ui.EmptyState
import com.miopet.app.ui.Field
import com.miopet.app.ui.Label
import com.miopet.app.ui.MioCard
import com.miopet.app.ui.MioColors
import com.miopet.app.ui.NumField
import com.miopet.app.ui.PrimaryButton
import com.miopet.app.ui.Routes
import com.miopet.app.ui.Screen
import com.miopet.app.ui.ScoreRow
import com.miopet.app.ui.SecondaryButton
import com.miopet.app.ui.SectionHeader
import com.miopet.app.ui.TimeField
import com.miopet.app.ui.dateTimeShort
import com.miopet.app.ui.emoji
import com.miopet.app.ui.entryTitle
import com.miopet.app.ui.entryValue
import com.miopet.app.ui.fmtNum
import com.miopet.app.ui.tint
import com.miopet.app.ui.todayDate
import com.miopet.app.ui.zoneId
import java.time.Instant
import java.time.LocalDate

// ---------------------------------------------------------------- shared row

/** One record in a list. Used on the Add Record screen and in the pet profile tabs. */
@Composable
fun EntryRow(e: Entry, onClick: () -> Unit) {
    MioCard(Modifier.padding(bottom = 8.dp), onClick = onClick, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EmojiBadge(e.type.emoji(), e.type.tint(), 42.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(entryTitle(e), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                val v = entryValue(e)
                if (v.isNotBlank()) Text(v, style = MaterialTheme.typography.bodySmall, color = MioColors.Ink, maxLines = 2)
                val by = if (e.loggedByName.isBlank()) "" else " by ${e.loggedByName}"
                Text(dateTimeShort(e.timestamp) + by, style = MaterialTheme.typography.bodySmall, color = MioColors.Muted, maxLines = 1)
                e.contextTag?.let { Text("Context: $it", style = MaterialTheme.typography.labelSmall, color = MioColors.Muted) }
            }
        }
    }
}

// ---------------------------------------------------------------- add record hub

@Composable
fun AddRecordScreen(vm: AppViewModel, nav: NavHostController) {
    val ctx = LocalContext.current
    val pet by vm.selectedPet.collectAsState()
    val entries by vm.entries.collectAsState()
    val role by vm.myRole.collectAsState()
    var draft by remember { mutableStateOf<VoiceDraft?>(null) }
    var typed by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { vm.pendingDraft = null }

    fun handleText(text: String) {
        val d = VoiceParser.parse(text, vm.petNames(), java.time.LocalTime.now(zoneId).hour)
        if (d == null) vm.messages.tryEmit("Sorry, I could not understand that. Try: \"ate 200 grams\" or \"walked 30 minutes\".")
        else draft = d
    }

    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val text = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (text.isNullOrBlank()) vm.messages.tryEmit("I did not hear anything. Please try again.")
            else handleText(text)
        }
    }

    Screen("Add Record", onBack = null) {
        if (pet == null) {
            EmptyState("🐾", "No pet selected", "Add a pet before logging records.", "Add pet") { nav.navigate(Routes.petForm()) }
            return@Screen
        }
        if (role?.canWrite != true) {
            Banner("You have view-only access to ${pet?.name}. Ask the owner for Editor access to add records.")
            Spacer(Modifier.height(12.dp))
        }
        Text("What would you like to log for ${pet?.name}?", style = MaterialTheme.typography.bodyMedium, color = MioColors.Muted)
        Spacer(Modifier.height(12.dp))

        val enabled = role?.canWrite == true
        EntryType.entries.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { t ->
                    CategoryCard(t, enabled, Modifier.weight(1f)) { nav.navigate(Routes.record(t)) }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        SectionHeader("Quick log by voice")
        MioCard(color = MioColors.MintCard) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(52.dp).clip(CircleShape).background(if (enabled) MioColors.Green else MioColors.Line)
                        .clickable(enabled = enabled) {
                            val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Say, for example: Milo ate 200 grams")
                            }
                            try {
                                speech.launch(i)
                            } catch (e: ActivityNotFoundException) {
                                vm.messages.tryEmit("Voice input is not available on this phone. You can type a sentence instead.")
                            }
                        },
                    contentAlignment = Alignment.Center
                ) { Text("🎤", style = MaterialTheme.typography.titleLarge) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Tap the mic and speak", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Examples: \"Milo ate 200 grams\", \"walked 30 minutes\", \"drank 300 ml\". You always confirm before anything is saved.",
                        style = MaterialTheme.typography.bodySmall, color = MioColors.Muted
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Field(typed, { typed = it }, "Or type a sentence", placeholder = "e.g. Luna ate 60 grams", dictate = true)
            Spacer(Modifier.height(4.dp))
            SecondaryButton("Understand this", { if (typed.isNotBlank() && enabled) handleText(typed) })
        }

        SectionHeader("Voice notes")
        MioCard(onClick = { nav.navigate(Routes.VOICE_NOTES) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🎙️", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Record a voice message", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Record, play back and send it on WhatsApp, like a voice message.",
                        style = MaterialTheme.typography.bodySmall, color = MioColors.Muted
                    )
                }
                Text("›", style = MaterialTheme.typography.titleLarge, color = MioColors.Muted)
            }
        }

        SectionHeader("Recent Records")
        if (entries.isEmpty()) {
            MioCard { Text("Nothing logged yet.", color = MioColors.Muted) }
        } else {
            entries.take(8).forEach { e -> EntryRow(e) { nav.navigate(Routes.record(e.type, e.id)) } }
        }
    }

    draft?.let { d ->
        ConfirmDialog(
            "Log this?",
            d.summary + (d.petName?.let { "\nPet: $it" } ?: "") + "\n\nYou can still change the details on the next screen.",
            "Continue",
            onConfirm = {
                draft = null
                vm.pendingDraft = d
                d.petName?.let { n -> vm.pets.value.orEmpty().firstOrNull { it.name.equals(n, true) }?.let { vm.selectPet(it.id) } }
                nav.navigate(Routes.record(d.type))
            },
            onDismiss = { draft = null }
        )
    }
}

@Composable
private fun CategoryCard(type: EntryType, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.clip(shape).background(Color.White).clickable(enabled = enabled, onClick = onClick).padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        EmojiBadge(type.emoji(), type.tint(), 52.dp)
        Spacer(Modifier.height(8.dp))
        Text(type.label, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, color = if (enabled) MioColors.Ink else MioColors.Muted)
    }
}

// ---------------------------------------------------------------- record form (add / edit / delete)

@Composable
fun RecordFormScreen(vm: AppViewModel, nav: NavHostController, type: EntryType, entryId: String?) {
    val activity = LocalContext.current as? Activity
    val pet by vm.selectedPet.collectAsState()
    val role by vm.myRole.collectAsState()
    val entries by vm.entries.collectAsState()
    val editingId = entryId?.takeIf { it.isNotBlank() }
    val editing: Entry? = editingId?.let { id -> entries.firstOrNull { it.id == id } }
    val canWrite = role?.canWrite == true

    val now = remember { System.currentTimeMillis() }
    var loaded by remember { mutableStateOf(false) }
    var dateMillis by remember { mutableStateOf(todayDate().atStartOfDay(zoneId).toInstant().toEpochMilli()) }
    var hour by remember { mutableStateOf(java.time.LocalTime.now(zoneId).hour) }
    var minute by remember { mutableStateOf(java.time.LocalTime.now(zoneId).minute) }
    var ctxTag by remember { mutableStateOf<String?>(null) }
    // activity
    var activityType by remember { mutableStateOf<String?>("Walk") }
    var minutes by remember { mutableStateOf("") }
    var steps by remember { mutableStateOf("") }
    // feeding
    var meal by remember { mutableStateOf<String?>(null) }
    var grams by remember { mutableStateOf("") }
    // water
    var ml by remember { mutableStateOf("") }
    // health
    var weight by remember { mutableStateOf("") }
    var appetite by remember { mutableStateOf<Int?>(null) }
    var energy by remember { mutableStateOf<Int?>(null) }
    var body by remember { mutableStateOf<String?>(null) }
    var stool by remember { mutableStateOf<String?>(null) }
    var vomiting by remember { mutableStateOf(false) }
    // behaviour
    var behaviour by remember { mutableStateOf<String?>(null) }
    // medication
    var medName by remember { mutableStateOf("") }
    var taken by remember { mutableStateOf(true) }
    // note
    var text by remember { mutableStateOf("") }

    var triedSave by remember { mutableStateOf(false) }
    var warning by remember { mutableStateOf<String?>(null) }
    var pendingEntry by remember { mutableStateOf<Entry?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    fun applyFields(f: Map<String, Any?>) {
        fun n(k: String): Double? = (f[k] as? Number)?.toDouble()
        fun s(k: String): String? = (f[k] as? String)?.takeIf { it.isNotBlank() }
        ctxTag = s(F.CONTEXT)
        s(F.ACTIVITY_TYPE)?.let { activityType = it }
        n(F.MINUTES)?.let { minutes = fmt(it) }
        n(F.STEPS)?.let { steps = fmt(it) }
        meal = s(F.MEAL)
        n(F.GRAMS)?.let { grams = fmt(it) }
        n(F.ML)?.let { ml = fmt(it) }
        n(F.WEIGHT)?.let { weight = fmt(it) }
        appetite = n(F.APPETITE)?.toInt()
        energy = n(F.ENERGY)?.toInt()
        body = s(F.BODY_CONDITION)
        stool = s(F.STOOL)
        vomiting = (f[F.VOMITING] as? Boolean) == true
        behaviour = s(F.BEHAVIOUR)
        s(F.MED_NAME)?.let { medName = it }
        taken = (f[F.TAKEN] as? Boolean) != false
        s(F.TEXT)?.let { text = it }
    }

    LaunchedEffect(editing?.id, pet?.id) {
        if (loaded) return@LaunchedEffect
        val e = editing
        if (e != null) {
            loaded = true
            val d = Instant.ofEpochMilli(e.timestamp).atZone(zoneId)
            dateMillis = d.toLocalDate().atStartOfDay(zoneId).toInstant().toEpochMilli()
            hour = d.hour; minute = d.minute
            applyFields(e.fields)
        } else if (editingId == null) {
            loaded = true
            val d = vm.pendingDraft
            if (d != null && d.type == type) applyFields(d.fields)
        }
    }
    DisposableEffect(Unit) {
        onDispose { if (activity?.isChangingConfigurations != true) vm.pendingDraft = null }
    }

    val ts = Instant.ofEpochMilli(dateMillis).atZone(zoneId).toLocalDate().atTime(hour, minute).atZone(zoneId).toInstant().toEpochMilli()
    val timeError = if (ts > now + 2 * 60_000L) "This time is in the future" else null

    val minutesV = fmtNum(minutes)
    val stepsV = fmtNum(steps)
    val gramsV = fmtNum(grams)
    val mlV = fmtNum(ml)
    val weightV = fmtNum(weight)

    val minutesErr = if (minutes.isNotBlank() && (minutesV == null || minutesV <= 0 || minutesV > 600)) "Enter 1 to 600 minutes" else null
    val stepsErr = if (steps.isNotBlank() && (stepsV == null || stepsV <= 0 || stepsV > 100000)) "Enter 1 to 100000 steps" else null
    val activityErr = if (type == EntryType.ACTIVITY && minutes.isBlank() && steps.isBlank()) "Enter minutes or steps" else null
    val gramsErr = if (type == EntryType.FEEDING && (gramsV == null || gramsV <= 0 || gramsV > 3000)) "Enter 1 to 3000 grams" else null
    val mlErr = if (type == EntryType.WATER && (mlV == null || mlV <= 0 || mlV > 5000)) "Enter 1 to 5000 ml" else null
    val weightErr = if (weight.isNotBlank() && (weightV == null || weightV < 0.1 || weightV > 120)) "Enter 0.1 to 120 kg" else null
    val healthEmpty = type == EntryType.HEALTH && weight.isBlank() && appetite == null && energy == null && body == null && stool == null && !vomiting
    val behaviourErr = if (type == EntryType.BEHAVIOUR && behaviour == null) "Choose what you saw" else null
    val medErr = if (type == EntryType.MEDICATION && medName.isBlank()) "Enter the medicine name" else null
    val noteErr = if (type == EntryType.NOTE && text.isBlank()) "Write a note" else null

    fun buildFields(): Map<String, Any?> {
        val f = mutableMapOf<String, Any?>()
        when (type) {
            EntryType.ACTIVITY -> {
                activityType?.let { f[F.ACTIVITY_TYPE] = it }
                minutesV?.let { f[F.MINUTES] = it }
                stepsV?.let { f[F.STEPS] = it }
            }
            EntryType.FEEDING -> {
                meal?.let { f[F.MEAL] = it }
                gramsV?.let { f[F.GRAMS] = it }
            }
            EntryType.WATER -> mlV?.let { f[F.ML] = it }
            EntryType.HEALTH -> {
                weightV?.let { f[F.WEIGHT] = it }
                appetite?.let { f[F.APPETITE] = it }
                energy?.let { f[F.ENERGY] = it }
                body?.let { f[F.BODY_CONDITION] = it }
                stool?.let { f[F.STOOL] = it }
                if (vomiting) f[F.VOMITING] = true
            }
            EntryType.BEHAVIOUR -> behaviour?.let { f[F.BEHAVIOUR] = it }
            EntryType.MEDICATION -> {
                f[F.MED_NAME] = medName.trim()
                f[F.TAKEN] = taken
            }
            EntryType.NOTE -> f[F.TEXT] = text.trim()
        }
        ctxTag?.let { f[F.CONTEXT] = it }
        return f
    }

    fun commit(e: Entry) {
        val p = pet ?: return
        vm.saveEntry(p.id, e)
        vm.pendingDraft = null
        nav.popBackStack()
    }

    val title = (if (editingId == null) "Add " else "Edit ") + type.label

    val formReady = pet != null && !(editingId != null && editing == null) && canWrite
    Screen(
        title, onBack = { nav.popBackStack() },
        bottomBar = if (formReady) ({
            PrimaryButton(if (editingId == null) "Save" else "Save changes", {
                triedSave = true
                val ok = timeError == null && !healthEmpty && minutesErr == null && stepsErr == null && activityErr == null &&
                    gramsErr == null && mlErr == null && weightErr == null && behaviourErr == null && medErr == null && noteErr == null &&
                    when (type) {
                        EntryType.ACTIVITY -> minutes.isNotBlank() || steps.isNotBlank()
                        EntryType.FEEDING -> gramsV != null
                        EntryType.WATER -> mlV != null
                        EntryType.BEHAVIOUR -> behaviour != null
                        EntryType.MEDICATION -> medName.isNotBlank()
                        EntryType.NOTE -> text.isNotBlank()
                        EntryType.HEALTH -> true
                    }
                if (ok) {
                    val e = (editing ?: Entry()).copy(type = type, timestamp = ts, fields = buildFields())
                    val w = vm.duplicateWarning(type, if (type == EntryType.MEDICATION) medName.trim() else null, ts, editingId)
                    if (w != null) {
                        pendingEntry = e
                        warning = w
                    } else commit(e)
                }
            })
        }) else null
    ) {
        if (pet == null) {
            EmptyState("🐾", "No pet selected", "Select a pet first.")
            return@Screen
        }
        if (editingId != null && editing == null) {
            EmptyState("🔍", "Record not found", "This record may have been deleted.")
            return@Screen
        }
        if (!canWrite) {
            Banner("View-only access: you can look at this record but not change it.")
            Spacer(Modifier.height(10.dp))
        }
        Text("For ${pet?.name}", style = MaterialTheme.typography.bodyMedium, color = MioColors.Muted)
        Spacer(Modifier.height(8.dp))

        when (type) {
            EntryType.ACTIVITY -> {
                Label("Activity type")
                ChipRow(Options.activityTypes, activityType, { activityType = it })
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumField(minutes, { minutes = it }, "Minutes", Modifier.weight(1f), error = minutesErr.takeIf { triedSave })
                    NumField(steps, { steps = it.filter { c -> c.isDigit() } }, "Steps (optional)", Modifier.weight(1f), error = stepsErr.takeIf { triedSave })
                }
                activityErr?.takeIf { triedSave }?.let { Text(it, color = MioColors.PinkDark, style = MaterialTheme.typography.bodySmall) }
            }
            EntryType.FEEDING -> {
                Label("Meal")
                ChipRow(Options.meals, meal, { meal = it })
                Spacer(Modifier.height(8.dp))
                NumField(grams, { grams = it }, "Amount eaten", suffix = "g", error = gramsErr.takeIf { triedSave })
            }
            EntryType.WATER -> NumField(ml, { ml = it }, "Water intake", suffix = "ml", error = mlErr.takeIf { triedSave })
            EntryType.HEALTH -> {
                NumField(weight, { weight = it }, "Weight (optional)", suffix = "kg", error = weightErr.takeIf { triedSave })
                Label("Appetite")
                ScoreRow(appetite, { appetite = it }, "Very low", "Very good")
                Label("Energy")
                ScoreRow(energy, { energy = it }, "Very low", "Very high")
                Label("Body condition (your own impression)")
                ChipRow(Options.bodyConditions, body, { body = it }, allowClear = true)
                Label("Stool")
                ChipRow(Options.stools, stool, { stool = it }, allowClear = true)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Vomiting today", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = vomiting, onCheckedChange = { vomiting = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = MioColors.Green)
                    )
                }
                if (triedSave && healthEmpty) Text("Fill in at least one field.", color = MioColors.PinkDark, style = MaterialTheme.typography.bodySmall)
            }
            EntryType.BEHAVIOUR -> {
                Label("What did you see?")
                ChipRow(Options.behaviours, behaviour, { behaviour = it })
                behaviourErr?.takeIf { triedSave }?.let { Text(it, color = MioColors.PinkDark, style = MaterialTheme.typography.bodySmall) }
            }
            EntryType.MEDICATION -> {
                Field(medName, { medName = it }, "Medicine name", error = medErr.takeIf { triedSave })
                Label("Was it taken?")
                ChipRow(listOf("Taken", "Not taken"), if (taken) "Taken" else "Not taken", { taken = it != "Not taken" })
            }
            EntryType.NOTE -> Field(text, { text = it }, "Note", singleLine = false, minLines = 4, dictate = true, error = noteErr.takeIf { triedSave })
        }

        Label("Date and time")
        DateField(dateMillis, { dateMillis = it })
        Spacer(Modifier.height(8.dp))
        TimeField(hour, minute, { h, m -> hour = h; minute = m })
        timeError?.let { Text(it, color = MioColors.PinkDark, style = MaterialTheme.typography.bodySmall) }

        if (type != EntryType.NOTE) {
            Label("Anything unusual that day? (optional)")
            ChipRow(Options.contextTags, ctxTag, { ctxTag = it }, allowClear = true)
        }

        if (canWrite) {
            if (editingId != null) {
                Spacer(Modifier.height(12.dp))
                SecondaryButton("Delete record", { confirmDelete = true }, danger = true)
            }
        }
    }

    warning?.let { w ->
        ConfirmDialog(
            "Possible double entry",
            "$w\n\nSave this record anyway?",
            "Save anyway",
            onConfirm = {
                val e = pendingEntry
                warning = null; pendingEntry = null
                if (e != null) commit(e)
            },
            onDismiss = { warning = null; pendingEntry = null }
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            "Delete this record?",
            "This removes it for everyone in the Care Circle. Insights will be recalculated without it.",
            "Delete", danger = true,
            onConfirm = {
                confirmDelete = false
                val p = pet
                if (p != null && editingId != null) vm.deleteEntry(p.id, editingId)
                nav.popBackStack()
            },
            onDismiss = { confirmDelete = false }
        )
    }
}
