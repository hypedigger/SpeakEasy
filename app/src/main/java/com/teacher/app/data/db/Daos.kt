package com.teacher.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Resultat brut d'une carte de vocabulaire, avant mise en forme. */
data class CardRow(
    val conceptId: Int,
    val fr: String,
    val type: String,
    val text: String,
    val pron: String?,
    val example: String?,
    val exampleFr: String?,
    val note: String?,
    val box: Int?,
)

data class VerbRow(
    val verbId: Long,
    val conceptId: Int,
    val infinitive: String,
    val meaningFr: String,
    val aspect: String?,
    val note: String?,
    val box: Int?,
)

data class BoxCount(val box: Int, val count: Int)

@Dao
interface ContentDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConcepts(items: List<ConceptEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTranslations(items: List<TranslationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVerbs(items: List<VerbEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConjugations(items: List<ConjugationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGrammar(items: List<GrammarPageEntity>)

    // --- Resynchronisation du contenu : ne touche jamais a la progression ---

    @Query("DELETE FROM concepts")
    suspend fun clearConcepts()

    @Query("DELETE FROM translations")
    suspend fun clearTranslations()

    @Query("DELETE FROM conjugations")
    suspend fun clearConjugations()

    @Query("DELETE FROM grammar_pages")
    suspend fun clearGrammar()

    @Query("SELECT * FROM verbs WHERE lang = :lang")
    suspend fun verbs(lang: String): List<VerbEntity>

    @Query("SELECT COUNT(*) FROM concepts")
    suspend fun countConcepts(): Int

    @Query("SELECT * FROM grammar_pages WHERE lang = :lang ORDER BY position")
    fun grammarPages(lang: String): Flow<List<GrammarPageEntity>>

    @Query("SELECT * FROM grammar_pages WHERE id = :id")
    suspend fun grammarPage(id: String): GrammarPageEntity?

    @Query("SELECT * FROM verbs WHERE lang = :lang AND conceptId = :conceptId")
    suspend fun verbForConcept(lang: String, conceptId: Int): VerbEntity?

    @Query("SELECT * FROM verbs WHERE id = :verbId")
    suspend fun verb(verbId: Long): VerbEntity?

    @Query("SELECT * FROM conjugations WHERE verbId = :verbId AND tense = :tense ORDER BY position")
    suspend fun conjugations(verbId: Long, tense: String): List<ConjugationEntity>

    @Query("SELECT * FROM conjugations WHERE verbId = :verbId ORDER BY tense, position")
    suspend fun allConjugations(verbId: Long): List<ConjugationEntity>

    /** Les temps pour lesquels cette langue a effectivement des conjugaisons. */
    @Query(
        """
        SELECT DISTINCT cj.tense FROM conjugations cj
        JOIN verbs v ON v.id = cj.verbId
        WHERE v.lang = :lang
        """
    )
    suspend fun tensesWithContent(lang: String): List<String>
}

@Dao
interface ReviewDao {

    /** Cartes deja commencees et arrivees a echeance, les plus en retard d'abord. */
    @Query(
        """
        SELECT c.id AS conceptId, c.fr AS fr, c.type AS type,
               t.text AS text, t.pron AS pron, t.example AS example, t.exampleFr AS exampleFr, t.note AS note,
               p.box AS box
        FROM concepts c
        JOIN translations t ON t.conceptId = c.id AND t.lang = :lang
        JOIN progress p ON p.conceptId = c.id AND p.lang = :lang AND p.direction = :direction
        WHERE c.type = :type AND p.dueAt <= :now
        ORDER BY p.dueAt ASC
        LIMIT :limit
        """
    )
    suspend fun dueCards(
        lang: String,
        direction: String,
        type: String,
        now: Long,
        limit: Int,
    ): List<CardRow>

    /** Cartes jamais vues, dans l'ordre de frequence. */
    @Query(
        """
        SELECT c.id AS conceptId, c.fr AS fr, c.type AS type,
               t.text AS text, t.pron AS pron, t.example AS example, t.exampleFr AS exampleFr, t.note AS note,
               NULL AS box
        FROM concepts c
        JOIN translations t ON t.conceptId = c.id AND t.lang = :lang
        LEFT JOIN progress p ON p.conceptId = c.id AND p.lang = :lang AND p.direction = :direction
        WHERE c.type = :type AND p.conceptId IS NULL
        ORDER BY t.rank ASC
        LIMIT :limit
        """
    )
    suspend fun newCards(
        lang: String,
        direction: String,
        type: String,
        limit: Int,
    ): List<CardRow>

    @Query(
        """
        SELECT COUNT(*) FROM progress
        WHERE lang = :lang AND direction = :direction AND okCount + failCount = 1
          AND lastSeenAt >= :since
        """
    )
    suspend fun newStartedSince(lang: String, direction: String, since: Long): Int

    @Query(
        """
        SELECT COUNT(*) FROM concepts c
        JOIN translations t ON t.conceptId = c.id AND t.lang = :lang
        JOIN progress p ON p.conceptId = c.id AND p.lang = :lang AND p.direction = :direction
        WHERE c.type = :type AND p.dueAt <= :now
        """
    )
    fun dueCount(lang: String, direction: String, type: String, now: Long): Flow<Int>

    @Query(
        "SELECT * FROM progress WHERE conceptId = :conceptId AND lang = :lang AND direction = :direction"
    )
    suspend fun progress(conceptId: Int, lang: String, direction: String): ProgressEntity?

    @Upsert
    suspend fun upsertProgress(progress: ProgressEntity)

    @Insert
    suspend fun logReview(entry: ReviewLogEntity)

    @Query("DELETE FROM progress WHERE lang = :lang")
    suspend fun resetProgress(lang: String)

    @Query(
        "DELETE FROM verb_progress WHERE verbId IN (SELECT id FROM verbs WHERE lang = :lang)"
    )
    suspend fun resetVerbProgress(lang: String)

    @Query("DELETE FROM review_log WHERE lang = :lang")
    suspend fun clearLog(lang: String)

    // --- Statistiques ---

    @Query(
        """
        SELECT COUNT(*) FROM concepts c
        JOIN translations t ON t.conceptId = c.id AND t.lang = :lang
        WHERE c.type = :type
        """
    )
    fun totalCards(lang: String, type: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM progress WHERE lang = :lang AND direction = :direction")
    fun startedCount(lang: String, direction: String): Flow<Int>

    @Query(
        "SELECT COUNT(*) FROM progress WHERE lang = :lang AND direction = :direction AND box >= :masteredBox"
    )
    fun masteredCount(lang: String, direction: String, masteredBox: Int): Flow<Int>

    @Query(
        """
        SELECT box, COUNT(*) AS count FROM progress
        WHERE lang = :lang AND direction = :direction GROUP BY box ORDER BY box
        """
    )
    fun boxDistribution(lang: String, direction: String): Flow<List<BoxCount>>

    /**
     * Jours travailles, numerotes dans le fuseau de l'utilisateur : [offsetMs]
     * ramene l'horodatage UTC a l'heure locale avant le decoupage par 24 h.
     */
    @Query(
        """
        SELECT DISTINCT (reviewedAt + :offsetMs) / 86400000 AS day
        FROM review_log WHERE lang = :lang ORDER BY day DESC LIMIT 400
        """
    )
    fun activeDays(lang: String, offsetMs: Long): Flow<List<Long>>

    @Query("SELECT COUNT(*) FROM review_log WHERE lang = :lang AND reviewedAt >= :since")
    fun reviewsSince(lang: String, since: Long): Flow<Int>

    /** Mots les plus souvent rates, pour la page des points faibles. */
    @Query(
        """
        SELECT c.id AS conceptId, c.fr AS fr, c.type AS type,
               t.text AS text, t.pron AS pron, t.example AS example, t.exampleFr AS exampleFr, t.note AS note,
               p.box AS box
        FROM progress p
        JOIN concepts c ON c.id = p.conceptId
        JOIN translations t ON t.conceptId = c.id AND t.lang = :lang
        WHERE p.lang = :lang AND p.failCount >= 2
        ORDER BY p.failCount DESC, p.okCount ASC
        LIMIT :limit
        """
    )
    fun weakest(lang: String, limit: Int): Flow<List<CardRow>>
}

@Dao
interface VerbReviewDao {

    @Query(
        """
        SELECT v.id AS verbId, v.conceptId AS conceptId, v.infinitive AS infinitive,
               c.fr AS meaningFr, v.aspect AS aspect, v.note AS note, p.box AS box
        FROM verbs v
        JOIN concepts c ON c.id = v.conceptId
        JOIN verb_progress p ON p.verbId = v.id AND p.tense = :tense
        WHERE v.lang = :lang AND p.dueAt <= :now
          AND EXISTS (SELECT 1 FROM conjugations cj WHERE cj.verbId = v.id AND cj.tense = :tense)
        ORDER BY p.dueAt ASC
        LIMIT :limit
        """
    )
    suspend fun dueVerbs(lang: String, tense: String, now: Long, limit: Int): List<VerbRow>

    @Query(
        """
        SELECT v.id AS verbId, v.conceptId AS conceptId, v.infinitive AS infinitive,
               c.fr AS meaningFr, v.aspect AS aspect, v.note AS note, NULL AS box
        FROM verbs v
        JOIN concepts c ON c.id = v.conceptId
        LEFT JOIN verb_progress p ON p.verbId = v.id AND p.tense = :tense
        WHERE v.lang = :lang AND p.verbId IS NULL
          AND EXISTS (SELECT 1 FROM conjugations cj WHERE cj.verbId = v.id AND cj.tense = :tense)
        ORDER BY c.rank ASC
        LIMIT :limit
        """
    )
    suspend fun newVerbs(lang: String, tense: String, limit: Int): List<VerbRow>

    @Query(
        """
        SELECT COUNT(*) FROM verbs v
        JOIN verb_progress p ON p.verbId = v.id AND p.tense = :tense
        WHERE v.lang = :lang AND p.dueAt <= :now
        """
    )
    fun dueVerbCount(lang: String, tense: String, now: Long): Flow<Int>

    @Query(
        """
        SELECT COUNT(DISTINCT v.id) FROM verbs v
        JOIN conjugations cj ON cj.verbId = v.id AND cj.tense = :tense
        WHERE v.lang = :lang
        """
    )
    fun verbCountForTense(lang: String, tense: String): Flow<Int>

    @Query("SELECT * FROM verb_progress WHERE verbId = :verbId AND tense = :tense")
    suspend fun verbProgress(verbId: Long, tense: String): VerbProgressEntity?

    @Upsert
    suspend fun upsertVerbProgress(progress: VerbProgressEntity)

    @Query(
        """
        SELECT v.id AS verbId, v.conceptId AS conceptId, v.infinitive AS infinitive,
               c.fr AS meaningFr, v.aspect AS aspect, v.note AS note, NULL AS box
        FROM verbs v
        JOIN concepts c ON c.id = v.conceptId
        WHERE v.lang = :lang
        ORDER BY c.rank ASC
        """
    )
    fun allVerbs(lang: String): Flow<List<VerbRow>>
}
