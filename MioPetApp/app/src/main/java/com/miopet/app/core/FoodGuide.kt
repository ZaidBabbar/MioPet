package com.miopet.app.core

import kotlin.math.pow
import kotlin.math.roundToInt

/** How safe a food is for a pet. */
enum class FoodVerdict(val label: String, val emoji: String) {
    HEALTHY("Healthy", "✅"),
    LIMIT("Small amounts only", "🟡"),
    AVOID("Avoid", "🟠"),
    TOXIC("Toxic - never give", "⛔")
}

data class FoodItem(val name: String, val verdict: FoodVerdict, val note: String, val source: String)

/** Activity levels the owner can pick in the pet profile. */
object Activity {
    const val LOW = "Low"
    const val NORMAL = "Normal"
    const val HIGH = "High"
    val all = listOf(LOW, NORMAL, HIGH)
}

/** Daily feeding suggestion for one pet. All numbers are starting estimates, not a prescription. */
data class FeedingPlan(
    val weightKg: Double,
    val lifeStage: String,
    val rerKcal: Double,
    val factor: Double,
    val factorReason: String,
    val dailyKcal: Int,
    val treatKcal: Int,
    val kcalPerKg: Int,
    val kcalAssumed: Boolean,
    val dailyGrams: Int,
    val mealsPerDay: Int,
    val gramsPerMeal: Int,
    val tips: List<String>
)

/**
 * Food guide (fixed, reviewed lists) and feeding estimate.
 * Formula: Resting Energy Requirement RER = 70 x (body weight kg)^0.75, then multiplied by a life-stage factor
 * (factors as commonly published in WSAVA / AAHA nutrition guidance). Re-check sources before submission.
 */
object FoodGuide {
    const val REVIEWED = "2026-11"
    private const val ASPCA = "ASPCA Animal Poison Control"
    private const val VET = "WSAVA / AAHA nutrition guidance"
    private const val AKC = "AKC / ASPCA safe-food lists"

    const val DEFAULT_DOG_KCAL_PER_KG = 3500
    const val DEFAULT_CAT_KCAL_PER_KG = 3800
    const val TREAT_SHARE = 0.10

    const val DISCLAIMER =
        "Starting estimate from a standard veterinary formula, not a prescription. Every pet is different: " +
            "check the feeding guide on your food bag, weigh food with a kitchen scale, re-check weight every 2-4 weeks and ask your vet."

    val dogFoods = listOf(
        FoodItem("Complete & balanced dog food", FoodVerdict.HEALTHY, "Main diet. Choose one labelled \"complete and balanced\" for your dog's life stage (puppy, adult, senior).", VET),
        FoodItem("Plain cooked chicken or turkey", FoodVerdict.HEALTHY, "No bones, skin, salt, onion or garlic.", AKC),
        FoodItem("Plain cooked rice", FoodVerdict.HEALTHY, "Plain, no oil or spices. Useful mixed with chicken.", AKC),
        FoodItem("Carrots", FoodVerdict.HEALTHY, "Raw or cooked, cut into small pieces.", AKC),
        FoodItem("Green beans", FoodVerdict.HEALTHY, "Plain, no salt.", AKC),
        FoodItem("Pumpkin (plain, cooked)", FoodVerdict.HEALTHY, "Plain pumpkin only, not pie filling.", AKC),
        FoodItem("Apple slices", FoodVerdict.HEALTHY, "Remove the seeds and core.", AKC),
        FoodItem("Blueberries", FoodVerdict.HEALTHY, "A few as a treat.", AKC),
        FoodItem("Cooked egg", FoodVerdict.HEALTHY, "Fully cooked, plain.", AKC),
        FoodItem("Watermelon", FoodVerdict.HEALTHY, "Seedless, no rind.", AKC),
        FoodItem("Plain cooked fish (boneless)", FoodVerdict.HEALTHY, "Salmon or white fish, cooked, all bones removed.", AKC),
        FoodItem("Peanut butter", FoodVerdict.LIMIT, "Only xylitol-free, unsalted, a small spoon.", AKC),
        FoodItem("Cheese", FoodVerdict.LIMIT, "Small pieces. High in fat; some dogs get an upset stomach.", AKC),
        FoodItem("Plain yogurt", FoodVerdict.LIMIT, "Unsweetened, no xylitol, small amount.", AKC),
        FoodItem("Banana", FoodVerdict.LIMIT, "A few slices; high in sugar.", AKC),
        FoodItem("Cooked bones", FoodVerdict.AVOID, "Can splinter and injure the mouth or gut.", AKC),
        FoodItem("Fatty meat, skin and trimmings", FoodVerdict.AVOID, "Can upset the stomach and may lead to pancreatitis.", AKC),
        FoodItem("Salty snacks (chips, crackers)", FoodVerdict.AVOID, "Too much salt.", ASPCA),
        FoodItem("Milk and ice cream", FoodVerdict.AVOID, "Many dogs cannot digest lactose well.", ASPCA),
        FoodItem("Raw bread dough", FoodVerdict.AVOID, "Rises in the stomach and produces alcohol.", ASPCA),
        FoodItem("Avocado", FoodVerdict.AVOID, "The pit can block the gut; skin and leaves are a concern.", ASPCA),
        FoodItem("Chocolate", FoodVerdict.TOXIC, "Contains theobromine. Dark and baking chocolate are the most dangerous.", ASPCA),
        FoodItem("Grapes and raisins", FoodVerdict.TOXIC, "Can cause kidney failure, even in small amounts.", ASPCA),
        FoodItem("Onion, garlic, leeks, chives", FoodVerdict.TOXIC, "Raw, cooked or powdered. Damages red blood cells.", ASPCA),
        FoodItem("Xylitol (sugar-free gum, sweets, some peanut butters)", FoodVerdict.TOXIC, "Can cause a sudden drop in blood sugar and liver damage.", ASPCA),
        FoodItem("Macadamia nuts", FoodVerdict.TOXIC, "Weakness, vomiting, trembling.", ASPCA),
        FoodItem("Alcohol", FoodVerdict.TOXIC, "Never give any amount.", ASPCA),
        FoodItem("Coffee, tea, energy drinks (caffeine)", FoodVerdict.TOXIC, "Restlessness, fast heart rate, tremors.", ASPCA)
    )

    val catFoods = listOf(
        FoodItem("Complete & balanced cat food", FoodVerdict.HEALTHY, "Main diet. Cats need meat-based food with taurine. Choose \"complete and balanced\" for the life stage (kitten, adult, senior).", VET),
        FoodItem("Wet cat food", FoodVerdict.HEALTHY, "Helps cats drink enough water. Many owners mix wet and dry.", VET),
        FoodItem("Plain cooked chicken or turkey", FoodVerdict.HEALTHY, "No bones, skin or seasoning. Small pieces as a treat.", AKC),
        FoodItem("Cooked egg", FoodVerdict.HEALTHY, "Fully cooked, plain, small amount.", AKC),
        FoodItem("Plain cooked fish (boneless)", FoodVerdict.LIMIT, "Occasional treat only, all bones removed.", AKC),
        FoodItem("Tuna", FoodVerdict.LIMIT, "In water, not oil or brine. Occasional only; too much is unbalanced.", AKC),
        FoodItem("Plain cooked pumpkin", FoodVerdict.LIMIT, "A teaspoon now and then.", AKC),
        FoodItem("Cat treats", FoodVerdict.LIMIT, "Keep treats to about 10% of daily calories.", VET),
        FoodItem("Milk and dairy", FoodVerdict.AVOID, "Most adult cats are lactose intolerant: diarrhoea and upset stomach.", ASPCA),
        FoodItem("Dog food", FoodVerdict.AVOID, "Does not have enough taurine and protein for cats.", VET),
        FoodItem("Raw fish, raw meat, raw egg", FoodVerdict.AVOID, "Risk of bacteria; raw fish can destroy vitamin B1.", ASPCA),
        FoodItem("Cooked bones", FoodVerdict.AVOID, "Can splinter.", AKC),
        FoodItem("Vegetarian or vegan diet", FoodVerdict.AVOID, "Cats must eat meat to stay healthy.", VET),
        FoodItem("Fatty trimmings and salty snacks", FoodVerdict.AVOID, "Stomach upset, too much salt.", ASPCA),
        FoodItem("Lilies (plant, flowers, pollen, vase water)", FoodVerdict.TOXIC, "Even a little can cause kidney failure in cats. Emergency.", ASPCA),
        FoodItem("Onion, garlic, chives", FoodVerdict.TOXIC, "Raw, cooked or powdered. Damages red blood cells.", ASPCA),
        FoodItem("Chocolate", FoodVerdict.TOXIC, "Contains theobromine and caffeine.", ASPCA),
        FoodItem("Grapes and raisins", FoodVerdict.TOXIC, "Possible kidney damage.", ASPCA),
        FoodItem("Alcohol", FoodVerdict.TOXIC, "Never give any amount.", ASPCA),
        FoodItem("Coffee, tea, energy drinks (caffeine)", FoodVerdict.TOXIC, "Restlessness, fast heart rate, tremors.", ASPCA),
        FoodItem("Paracetamol and human painkillers", FoodVerdict.TOXIC, "Not food, but a common poisoning. Never give human medicine.", ASPCA)
    )

    fun foods(species: Species): List<FoodItem> = if (species == Species.CAT) catFoods else dogFoods

    fun rer(weightKg: Double): Double = 70.0 * weightKg.pow(0.75)

    /**
     * Daily feeding estimate. Returns null when the weight is missing.
     * [bodyCondition] is the owner's latest note ("Underweight" / "Ideal" / "Overweight"), [neutered] null = unknown.
     */
    fun plan(
        species: Species,
        weightKg: Double?,
        birthYear: Int?,
        nowYear: Int,
        neutered: Boolean?,
        activity: String,
        bodyCondition: String?,
        kcalPerKg: Int?,
        mealsPerDay: Int?,
        allergies: String = ""
    ): FeedingPlan? {
        val w = weightKg?.takeIf { it > 0 } ?: return null
        val age = birthYear?.let { (nowYear - it).coerceAtLeast(0) }
        val young = age == 0
        val senior = age != null && age >= (if (species == Species.CAT) 11 else 8)
        val cat = species == Species.CAT

        var factor: Double
        val reasons = mutableListOf<String>()
        val stage: String
        if (young) {
            factor = 2.5
            stage = if (cat) "Kitten (growing)" else "Puppy (growing)"
            reasons += "growing"
        } else {
            stage = if (senior) "Senior" else "Adult"
            factor = when {
                cat && neutered == false -> 1.4
                cat -> 1.2
                neutered == false -> 1.8
                else -> 1.6
            }
            reasons += when (neutered) {
                true -> "neutered/spayed"
                false -> "not neutered"
                null -> "neutered status unknown (neutered value used)"
            }
            when (activity) {
                Activity.LOW -> { factor -= 0.2; reasons += "low activity" }
                Activity.HIGH -> { factor += if (cat) 0.2 else 0.4; reasons += "high activity" }
                else -> reasons += "normal activity"
            }
            if (senior && activity != Activity.HIGH) { factor -= 0.1; reasons += "senior" }
            when (bodyCondition) {
                "Overweight" -> { factor = if (cat) 0.8 else 1.0; reasons.clear(); reasons += "logged as overweight (weight-loss level)" }
                "Underweight" -> { factor += 0.2; reasons += "logged as underweight" }
            }
        }
        factor = (factor * 10).roundToInt() / 10.0

        val r = rer(w)
        val daily = r * factor
        val assumed = kcalPerKg == null || kcalPerKg <= 0
        val density = if (assumed) (if (cat) DEFAULT_CAT_KCAL_PER_KG else DEFAULT_DOG_KCAL_PER_KG) else kcalPerKg!!
        val foodKcal = daily * (1 - TREAT_SHARE)
        val grams = foodKcal / density * 1000
        val meals = (mealsPerDay?.takeIf { it in 1..6 }) ?: when {
            young && cat -> 4
            young -> 3
            else -> 2
        }

        val tips = mutableListOf<String>()
        tips += "Pick food labelled \"complete and balanced\" for ${stage.lowercase().substringBefore(" (")}s."
        if (cat) {
            tips += "Cats need meat-based food with taurine. Wet food helps them drink enough water."
            tips += "Fresh water every day; many cats like a water fountain."
        } else {
            tips += "Fresh water always available, more after walks and on hot days."
        }
        tips += "Change food slowly: mix new with old over about 7 days."
        tips += "Treats should stay under about 10% of daily calories (about ${(daily * TREAT_SHARE).roundToInt()} kcal)."
        if (assumed) tips += "Enter the calories from your food bag (kcal per kg) in the pet profile for a more accurate amount."
        if (young) tips += "Growing pets change fast. Follow the puppy/kitten food bag and ask your vet at each check-up."
        if (bodyCondition == "Overweight") tips += "Ask your vet for a weight-loss plan before cutting food a lot."
        if (allergies.isNotBlank()) tips += "Check every ingredient list for: $allergies."

        return FeedingPlan(
            weightKg = w, lifeStage = stage, rerKcal = r, factor = factor, factorReason = reasons.joinToString(", "),
            dailyKcal = daily.roundToInt(), treatKcal = (daily * TREAT_SHARE).roundToInt(), kcalPerKg = density, kcalAssumed = assumed,
            dailyGrams = grams.roundToInt(), mealsPerDay = meals, gramsPerMeal = (grams / meals).roundToInt(), tips = tips
        )
    }
}
