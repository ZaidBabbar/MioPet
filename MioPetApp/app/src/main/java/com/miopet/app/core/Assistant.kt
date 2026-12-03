package com.miopet.app.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Rule-based assistant. This class itself never calls a generative model.
 * When it has no answer (intent "fallback") AppViewModel may ask Gemini, see AiPolicy.
 * It matches keywords to a fixed FAQ, a reviewed safety list, or the user's own records.
 */
data class AssistantReply(
    val text: String,
    val bullets: List<String> = emptyList(),
    val intent: String,
    val ruleId: String? = null,
    val offerContact: Boolean = false
)

data class AssistantContext(
    val petName: String,
    val species: Species,
    val entries: List<Entry>,
    val insights: InsightsResult?,
    val now: Long,
    val zone: ZoneId = ZoneId.systemDefault()
)

object Assistant {

    private val urgentMessage = "This may be urgent. Please contact a veterinarian or emergency clinic now."

    fun reply(message: String, ctx: AssistantContext): AssistantReply {
        val raw = message.trim()
        val t = " " + raw.lowercase(Locale.ROOT).replace(Regex("[?!.,]"), " ").replace(Regex("\\s+"), " ") + " "

        // K-01 urgent keywords come first, always
        if (SafetyData.urgentKeywords.any { t.contains(" $it ") || t.contains(it) }) {
            return AssistantReply(
                urgentMessage,
                listOf("Call your vet or the nearest emergency clinic now.", "Tell them what happened and when it started.", "Do not wait for the app."),
                intent = "urgent", ruleId = "K-01"
            )
        }
        if (t.isBlank()) return fallback()

        // greetings / what can you do
        if (Regex("^ (hi|hello|hey|salam|assalam o alaikum|assalamualaikum|hola) ").containsMatchIn(t) && t.trim().split(" ").size <= 3) {
            return AssistantReply(
                "Hi! I'm the MioPet assistant. I can help with how to use the app, look up foods and items that are risky for pets, and answer questions about ${ctx.petName}'s own records.",
                listOf("Try: \"When did ${ctx.petName} last eat?\"", "Try: \"Can my ${ctx.species.label.lowercase()} eat grapes?\"", "Try: \"How do I add a reminder?\""),
                intent = "greeting"
            )
        }
        if (has(t, "what can you do", "who are you", "help me", "what do you do") || t.trim() == "help") {
            return AssistantReply(
                "I'm not a vet. I answer from reviewed information: I can explain the app, check a food-safety list and read back ${ctx.petName}'s records. For other pet-care questions I can use AI (Google Gemini) when it is switched on. I can't diagnose or give medicine doses.",
                intent = "about"
            )
        }

        // chips
        if (has(t, "appetite tips")) return appetiteTips(ctx)
        if (has(t, "normal behaviour", "normal behavior")) return normalBehaviour(ctx)
        if (has(t, "health advice")) return healthAdvice(ctx)

        // safety lookup (S-01)
        val safety = SafetyData.items.firstOrNull { item -> item.keywords.any { k -> Regex("\\b" + Regex.escape(k) + "\\b").containsMatchIn(t) } }
        if (safety != null && (has(t, "eat", "eaten", "ate", "safe", "toxic", "poison", "give", "feed", "lick", "swallow", "chew", "drink", "okay", "ok", "bad", "dangerous", "harm") || t.trim().split(" ").size <= 3)) {
            val rel = if (safety.species == "Dogs and cats" || safety.species.contains(ctx.species.label + "s")) ""
            else " This item is mainly reported as a risk for ${safety.species.lowercase()}, but if in doubt ask a vet."
            return AssistantReply(
                "${safety.name}: ${safety.risk}$rel",
                listOf(safety.advice, "Source: ${safety.source}", "Reviewed: ${safety.reviewedOn}"),
                intent = "safety", ruleId = "S-01"
            )
        }

        // own records
        ownRecords(t, ctx)?.let { return it }

        // FAQ
        for (f in SafetyData.faq) {
            if (f.patterns.any { p -> Regex("\\b" + Regex.escape(p.lowercase()) + "\\b").containsMatchIn(t) }) {
                return AssistantReply(f.answer, intent = "faq:${f.id}", offerContact = f.offerContact)
            }
        }
        return fallback()
    }

    private fun fallback() = AssistantReply(
        "I can't answer that. You can send a message to our team.",
        intent = "fallback", offerContact = true
    )

    private fun has(t: String, vararg words: String) = words.any { t.contains(it) }

    private fun timeText(ts: Long, now: Long, zone: ZoneId): String {
        val d = Instant.ofEpochMilli(ts).atZone(zone)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val time = DateTimeFormatter.ofPattern("h:mm a", Locale.US).format(d)
        return when (d.toLocalDate()) {
            today -> "today at $time"
            today.minusDays(1) -> "yesterday at $time"
            else -> DateTimeFormatter.ofPattern("d MMM", Locale.US).format(d) + " at $time"
        }
    }

    private fun ownRecords(t: String, ctx: AssistantContext): AssistantReply? {
        val e = ctx.entries
        val name = ctx.petName
        val today = dateOf(ctx.now, ctx.zone)

        // eating less / appetite
        if (has(t, "eating less", "eat less", "not eating", "eating much", "lost appetite", "loss of appetite", "appetite", "eating enough", "eating lower", "khana nahi")) {
            return eatingLess(ctx)
        }
        if (has(t, "last eat", "last ate", "last fed", "last meal", "when did") && has(t, "eat", "ate", "fed", "feed", "meal")) {
            val last = e.filter { it.type == EntryType.FEEDING }.maxByOrNull { it.timestamp }
                ?: return AssistantReply("I can't find any feeding entry for $name yet. Tap + and choose Feeding to add one.", intent = "records")
            return AssistantReply(
                "$name was last fed ${timeText(last.timestamp, ctx.now, ctx.zone)}: ${last.str(F.MEAL) ?: "meal"}, ${fmt(last.num(F.GRAMS) ?: 0.0)} g" +
                    (if (last.loggedByName.isNotBlank()) ", logged by ${last.loggedByName}." else "."),
                intent = "records"
            )
        }
        if (has(t, "last walk", "when did") && has(t, "walk")) {
            val last = e.filter { it.type == EntryType.ACTIVITY && it.str(F.ACTIVITY_TYPE).equals("Walk", true) }.maxByOrNull { it.timestamp }
                ?: return AssistantReply("I can't find any walk logged for $name yet.", intent = "records")
            val m = last.num(F.MINUTES)
            return AssistantReply("$name's last walk was ${timeText(last.timestamp, ctx.now, ctx.zone)}" + (if (m != null) " (${fmt(m)} min)." else "."), intent = "records")
        }
        if (has(t, "how many walks", "walks this week", "walks last week", "activity this week")) {
            val from = ctx.now - 7 * DAY_MS
            val acts = e.filter { it.type == EntryType.ACTIVITY && it.timestamp >= from }
            val walks = acts.filter { it.str(F.ACTIVITY_TYPE).equals("Walk", true) }
            val mins = acts.sumOf { it.num(F.MINUTES) ?: 0.0 }
            return AssistantReply(
                "In the last 7 days $name had ${walks.size} walk${if (walks.size == 1) "" else "s"} logged and ${fmt(mins)} minutes of activity in total.",
                intent = "records"
            )
        }
        if (has(t, "water") && has(t, "today", "how much", "drink", "drank")) {
            val ml = e.filter { it.type == EntryType.WATER && it.date(ctx.zone) == today }.sumOf { it.num(F.ML) ?: 0.0 }
            return AssistantReply(
                if (ml > 0) "$name has had ${fmt(ml)} ml of water logged today." else "No water has been logged for $name today.",
                intent = "records"
            )
        }
        if (has(t, "weight", "weigh")) {
            val last = e.filter { it.type == EntryType.HEALTH && it.num(F.WEIGHT) != null }.maxByOrNull { it.timestamp }
                ?: return AssistantReply("No weight has been logged for $name yet.", intent = "records")
            return AssistantReply("$name's last logged weight is ${fmt(last.num(F.WEIGHT)!!)} kg (${timeText(last.timestamp, ctx.now, ctx.zone)}).", intent = "records")
        }
        if (has(t, "medicine", "medication", "tablet", "pill")) {
            val last = e.filter { it.type == EntryType.MEDICATION }.maxByOrNull { it.timestamp }
                ?: return AssistantReply("No medication has been logged for $name yet. I can't give dose advice. Please follow your vet's instructions.", intent = "records")
            return AssistantReply(
                "The last medication entry for $name is ${last.str(F.MED_NAME) ?: "medicine"}, ${if (last.bool(F.TAKEN) == false) "marked not taken" else "marked taken"} ${timeText(last.timestamp, ctx.now, ctx.zone)}. I can't give dose advice. Please follow your vet's instructions.",
                intent = "records"
            )
        }
        if (has(t, "any alert", "my alerts", "current alert", "alerts for", "alerts today", "insight", "anything wrong", "any concern", "concerns", "is he ok", "is she ok")) {
            return alertsSummary(ctx)
        }
        return null
    }

    private fun alertsSummary(ctx: AssistantContext): AssistantReply {
        val ins = ctx.insights
        val list = ins?.alerts?.filter { it.kind != InsightKind.LEARNING } ?: emptyList()
        if (list.isEmpty()) {
            return AssistantReply(
                "I don't see any alerts for ${ctx.petName} right now. This only reflects what has been logged, so keep logging daily. If you are worried, contact your vet.",
                intent = "records"
            )
        }
        return AssistantReply(
            "There ${if (list.size == 1) "is 1 alert" else "are ${list.size} alerts"} for ${ctx.petName}. Open Insights to see the numbers behind each one.",
            list.take(4).map { "${it.title} (${it.ruleId})" } + "If you are worried, contact your vet.",
            intent = "records"
        )
    }

    private fun eatingLess(ctx: AssistantContext): AssistantReply {
        val zone = ctx.zone
        val today = dateOf(ctx.now, zone)
        val feeds = ctx.entries.filter { it.type == EntryType.FEEDING }
        val todayFeeds = feeds.filter { it.date(zone) == today }
        val prevDays = feeds.filter { it.date(zone) < today && it.date(zone) >= today.minusDays(7) }.groupBy { it.date(zone) }
        val lines = mutableListOf<String>()
        val name = ctx.petName
        val intro: String
        if (prevDays.size >= 3) {
            val usualMeals = median(prevDays.values.map { it.size.toDouble() })
            val usualGrams = median(prevDays.values.map { l -> l.sumOf { it.num(F.GRAMS) ?: 0.0 } })
            val gramsToday = todayFeeds.sumOf { it.num(F.GRAMS) ?: 0.0 }
            intro = "$name has had ${todayFeeds.size} meal${if (todayFeeds.size == 1) "" else "s"} (${fmt(gramsToday)} g) logged today. Usually it is ${fmt(usualMeals)} meals (${fmt(usualGrams)} g a day, median of the last days with logs)."
        } else {
            intro = "$name has ${todayFeeds.size} meal${if (todayFeeds.size == 1) "" else "s"} logged today. There are not enough earlier days yet to compare with the usual pattern."
        }
        val bl = ctx.insights?.baselines
        val app = bl?.firstOrNull { it.metric == Metric.APPETITE && it.status != BaselineStatus.INSUFFICIENT }
        if (app != null) lines += "Appetite score: recent ${fmt(app.recent!!)} vs usual ${fmt(app.baseline!!)} (${if (app.status == BaselineStatus.ALERT) "outside" else "within"} the usual range)."
        val act = bl?.firstOrNull { it.metric == Metric.ACTIVITY_MIN && it.status != BaselineStatus.INSUFFICIENT }
        if (act != null) lines += "Activity: ${if (act.status == BaselineStatus.ALERT) "different from" else "within"} ${name}'s usual range."
        val txt = intro + (if (lines.isNotEmpty()) " " + lines.joinToString(" ") else "") +
            " I can't tell why. If it continues, consider contacting a vet."
        return AssistantReply(
            txt,
            listOf("Monitor appetite", "Ensure fresh water", "Avoid sudden diet changes", "Consult a vet if symptoms persist"),
            intent = "records", ruleId = "B-01"
        )
    }

    private fun appetiteTips(ctx: AssistantContext) = AssistantReply(
        "General tips that are not medical advice:",
        listOf(
            "Keep meals at the usual times and in the usual place",
            "Make sure fresh water is always available",
            "Avoid sudden changes to the diet",
            "Log each meal so you can see changes against ${ctx.petName}'s usual pattern",
            "Consult a vet if you are worried or it continues"
        ),
        intent = "tips"
    )

    private fun normalBehaviour(ctx: AssistantContext): AssistantReply {
        val from = ctx.now - 7 * DAY_MS
        val b = ctx.entries.filter { it.type == EntryType.BEHAVIOUR && it.timestamp >= from }
            .groupBy { it.str(F.BEHAVIOUR) ?: "Other" }.map { "${it.key}: ${it.value.size} time${if (it.value.size == 1) "" else "s"} in the last 7 days" }
        return AssistantReply(
            "\"Normal\" is different for every pet, so MioPet compares ${ctx.petName} only with ${ctx.petName}'s own usual pattern, not with other pets.",
            (if (b.isEmpty()) listOf("No behaviour has been logged in the last 7 days.") else b) +
                "If something seems different to you, log it and consider mentioning it to your vet.",
            intent = "tips"
        )
    }

    private fun healthAdvice(ctx: AssistantContext): AssistantReply {
        val ins = ctx.insights?.alerts?.filter { it.kind != InsightKind.LEARNING } ?: emptyList()
        return AssistantReply(
            "I can't give medical advice or diagnose. I can show what you have logged for ${ctx.petName}, and a vet is the right person to ask about health concerns.",
            (if (ins.isEmpty()) listOf("No alerts right now.") else ins.take(3).map { "${it.title} (${it.ruleId})" }) +
                "Open Reports, then Vet Visit Prep, to prepare a summary for your vet.",
            intent = "tips"
        )
    }
}
