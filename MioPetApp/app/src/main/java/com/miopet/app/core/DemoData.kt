package com.miopet.app.core

import java.time.LocalDate
import java.time.ZoneId
import java.util.Random

data class DemoDone(val reminderRef: String, val dayKey: String, val timestamp: Long)

data class DemoPet(
    val pet: Pet,
    val entries: List<Entry>,
    val reminders: List<Reminder>,
    val done: List<DemoDone>,
    val stock: FoodStock,
    val extraMembers: Map<String, Pair<String, Role>> = emptyMap()
)

/**
 * 30 days of sample data for one dog (Milo) and one cat (Luna).
 * Milo's last 4 days deliberately show lower activity, appetite and energy, scratching is logged 4 times in 7 days,
 * and "Visitors" is followed by "Hiding" on 3 of 4 occasions, so alerts B-01, R-01, R-02, P-01 and F-01 can be demonstrated.
 * Luna has a daily supplement reminder (R-03 can be shown when it is overdue).
 * A feeding entry by "Sam (demo)" 40 minutes ago lets the duplicate-care warning (D-01) be shown.
 */
object DemoData {

    fun build(now: Long, zone: ZoneId = ZoneId.systemDefault()): List<DemoPet> {
        val today = dateOf(now, zone)
        return listOf(milo(now, today, zone), luna(now, today, zone))
    }

    /**
     * Six extra pets with 60 days of SYNTHETIC history each (about 2,500 records), for testing on a phone.
     * Every pet is labelled "Test:" and "Synthetic test data". The history ends yesterday at 23:30 so that
     * "today" is empty and no half-logged day disturbs the result. The expected alert is in the pet's name.
     */
    fun buildTestSet(now: Long, zone: ZoneId = ZoneId.systemDefault()): List<DemoPet> {
        val genNow = dateOf(now, zone).minusDays(1).atTime(23, 30).atZone(zone).toInstant().toEpochMilli()
        val plan = listOf(
            Triple("STABLE_DOG", "Stable dog (no alert expected)", 101),
            Triple("ACTIVITY_DROP", "Activity drop (B-01)", 102),
            Triple("LOW_ACT_APPETITE", "Low activity + appetite (R-01)", 103),
            Triple("SCRATCH_3PLUS", "Scratching (R-02)", 104),
            Triple("FOOD_CRITICAL", "Food almost out (F-01)", 105),
            Triple("PATTERN_YES", "Visitors then hiding (P-01)", 106)
        )
        val specs = SyntheticData.scenarios()
        return plan.map { (id, label, seed) ->
            val c = SyntheticData.generateAt(specs.first { it.id == id }, seed, zone, genNow)
            DemoPet(
                pet = Pet(
                    name = "Test: $label", species = c.species, breed = "Synthetic test data",
                    birthYear = dateOf(now, zone).year - 3, weightKg = if (c.species == Species.DOG) 22.0 else 4.2,
                    allergies = "Synthetic test data, not a real animal", isDemo = true
                ),
                entries = c.entries, reminders = c.reminders, done = emptyList(),
                stock = c.stock ?: FoodStock(bagKg = 8.0, startMillis = genNow - 10 * DAY_MS, gramsPerMeal = 150.0, mealsPerDay = 2)
            )
        }
    }

    private fun ts(date: LocalDate, h: Int, m: Int, zone: ZoneId): Long =
        date.atTime(h, m).atZone(zone).toInstant().toEpochMilli()

    private fun milo(now: Long, today: LocalDate, zone: ZoneId): DemoPet {
        val rnd = Random(42)
        val list = mutableListOf<Entry>()
        fun add(type: EntryType, date: LocalDate, h: Int, m: Int, fields: Map<String, Any?>, by: String = "", byName: String = "") {
            val t = ts(date, h, m, zone)
            if (t <= now) list += Entry(type = type, timestamp = t, loggedBy = by, loggedByName = byName, fields = fields)
        }
        for (d in 29 downTo 0) {
            val date = today.minusDays(d.toLong())
            val low = d <= 3
            // activity: morning walk and evening walk
            val morning = if (low) (10 + (3 - d) * 2 - 6).coerceAtLeast(8) else 40 + rnd.nextInt(17) - 8
            add(EntryType.ACTIVITY, date, 7, 30, mapOf(F.ACTIVITY_TYPE to "Walk", F.MINUTES to morning.toDouble(), F.STEPS to morning * 95.0))
            if (!low) {
                val evening = 20 + rnd.nextInt(11) - 5
                add(EntryType.ACTIVITY, date, 18, 30, mapOf(F.ACTIVITY_TYPE to "Play", F.MINUTES to evening.toDouble(), F.STEPS to evening * 80.0))
            }
            // feeding
            if (low) {
                add(EntryType.FEEDING, date, 8, 0, mapOf(F.MEAL to "Breakfast", F.GRAMS to 100.0))
                add(EntryType.FEEDING, date, 19, 0, mapOf(F.MEAL to "Dinner", F.GRAMS to 80.0))
            } else {
                add(EntryType.FEEDING, date, 8, 0, mapOf(F.MEAL to "Breakfast", F.GRAMS to 150.0))
                add(EntryType.FEEDING, date, 13, 0, mapOf(F.MEAL to "Lunch", F.GRAMS to 150.0))
                add(EntryType.FEEDING, date, 19, 0, mapOf(F.MEAL to "Dinner", F.GRAMS to 150.0))
            }
            // water
            add(EntryType.WATER, date, 7, 45, mapOf(F.ML to (280 + rnd.nextInt(41)).toDouble()))
            add(EntryType.WATER, date, 18, 0, mapOf(F.ML to (420 + rnd.nextInt(61)).toDouble()))
            // health check
            val health = mutableMapOf<String, Any?>(
                F.APPETITE to if (low) 2.0 else if (d % 3 == 0) 5.0 else 4.0,
                F.ENERGY to if (low) 2.0 else 4.0
            )
            if (d % 3 == 0) {
                health[F.WEIGHT] = 26.0 + (29 - d) * 0.0138
                health[F.BODY_CONDITION] = "Ideal"
            }
            add(EntryType.HEALTH, date, 9, 0, health)
        }
        // scratching 4 times in the last 7 days
        for (d in listOf(6, 4, 2, 1)) add(EntryType.BEHAVIOUR, today.minusDays(d.toLong()), 21, 0, mapOf(F.BEHAVIOUR to "Scratching"))
        // visitors -> hiding next day on 3 of 4 occasions
        for (d in listOf(25, 18, 11, 5)) {
            add(EntryType.NOTE, today.minusDays(d.toLong()), 19, 0, mapOf(F.TEXT to "Guests visited in the evening", F.CONTEXT to "Visitors"))
        }
        for (d in listOf(24, 17, 10)) add(EntryType.BEHAVIOUR, today.minusDays(d.toLong()), 10, 0, mapOf(F.BEHAVIOUR to "Hiding"))
        // another family member fed a snack 40 minutes ago (for the duplicate-care warning)
        list += Entry(
            type = EntryType.FEEDING, timestamp = now - 40 * 60_000L, loggedBy = "demo_sam", loggedByName = "Sam (demo)",
            fields = mapOf(F.MEAL to "Snack", F.GRAMS to 20.0)
        )

        val reminders = listOf(
            Reminder(id = "r1", title = "Breakfast", type = ReminderType.FEEDING, hour = 8, minute = 0, repeat = Repeat.DAILY, assignedToName = "Anyone"),
            Reminder(id = "r2", title = "Evening walk", type = ReminderType.WALK, hour = 19, minute = 30, repeat = Repeat.DAILY, assignedToName = "Anyone"),
            Reminder(id = "r3", title = "Deworming medicine", type = ReminderType.MEDICATION, hour = 20, minute = 0, repeat = Repeat.ONCE,
                onceDate = startOfDayMillis(today, zone), assignedToName = "Owner")
        )
        val checkupYear = if (LocalDate.of(today.year, 6, 2).isAfter(today)) today.year - 1 else today.year
        val pet = Pet(
            name = "Milo", species = Species.DOG, breed = "Golden Retriever", birthYear = today.year - 2, weightKg = 26.4,
            lastCheckupMillis = ts(LocalDate.of(checkupYear, 6, 2), 10, 0, zone), lastCheckupClinic = "Vet Clinic",
            vetName = "Vet Clinic (demo)", vetPhone = "+60 3-0000 0000", allergies = "None known", isDemo = true
        )
        return DemoPet(
            pet, list, reminders, emptyList(),
            FoodStock(bagKg = 8.0, startMillis = now - 14 * DAY_MS, gramsPerMeal = 150.0, mealsPerDay = 3),
            mapOf("demo_sam" to ("Sam (demo)" to Role.EDITOR))
        )
    }

    private fun luna(now: Long, today: LocalDate, zone: ZoneId): DemoPet {
        val rnd = Random(7)
        val list = mutableListOf<Entry>()
        val done = mutableListOf<DemoDone>()
        fun add(type: EntryType, date: LocalDate, h: Int, m: Int, fields: Map<String, Any?>) {
            val t = ts(date, h, m, zone)
            if (t <= now) list += Entry(type = type, timestamp = t, fields = fields)
        }
        for (d in 29 downTo 0) {
            val date = today.minusDays(d.toLong())
            add(EntryType.ACTIVITY, date, 17, 0, mapOf(F.ACTIVITY_TYPE to "Play", F.MINUTES to (20 + rnd.nextInt(11) - 5).toDouble()))
            add(EntryType.FEEDING, date, 7, 30, mapOf(F.MEAL to "Breakfast", F.GRAMS to 60.0))
            add(EntryType.FEEDING, date, 18, 30, mapOf(F.MEAL to "Dinner", F.GRAMS to 60.0))
            add(EntryType.WATER, date, 10, 0, mapOf(F.ML to (150 + rnd.nextInt(51)).toDouble()))
            val health = mutableMapOf<String, Any?>(F.APPETITE to 4.0, F.ENERGY to 4.0)
            if (d % 4 == 0) {
                health[F.WEIGHT] = 4.2 + (rnd.nextInt(5) - 2) * 0.02
                health[F.BODY_CONDITION] = "Ideal"
            }
            add(EntryType.HEALTH, date, 9, 0, health)
            if (d >= 1) {
                add(EntryType.MEDICATION, date, 6, 15, mapOf(F.MED_NAME to "Vitamin supplement", F.TAKEN to true))
                done += DemoDone("r1", date.toString(), ts(date, 6, 15, zone))
            }
        }
        val reminders = listOf(
            Reminder(id = "r1", title = "Vitamin supplement", type = ReminderType.MEDICATION, hour = 6, minute = 0, repeat = Repeat.DAILY, assignedToName = "Owner"),
            Reminder(id = "r2", title = "Dinner", type = ReminderType.FEEDING, hour = 18, minute = 30, repeat = Repeat.DAILY, assignedToName = "Anyone")
        )
        val pet = Pet(
            name = "Luna", species = Species.CAT, breed = "Domestic Shorthair", birthYear = today.year - 3, weightKg = 4.2,
            vetName = "Vet Clinic (demo)", vetPhone = "+60 3-0000 0000", allergies = "None known", isDemo = true
        )
        return DemoPet(pet, list, reminders, done, FoodStock(bagKg = 4.0, startMillis = now - 10 * DAY_MS, gramsPerMeal = 60.0, mealsPerDay = 2))
    }
}
