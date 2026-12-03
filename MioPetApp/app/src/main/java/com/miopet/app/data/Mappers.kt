package com.miopet.app.data

import com.google.firebase.firestore.DocumentSnapshot
import com.miopet.app.core.DoneLog
import com.miopet.app.core.Entry
import com.miopet.app.core.EntryType
import com.miopet.app.core.FoodStock
import com.miopet.app.core.Pet
import com.miopet.app.core.Reminder
import com.miopet.app.core.ReminderType
import com.miopet.app.core.Repeat
import com.miopet.app.core.Role
import com.miopet.app.core.Species

/** Manual Firestore <-> model mapping (no reflection, no annotations needed). */

private fun Map<String, Any?>.str(k: String): String = (this[k] as? String) ?: ""
private fun Map<String, Any?>.num(k: String): Double? = (this[k] as? Number)?.toDouble()
private fun Map<String, Any?>.lng(k: String): Long? = (this[k] as? Number)?.toLong()
private fun Map<String, Any?>.bool(k: String): Boolean = (this[k] as? Boolean) ?: false

private fun DocumentSnapshot.safeData(): Map<String, Any?> = data ?: emptyMap()

fun Pet.toMap(): Map<String, Any?> = mapOf(
    "ownerId" to ownerId,
    "name" to name,
    "species" to species.name,
    "breed" to breed,
    "birthYear" to birthYear,
    "weightKg" to weightKg,
    "lastCheckupMillis" to lastCheckupMillis,
    "lastCheckupClinic" to lastCheckupClinic,
    "allergies" to allergies,
    "vetName" to vetName,
    "vetPhone" to vetPhone,
    "ownerPhone" to ownerPhone,
    "neutered" to neutered,
    "activity" to activity,
    "foodKcalPerKg" to foodKcalPerKg,
    "mealsPerDay" to mealsPerDay,
    "members" to members.mapValues { it.value.name },
    "memberIds" to members.keys.toList(),
    "memberNames" to memberNames,
    "isDemo" to isDemo
)

fun DocumentSnapshot.toPet(): Pet {
    val d = safeData()
    val members = (d["members"] as? Map<*, *>)?.entries?.associate { it.key.toString() to Role.from(it.value?.toString()) } ?: emptyMap()
    val names = (d["memberNames"] as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value.toString() } ?: emptyMap()
    return Pet(
        id = id,
        ownerId = d.str("ownerId"),
        name = d.str("name"),
        species = Species.from(d.str("species")),
        breed = d.str("breed"),
        birthYear = d.lng("birthYear")?.toInt(),
        weightKg = d.num("weightKg"),
        lastCheckupMillis = d.lng("lastCheckupMillis"),
        lastCheckupClinic = d.str("lastCheckupClinic"),
        allergies = d.str("allergies"),
        vetName = d.str("vetName"),
        vetPhone = d.str("vetPhone"),
        ownerPhone = d.str("ownerPhone"),
        neutered = d["neutered"] as? Boolean,
        activity = d.str("activity").ifBlank { "Normal" },
        foodKcalPerKg = d.lng("foodKcalPerKg")?.toInt(),
        mealsPerDay = d.lng("mealsPerDay")?.toInt(),
        members = members,
        memberNames = names,
        isDemo = d.bool("isDemo")
    )
}

fun Entry.toMap(): Map<String, Any?> = mapOf(
    "type" to type.name,
    "timestamp" to timestamp,
    "loggedBy" to loggedBy,
    "loggedByName" to loggedByName,
    "fields" to fields.filterValues { it != null }
)

fun DocumentSnapshot.toEntry(petId: String): Entry {
    val d = safeData()
    val f = (d["fields"] as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value } ?: emptyMap()
    return Entry(
        id = id,
        petId = petId,
        type = EntryType.from(d.str("type")),
        timestamp = d.lng("timestamp") ?: 0L,
        loggedBy = d.str("loggedBy"),
        loggedByName = d.str("loggedByName"),
        fields = f
    )
}

fun Reminder.toMap(): Map<String, Any?> = mapOf(
    "title" to title,
    "type" to type.name,
    "hour" to hour,
    "minute" to minute,
    "repeat" to repeat.name,
    "weekdays" to weekdays.sorted(),
    "onceDate" to onceDate,
    "doseIntervalHours" to doseIntervalHours,
    "assignedToName" to assignedToName,
    "enabled" to enabled
)

fun DocumentSnapshot.toReminder(petId: String): Reminder {
    val d = safeData()
    val wd = (d["weekdays"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }?.toSet() ?: emptySet()
    return Reminder(
        id = id,
        petId = petId,
        title = d.str("title"),
        type = ReminderType.entries.firstOrNull { it.name == d.str("type") } ?: ReminderType.FEEDING,
        hour = d.lng("hour")?.toInt() ?: 8,
        minute = d.lng("minute")?.toInt() ?: 0,
        repeat = Repeat.entries.firstOrNull { it.name == d.str("repeat") } ?: Repeat.DAILY,
        weekdays = wd,
        onceDate = d.lng("onceDate"),
        doseIntervalHours = d.lng("doseIntervalHours")?.toInt(),
        assignedToName = d.str("assignedToName"),
        enabled = if (d.containsKey("enabled")) d.bool("enabled") else true
    )
}

fun DoneLog.toMap(): Map<String, Any?> = mapOf(
    "reminderId" to reminderId,
    "dayKey" to dayKey,
    "doneBy" to doneBy,
    "doneByName" to doneByName,
    "timestamp" to timestamp
)

fun DocumentSnapshot.toDoneLog(petId: String): DoneLog {
    val d = safeData()
    return DoneLog(
        id = id, reminderId = d.str("reminderId"), petId = petId, dayKey = d.str("dayKey"),
        doneBy = d.str("doneBy"), doneByName = d.str("doneByName"), timestamp = d.lng("timestamp") ?: 0L
    )
}

fun FoodStock.toMap(): Map<String, Any?> = mapOf(
    "bagKg" to bagKg,
    "startMillis" to startMillis,
    "gramsPerMeal" to gramsPerMeal,
    "mealsPerDay" to mealsPerDay
)

fun DocumentSnapshot.toFoodStock(): FoodStock? {
    if (!exists()) return null
    val d = safeData()
    return FoodStock(
        bagKg = d.num("bagKg") ?: 0.0,
        startMillis = d.lng("startMillis") ?: 0L,
        gramsPerMeal = d.num("gramsPerMeal") ?: 0.0,
        mealsPerDay = d.lng("mealsPerDay")?.toInt() ?: 0
    )
}

/** A chat bubble stored under users/{uid}/chat. */
data class ChatMsg(
    val id: String = "",
    val fromUser: Boolean = true,
    val text: String = "",
    val bullets: List<String> = emptyList(),
    val ruleId: String? = null,
    val offerContact: Boolean = false,
    val timestamp: Long = 0L
)

fun DocumentSnapshot.toChat(): ChatMsg {
    val d = safeData()
    return ChatMsg(
        id = id,
        fromUser = d.bool("fromUser"),
        text = d.str("text"),
        bullets = (d["bullets"] as? List<*>)?.map { it.toString() } ?: emptyList(),
        ruleId = (d["ruleId"] as? String)?.takeIf { it.isNotBlank() },
        offerContact = d.bool("offerContact"),
        timestamp = d.lng("timestamp") ?: 0L
    )
}

data class SupportMsg(
    val id: String = "",
    val subject: String = "",
    val text: String = "",
    val status: String = "Sent",
    val reply: String = "",
    val timestamp: Long = 0L
)

fun DocumentSnapshot.toSupport(): SupportMsg {
    val d = safeData()
    return SupportMsg(
        id = id, subject = d.str("subject"), text = d.str("text"),
        status = d.str("status").ifBlank { "Sent" }, reply = d.str("reply"), timestamp = d.lng("timestamp") ?: 0L
    )
}
