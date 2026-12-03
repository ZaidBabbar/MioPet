package com.miopet.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.miopet.app.core.Engine
import com.miopet.app.core.FoodStock
import com.miopet.app.core.Metric
import com.miopet.app.core.Story
import com.miopet.app.core.fmt
import com.miopet.app.core.startOfDayMillis
import com.miopet.app.ui.AppViewModel
import com.miopet.app.ui.Banner
import com.miopet.app.ui.BarChart
import com.miopet.app.ui.ChipRow
import com.miopet.app.ui.ConfirmDialog
import com.miopet.app.ui.DateField
import com.miopet.app.ui.EmptyState
import com.miopet.app.ui.Label
import com.miopet.app.ui.MioCard
import com.miopet.app.ui.MioColors
import com.miopet.app.ui.NumField
import com.miopet.app.ui.PrimaryButton
import com.miopet.app.ui.Routes
import com.miopet.app.ui.Screen
import com.miopet.app.ui.SecondaryButton
import com.miopet.app.ui.SectionHeader
import com.miopet.app.ui.dayLabel
import com.miopet.app.ui.fmtNum
import com.miopet.app.ui.todayDate
import com.miopet.app.ui.zoneId
import com.miopet.app.util.PdfExporter

// ================================================================ reports

@Composable
fun ReportsScreen(vm: AppViewModel, nav: NavHostController) {
    val ctx = LocalContext.current
    val pet by vm.selectedPet.collectAsState()
    val entries by vm.entries.collectAsState()
    val insights by vm.insights.collectAsState()
    var range by remember { mutableStateOf("Last 7 days") }
    var metricName by remember { mutableStateOf("Activity") }
    val ranges = mapOf("Last 7 days" to 7, "Last 14 days" to 14, "Last 30 days" to 30)
    val metrics = mapOf(
        "Activity" to Metric.ACTIVITY_MIN, "Food" to Metric.FEEDING, "Water" to Metric.WATER,
        "Appetite" to Metric.APPETITE, "Energy" to Metric.ENERGY
    )

    Screen("Reports", onBack = null) {
        val p = pet
        if (p == null) {
            EmptyState("🐾", "No pet selected", "Add a pet to see reports.", "Add pet") { nav.navigate(Routes.petForm()) }
            return@Screen
        }
        val days = ranges[range] ?: 7
        val today = todayDate()
        val from = today.minusDays((days - 1).toLong())

        Text("Reports for ${p.name}", color = MioColors.Muted)
        Spacer(Modifier.height(8.dp))
        ChipRow(ranges.keys.toList(), range, { it?.let { r -> range = r } })

        // summary
        SectionHeader("Summary")
        val stats = Story.summaryStats(entries, from, today, zoneId)
        MioCard {
            stats.forEachIndexed { i, (k, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    Text(k, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MioColors.Muted)
                    Text(v, style = MaterialTheme.typography.titleSmall)
                }
                if (i < stats.lastIndex) Spacer(Modifier.height(1.dp))
            }
        }

        // chart
        SectionHeader("Daily chart")
        ChipRow(metrics.keys.toList(), metricName, { it?.let { m -> metricName = m } })
        Spacer(Modifier.height(8.dp))
        val metric = metrics[metricName] ?: Metric.ACTIVITY_MIN
        val totals = Story.dailyTotals(entries, metric, from, today, zoneId)
        MioCard {
            Text("${metric.label} (${metric.unit})", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            if (totals.all { it.value == 0.0 }) {
                Text("Nothing logged in this period.", color = MioColors.Muted, modifier = Modifier.padding(vertical = 20.dp))
            } else {
                val logged = totals.map { it.value }.filter { it > 0 }
                BarChart(
                    totals.map { it.value },
                    totals.mapIndexed { i, d ->
                        when {
                            days <= 7 -> dayLabel(d.date)
                            i % (if (days <= 14) 2 else 5) == 0 -> d.date.dayOfMonth.toString()
                            else -> ""
                        }
                    },
                    average = if (logged.isEmpty()) null else logged.average()
                )
            }
        }

        // vet visit prep
        val story = Story.build(p.name, entries, insights, from, today, zoneId)
        SectionHeader("Vet Visit Prep")
        MioCard(color = MioColors.MintCard) {
            Text("A one-page timeline of what you logged, ready to show your vet.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            Text(Story.DISCLAIMER, style = MaterialTheme.typography.labelMedium, color = MioColors.GreenDark)
        }
        Spacer(Modifier.height(10.dp))
        PreviewBlock("Changes compared with usual", story.changes, "No alerts or patterns right now.")
        PreviewBlock("Timeline (symptoms, behaviour, medication, notes)", story.timeline.takeLast(25).map { Story.timeFmt(it.time, zoneId) + " - " + it.text },
            "Nothing logged in this period.")
        PreviewBlock("Medications", story.medications, "None logged.")
        PreviewBlock("Context tags", story.contextTags, "None logged.")
        if (story.timeline.size > 25) Text("Preview shows the latest 25 timeline lines. The PDF has all of them.", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)

        Spacer(Modifier.height(12.dp))
        PrimaryButton("Export PDF and share", {
            try {
                PdfExporter.share(ctx, PdfExporter.storyToPdf(ctx, story, zoneId))
            } catch (e: Exception) {
                vm.messages.tryEmit("Could not create the PDF: ${e.message}")
            }
        })
        Spacer(Modifier.height(10.dp))
        SecondaryButton("Open PDF", {
            try {
                PdfExporter.view(ctx, PdfExporter.storyToPdf(ctx, story, zoneId))
            } catch (e: Exception) {
                vm.messages.tryEmit("Could not create the PDF: ${e.message}")
            }
        })
    }
}

@Composable
private fun PreviewBlock(title: String, lines: List<String>, empty: String) {
    MioCard(Modifier.padding(bottom = 8.dp), padding = 14.dp) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        if (lines.isEmpty()) Text(empty, style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
        lines.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp)) }
    }
}

// ================================================================ food stock

@Composable
fun FoodScreen(vm: AppViewModel, nav: NavHostController) {
    val pet by vm.selectedPet.collectAsState()
    val entries by vm.entries.collectAsState()
    val food by vm.food.collectAsState()
    val role by vm.myRole.collectAsState()
    val canWrite = role?.canWrite == true

    var loaded by remember { mutableStateOf(false) }
    var bag by remember { mutableStateOf("") }
    var start by remember { mutableStateOf(startOfDayMillis(todayDate(), zoneId)) }
    var grams by remember { mutableStateOf("") }
    var meals by remember { mutableStateOf("") }
    var triedSave by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(food) {
        val f = food
        if (f != null && !loaded) {
            loaded = true
            bag = fmt(f.bagKg)
            if (f.startMillis > 0) start = f.startMillis
            grams = if (f.gramsPerMeal > 0) fmt(f.gramsPerMeal) else ""
            meals = if (f.mealsPerDay > 0) f.mealsPerDay.toString() else ""
        }
    }

    val bagV = fmtNum(bag)
    val gramsV = fmtNum(grams)
    val mealsV = meals.toIntOrNull()
    val bagErr = if ((bagV == null || bagV <= 0 || bagV > 100)) "Enter a bag size between 0.1 and 100 kg" else null
    val plannedBlank = grams.isBlank() && meals.isBlank()
    val gramsErr = if (!plannedBlank && (gramsV == null || gramsV <= 0 || gramsV > 3000)) "Enter grams per meal" else null
    val mealsErr = if (!plannedBlank && (mealsV == null || mealsV < 1 || mealsV > 12)) "Enter 1 to 12 meals" else null

    Screen("Food Stock", onBack = { nav.popBackStack() }) {
        val p = pet
        if (p == null) {
            EmptyState("🐾", "No pet selected", "Add a pet first.", "Add pet") { nav.navigate(Routes.petForm()) }
            return@Screen
        }
        Text("Food for ${p.name}", color = MioColors.Muted)
        Spacer(Modifier.height(8.dp))

        val st = Engine.foodStatus(food, entries, System.currentTimeMillis(), zoneId)
        val days = st.daysLeft
        MioCard(color = if (days != null && days <= 3) MioColors.Pink else if (days != null && days <= 7) MioColors.Yellow else MioColors.MintCard) {
            Text(if (days == null) "No estimate yet" else "About ${fmt(days)} days left", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(4.dp))
            if (days == null) {
                Text("Enter the bag size and how much ${p.name} eats. Or log feedings for 3 or more days and MioPet will use your average.", style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(st.basis, style = MaterialTheme.typography.bodyMedium)
                st.remainingGrams?.let { Text("Remaining (estimate): ${fmt(it)} g", style = MaterialTheme.typography.bodyMedium) }
            }
            Spacer(Modifier.height(6.dp))
            Text("Estimate only, not nutrition advice. You get a reminder at 7 and 3 days left.", style = MaterialTheme.typography.labelMedium, color = MioColors.Muted)
        }

        Spacer(Modifier.height(10.dp))
        SecondaryButton("\uD83E\uDD57 Food Guide: what and how much to feed", { nav.navigate(Routes.FOOD_GUIDE) })

        if (!canWrite) {
            Spacer(Modifier.height(10.dp))
            Banner("View-only access: you cannot change the food stock.")
            return@Screen
        }

        SectionHeader("Current bag")
        NumField(bag, { bag = it }, "Bag size", suffix = "kg", error = bagErr.takeIf { triedSave })
        Label("Opened on")
        DateField(start, { start = it })
        Label("Planned portions (optional)")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumField(grams, { grams = it }, "Grams per meal", Modifier.weight(1f), suffix = "g", error = gramsErr.takeIf { triedSave })
            NumField(meals, { meals = it.filter { c -> c.isDigit() } }, "Meals a day", Modifier.weight(1f), error = mealsErr.takeIf { triedSave })
        }
        Text("Leave portions empty to use the daily average from your feeding logs.", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)

        Spacer(Modifier.height(20.dp))
        PrimaryButton("Save", {
            triedSave = true
            val ok = bagV != null && bagV > 0 && bagV <= 100 &&
                (plannedBlank || (gramsV != null && gramsV > 0 && gramsV <= 3000 && mealsV != null && mealsV in 1..12))
            if (ok) {
                vm.saveFood(
                    p.id,
                    FoodStock(
                        bagKg = bagV!!, startMillis = start,
                        gramsPerMeal = if (plannedBlank) 0.0 else gramsV!!,
                        mealsPerDay = if (plannedBlank) 0 else mealsV!!
                    )
                )
            }
        })
        if (food != null) {
            Spacer(Modifier.height(10.dp))
            SecondaryButton("Clear food stock", { confirmClear = true }, danger = true)
        }
    }
    if (confirmClear) {
        ConfirmDialog(
            "Clear food stock?", "This removes the bag details and stops the low-food reminders.", "Clear", danger = true,
            onConfirm = {
                confirmClear = false
                pet?.let { vm.clearFood(it.id) }
                bag = ""; grams = ""; meals = ""; loaded = false
            },
            onDismiss = { confirmClear = false }
        )
    }
}
