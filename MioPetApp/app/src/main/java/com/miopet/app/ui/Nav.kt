package com.miopet.app.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.miopet.app.core.EntryType
import com.miopet.app.ui.screens.AddRecordScreen
import com.miopet.app.ui.screens.AssistantScreen
import com.miopet.app.ui.screens.CareCircleScreen
import com.miopet.app.ui.screens.ContactScreen
import com.miopet.app.ui.screens.EmergencyCardScreen
import com.miopet.app.ui.screens.FoodGuideScreen
import com.miopet.app.ui.screens.VoiceNotesScreen
import com.miopet.app.ui.screens.FoodScreen
import com.miopet.app.ui.screens.HomeScreen
import com.miopet.app.ui.screens.InsightsScreen
import com.miopet.app.ui.screens.NearbyScreen
import com.miopet.app.ui.screens.PetFormScreen
import com.miopet.app.ui.screens.PetProfileScreen
import com.miopet.app.ui.screens.PetsScreen
import com.miopet.app.ui.screens.ProfileScreen
import com.miopet.app.ui.screens.RecordFormScreen
import com.miopet.app.ui.screens.ReminderEditScreen
import com.miopet.app.ui.screens.RemindersScreen
import com.miopet.app.ui.screens.ReportsScreen
import com.miopet.app.ui.screens.RulesScreen
import com.miopet.app.ui.screens.SettingsScreen

object Routes {
    const val HOME = "home"
    const val PETS = "pets"
    const val REPORTS = "reports"
    const val PROFILE = "profile"
    const val ADD_RECORD = "addRecord"
    const val ASSISTANT = "assistant"
    const val INSIGHTS = "insights"
    const val PATTERNS = "patterns"
    const val REMINDERS = "reminders"
    const val CIRCLE = "circle"
    const val FOOD = "food"
    const val CONTACT = "contact"
    const val EMERGENCY = "emergency"
    const val SETTINGS = "settings"
    const val RULES = "rules"
    const val NEARBY = "nearby?tab={tab}"
    const val FOOD_GUIDE = "foodGuide"
    const val VOICE_NOTES = "voiceNotes"

    const val RECORD = "record/{type}?id={id}"
    const val PET = "pet/{id}"
    const val PET_FORM = "petForm?id={id}"
    const val REMINDER_EDIT = "reminderEdit?id={id}"

    fun record(type: EntryType, id: String? = null): String =
        "record/${type.name}" + (if (id.isNullOrBlank()) "" else "?id=${Uri.encode(id)}")

    fun pet(id: String): String = "pet/${Uri.encode(id)}"

    fun petForm(id: String? = null): String = "petForm" + (if (id.isNullOrBlank()) "" else "?id=${Uri.encode(id)}")

    fun nearby(vets: Boolean = true): String = "nearby?tab=" + if (vets) "vets" else "shops"

    fun reminderEdit(id: String? = null): String = "reminderEdit" + (if (id.isNullOrBlank()) "" else "?id=${Uri.encode(id)}")
}

private val TAB_ROUTES = setOf(Routes.HOME, Routes.PETS, Routes.ADD_RECORD, Routes.ASSISTANT, Routes.PROFILE, Routes.REPORTS)

private fun NavHostController.goTab(route: String) {
    navigate(route) {
        popUpTo(Routes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = route != Routes.ADD_RECORD
    }
}

private val optionalId = listOf(navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null })

@Composable
fun MainApp(vm: AppViewModel) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val showBar = route in TAB_ROUTES
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val barShown = showBar && !imeVisible

    Column(Modifier.fillMaxSize().background(MioColors.Page)) {
        Box(
            Modifier.weight(1f).fillMaxWidth()
                .then(if (barShown) Modifier else Modifier.navigationBarsPadding())
                .imePadding()
        ) {
            NavHost(nav, startDestination = Routes.HOME, modifier = Modifier.fillMaxSize()) {
                composable(Routes.HOME) { HomeScreen(vm, nav) }
                composable(Routes.PETS) { PetsScreen(vm, nav) }
                composable(Routes.REPORTS) { ReportsScreen(vm, nav) }
                composable(Routes.PROFILE) { ProfileScreen(vm, nav) }
                composable(Routes.ADD_RECORD) { AddRecordScreen(vm, nav) }
                composable(Routes.ASSISTANT) { AssistantScreen(vm, nav) }
                composable(Routes.INSIGHTS) { InsightsScreen(vm, nav, false) }
                composable(Routes.PATTERNS) { InsightsScreen(vm, nav, true) }
                composable(Routes.REMINDERS) { RemindersScreen(vm, nav) }
                composable(Routes.CIRCLE) { CareCircleScreen(vm, nav) }
                composable(Routes.FOOD) { FoodScreen(vm, nav) }
                composable(Routes.CONTACT) { ContactScreen(vm, nav) }
                composable(Routes.EMERGENCY) { EmergencyCardScreen(vm, nav) }
                composable(Routes.SETTINGS) { SettingsScreen(vm, nav) }
                composable(Routes.RULES) { RulesScreen(vm, nav) }
                composable(Routes.FOOD_GUIDE) { FoodGuideScreen(vm, nav) }
                composable(Routes.VOICE_NOTES) { VoiceNotesScreen(vm, nav) }
                composable(
                    Routes.NEARBY,
                    arguments = listOf(navArgument("tab") { type = NavType.StringType; nullable = true; defaultValue = "vets" })
                ) { e -> NearbyScreen(vm, nav, e.arguments?.getString("tab") != "shops") }
                composable(
                    Routes.RECORD,
                    arguments = listOf(navArgument("type") { type = NavType.StringType }) + optionalId
                ) { e ->
                    RecordFormScreen(
                        vm, nav,
                        EntryType.from(e.arguments?.getString("type")),
                        e.arguments?.getString("id")
                    )
                }
                composable(Routes.PET, arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
                    PetProfileScreen(vm, nav, e.arguments?.getString("id") ?: "")
                }
                composable(Routes.PET_FORM, arguments = optionalId) { e ->
                    PetFormScreen(vm, nav, e.arguments?.getString("id"))
                }
                composable(Routes.REMINDER_EDIT, arguments = optionalId) { e ->
                    ReminderEditScreen(vm, nav, e.arguments?.getString("id"))
                }
            }
        }
        if (barShown) MioBottomBar(route) { nav.goTab(it) }
    }
}

// ---------------------------------------------------------------- bottom bar with raised centre button

@Composable
private fun MioBottomBar(current: String?, onTab: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().navigationBarsPadding().height(84.dp)) {
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(64.dp),
            color = Color.White, shadowElevation = 8.dp
        ) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                BarItem("🏠", "Home", current == Routes.HOME, Modifier.weight(1f)) { onTab(Routes.HOME) }
                BarItem("🐾", "Pets", current == Routes.PETS, Modifier.weight(1f)) { onTab(Routes.PETS) }
                Box(Modifier.weight(1f))
                BarItem("💬", "Assistant", current == Routes.ASSISTANT, Modifier.weight(1f)) { onTab(Routes.ASSISTANT) }
                BarItem("👤", "Profile", current == Routes.PROFILE || current == Routes.REPORTS, Modifier.weight(1f)) { onTab(Routes.PROFILE) }
            }
        }
        Box(
            Modifier.align(Alignment.TopCenter).size(64.dp)
                .shadow(8.dp, CircleShape)
                .clip(CircleShape)
                .background(MioColors.Green)
                .clickable { onTab(Routes.ADD_RECORD) },
            contentAlignment = Alignment.Center
        ) {
            Text("+", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Light)
        }
    }
}

@Composable
private fun BarItem(emoji: String, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.fillMaxSize().clickable(onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
    ) {
        Text(emoji, fontSize = 20.sp, modifier = Modifier.padding(bottom = 2.dp))
        Text(
            label, style = MaterialTheme.typography.labelSmall,
            color = if (selected) MioColors.Green else MioColors.Muted,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
        Box(Modifier.padding(top = 2.dp).size(4.dp).clip(CircleShape).background(if (selected) MioColors.Green else Color.Transparent))
    }
}
