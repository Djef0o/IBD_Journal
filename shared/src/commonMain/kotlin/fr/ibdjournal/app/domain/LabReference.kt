package fr.ibdjournal.app.domain

import fr.ibdjournal.app.data.model.LabQualifier
import fr.ibdjournal.app.data.model.LabResult
import fr.ibdjournal.app.data.model.LabTest

/** Values printed by the laboratory; a missing bound is not checked (CRP: only a maximum). */
data class ReferenceRange(val low: Double?, val high: Double?)

/** Result outside the laboratory's values, as flagged by its report. */
enum class LabStatus { BELOW, ABOVE }

/** Laboratory values (imported or entered), or null if it gives none: the app provides none. */
fun LabResult.reference(): ReferenceRange? =
    if (referenceLow != null || referenceHigh != null) ReferenceRange(referenceLow, referenceHigh) else null

/**
 * Where a result falls on a scale from 0 to 1 drawn around the laboratory's values: the band
 * [low]..[high] and the marker [value], held at the end of the scale when far outside.
 */
data class RangePosition(val low: Float, val high: Float, val value: Float)

/**
 * Same band for every test with the same kind of bounds, so that rows compare at a glance: the
 * middle third between two bounds, a half with only one. Null without usable laboratory values.
 */
fun LabResult.rangePosition(): RangePosition? {
    val range = reference() ?: return null
    val low = range.low
    val high = range.high
    val (from, to) = when {
        low != null && high != null -> (2 * low - high) to (2 * high - low)
        high != null -> 0.0 to 2 * high
        else -> 0.0 to 2 * low!!
    }
    if (to <= from) return null
    fun position(value: Double) = ((value - from) / (to - from)).coerceIn(0.0, 1.0).toFloat()
    return RangePosition(
        low = low?.let(::position) ?: 0f,
        high = high?.let(::position) ?: 1f,
        value = position(value),
    )
}

/** Latest result of [test] carrying laboratory values; on equal dates, the last entered. */
fun List<LabResult>.latestWithReference(test: LabTest): LabResult? =
    filter { it.test == test && it.reference() != null }
        .maxWithOrNull(compareBy<LabResult> { it.date }.thenBy { it.id })

/**
 * Position relative to the laboratory's values; null if inside or without laboratory values.
 * A threshold ("< 1") only says on one side where the value is: "< 1" is never above,
 * "> 300" never below; it is only flagged if the threshold itself is outside the values.
 */
fun LabResult.status(): LabStatus? {
    val range = reference() ?: return null
    val low = range.low
    val high = range.high
    return when {
        qualifier != LabQualifier.ABOVE && low != null && value < low -> LabStatus.BELOW
        qualifier == LabQualifier.BELOW && low != null && value <= low -> LabStatus.BELOW
        qualifier != LabQualifier.BELOW && high != null && value > high -> LabStatus.ABOVE
        qualifier == LabQualifier.ABOVE && high != null && value >= high -> LabStatus.ABOVE
        else -> null
    }
}
