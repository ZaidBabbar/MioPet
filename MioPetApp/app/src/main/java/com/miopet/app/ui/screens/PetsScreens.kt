package com.miopet.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.miopet.app.core.Engine
import com.miopet.app.core.EntryType
import com.miopet.app.core.F
import com.miopet.app.core.Metric
import com.miopet.app.core.Pet
import com.miopet.app.core.ReminderTime
import com.miopet.app.core.Role
import com.miopet.app.core.Species
import com.miopet.app.core.Story
import com.miopet.app.core.fmt
import com.miopet.app.core.median
import com.miopet.app.ui.AppViewModel
import com.miopet.app.ui.BarChart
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
import com.miopet.app.ui.PetAvatar
import com.miopet.app.ui.PrimaryButton
import com.miopet.app.ui.Routes
import com.miopet.app.ui.Screen
import com.miopet.app.ui.SecondaryButton
import com.miopet.app.ui.SectionHeader
import com.miopet.app.ui.Sparkline
import com.miopet.app.ui.dayLabel
import com.miopet.app.ui.fmtNum
import com.miopet.app.ui.todayDate
import com.miopet.app.ui.zoneId
import com.miopet.app.util.PhotoStore
import java.time.Instant

// ---------------------------------------------------------------- list

@Composable
fun PetsScreen(vm: AppViewModel, nav: NavHostController) {
    val pets by vm.pets.collectAsState()
    val selected by vm.selectedPet.collectAsState()
    val user by vm.user.collectAsState()
    Screen("My Pets", onBack = null) {
        when {
            pets == null -> Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = MioColors.Green) }
            pets.orEmpty().isEmpty() -> EmptyState("🐾", "No pets yet", "Add your first dog or cat to get started.")
            else -> pets.orEmpty().forEach { p ->
                val role = p.members[user?.uid]
                MioCard(Modifier.padding(bottom = 12.dp), onClick = { vm.selectPet(p.id); nav.navigate(Routes.pet(p.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PetAvatar(p, 60.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                listOf(p.breed.ifBlank { p.species.label }, p.ageText(todayDate().year)).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall, color = MioColors.Muted
                            )
                            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (p.id == selected?.id) Tag("Selected", MioColors.Green, Color.White)
                                role?.let { Tag(it.label, MioColors.Mint, MioColors.GreenDark) }
                                if (p.isDemo) Tag("Demo", MioColors.Yellow, MioColors.Ink)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        PrimaryButton("Add Pet", { nav.navigate(Routes.petForm()) })
    }
}

@Composable
private fun Tag(text: String, bg: Color, fg: Color) {
    Text(
        text, color = fg, style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 10.dp, vertical = 3.dp)
    )
}

// ---------------------------------------------------------------- add / edit / delete

@Composable
fun PetFormScreen(vm: AppViewModel, nav: NavHostController, petId: String?) {
    val ctx = LocalContext.current
    val pets by vm.pets.collectAsState()
    val user by vm.user.collectAsState()
    val editing: Pet? = petId?.takeIf { it.isNotBlank() }?.let { id -> pets?.firstOrNull { it.id == id } }
    val id = remember { petId?.takeIf { it.isNotBlank() } ?: vm.newPetId() }

    var loaded by remember { mutableStateOf(false) }
    var species by remember { mutableStateOf(Species.DOG) }
    var name by remember { mutableStateOf("") }
    var breed by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var weight by remember { mutableStateOf("") }
    var ownerPhone by remember { mutableStateOf("") }
    var vetName by remember { mutableStateOf("") }
    var vetPhone by remember { mutableStateOf("") }
    var allergies by remember { mutableStateOf("") }
    var checkup by remember { mutableStateOf<Long?>(null) }
    var clinic by remember { mutableStateOf("") }
    var neutered by remember { mutableStateOf<String?>(null) }
    var activity by remember { mutableStateOf("Normal") }
    var kcal by remember { mutableStateOf("") }
    var meals by remember { mutableStateOf<String?>(null) }
    var photoVersion by remember { mutableIntStateOf(0) }
    var triedSave by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(editing?.id) {
        val e = editing
        if (e != null && !loaded) {
            loaded = true
            species = e.species; name = e.name; breed = e.breed
            year = e.birthYear?.toString() ?: ""
            weight = e.weightKg?.let { fmt(it) } ?: ""
            neutered = when (e.neutered) { true -> "Yes"; false -> "No"; null -> null }
            activity = e.activity
            kcal = e.foodKcalPerKg?.toString() ?: ""
            meals = e.mealsPerDay?.toString()
            ownerPhone = e.ownerPhone; vetName = e.vetName; vetPhone = e.vetPhone; allergies = e.allergies
            checkup = e.lastCheckupMillis; clinic = e.lastCheckupClinic
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            if (PhotoStore.save(ctx, id, uri)) photoVersion++
            else vm.messages.tryEmit("Could not use that photo")
        }
    }

    val thisYear = todayDate().year
    val yearVal = year.toIntOrNull()
    val weightVal = fmtNum(weight)
    val nameError = if (name.isBlank()) "Please enter a name" else null
    val yearError = if (year.isNotBlank() && (yearVal == null || yearVal < 1995 || yearVal > thisYear)) "Enter a year between 1995 and $thisYear" else null
    val weightError = if (weight.isNotBlank() && (weightVal == null || weightVal <= 0 || weightVal > 120)) "Enter a weight between 0 and 120 kg" else null
    val kcalVal = kcal.toIntOrNull()
    val kcalError = if (kcal.isNotBlank() && (kcalVal == null || kcalVal < 500 || kcalVal > 6000)) "Enter kcal per kg from the bag (usually 700-1200 wet, 3000-4500 dry)" else null
    val isOwner = editing != null && editing.ownerId == user?.uid
    val canEdit = editing == null || isOwner

    val notFound = petId != null && petId.isNotBlank() && editing == null
    Screen(
        if (editing == null) "Add a Pet" else "Edit Profile", onBack = { nav.popBackStack() },
        bottomBar = if (canEdit && !notFound) ({
            PrimaryButton("Save", {
                triedSave = true
                if (name.isNotBlank() && yearError == null && weightError == null && kcalError == null && (year.isBlank() || yearVal != null)) {
                    val base = editing ?: Pet(id = id)
                    val pet = base.copy(
                        id = id, name = name.trim(), species = species, breed = breed.trim(),
                        birthYear = yearVal, weightKg = weightVal, ownerPhone = ownerPhone.trim(), vetName = vetName.trim(),
                        vetPhone = vetPhone.trim(), allergies = allergies.trim(),
                        lastCheckupMillis = checkup, lastCheckupClinic = if (checkup == null) "" else clinic.trim(),
                        neutered = when (neutered) { "Yes" -> true; "No" -> false; else -> null },
                        activity = activity, foodKcalPerKg = kcalVal, mealsPerDay = meals?.toIntOrNull()
                    )
                    if (editing == null) vm.addPet(pet) else vm.updatePet(pet)
                    nav.popBackStack()
                }
            })
        }) else null
    ) {
        if (notFound && pets != null) {
            EmptyState("🔍", "Pet not found", "This pet may have been removed.")
            return@Screen
        }
        if (!canEdit) {
            EmptyState("🔒", "Owner only", "Only the owner of this pet can change the profile.")
            return@Screen
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.clickable { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                PetAvatar(Pet(id = id, species = species), 110.dp, photoVersion)
            }
            Text("Tap to add a photo (stored on this phone only)", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted, modifier = Modifier.padding(top = 6.dp))
        }
        Label("Species")
        ChipRow(Species.entries.map { it.label }, species.label, { it?.let { s -> species = Species.from(s) } })
        Spacer(Modifier.height(8.dp))
        Field(name, { name = it }, "Pet name", error = nameError.takeIf { triedSave })
        Spacer(Modifier.height(4.dp))
        Field(breed, { breed = it }, "Breed (optional)", placeholder = "e.g. Golden Retriever")
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumField(year, { year = it.filter { c -> c.isDigit() } }, "Birth year", Modifier.weight(1f), error = yearError.takeIf { triedSave })
            NumField(weight, { weight = it }, "Weight", Modifier.weight(1f), suffix = "kg", error = weightError.takeIf { triedSave })
        }
        SectionHeader("Vet and emergency details (optional)")
        Field(ownerPhone, { ownerPhone = it }, "Your phone number", keyboard = KeyboardType.Phone)
        Spacer(Modifier.height(4.dp))
        Field(vetName, { vetName = it }, "Vet or clinic name")
        Spacer(Modifier.height(4.dp))
        Field(vetPhone, { vetPhone = it }, "Vet phone number", keyboard = KeyboardType.Phone)
        Spacer(Modifier.height(4.dp))
        Field(allergies, { allergies = it }, "Allergies or conditions you want on the emergency card")
        SectionHeader("Feeding profile (optional)")
        Text("Used by the Food Guide to suggest how much to feed. You can leave it empty.", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
        Label("Neutered / spayed?")
        ChipRow(listOf("Yes", "No", "Not sure"), neutered ?: "Not sure", { neutered = if (it == "Not sure") null else it })
        Label("Activity level")
        ChipRow(com.miopet.app.core.Activity.all, activity, { it?.let { a -> activity = a } })
        Label("Meals per day")
        ChipRow(listOf("1", "2", "3", "4"), meals, { meals = it }, allowClear = true)
        Spacer(Modifier.height(8.dp))
        NumField(kcal, { kcal = it.filter { c -> c.isDigit() } }, "Food calories (kcal per kg, from the bag)", suffix = "kcal/kg", error = kcalError.takeIf { triedSave })
        Text("Look for \"Metabolisable energy\" or \"kcal/kg\" on the food bag.", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
        Label("Last check-up")
        val c = checkup
        if (c == null) {
            SecondaryButton("Add last check-up date", { checkup = System.currentTimeMillis() })
        } else {
            DateField(c, { checkup = it }, "Check-up date")
            Spacer(Modifier.height(8.dp))
            Field(clinic, { clinic = it }, "Clinic")
            Text("Remove check-up date", color = MioColors.Muted, modifier = Modifier.padding(top = 4.dp).clickable { checkup = null }.padding(8.dp))
        }
        if (editing != null && isOwner) {
            Spacer(Modifier.height(12.dp))
            SecondaryButton("Delete pet", { confirmDelete = true }, danger = true)
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            "Delete ${name.ifBlank { "this pet" }}?",
            "This permanently deletes the profile and all records, reminders and food stock for this pet, for everyone in the Care Circle. This cannot be undone.",
            "Delete", danger = true,
            onConfirm = {
                confirmDelete = false
                vm.deletePet(id)
                nav.navigate(Routes.PETS) { popUpTo(Routes.HOME) }
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

// ---------------------------------------------------------------- profile

@Composable
fun PetProfileScreen(vm: AppViewModel, nav: NavHostController, petId: String) {
    val selected by vm.selectedPet.collectAsState()
    val pets by vm.pets.collectAsState()
    val entries by vm.entries.collectAsState()
    val reminders by vm.reminders.collectAsState()
    val food by vm.food.collectAsState()
    val role by vm.myRole.collectAsState()
    LaunchedEffect(petId) { if (selected?.id != petId) vm.selectPet(petId) }
    val pet = pets?.firstOrNull { it.id == petId }
    var tab by remember { mutableIntStateOf(0) }
    var week by remember { mutableStateOf("This Week") }

    Screen(
        pet?.name ?: "Pet", onBack = { nav.popBackStack() },
        actions = {
            if (pet != null && role == Role.OWNER) IconButton(onClick = { nav.navigate(Routes.petForm(petId)) }) {
                Icon(Icons.Filled.Edit, contentDescription = "Edit profile")
            }
        }
    ) {
        if (pet == null) {
            if (pets != null) EmptyState("🔍", "Pet not found", "This pet may have been removed.")
            else Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = MioColors.Green) }
            return@Screen
        }
        // header
        MioCard(color = MioColors.MintCard) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PetAvatar(pet, 84.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(pet.name, style = MaterialTheme.typography.headlineMedium)
                    Text(
                        listOf(pet.breed.ifBlank { pet.species.label }, pet.ageText(todayDate().year)).joinToString(" • "),
                        color = MioColors.GreenDark
                    )
                    pet.weightKg?.let { Text("Profile weight: ${fmt(it)} kg", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted) }
                }
            }
            if (role == Role.OWNER) {
                Spacer(Modifier.height(10.dp))
                SecondaryButton("Edit Profile", { nav.navigate(Routes.petForm(petId)) })
            }
        }
        Spacer(Modifier.height(12.dp))

        // tabs
        val tabs = listOf("Overview", "Activity", "Health", "Behaviour", "Routine")
        Row(Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { i, t ->
                Column(Modifier.weight(1f).clickable { tab = i }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(t, fontSize = 12.sp, fontWeight = if (tab == i) FontWeight.Bold else FontWeight.Normal, color = if (tab == i) MioColors.GreenDark else MioColors.Muted, maxLines = 1)
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.height(3.dp).fillMaxWidth().background(if (tab == i) MioColors.Green else Color.Transparent))
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        when (tab) {
            0 -> OverviewTab(vm, nav, pet, week, { week = it })
            1 -> EntryListTab(vm, nav, EntryType.ACTIVITY, entries.filter { it.type == EntryType.ACTIVITY })
            2 -> EntryListTab(vm, nav, EntryType.HEALTH, entries.filter { it.type == EntryType.HEALTH || it.type == EntryType.WATER || it.type == EntryType.FEEDING || it.type == EntryType.MEDICATION })
            3 -> {
                EntryListTab(vm, nav, EntryType.BEHAVIOUR, entries.filter { it.type == EntryType.BEHAVIOUR || it.type == EntryType.NOTE })
                Spacer(Modifier.height(8.dp))
                SecondaryButton("See patterns", { nav.navigate(Routes.PATTERNS) })
            }
            else -> {
                SectionHeader("Reminders", "Manage") { nav.navigate(Routes.REMINDERS) }
                if (reminders.isEmpty()) MioCard { Text("No reminders yet.", color = MioColors.Muted) }
                reminders.forEach { r ->
                    MioCard(Modifier.padding(bottom = 8.dp), onClick = { nav.navigate(Routes.reminderEdit(r.id)) }, padding = 12.dp) {
                        Text(r.title, style = MaterialTheme.typography.titleSmall)
                        Text("${ReminderTime.timeText(r.hour, r.minute)} • ${ReminderTime.repeatText(r)}", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
                    }
                }
                val st = Engine.foodStatus(food, entries, System.currentTimeMillis(), zoneId)
                SectionHeader("Food stock", "Open") { nav.navigate(Routes.FOOD) }
                MioCard(color = MioColors.Yellow, onClick = { nav.navigate(Routes.FOOD) }) {
                    Text(st.daysLeft?.let { "About ${fmt(it)} days left" } ?: "Not set up yet", style = MaterialTheme.typography.titleSmall)
                }
                SectionHeader("Care Circle", "Open") { nav.navigate(Routes.CIRCLE) }
                MioCard(onClick = { nav.navigate(Routes.CIRCLE) }) {
                    Text(pet.members.entries.joinToString(", ") { (uid, r) -> "${pet.memberNames[uid] ?: "Member"} (${r.label})" }, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun OverviewTab(vm: AppViewModel, nav: NavHostController, pet: Pet, range: String, onRange: (String) -> Unit) {
    val entries by vm.entries.collectAsState()
    val today = todayDate()
    val weekly = range == "This Week"
    val from = if (weekly) today.minusDays(6) else today.minusDays(29)
    val hasSteps = entries.any { it.type == EntryType.ACTIVITY && it.num(F.STEPS) != null }
    val metric = if (hasSteps) Metric.STEPS else Metric.ACTIVITY_MIN
    val totals = Story.dailyTotals(entries, metric, from, today, zoneId)
    val avg = totals.map { it.value }.filter { it > 0 }.let { if (it.isEmpty()) 0.0 else it.average() }

    MioCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Activity Summary", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            DropdownField("", listOf("This Week", "This Month"), range, onRange)
        }
        Spacer(Modifier.height(4.dp))
        Text("Avg. ${fmt(avg)} ${if (hasSteps) "steps" else "min"} per logged day", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
        Spacer(Modifier.height(8.dp))
        if (totals.all { it.value == 0.0 }) {
            Text("No activity logged in this period yet.", color = MioColors.Muted, modifier = Modifier.padding(vertical = 24.dp))
        } else {
            BarChart(
                totals.map { it.value },
                totals.mapIndexed { i, d -> if (weekly) dayLabel(d.date) else if (i % 5 == 0) d.date.dayOfMonth.toString() else "" },
                average = avg
            )
        }
    }
    Spacer(Modifier.height(12.dp))

    // health summary
    val weights = entries.filter { it.type == EntryType.HEALTH && it.num(F.WEIGHT) != null }.sortedBy { it.timestamp }
    val lastBody = entries.filter { it.type == EntryType.HEALTH && it.str(F.BODY_CONDITION) != null }.maxByOrNull { it.timestamp }
    MioCard {
        Text("Health Summary", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Weight", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
                Text(weights.lastOrNull()?.num(F.WEIGHT)?.let { "${fmt(it)} kg" } ?: "Not logged", style = MaterialTheme.typography.titleMedium)
                if (weights.size >= 2) {
                    val latest = weights.last().num(F.WEIGHT)!!
                    val prev = median(weights.dropLast(1).takeLast(5).map { it.num(F.WEIGHT)!! })
                    val d = (latest - prev) / prev * 100
                    Text(
                        when {
                            d > 5 -> "Up ${fmt(d)}% vs usual"
                            d < -5 -> "Down ${fmt(-d)}% vs usual"
                            else -> "Stable"
                        },
                        style = MaterialTheme.typography.labelMedium, color = MioColors.GreenDark
                    )
                }
            }
            if (weights.size >= 2) Sparkline(weights.takeLast(10).map { it.num(F.WEIGHT)!! })
        }
        Spacer(Modifier.height(14.dp))
        Row {
            Column(Modifier.weight(1f)) {
                Text("Body condition (your note)", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
                Text(lastBody?.str(F.BODY_CONDITION) ?: "Not logged", style = MaterialTheme.typography.titleSmall)
            }
            Column(Modifier.weight(1f)) {
                Text("Last check-up", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
                val c = pet.lastCheckupMillis
                Text(
                    if (c == null) "Not set" else Instant.ofEpochMilli(c).atZone(zoneId).toLocalDate().toString() + (if (pet.lastCheckupClinic.isBlank()) "" else ", ${pet.lastCheckupClinic}"),
                    style = MaterialTheme.typography.titleSmall
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Weight comparison uses this pet's own earlier values, not breed charts.", style = MaterialTheme.typography.labelSmall, color = MioColors.Muted)
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        QuickLink("Insights", Modifier.weight(1f)) { nav.navigate(Routes.INSIGHTS) }
        QuickLink("Care Circle", Modifier.weight(1f)) { nav.navigate(Routes.CIRCLE) }
        QuickLink("Emergency", Modifier.weight(1f)) { nav.navigate(Routes.EMERGENCY) }
    }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        QuickLink("\uD83E\uDD57 Food Guide", Modifier.weight(1f)) { nav.navigate(Routes.FOOD_GUIDE) }
        QuickLink("\uD83D\uDCCD Nearby vets", Modifier.weight(1f)) { nav.navigate(Routes.nearby(true)) }
    }
}

@Composable
private fun QuickLink(text: String, modifier: Modifier, onClick: () -> Unit) {
    Text(
        text, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold, color = MioColors.GreenDark,
        modifier = modifier.clip(RoundedCornerShape(14.dp)).background(MioColors.MintCard).clickable(onClick = onClick).padding(vertical = 14.dp)
    )
}

@Composable
private fun EntryListTab(vm: AppViewModel, nav: NavHostController, addType: EntryType, list: List<com.miopet.app.core.Entry>) {
    val role by vm.myRole.collectAsState()
    if (role?.canWrite == true) {
        PrimaryButton("Add ${addType.label.lowercase()}", { nav.navigate(Routes.record(addType)) })
        Spacer(Modifier.height(10.dp))
    }
    if (list.isEmpty()) {
        MioCard { Text("Nothing logged yet.", color = MioColors.Muted) }
    } else {
        list.take(40).forEach { e -> EntryRow(e) { nav.navigate(Routes.record(e.type, e.id)) } }
        if (list.size > 40) Text("Showing the latest 40 of ${list.size}.", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
    }
}
