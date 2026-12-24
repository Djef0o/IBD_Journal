package fr.ibdjournal.app.domain

import fr.ibdjournal.app.data.model.Stool

/** Bristol 3–4: normal stools. */
private val NORMAL_TYPES = 3..4

/** More stools than this in a day is a sign of its own, even without any other symptom. */
private const val MAX_CALM_STOOLS = 3

/**
 * Whether today can be called calm so far, from the [stools] logged: only normal stools, few of
 * them, and no symptom at all. Never during a flare, nor when nothing was logged: a wrongly
 * reassuring word is worse than none. A false urge or a stool-free day (type 0) is not calm.
 */
fun isCalmSoFar(stools: List<Stool>, ongoingFlare: Boolean): Boolean =
    !ongoingFlare &&
        stools.size in 1..MAX_CALM_STOOLS &&
        stools.all { it.bristolType in NORMAL_TYPES && !it.hasSymptom }

private val Stool.hasSymptom: Boolean
    get() = bloodLevel > 0 || mucusLevel > 0 || painLevel > 0 || fatigueLevel > 0 || urgency || nocturnal
