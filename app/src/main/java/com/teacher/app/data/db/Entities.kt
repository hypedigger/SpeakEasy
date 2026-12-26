package com.teacher.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Concept français pivot : le même pour toutes les langues. */
@Entity(tableName = "concepts")
data class ConceptEntity(
    @PrimaryKey val id: Int,
    val fr: String,
    val pos: String?,
    val type: String,
    val tags: String,
    /** Rang d'introduction : plus c'est petit, plus le mot est fréquent/utile. */
    val rank: Int,
)

/** Traduction d'un concept dans une langue donnée. */
@Entity(
    tableName = "translations",
    indices = [Index(value = ["conceptId", "lang"], unique = true), Index("lang")],
)
data class TranslationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conceptId: Int,
    val lang: String,
    val text: String,
    val pron: String?,
    val example: String?,
    val exampleFr: String?,
    /** Remarque affichee sous la reponse (ex. la forme du frioulan central). */
    val note: String?,
    /**
     * Ordre d'introduction propre a cette langue : les mots issus de la liste
     * personnelle de l'utilisateur pour cette langue passent avant ceux qui
     * viennent d'une autre liste ou du corpus de frequence.
     */
    val rank: Int,
)

@Entity(
    tableName = "verbs",
    indices = [Index(value = ["conceptId", "lang"], unique = true), Index("lang")],
)
data class VerbEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conceptId: Int,
    val lang: String,
    val infinitive: String,
    val aspect: String?,
    val aspectPair: String?,
    val group: String?,
    val note: String?,
)

@Entity(
    tableName = "conjugations",
    indices = [Index(value = ["verbId", "tense"])],
)
data class ConjugationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val verbId: Long,
    val tense: String,
    val person: String,
    val form: String,
    val position: Int,
)

@Entity(tableName = "grammar_pages", indices = [Index("lang")])
data class GrammarPageEntity(
    @PrimaryKey val id: String,
    val lang: String,
    val title: String,
    val position: Int,
    val category: String,
    val contentMd: String,
    val links: String,
)

/**
 * Progression SRS d'un concept, par langue ET par sens de révision.
 * La clé primaire composite garantit deux lignes indépendantes par mot et langue.
 */
@Entity(tableName = "progress", primaryKeys = ["conceptId", "lang", "direction"])
data class ProgressEntity(
    val conceptId: Int,
    val lang: String,
    val direction: String,
    val box: Int,
    val dueAt: Long,
    val okCount: Int,
    val failCount: Int,
    val lastSeenAt: Long,
)

/** Progression SRS d'un verbe, par temps. */
@Entity(tableName = "verb_progress", primaryKeys = ["verbId", "tense"])
data class VerbProgressEntity(
    val verbId: Long,
    val tense: String,
    val box: Int,
    val dueAt: Long,
    val okCount: Int,
    val failCount: Int,
    val lastSeenAt: Long,
)

/** Journal des révisions, pour les statistiques et la série de jours. */
@Entity(tableName = "review_log")
data class ReviewLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val lang: String,
    val reviewedAt: Long,
    val success: Boolean,
    val kind: String,
)
