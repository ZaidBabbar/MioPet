package com.miopet.app.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Pure Kotlin domain models. No Android or Firebase imports so they can be unit-tested on the JVM. */

enum class Species(val label: String, val emoji: String) {
    DOG("Dog", "🐶"),
    CAT("Cat", "🐱");

    companion object {
        fun from(s: String?): Species = entries.firstOrNull { it.name.equals(s, true) } ?: DOG
    }
}

enum class Role(val label: String) {
    OWNER("Owner"),
    EDITOR("Editor"),
    VIEWER("Viewer");

    val canWrite: Boolean get() = this != VIEWER

    companion object {
        fun from(s: String?): Role = entries.firstOrNull { it.name.equals(s, true) } ?: VIEWER
    }
}

enum class EntryType(val label: String) {
    ACTIVITY("Activity"),
    FEEDING("Feeding"),
    WATER("Water Intake"),
    HEALTH("Health"),
    BEHAVIOUR("Behaviour"),
    MEDICATION("Medication"),
    NOTE("Note");

    companion object {
        fun from(s: String?): EntryType = entries.firstOrNull { it.name.equals(s, true) } ?: NOTE
    }
}

/** Field keys used inside Entry.fields. */
object F {
    const val ACTIVITY_TYPE = "activityType"
    const val MINUTES = "minutes"
    const val STEPS = "steps"
    const val MEAL = "meal"
    const val GRAMS = "grams"
    const val ML = "ml"
    const val APPETITE = "appetite"          // 1..5
    const val ENERGY = "energy"              // 1..5
    const val WEIGHT = "weight"              // kg
    const val BODY_CONDITION = "bodyCondition"
    const val STOOL = "stool"
    const val VOMITING = "vomiting"          // Boolean
    const val BEHAVIOUR = "behaviour"
    const val MED_NAME = "medName"
    const val TAKEN = "taken"                // Boolean
    const val TEXT = "text"
    const val CONTEXT = "contextTag"
}

object Options {
    val activityTypes = listOf("Walk", "Play", "Run", "Training", "Other")
    val meals = listOf("Breakfast", "Lunch", "Dinner", "Snack")
    val behaviours = listOf("Scratching", "Hiding", "Vocalising", "Restlessness", "Other")
    val contextTags = listOf("Visitors", "Rain", "New food", "Fireworks", "Left alone", "Vet visit", "Travel")
    val bodyConditions = listOf("Underweight", "Ideal", "Overweight")
    val stools = listOf("Normal", "Soft", "Hard", "None")
}

data class Entry(
    val id: String = "",
    val petId: String = "",
    val type: EntryType = EntryType.NOTE,
    val timestamp: Long = 0L,
    val loggedBy: String = "",
    val loggedByName: String = "",
    val fields: Map<String, Any?> = emptyMap()
) {
    fun num(key: String): Double? = (fields[key] as? Number)?.toDouble()
    fun str(key: String): String? = (fields[key] as? String)?.takeIf { it.isNotBlank() }
    fun bool(key: String): Boolean? = fields[key] as? Boolean
    val contextTag: String? get() = str(F.CONTEXT)

    fun date(zone: ZoneId): LocalDate = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
}

data class Pet(
    val id: String = "",
    val ownerId: String = "",
    val name: String = "",
    val species: Species = Species.DOG,
    val breed: String = "",
    val birthYear: Int? = null,
    val weightKg: Double? = null,
    val photoPath: String? = null,
    val lastCheckupMillis: Long? = null,
    val lastCheckupClinic: String = "",
    val allergies: String = "",
    val vetName: String = "",
    val vetPhone: String = "",
    val ownerPhone: String = "",
    /** Feeding profile, used by the Food Guide. null = not answered. */
    val neutered: Boolean? = null,
    val activity: String = "Normal",
    val foodKcalPerKg: Int? = null,
    val mealsPerDay: Int? = null,
    val members: Map<String, Role> = emptyMap(),
    val memberNames: Map<String, String> = emptyMap(),
    val isDemo: Boolean = false
) {
    fun ageText(nowYear: Int): String {
        val by = birthYear ?: return "Age unknown"
        val years = (nowYear - by).coerceAtLeast(0)
        return if (years == 0) "Under 1 year" else if (years == 1) "1 Year" else "$years Years"
    }
}

enum class ReminderType(val label: String) {
    FEEDING("Feeding"), MEDICATION("Medication"), WALK("Walk"), GROOMING("Grooming"), VET("Vet appointment")
}

enum class Repeat(val label: String) { ONCE("Once"), DAILY("Daily"), WEEKLY("Weekly") }

data class Reminder(
    val id: String = "",
    val petId: String = "",
    val title: String = "",
    val type: ReminderType = ReminderType.FEEDING,
    val hour: Int = 8,
    val minute: Int = 0,
    val repeat: Repeat = Repeat.DAILY,
    val weekdays: Set<Int> = emptySet(),   // 1=Mon .. 7=Sun (java.time DayOfWeek value)
    val onceDate: Long? = null,            // epoch millis (start of day) for ONCE
    val doseIntervalHours: Int? = null,
    val assignedToName: String = "",
    val enabled: Boolean = true
)

data class DoneLog(
    val id: String = "",
    val reminderId: String = "",
    val petId: String = "",
    val dayKey: String = "",       // yyyy-MM-dd
    val doneBy: String = "",
    val doneByName: String = "",
    val timestamp: Long = 0L
)

data class FoodStock(
    val bagKg: Double = 0.0,
    val startMillis: Long = 0L,
    val gramsPerMeal: Double = 0.0,
    val mealsPerDay: Int = 0
)

data class AlertState(
    val key: String = "",
    val hiddenUntil: Long = 0L,
    val feedback: String = ""
)

enum class Confidence(val label: String) { LOW("Low"), MEDIUM("Medium"), HIGH("High") }

enum class InsightKind { ALERT, PATTERN, REMINDER, STOCK, LEARNING }

data class Insight(
    val key: String,
    val ruleId: String,
    val kind: InsightKind,
    val title: String,
    val message: String,
    val details: List<String> = emptyList(),
    val confidence: Confidence? = null
)
