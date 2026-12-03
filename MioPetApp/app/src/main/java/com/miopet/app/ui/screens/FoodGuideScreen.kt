package com.miopet.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.miopet.app.core.EntryType
import com.miopet.app.core.F
import com.miopet.app.core.FeedingPlan
import com.miopet.app.core.FoodGuide
import com.miopet.app.core.FoodItem
import com.miopet.app.core.FoodVerdict
import com.miopet.app.core.Role
import com.miopet.app.core.Species
import com.miopet.app.core.fmt
import com.miopet.app.ui.AppViewModel
import com.miopet.app.ui.ChipRow
import com.miopet.app.ui.Field
import com.miopet.app.ui.MioCard
import com.miopet.app.ui.MioColors
import com.miopet.app.ui.PrimaryButton
import com.miopet.app.ui.Routes
import com.miopet.app.ui.Screen
import com.miopet.app.ui.SecondaryButton
import com.miopet.app.ui.SectionHeader
import com.miopet.app.ui.todayDate

/** Food Guide: healthy / unhealthy foods for dogs and cats, plus a feeding suggestion for the selected pet. */
@Composable
fun FoodGuideScreen(vm: AppViewModel, nav: NavHostController) {
    val pet by vm.selectedPet.collectAsState()
    val entries by vm.entries.collectAsState()
    val role by vm.myRole.collectAsState()

    var catTab by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var filter by rememberSaveable { mutableStateOf("All") }
    var search by rememberSaveable { mutableStateOf("") }
    var showWhy by remember { mutableStateOf(false) }
    var openItem by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pet?.id) { if (catTab == null) catTab = pet?.species == Species.CAT }
    val cats = catTab ?: (pet?.species == Species.CAT)
    val species = if (cats) Species.CAT else Species.DOG

    Screen("Food Guide", onBack = { nav.popBackStack() }) {
        // species tabs
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White)) {
            SpeciesTab("🐶 Dogs", !cats, Modifier.weight(1f)) { catTab = false }
            SpeciesTab("🐱 Cats", cats, Modifier.weight(1f)) { catTab = true }
        }
        Spacer(Modifier.height(12.dp))

        // personal suggestion
        val p = pet
        if (p != null && p.species == species) {
            val body = entries.filter { it.type == EntryType.HEALTH && it.str(F.BODY_CONDITION) != null }.maxByOrNull { it.timestamp }?.str(F.BODY_CONDITION)
            val latestWeight = entries.filter { it.type == EntryType.HEALTH && it.num(F.WEIGHT) != null }.maxByOrNull { it.timestamp }?.num(F.WEIGHT)
            val plan = FoodGuide.plan(
                species = p.species, weightKg = latestWeight ?: p.weightKg, birthYear = p.birthYear, nowYear = todayDate().year,
                neutered = p.neutered, activity = p.activity, bodyCondition = body, kcalPerKg = p.foodKcalPerKg,
                mealsPerDay = p.mealsPerDay, allergies = p.allergies
            )
            MioCard(color = MioColors.MintCard) {
                Text("Suggested for ${p.name}", style = MaterialTheme.typography.titleMedium, color = MioColors.GreenDark)
                Spacer(Modifier.height(6.dp))
                if (plan == null) {
                    Text("Add ${p.name}'s weight to get a feeding suggestion.", style = MaterialTheme.typography.bodyMedium)
                    if (role == Role.OWNER) {
                        Spacer(Modifier.height(8.dp))
                        SecondaryButton("Add weight in profile", { nav.navigate(Routes.petForm(p.id)) })
                    }
                } else {
                    PlanSummary(plan)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (showWhy) "Hide how this was calculated" else "How was this calculated?",
                        color = MioColors.Green, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { showWhy = !showWhy }.padding(vertical = 4.dp)
                    )
                    if (showWhy) {
                        Text(
                            "1. Resting energy = 70 × ${fmt(plan.weightKg)}^0.75 = ${plan.rerKcal.toInt()} kcal\n" +
                                "2. × ${fmt(plan.factor)} (${plan.lifeStage.lowercase()}, ${plan.factorReason}) = ${plan.dailyKcal} kcal a day\n" +
                                "3. 90% from main food (10% left for treats) ÷ ${plan.kcalPerKg} kcal/kg" +
                                (if (plan.kcalAssumed) " (typical ${if (cats) "cat" else "dog"} dry food)" else " (your bag)") +
                                " = ${plan.dailyGrams} g a day\n" +
                                "4. ÷ ${plan.mealsPerDay} meals = about ${plan.gramsPerMeal} g per meal",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    plan.tips.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp)) }
                    Spacer(Modifier.height(8.dp))
                    Text(FoodGuide.DISCLAIMER, style = MaterialTheme.typography.labelSmall, color = MioColors.Muted)
                    if (role == Role.OWNER && (p.neutered == null || p.foodKcalPerKg == null)) {
                        Spacer(Modifier.height(8.dp))
                        SecondaryButton("Improve accuracy (feeding profile)", { nav.navigate(Routes.petForm(p.id)) })
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        } else if (p != null) {
            Text(
                "${p.name} is a ${p.species.label.lowercase()}. Switch tab to see ${p.name}'s feeding suggestion.",
                style = MaterialTheme.typography.bodySmall, color = MioColors.Muted
            )
        } else {
            MioCard(color = MioColors.MintCard) {
                Text("Add a pet to get a personal feeding suggestion.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                PrimaryButton("Add pet", { nav.navigate(Routes.petForm()) })
            }
        }

        // food lists
        SectionHeader(if (cats) "Foods for cats" else "Foods for dogs")
        ChipRow(listOf("All", "Healthy", "Small amounts", "Avoid", "Toxic"), filter, { it?.let { f -> filter = f } })
        Spacer(Modifier.height(8.dp))
        Field(search, { search = it }, "Search a food", placeholder = "e.g. chicken, grapes, milk")
        Spacer(Modifier.height(8.dp))

        val wanted = when (filter) {
            "Healthy" -> FoodVerdict.HEALTHY
            "Small amounts" -> FoodVerdict.LIMIT
            "Avoid" -> FoodVerdict.AVOID
            "Toxic" -> FoodVerdict.TOXIC
            else -> null
        }
        val list = FoodGuide.foods(species).filter { (wanted == null || it.verdict == wanted) && (search.isBlank() || it.name.contains(search.trim(), true)) }
        if (list.isEmpty()) {
            Text(
                "Not in the list. If you are not sure a food is safe, do not give it and ask your vet.",
                color = MioColors.Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(16.dp)
            )
        }
        FoodVerdict.entries.forEach { v ->
            val group = list.filter { it.verdict == v }
            if (group.isNotEmpty()) {
                Text("${v.emoji} ${v.label}", style = MaterialTheme.typography.titleSmall, color = verdictColor(v), modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                group.forEach { item ->
                    FoodRow(item, open = openItem == item.name) { openItem = if (openItem == item.name) null else item.name }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        MioCard(color = MioColors.Pink, padding = 14.dp) {
            Text(
                "Ate something toxic? Do not wait for signs. Contact a vet or emergency clinic now.",
                style = MaterialTheme.typography.bodyMedium, color = MioColors.PinkDark, fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            PrimaryButton("🏥 Find nearest vet", { nav.navigate(Routes.nearby(true)) })
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Lists based on ASPCA Animal Poison Control, AKC and WSAVA/AAHA guidance, reviewed ${FoodGuide.REVIEWED}. Not a complete list.",
            style = MaterialTheme.typography.labelSmall, color = MioColors.Muted
        )
    }
}

@Composable
private fun PlanSummary(plan: FeedingPlan) {
    Row(Modifier.fillMaxWidth()) {
        Stat("${plan.gramsPerMeal} g", "per meal", Modifier.weight(1f))
        Stat("${plan.mealsPerDay}×", "meals a day", Modifier.weight(1f))
        Stat("${plan.dailyGrams} g", "a day", Modifier.weight(1f))
    }
    Spacer(Modifier.height(6.dp))
    Text(
        "${plan.lifeStage} • ${fmt(plan.weightKg)} kg • about ${plan.dailyKcal} kcal a day (treats max ${plan.treatKcal} kcal)",
        style = MaterialTheme.typography.bodySmall, color = MioColors.Ink
    )
    if (plan.kcalAssumed) {
        Text(
            "Based on a typical dry food (${plan.kcalPerKg} kcal/kg). Wet food needs a lot more grams.",
            style = MaterialTheme.typography.bodySmall, color = MioColors.WarnDark
        )
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MioColors.GreenDark)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MioColors.Muted)
    }
}

private fun verdictColor(v: FoodVerdict): Color = when (v) {
    FoodVerdict.HEALTHY -> MioColors.GreenDark
    FoodVerdict.LIMIT -> MioColors.WarnDark
    FoodVerdict.AVOID -> MioColors.WarnDark
    FoodVerdict.TOXIC -> MioColors.PinkDark
}

@Composable
private fun FoodRow(item: FoodItem, open: Boolean, onClick: () -> Unit) {
    val bg = when (item.verdict) {
        FoodVerdict.HEALTHY -> Color.White
        FoodVerdict.LIMIT -> MioColors.Yellow
        FoodVerdict.AVOID -> MioColors.Warn
        FoodVerdict.TOXIC -> MioColors.Pink
    }
    MioCard(Modifier.padding(bottom = 6.dp), color = bg, onClick = onClick, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(item.verdict.emoji, fontSize = 18.sp)
            Spacer(Modifier.width(10.dp))
            Text(item.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(if (open) "−" else "+", color = MioColors.Muted, style = MaterialTheme.typography.titleMedium)
        }
        if (open) {
            Spacer(Modifier.height(6.dp))
            Text(item.note, style = MaterialTheme.typography.bodyMedium)
            Text("Source: ${item.source}", style = MaterialTheme.typography.labelSmall, color = MioColors.Muted, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun SpeciesTab(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Text(
        text, textAlign = TextAlign.Center,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        color = if (selected) Color.White else MioColors.Ink,
        style = MaterialTheme.typography.labelLarge,
        modifier = modifier.clip(RoundedCornerShape(16.dp)).background(if (selected) MioColors.Green else Color.Transparent)
            .clickable(onClick = onClick).padding(vertical = 12.dp)
    )
}
