package com.teacher.app.data.repo

import com.teacher.app.data.db.CardRow
import com.teacher.app.data.db.GrammarPageEntity
import com.teacher.app.data.db.ProgressEntity
import com.teacher.app.data.db.ReviewLogEntity
import com.teacher.app.data.db.TeacherDatabase
import com.teacher.app.data.db.VerbRow
import com.teacher.app.data.db.VerbProgressEntity
import com.teacher.app.data.model.Direction
import com.teacher.app.data.model.ItemType
import com.teacher.app.data.model.Language
import com.teacher.app.data.model.ReviewCard
import com.teacher.app.data.model.Tense
import com.teacher.app.data.model.VerbCard
import com.teacher.app.srs.Leitner
import com.teacher.app.util.LocalDay
import kotlinx.coroutines.flow.Flow

/**
 * Point d'entree unique pour lire le contenu et enregistrer la progression.
 *
 * Une session melange les cartes en retard (prioritaires) et un nombre limite
 * de nouveautes : c'est ce plafond quotidien qui evite la noyade et fait
 * l'efficacite d'un systeme de repetition espacee.
 */
class TeacherRepository(private val db: TeacherDatabase) {

    private val content = db.contentDao()
    private val review = db.reviewDao()
    private val verbs = db.verbReviewDao()

    // ------------------------------------------------------------------
    // Vocabulaire et phrases
    // ------------------------------------------------------------------

    suspend fun buildSession(
        language: Language,
        direction: Direction,
        type: ItemType,
        sessionSize: Int,
        newPerDay: Int,
        now: Long = System.currentTimeMillis(),
    ): List<ReviewCard> {
        val due = review.dueCards(language.code, direction.code, type.code, now, sessionSize)

        val alreadyStarted = review.newStartedSince(language.code, direction.code, startOfDay(now))
        val newAllowance = (newPerDay - alreadyStarted)
            .coerceAtLeast(0)
            .coerceAtMost(sessionSize - due.size)

        val fresh = if (newAllowance > 0) {
            review.newCards(language.code, direction.code, type.code, newAllowance)
        } else {
            emptyList()
        }

        return (due + fresh).map { it.toCard(direction) }
    }

    suspend fun answer(
        language: Language,
        direction: Direction,
        conceptId: Int,
        success: Boolean,
        now: Long = System.currentTimeMillis(),
    ) {
        val current = review.progress(conceptId, language.code, direction.code)
        val outcome = Leitner.apply(success, current?.box ?: 0, now)
        review.upsertProgress(
            ProgressEntity(
                conceptId = conceptId,
                lang = language.code,
                direction = direction.code,
                box = outcome.box,
                dueAt = outcome.dueAt,
                okCount = (current?.okCount ?: 0) + if (success) 1 else 0,
                failCount = (current?.failCount ?: 0) + if (success) 0 else 1,
                lastSeenAt = now,
            )
        )
        review.logReview(
            ReviewLogEntity(
                lang = language.code,
                reviewedAt = now,
                success = success,
                kind = "vocab",
            )
        )
    }

    fun dueCount(language: Language, direction: Direction, type: ItemType): Flow<Int> =
        review.dueCount(language.code, direction.code, type.code, System.currentTimeMillis())

    fun totalCards(language: Language, type: ItemType): Flow<Int> =
        review.totalCards(language.code, type.code)

    fun startedCount(language: Language, direction: Direction): Flow<Int> =
        review.startedCount(language.code, direction.code)

    fun masteredCount(language: Language, direction: Direction): Flow<Int> =
        review.masteredCount(language.code, direction.code, Leitner.MASTERED_BOX)

    fun boxDistribution(language: Language, direction: Direction) =
        review.boxDistribution(language.code, direction.code)

    fun activeDays(language: Language): Flow<List<Long>> =
        review.activeDays(language.code, LocalDay.zoneOffsetMs(System.currentTimeMillis()))

    fun reviewsToday(language: Language): Flow<Int> =
        review.reviewsSince(language.code, startOfDay(System.currentTimeMillis()))

    fun weakest(language: Language, limit: Int = 30): Flow<List<CardRow>> =
        review.weakest(language.code, limit)

    suspend fun resetProgress(language: Language) {
        review.resetProgress(language.code)
        review.clearLog(language.code)
        review.resetVerbProgress(language.code)
    }

    // ------------------------------------------------------------------
    // Verbes et conjugaison
    // ------------------------------------------------------------------

    suspend fun buildVerbSession(
        language: Language,
        tense: Tense,
        sessionSize: Int,
        newPerDay: Int,
        now: Long = System.currentTimeMillis(),
    ): List<VerbCard> {
        val due = verbs.dueVerbs(language.code, tense.code, now, sessionSize)
        val remaining = (sessionSize - due.size).coerceAtLeast(0)
        val fresh = if (remaining > 0) {
            verbs.newVerbs(language.code, tense.code, minOf(remaining, newPerDay))
        } else {
            emptyList()
        }
        return (due + fresh).map { row -> row.toVerbCard(tense) }
    }

    suspend fun conjugationTable(verbId: Long, tense: Tense): List<Pair<String, String>> =
        content.conjugations(verbId, tense.code).map { it.person to it.form }

    suspend fun fullConjugation(verbId: Long): Map<Tense, List<Pair<String, String>>> =
        content.allConjugations(verbId)
            .groupBy { Tense.fromCode(it.tense) }
            .filterKeys { it != null }
            .mapKeys { (tense, _) -> tense!! }
            .mapValues { entry -> entry.value.sortedBy { it.position }.map { it.person to it.form } }

    /** Les temps proposables a la revision pour cette langue, dans l'ordre du modele. */
    suspend fun availableTenses(language: Language): List<Tense> {
        val codes = content.tensesWithContent(language.code).toSet()
        return Tense.entries.filter { it.code in codes }
    }

    suspend fun verbForConcept(language: Language, conceptId: Int) =
        content.verbForConcept(language.code, conceptId)

    suspend fun verb(verbId: Long) = content.verb(verbId)

    suspend fun answerVerb(
        verbId: Long,
        tense: Tense,
        language: Language,
        success: Boolean,
        now: Long = System.currentTimeMillis(),
    ) {
        val current = verbs.verbProgress(verbId, tense.code)
        val outcome = Leitner.apply(success, current?.box ?: 0, now)
        verbs.upsertVerbProgress(
            VerbProgressEntity(
                verbId = verbId,
                tense = tense.code,
                box = outcome.box,
                dueAt = outcome.dueAt,
                okCount = (current?.okCount ?: 0) + if (success) 1 else 0,
                failCount = (current?.failCount ?: 0) + if (success) 0 else 1,
                lastSeenAt = now,
            )
        )
        review.logReview(
            ReviewLogEntity(
                lang = language.code,
                reviewedAt = now,
                success = success,
                kind = "verb",
            )
        )
    }

    fun dueVerbCount(language: Language, tense: Tense): Flow<Int> =
        verbs.dueVerbCount(language.code, tense.code, System.currentTimeMillis())

    fun verbCountForTense(language: Language, tense: Tense): Flow<Int> =
        verbs.verbCountForTense(language.code, tense.code)

    fun allVerbs(language: Language): Flow<List<VerbRow>> = verbs.allVerbs(language.code)

    // ------------------------------------------------------------------
    // Grammaire
    // ------------------------------------------------------------------

    fun grammarPages(language: Language): Flow<List<GrammarPageEntity>> =
        content.grammarPages(language.code)

    suspend fun grammarPage(id: String): GrammarPageEntity? = content.grammarPage(id)

    // ------------------------------------------------------------------

    private fun CardRow.toCard(direction: Direction): ReviewCard {
        val frToTarget = direction == Direction.FR_TO_TARGET
        return ReviewCard(
            conceptId = conceptId,
            prompt = if (frToTarget) fr else text,
            answer = if (frToTarget) text else fr,
            pronunciation = pron,
            example = example,
            exampleFr = exampleFr,
            note = note,
            direction = direction,
            box = box ?: 0,
            isNew = box == null,
            speakText = text,
        )
    }

    private fun VerbRow.toVerbCard(tense: Tense) = VerbCard(
        verbId = verbId,
        conceptId = conceptId,
        infinitive = infinitive,
        meaningFr = meaningFr,
        aspect = aspect,
        note = note,
        tense = tense,
        forms = emptyList(),
        box = box ?: 0,
        isNew = box == null,
    )

    private fun startOfDay(now: Long): Long = LocalDay.startOfDay(now)
}
