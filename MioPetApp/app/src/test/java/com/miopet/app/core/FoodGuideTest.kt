package com.miopet.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FoodGuideTest {
    @Test fun rerFormula() {
        assertEquals(70.0, FoodGuide.rer(1.0), 0.001)
        assertEquals(394.0, FoodGuide.rer(10.0), 1.0)
    }

    @Test fun adultNeuteredDog() {
        val p = FoodGuide.plan(Species.DOG, 10.0, 2020, 2026, true, Activity.NORMAL, "Ideal", 3500, null)!!
        assertEquals(1.6, p.factor, 0.001)
        assertEquals(630, p.dailyKcal)            // 393.7 x 1.6
        assertEquals(162, p.dailyGrams)           // 630 x 0.9 / 3500 x 1000
        assertEquals(2, p.mealsPerDay)
        assertEquals(81, p.gramsPerMeal)
        assertTrue(!p.kcalAssumed)
    }

    @Test fun neuteredIndoorCatLowActivity() {
        val p = FoodGuide.plan(Species.CAT, 4.0, 2021, 2026, true, Activity.LOW, null, null, 3)!!
        assertEquals(1.0, p.factor, 0.001)
        assertTrue(p.kcalAssumed)
        assertEquals(3800, p.kcalPerKg)
        assertEquals(3, p.mealsPerDay)
    }

    @Test fun overweightUsesWeightLossLevel() {
        assertEquals(1.0, FoodGuide.plan(Species.DOG, 20.0, 2019, 2026, false, Activity.HIGH, "Overweight", null, null)!!.factor, 0.001)
        assertEquals(0.8, FoodGuide.plan(Species.CAT, 6.0, 2019, 2026, true, Activity.NORMAL, "Overweight", null, null)!!.factor, 0.001)
    }

    @Test fun puppyAndKitten() {
        val pup = FoodGuide.plan(Species.DOG, 5.0, 2026, 2026, null, Activity.NORMAL, null, null, null)!!
        assertEquals(2.5, pup.factor, 0.001); assertEquals(3, pup.mealsPerDay)
        assertEquals(4, FoodGuide.plan(Species.CAT, 1.5, 2026, 2026, null, Activity.NORMAL, null, null, null)!!.mealsPerDay)
    }

    @Test fun noWeightNoPlan() {
        assertNull(FoodGuide.plan(Species.DOG, null, 2020, 2026, true, Activity.NORMAL, null, null, null))
    }

    @Test fun allergiesTip() {
        val p = FoodGuide.plan(Species.DOG, 8.0, 2020, 2026, true, Activity.NORMAL, null, null, null, allergies = "chicken")!!
        assertTrue(p.tips.any { it.contains("chicken") })
    }

    @Test fun listsHaveKeyToxicItems() {
        assertTrue(FoodGuide.dogFoods.any { it.name.startsWith("Grapes") && it.verdict == FoodVerdict.TOXIC })
        assertTrue(FoodGuide.catFoods.any { it.name.startsWith("Lilies") && it.verdict == FoodVerdict.TOXIC })
        assertTrue(FoodGuide.catFoods.any { it.name == "Dog food" && it.verdict == FoodVerdict.AVOID })
    }
}
