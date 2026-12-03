package com.miopet.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavHostController
import com.miopet.app.core.Area
import com.miopet.app.core.Place
import com.miopet.app.core.Places
import com.miopet.app.core.Role
import com.miopet.app.ui.AppViewModel
import com.miopet.app.ui.Banner
import com.miopet.app.ui.Chip
import com.miopet.app.ui.ConfirmDialog
import com.miopet.app.ui.EmojiBadge
import com.miopet.app.ui.Field
import com.miopet.app.ui.MioCard
import com.miopet.app.ui.MioColors
import com.miopet.app.ui.PrimaryButton
import com.miopet.app.ui.Screen
import com.miopet.app.ui.SecondaryButton
import com.miopet.app.util.PlacesApi
import kotlinx.coroutines.launch

private fun hasLocationPermission(ctx: Context) =
    ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

private fun openUrl(ctx: Context, vm: AppViewModel, url: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        vm.messages.tryEmit("No app found to open this link")
    }
}

/** Nearby vet clinics and pet food shops (OpenStreetMap, free). */
@Composable
fun NearbyScreen(vm: AppViewModel, nav: NavHostController, startWithVets: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pet by vm.selectedPet.collectAsState()
    val role by vm.myRole.collectAsState()

    var vets by rememberSaveable { mutableStateOf(startWithVets) }
    var radiusKm by rememberSaveable { mutableIntStateOf(5) }
    var supermarkets by rememberSaveable { mutableStateOf(false) }
    var origin by remember { mutableStateOf<Area?>(null) }
    var usingMyLocation by remember { mutableStateOf(false) }
    var locating by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var areaText by remember { mutableStateOf("") }
    var areaChoices by remember { mutableStateOf<List<Area>>(emptyList()) }
    var searchingArea by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var saveVet by remember { mutableStateOf<Place?>(null) }

    fun locate() {
        locating = true
        scope.launch {
            val loc = PlacesApi.currentLocation(ctx)
            locating = false
            if (loc != null) {
                origin = Area("your location", loc.latitude, loc.longitude)
                usingMyLocation = true
            } else {
                if (origin == null) origin = Places.CYBERJAYA
                usingMyLocation = false
                vm.messages.tryEmit("Could not get your location. Turn on Location in phone settings. Showing ${origin?.name}.")
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.any { it }) locate()
        else {
            if (origin == null) origin = Places.CYBERJAYA
            vm.messages.tryEmit("Location not allowed. Showing results near ${origin?.name}.")
        }
    }

    LaunchedEffect(Unit) {
        if (origin == null) {
            if (hasLocationPermission(ctx)) locate() else origin = Places.CYBERJAYA
        }
    }

    LaunchedEffect(origin, vets, radiusKm, supermarkets, reloadKey) {
        val o = origin ?: return@LaunchedEffect
        loading = true
        error = null
        try {
            results = PlacesApi.search(o.lat, o.lon, radiusKm, vets, supermarkets && !vets)
        } catch (e: Exception) {
            results = emptyList()
            error = e.message ?: "Could not load places."
        }
        loading = false
    }

    Screen("Nearby", onBack = { nav.popBackStack() }) {
        // tabs
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White)) {
            TabButton("🏥 Vet Clinics", vets, Modifier.weight(1f)) { vets = true }
            TabButton("🛒 Pet Food & Shops", !vets, Modifier.weight(1f)) { vets = false }
        }
        Spacer(Modifier.height(12.dp))

        // where
        MioCard(color = MioColors.MintCard, padding = 14.dp) {
            val o = origin
            Text(
                when {
                    locating -> "Finding your location..."
                    o == null -> "Loading..."
                    usingMyLocation -> "Showing places near your location"
                    else -> "Showing places near ${o.name}"
                },
                style = MaterialTheme.typography.titleSmall, color = MioColors.GreenDark
            )
            Spacer(Modifier.height(8.dp))
            if (!usingMyLocation) {
                SecondaryButton(if (locating) "Locating..." else "📍 Use my location", {
                    if (!locating) {
                        if (hasLocationPermission(ctx)) locate()
                        else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    }
                })
                Text(
                    "MioPet uses your location only to find places near you. It is not saved.",
                    style = MaterialTheme.typography.labelSmall, color = MioColors.Muted, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)
                )
            }
            Field(areaText, { areaText = it }, "Or search an area", placeholder = "e.g. Putrajaya, Puchong, Kuala Lumpur")
            Spacer(Modifier.height(6.dp))
            SecondaryButton(if (searchingArea) "Searching..." else "Search area", {
                if (areaText.isNotBlank() && !searchingArea) {
                    searchingArea = true
                    scope.launch {
                        try {
                            areaChoices = PlacesApi.geocode(areaText)
                            if (areaChoices.isEmpty()) vm.messages.tryEmit("No area found with that name in Malaysia")
                        } catch (e: Exception) {
                            vm.messages.tryEmit("Could not search right now. Check your internet.")
                        }
                        searchingArea = false
                    }
                }
            })
            areaChoices.forEach { a ->
                Text(
                    "📍 " + a.name,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().clickable {
                        origin = a
                        usingMyLocation = false
                        areaChoices = emptyList()
                        areaText = ""
                    }.padding(vertical = 8.dp)
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        // radius + supermarkets
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Within", style = MaterialTheme.typography.labelLarge, color = MioColors.Muted)
            Spacer(Modifier.width(6.dp))
            Places.RADII_KM.forEach { r -> Chip("$r km", r == radiusKm) { radiusKm = r } }
        }
        if (!vets) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Include supermarkets (many sell cat & dog food)", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Switch(checked = supermarkets, onCheckedChange = { supermarkets = it }, colors = SwitchDefaults.colors(checkedTrackColor = MioColors.Green))
            }
        }
        Spacer(Modifier.height(10.dp))

        val o = origin
        PrimaryButton("Search in Google Maps", {
            if (o != null) openUrl(ctx, vm, Places.googleSearchUrl(vets, if (usingMyLocation) null else o.name, o.lat, o.lon))
        })
        Text(
            "Some small clinics and shops may be missing from the list below. Google Maps shows more.",
            style = MaterialTheme.typography.labelSmall, color = MioColors.Muted, modifier = Modifier.padding(top = 4.dp)
        )
        Spacer(Modifier.height(12.dp))

        // results
        when {
            loading || o == null -> Box(Modifier.fillMaxWidth().padding(30.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MioColors.Green)
            }
            error != null -> {
                Banner(error ?: "")
                Spacer(Modifier.height(8.dp))
                SecondaryButton("Retry", { reloadKey++ })
            }
            results.isEmpty() -> Text(
                "No ${if (vets) "vet clinics" else "pet shops"} found within $radiusKm km. Try a bigger distance or Search in Google Maps.",
                color = MioColors.Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(20.dp)
            )
            else -> {
                Text("${results.size} found, nearest first", style = MaterialTheme.typography.labelLarge, color = MioColors.Muted)
                Spacer(Modifier.height(6.dp))
                results.take(60).forEach { p ->
                    PlaceCard(
                        p,
                        onDirections = { openUrl(ctx, vm, Places.directionsUrl(p)) },
                        onCall = { openUrl(ctx, vm, "tel:" + p.phone.filter { it.isDigit() || it == '+' }) },
                        onShare = {
                            val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, Places.shareText(p)) }
                            ctx.startActivity(Intent.createChooser(send, "Share place").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        },
                        onSaveVet = if (p.kind == com.miopet.app.core.PlaceKind.VET && pet != null && role == Role.OWNER) ({ saveVet = p }) else null
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Place data © OpenStreetMap contributors. Check opening times before you go. In an emergency, call the clinic first.",
            style = MaterialTheme.typography.labelSmall, color = MioColors.Muted
        )
    }

    saveVet?.let { p ->
        val pt = pet
        ConfirmDialog(
            "Save as ${pt?.name ?: "your pet"}'s vet?",
            "${p.name}${if (p.phone.isNotBlank()) "\n${p.phone}" else ""}\n\nThis will be shown on the Emergency Card.",
            "Save",
            onConfirm = {
                saveVet = null
                if (pt != null) {
                    vm.updatePet(pt.copy(vetName = p.name, vetPhone = p.phone.ifBlank { pt.vetPhone }))
                    vm.messages.tryEmit("Saved as ${pt.name}'s vet")
                }
            },
            onDismiss = { saveVet = null }
        )
    }
}

@Composable
private fun TabButton(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Text(
        text, textAlign = TextAlign.Center, maxLines = 1,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        color = if (selected) Color.White else MioColors.Ink,
        style = MaterialTheme.typography.labelLarge,
        modifier = modifier.clip(RoundedCornerShape(16.dp)).background(if (selected) MioColors.Green else Color.Transparent)
            .clickable(onClick = onClick).padding(vertical = 12.dp)
    )
}

@Composable
private fun PlaceCard(p: Place, onDirections: () -> Unit, onCall: () -> Unit, onShare: () -> Unit, onSaveVet: (() -> Unit)?) {
    MioCard(Modifier.padding(bottom = 10.dp), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EmojiBadge(p.kind.emoji, MioColors.Mint, 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.titleSmall)
                Text("${p.kind.label} • ${Places.distanceText(p.distanceM)}", style = MaterialTheme.typography.bodySmall, color = MioColors.GreenDark)
            }
            if (p.emergency) {
                Text(
                    "24h / Emergency", color = Color.White, style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(MioColors.PinkDark).padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        if (p.address.isNotBlank()) Text(p.address, style = MaterialTheme.typography.bodySmall, color = MioColors.Muted, modifier = Modifier.padding(top = 6.dp))
        if (p.openingHours.isNotBlank()) Text("Hours: ${p.openingHours}", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
        if (p.phone.isNotBlank()) Text("Phone: ${p.phone}", style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionPill("Directions", true, onDirections)
            if (p.phone.isNotBlank()) ActionPill("Call", false, onCall)
            ActionPill("Share", false, onShare)
            if (onSaveVet != null) ActionPill("⭐ My vet", false, onSaveVet)
        }
    }
}

@Composable
private fun ActionPill(text: String, primary: Boolean, onClick: () -> Unit) {
    Text(
        text, style = MaterialTheme.typography.labelLarge,
        color = if (primary) Color.White else MioColors.GreenDark,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (primary) MioColors.Green else MioColors.MintCard)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp)
    )
}
