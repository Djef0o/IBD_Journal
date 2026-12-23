package fr.ibdjournal.app.domain

import fr.ibdjournal.app.data.model.Meal
import fr.ibdjournal.app.data.model.MealType

/** Days searched for meals to log again. */
const val RECENT_MEAL_DAYS = 60

/**
 * Meals worth logging again as [type]: the latest of that type first, then the latest of the
 * others, each content once. A meal with only a photo is left out: the photo shows one plate,
 * there is nothing to copy.
 */
fun recentMeals(meals: List<Meal>, type: MealType, limit: Int = 4): List<Meal> = meals
    .filter { it.description.isNotBlank() || it.product != null }
    .sortedWith(
        compareByDescending<Meal> { it.type == type }
            .thenByDescending { it.date }
            .thenByDescending { it.id }
    )
    .distinctBy { it.description.trim().lowercase() to it.product?.barcode }
    .take(limit)
