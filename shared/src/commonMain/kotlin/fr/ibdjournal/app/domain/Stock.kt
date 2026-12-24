package fr.ibdjournal.app.domain

import fr.ibdjournal.app.data.model.DoseStatus
import fr.ibdjournal.app.data.model.Medication
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime
import kotlinx.datetime.plus

/**
 * Change of the intakes left when a dose goes from [previous] to [new] (null: no confirmation):
 * -1 when it becomes taken, +1 when a taken dose is undone or changed to missed, 0 otherwise.
 * A scheduled dose nobody confirmed never counts as taken.
 */
fun stockDelta(previous: DoseStatus?, new: DoseStatus?): Int =
    (if (previous == DoseStatus.TAKEN) 1 else 0) - (if (new == DoseStatus.TAKEN) 1 else 0)

/**
 * Last reorder alert of a treatment whose stock is counted: its time ([at] null: given at an
 * unknown time) and the lowest number of intakes left seen since it was set.
 */
data class RefillAlert(val stock: Int, val at: LocalDateTime?)

/** True once [last] has been given for the current box: only a stock that rises makes room for another. */
fun Medication.refillAlertGiven(last: RefillAlert?, now: LocalDateTime): Boolean {
    val left = stockDoses?.takeIf { hasCountedStock } ?: return false
    return last != null && left <= last.stock && (last.at == null || last.at <= now)
}

/**
 * Reorder alert to set at [now], or null. With a counted stock, one per box: the planned alert, or
 * the next dose hour when that moment is already past (stock entered late, dose taken early).
 */
fun Medication.refillAlertAt(last: RefillAlert?, now: LocalDateTime): LocalDateTime? {
    if (!refillAlert || refillAlertGiven(last, now)) return null
    nextRefillAlert(now)?.let { return it }
    if (!hasCountedStock) return null
    val today = now.date.atTime(schedule.hour, schedule.minute)
    return if (today > now) today else now.date.plus(1, DateTimeUnit.DAY).atTime(today.time)
}

/** True when [after] has just fallen to its low-stock threshold or below, from above it. */
fun crossedLowStock(before: Medication?, after: Medication): Boolean =
    after.isLowStock && before?.stockDoses != null && !before.isLowStock
