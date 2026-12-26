package com.teacher.app.util

import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Decoupage des journees dans le fuseau de l'utilisateur.
 *
 * Diviser simplement un horodatage par 24 h donne le jour **UTC** : en France la
 * journee basculerait alors a 01h ou 02h du matin, ce qui reinitialise le quota
 * de nouveaux mots au mauvais moment et peut casser la serie a tort. Tout ce qui
 * raisonne en « jours » passe donc par ici.
 */
object LocalDay {

    private val DAY_MS = TimeUnit.DAYS.toMillis(1)

    private fun zone(): ZoneId = ZoneId.systemDefault()

    /** Minuit local precedant [now]. */
    fun startOfDay(now: Long): Long =
        Instant.ofEpochMilli(now)
            .atZone(zone())
            .toLocalDate()
            .atStartOfDay(zone())
            .toInstant()
            .toEpochMilli()

    /**
     * Decalage du fuseau, en millisecondes, applicable a [now].
     *
     * Sert a regrouper les revisions par jour cote SQL, ou l'on ne dispose pas
     * du calendrier. Le decalage etant celui de l'instant courant, un changement
     * d'heure peut deplacer d'un jour une revision faite entre minuit et 1 h ;
     * c'est sans consequence pour un compteur de serie.
     */
    fun zoneOffsetMs(now: Long): Long =
        zone().rules.getOffset(Instant.ofEpochMilli(now)).totalSeconds * 1_000L

    /** Numero de jour local, comparable d'un appel a l'autre. */
    fun index(instant: Long): Long = (instant + zoneOffsetMs(instant)) / DAY_MS
}
