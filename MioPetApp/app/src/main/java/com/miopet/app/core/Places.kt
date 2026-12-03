package com.miopet.app.core

import java.net.URLEncoder
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Kind of place shown on the Nearby screen. */
enum class PlaceKind(val label: String, val emoji: String) {
    VET("Vet clinic", "🏥"),
    PET_SHOP("Pet shop", "🛒"),
    GROOMING("Pet grooming", "✂️"),
    SUPERMARKET("Supermarket", "🏬")
}

/** One place returned by OpenStreetMap. Nothing here is invented: every field comes from the map data. */
data class Place(
    val id: String,
    val name: String,
    val kind: PlaceKind,
    val lat: Double,
    val lon: Double,
    val address: String = "",
    val phone: String = "",
    val website: String = "",
    val openingHours: String = "",
    val emergency: Boolean = false,
    val distanceM: Double = 0.0
)

/** A named area (from the area search box). */
data class Area(val name: String, val lat: Double, val lon: Double)

object Places {
    /** Default when location is not available: Cyberjaya, Selangor. */
    val CYBERJAYA = Area("Cyberjaya", 2.9213, 101.6559)

    val RADII_KM = listOf(2, 5, 10, 25)

    /** Great-circle distance in metres. */
    fun distanceM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(a))
    }

    fun distanceText(m: Double): String =
        if (m < 1000) "${(m / 10).roundToInt() * 10} m" else "${fmt(m / 1000)} km"

    /** Overpass QL query for vets (vets = true) or pet shops. Uses "out center" so buildings get a point too. */
    fun overpassQuery(lat: Double, lon: Double, radiusM: Int, vets: Boolean, includeSupermarkets: Boolean): String {
        val around = "(around:$radiusM,$lat,$lon)"
        val filters = if (vets) {
            listOf("[\"amenity\"=\"veterinary\"]")
        } else {
            listOf("[\"shop\"=\"pet\"]", "[\"shop\"=\"pet_grooming\"]") +
                if (includeSupermarkets) listOf("[\"shop\"=\"supermarket\"]") else emptyList()
        }
        val body = filters.joinToString("") { f -> "nwr$f$around;" }
        return "[out:json][timeout:25];($body);out center tags;"
    }

    /** Decides the kind of a place from its OSM tags. */
    fun kindOf(tags: Map<String, String>): PlaceKind? = when {
        tags["amenity"] == "veterinary" -> PlaceKind.VET
        tags["shop"] == "pet" -> PlaceKind.PET_SHOP
        tags["shop"] == "pet_grooming" -> PlaceKind.GROOMING
        tags["shop"] == "supermarket" -> PlaceKind.SUPERMARKET
        else -> null
    }

    /** Builds a Place from raw OSM values, or null if it is not a place we show. */
    fun fromTags(id: String, lat: Double, lon: Double, tags: Map<String, String>, fromLat: Double, fromLon: Double): Place? {
        val kind = kindOf(tags) ?: return null
        val name = tags["name:en"] ?: tags["name"] ?: tags["brand"] ?: when (kind) {
            PlaceKind.VET -> "Unnamed vet clinic"
            PlaceKind.PET_SHOP -> "Unnamed pet shop"
            PlaceKind.GROOMING -> "Unnamed grooming shop"
            PlaceKind.SUPERMARKET -> "Unnamed supermarket"
        }
        val street = listOfNotNull(tags["addr:housenumber"], tags["addr:street"]).joinToString(" ")
        val address = listOf(street, tags["addr:city"] ?: "", tags["addr:postcode"] ?: "").filter { it.isNotBlank() }.joinToString(", ")
            .ifBlank { tags["addr:full"] ?: "" }
        val hours = tags["opening_hours"] ?: ""
        return Place(
            id = id, name = name, kind = kind, lat = lat, lon = lon, address = address,
            phone = (tags["phone"] ?: tags["contact:phone"] ?: "").split(";").first().trim(),
            website = tags["website"] ?: tags["contact:website"] ?: "",
            openingHours = if (hours == "24/7") "Open 24 hours" else hours,
            emergency = tags["emergency"] == "yes" || hours == "24/7",
            distanceM = distanceM(fromLat, fromLon, lat, lon)
        )
    }

    /** Removes duplicates (same name within 30 m) and sorts nearest first. */
    fun tidy(list: List<Place>): List<Place> {
        val out = mutableListOf<Place>()
        list.sortedBy { it.distanceM }.forEach { p ->
            if (out.none { it.name.equals(p.name, true) && distanceM(it.lat, it.lon, p.lat, p.lon) < 30 }) out += p
        }
        return out
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    fun directionsUrl(p: Place) = "https://www.google.com/maps/dir/?api=1&destination=${p.lat},${p.lon}"

    fun mapUrl(p: Place) = "https://www.google.com/maps/search/?api=1&query=${p.lat},${p.lon}"

    /** Google Maps search, used for places that are missing from OpenStreetMap. */
    fun googleSearchUrl(vets: Boolean, areaName: String?, lat: Double, lon: Double): String {
        val what = if (vets) "veterinary clinic" else "pet shop pet food"
        val near = areaName?.takeIf { it.isNotBlank() } ?: "$lat,$lon"
        return "https://www.google.com/maps/search/?api=1&query=${enc("$what near $near")}"
    }

    fun shareText(p: Place): String = buildString {
        append(p.name)
        if (p.address.isNotBlank()) append("\n").append(p.address)
        if (p.phone.isNotBlank()) append("\nPhone: ").append(p.phone)
        append("\n").append(mapUrl(p))
    }
}
