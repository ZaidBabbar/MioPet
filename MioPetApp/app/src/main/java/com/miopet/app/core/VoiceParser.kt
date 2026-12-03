package com.miopet.app.core

import java.util.Locale

/**
 * Rule-based voice quick-log parser. The phone's speech recogniser turns speech into text;
 * this class only applies simple keyword and number rules to build a DRAFT entry that the
 * user must confirm. No cloud AI and no medical interpretation.
 */
data class VoiceDraft(
    val type: EntryType,
    val fields: Map<String, Any?>,
    val petName: String?,
    val summary: String
)

object VoiceParser {

    private val numberWords = mapOf(
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7,
        "eight" to 8, "nine" to 9, "ten" to 10, "fifteen" to 15, "twenty" to 20, "thirty" to 30,
        "forty" to 40, "fifty" to 50, "hundred" to 100
    )

    private val numRegex = Regex("""(\d+(?:[.,]\d+)?)\s*(kilograms|kilogram|kilos|kilo|kg|grams|gram|gm|g|milliliters|millilitres|milliliter|millilitre|ml|liters|litres|liter|litre|l|minutes|minute|mins|min|hours|hour|hrs|hr|steps|step)?\b""")

    private fun has(t: String, vararg words: String) = words.any { w -> Regex("\\b" + Regex.escape(w) + "\\b").containsMatchIn(t) }

    private fun normalize(text: String): String {
        var t = " " + text.lowercase(Locale.ROOT).trim() + " "
        // spoken numbers such as "two hundred" or "thirty" (simple cases)
        val hundredRe = Regex("""\b(one|two|three|four|five|six|seven|eight|nine)\s+hundred\b""")
        t = hundredRe.replace(t) { m -> (numberWords[m.groupValues[1]]!! * 100).toString() }
        for ((w, n) in numberWords) t = Regex("\\b$w\\b").replace(t, n.toString())
        return t.replace(",", " ").replace(Regex("\\s+"), " ")
    }

    fun parse(text: String, petNames: List<String>, nowHour: Int): VoiceDraft? {
        val t = normalize(text)
        if (t.isBlank()) return null
        val pet = petNames.firstOrNull { it.isNotBlank() && Regex("\\b" + Regex.escape(it.lowercase(Locale.ROOT)) + "\\b").containsMatchIn(t) }

        val nums = numRegex.findAll(t).map {
            it.groupValues[1].replace(',', '.').toDouble() to it.groupValues[2]
        }.toList()
        val first = nums.firstOrNull()

        val context = detectContext(t)
        fun withCtx(m: Map<String, Any?>): Map<String, Any?> = if (context != null) m + (F.CONTEXT to context) else m

        // note
        if (t.trimStart().startsWith("note") || has(t, "remember")) {
            val body = text.trim().replace(Regex("^(note|add note|remember)[:,]?\\s*", RegexOption.IGNORE_CASE), "")
            return VoiceDraft(EntryType.NOTE, withCtx(mapOf(F.TEXT to body)), pet, "Note: $body")
        }

        // medication
        if (has(t, "medicine", "medication", "pill", "tablet", "tablets", "dawa", "dawai", "antibiotic", "drops")) {
            val skipped = has(t, "skipped", "missed", "refused", "forgot")
            val name = Regex("""(?:medicine|medication|pill|tablet|tablets|antibiotic|drops)\s+(?:called\s+|named\s+)?([a-z][a-z0-9-]{2,})""")
                .find(t)?.groupValues?.get(1)?.takeIf { it !in setOf("to", "for", "at", "and", "with", "after", "before", "this", "morning", "evening") }
            val medName = (name ?: "Medicine").replaceFirstChar { it.uppercase() }
            return VoiceDraft(
                EntryType.MEDICATION,
                withCtx(mapOf(F.MED_NAME to medName, F.TAKEN to !skipped)),
                pet,
                "Medication: $medName, ${if (skipped) "not taken" else "taken"}"
            )
        }

        // water
        if (has(t, "water", "drank", "drink", "drinks", "paani", "pani")) {
            val ml = when {
                first == null -> null
                first.second.startsWith("l") && first.second != "ml" -> first.first * 1000
                first.second.startsWith("m") -> first.first
                first.first >= 10 -> first.first
                else -> null
            } ?: return null
            return VoiceDraft(EntryType.WATER, withCtx(mapOf(F.ML to ml)), pet, "Water: ${fmt(ml)} ml")
        }

        // behaviour
        val behaviour = when {
            has(t, "scratch", "scratching", "scratched", "itch", "itching", "itchy", "khujli") -> "Scratching"
            has(t, "hiding", "hid", "hides", "hide") -> "Hiding"
            has(t, "barking", "barked", "meowing", "meowed", "howling", "crying", "whining", "vocal", "vocalising") -> "Vocalising"
            has(t, "restless", "pacing", "agitated", "anxious") -> "Restlessness"
            else -> null
        }
        if (behaviour != null) {
            return VoiceDraft(EntryType.BEHAVIOUR, withCtx(mapOf(F.BEHAVIOUR to behaviour)), pet, "Behaviour: $behaviour")
        }

        // health
        if (has(t, "weight", "weighs", "weighed", "vomit", "vomited", "vomiting", "stool", "poop", "appetite", "energy")) {
            val f = mutableMapOf<String, Any?>()
            val parts = mutableListOf<String>()
            if (has(t, "weight", "weighs", "weighed") && first != null) {
                val kg = if (first.second.startsWith("g")) first.first / 1000 else first.first
                f[F.WEIGHT] = kg; parts += "weight ${fmt(kg)} kg"
            }
            if (has(t, "vomit", "vomited", "vomiting")) {
                f[F.VOMITING] = true; parts += "vomiting"
            }
            if (has(t, "stool", "poop")) {
                val s = when {
                    has(t, "soft", "loose", "diarrhea", "diarrhoea") -> "Soft"
                    has(t, "hard") -> "Hard"
                    else -> "Normal"
                }
                f[F.STOOL] = s; parts += "stool $s"
            }
            scoreWord(t, "appetite")?.let { f[F.APPETITE] = it; parts += "appetite $it/5" }
            scoreWord(t, "energy")?.let { f[F.ENERGY] = it; parts += "energy $it/5" }
            if (f.isEmpty()) return null
            return VoiceDraft(EntryType.HEALTH, withCtx(f), pet, "Health: " + parts.joinToString(", "))
        }

        // activity
        if (has(t, "walk", "walked", "walking", "run", "ran", "running", "play", "played", "playing", "jog", "jogged", "training", "trained", "exercise", "steps")) {
            val actType = when {
                has(t, "walk", "walked", "walking") -> "Walk"
                has(t, "run", "ran", "running", "jog", "jogged") -> "Run"
                has(t, "play", "played", "playing") -> "Play"
                has(t, "training", "trained") -> "Training"
                else -> "Other"
            }
            val f = mutableMapOf<String, Any?>(F.ACTIVITY_TYPE to actType)
            var summary = actType
            if (first != null) {
                val u = first.second
                when {
                    u.startsWith("step") -> { f[F.STEPS] = first.first; summary += ", ${fmt(first.first)} steps" }
                    u.startsWith("h") -> { f[F.MINUTES] = first.first * 60; summary += ", ${fmt(first.first * 60)} min" }
                    else -> { f[F.MINUTES] = first.first; summary += ", ${fmt(first.first)} min" }
                }
            }
            nums.firstOrNull { it.second.startsWith("step") }?.let { f[F.STEPS] = it.first }
            if (f[F.MINUTES] == null && f[F.STEPS] == null) return null
            return VoiceDraft(EntryType.ACTIVITY, withCtx(f), pet, "Activity: $summary")
        }

        // feeding
        if (has(t, "ate", "eat", "eats", "eaten", "fed", "feed", "food", "meal", "breakfast", "lunch", "dinner", "kibble", "khana", "khaya", "khilaya")) {
            val grams = when {
                first == null -> null
                first.second.startsWith("k") -> first.first * 1000
                first.second.startsWith("g") -> first.first
                first.second.isEmpty() && first.first >= 10 -> first.first
                else -> null
            } ?: return null
            val meal = when {
                has(t, "breakfast") -> "Breakfast"
                has(t, "lunch") -> "Lunch"
                has(t, "dinner") -> "Dinner"
                has(t, "snack", "treat", "treats") -> "Snack"
                nowHour < 11 -> "Breakfast"
                nowHour < 16 -> "Lunch"
                else -> "Dinner"
            }
            return VoiceDraft(EntryType.FEEDING, withCtx(mapOf(F.MEAL to meal, F.GRAMS to grams)), pet, "Feeding: $meal, ${fmt(grams)} g")
        }
        return null
    }

    private fun scoreWord(t: String, key: String): Int? {
        val idx = t.indexOf(key)
        if (idx < 0) return null
        val after = t.substring(idx + key.length)
        Regex("""\b([1-5])\b""").find(after)?.let { return it.groupValues[1].toInt() }
        return when {
            has(after, "very low", "poor", "none", "no") -> 1
            has(after, "low", "less", "reduced", "bad") -> 2
            has(after, "normal", "okay", "ok", "average", "usual") -> 3
            has(after, "good", "high", "fine", "better") -> 4
            has(after, "excellent", "very high", "great") -> 5
            else -> null
        }
    }

    private fun detectContext(t: String): String? = when {
        has(t, "visitors", "visitor", "guests", "guest") -> "Visitors"
        has(t, "rain", "raining", "thunder") -> "Rain"
        has(t, "new food") -> "New food"
        has(t, "fireworks") -> "Fireworks"
        has(t, "left alone", "alone") -> "Left alone"
        has(t, "vet") -> "Vet visit"
        has(t, "travel", "trip", "car ride") -> "Travel"
        else -> null
    }
}
