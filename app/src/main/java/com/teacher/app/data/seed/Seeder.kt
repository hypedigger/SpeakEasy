package com.teacher.app.data.seed

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.teacher.app.data.db.ConceptEntity
import com.teacher.app.data.db.ConjugationEntity
import com.teacher.app.data.db.GrammarPageEntity
import com.teacher.app.data.db.TeacherDatabase
import com.teacher.app.data.db.TranslationEntity
import com.teacher.app.data.db.VerbEntity
import com.teacher.app.data.model.Language
import com.teacher.app.data.model.Tense
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class PivotItem(
    val id: Int,
    val fr: String,
    val pos: String? = null,
    val type: String = "mot",
    val tags: List<String> = emptyList(),
    val origine: List<String> = emptyList(),
    val traductions: Map<String, PivotTranslation> = emptyMap(),
)

@Serializable
private data class PivotTranslation(
    val texte: String? = null,
    val pron: String? = null,
    val exemple: String? = null,
    @SerialName("exemple_fr") val exempleFr: String? = null,
    val note: String? = null,
)

@Serializable
private data class VerbItem(
    /** Null quand aucun concept du pivot ne correspond : le verbe est alors ignore. */
    val id: Int? = null,
    val infinitif: String,
    val aspect: String? = null,
    @SerialName("paire_aspect") val paireAspect: String? = null,
    val groupe: String? = null,
    val present: Map<String, String?>? = null,
    val passe: Map<String, String?>? = null,
    val imparfait: Map<String, String?>? = null,
    val futur: Map<String, String?>? = null,
    val conditionnel: Map<String, String?>? = null,
    val subjonctif: Map<String, String?>? = null,
    val imperatif: Map<String, String?>? = null,
    val note: String? = null,
)

@Serializable
private data class GrammarItem(
    val id: String,
    val titre: String,
    val ordre: Int = 0,
    val categorie: String = "divers",
    @SerialName("contenu_md") val contenuMd: String,
    val liens: List<String> = emptyList(),
)

/**
 * Charge le contenu embarque (dossier assets) dans la base.
 * Le contenu est fige : seule la progression de l'utilisateur evolue ensuite.
 */
object Seeder {

    private const val TAG = "Seeder"
    private const val PREFS = "content_sync"
    private const val KEY_SYNCED = "synced_install_time"

    /** Reserve de rangs pour les listes personnelles, avant le corpus de frequence. */
    private const val PERSONAL_RANK_SPACE = 100_000

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    /** Ordre d'affichage des personnes dans les tableaux de conjugaison. */
    private val PERSON_ORDER = listOf(
        // russe
        "я", "ты", "он", "мы", "вы", "они",
        // italien
        "io", "tu", "lui/lei", "lui", "noi", "voi", "loro",
        // frioulan (pronoms sujets clitiques)
        "jo", "nô", "vô", "lôr",
        // genres du passe russe
        "m", "f", "n", "pl",
    )

    /**
     * Charge le contenu au premier lancement, puis le resynchronise apres chaque
     * mise a jour de l'app : sans cela, les mots ajoutes ou corriges n'arriveraient
     * jamais sur une installation existante.
     *
     * Tout se fait dans une transaction unique : si quoi que ce soit echoue, la
     * base reste dans son etat precedent et le prochain lancement recommence.
     * La progression, rattachee aux ids des concepts et des verbes, est conservee.
     */
    suspend fun syncIfNeeded(context: Context, db: TeacherDatabase) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val installed = context.packageManager
            .getPackageInfo(context.packageName, 0).lastUpdateTime
        val upToDate = prefs.getLong(KEY_SYNCED, 0L) == installed
        if (upToDate && db.contentDao().countConcepts() > 0) return

        db.withTransaction { seed(context, db) }
        prefs.edit().putLong(KEY_SYNCED, installed).apply()
    }

    private suspend fun seed(context: Context, db: TeacherDatabase) {
        val dao = db.contentDao()

        val pivot = readAsset(context, "pivot.json")
            ?.let { json.decodeFromString<List<PivotItem>>(it) }
            ?: emptyList()

        if (pivot.isEmpty()) {
            Log.w(TAG, "pivot.json introuvable ou vide : aucun contenu charge")
            return
        }

        dao.clearConcepts()
        dao.clearTranslations()
        dao.clearConjugations()
        dao.clearGrammar()

        dao.insertConcepts(
            pivot.mapIndexed { index, item ->
                ConceptEntity(
                    id = item.id,
                    fr = item.fr,
                    pos = item.pos,
                    type = item.type,
                    tags = item.tags.joinToString(","),
                    rank = index,
                )
            }
        )

        dao.insertTranslations(buildTranslations(pivot))

        seedVerbs(context, db, Language.RU, "ru_verbes.json")
        seedGrammar(context, db, Language.RU, "ru_grammaire.json")
        seedVerbs(context, db, Language.IT, "it_verbes.json")
        seedGrammar(context, db, Language.IT, "it_grammaire.json")
        seedVerbs(context, db, Language.FUR, "fur_verbes.json")
        seedGrammar(context, db, Language.FUR, "fur_grammaire.json")

        Log.i(TAG, "Contenu charge : ${pivot.size} concepts")
    }

    /**
     * Construit les traductions en donnant a chaque langue son propre ordre
     * d'introduction : d'abord les mots qui viennent de la liste personnelle
     * de l'utilisateur pour CETTE langue, ensuite le reste par frequence.
     */
    private fun buildTranslations(pivot: List<PivotItem>): List<TranslationEntity> {
        val ownList = mapOf("ru" to "russe", "it" to "italien")
        val nextRank = mutableMapOf<String, Int>()
        val personal = mutableListOf<TranslationEntity>()
        val rest = mutableListOf<TranslationEntity>()

        pivot.forEach { item ->
            item.traductions.forEach translation@{ (lang, tr) ->
                val text = tr.texte?.takeIf { it.isNotBlank() } ?: return@translation
                val entity = TranslationEntity(
                    conceptId = item.id,
                    lang = lang,
                    text = text,
                    pron = tr.pron,
                    example = tr.exemple,
                    exampleFr = tr.exempleFr,
                    note = tr.note,
                    rank = 0,
                )
                if (ownList[lang] in item.origine) personal += entity else rest += entity
            }
        }

        fun rank(entity: TranslationEntity, offset: Int): TranslationEntity {
            val position = nextRank.getOrDefault(entity.lang, 0)
            nextRank[entity.lang] = position + 1
            return entity.copy(rank = offset + position)
        }

        // Les listes personnelles d'abord, puis tout le reste.
        val ranked = personal.map { rank(it, 0) }
        nextRank.clear()
        return ranked + rest.map { rank(it, PERSONAL_RANK_SPACE) }
    }

    private suspend fun seedVerbs(
        context: Context,
        db: TeacherDatabase,
        language: Language,
        assetName: String,
    ) {
        val raw = readAsset(context, assetName) ?: return
        val all = json.decodeFromString<List<VerbItem>>(raw)
        val orphans = all.count { it.id == null }
        if (orphans > 0) {
            Log.w(TAG, "$assetName : $orphans verbe(s) sans concept associe, ignore(s)")
        }
        val verbs = all
            .filter { it.id != null }
            .filter { v ->
                listOfNotNull(v.present, v.passe, v.imparfait, v.futur, v.conditionnel, v.subjonctif)
                    .any { table -> table.values.any { !it.isNullOrBlank() } }
            }
        if (verbs.isEmpty()) return

        val dao = db.contentDao()
        // Un verbe deja connu garde son id : sa progression y est rattachee.
        val knownIds = dao.verbs(language.code).associate { it.conceptId to it.id }
        val ids = dao.insertVerbs(
            verbs.map { v ->
                VerbEntity(
                    id = knownIds[v.id] ?: 0,
                    conceptId = v.id!!,
                    lang = language.code,
                    infinitive = v.infinitif,
                    aspect = v.aspect,
                    aspectPair = v.paireAspect,
                    group = v.groupe,
                    note = v.note,
                )
            }
        )

        val conjugations = buildList {
            verbs.forEachIndexed { index, v ->
                val verbId = ids.getOrNull(index) ?: return@forEachIndexed
                if (verbId <= 0) return@forEachIndexed
                addAll(flatten(verbId, Tense.PRESENT, v.present))
                addAll(flatten(verbId, Tense.PAST, v.passe))
                addAll(flatten(verbId, Tense.IMPERFECT, v.imparfait))
                addAll(flatten(verbId, Tense.FUTURE, v.futur))
                addAll(flatten(verbId, Tense.CONDITIONAL, v.conditionnel))
                addAll(flatten(verbId, Tense.SUBJUNCTIVE, v.subjonctif))
                addAll(flatten(verbId, Tense.IMPERATIVE, v.imperatif))
            }
        }
        dao.insertConjugations(conjugations)
        Log.i(TAG, "Verbes charges : ${verbs.size}, formes : ${conjugations.size}")
    }

    private fun flatten(
        verbId: Long,
        tense: Tense,
        forms: Map<String, String?>?,
    ): List<ConjugationEntity> {
        if (forms.isNullOrEmpty()) return emptyList()
        // Les verbes impersonnels (хочется, надо...) n'ont qu'une forme : on
        // ignore les personnes vides plutot que d'afficher des lignes creuses.
        return forms.entries
            .filter { !it.value.isNullOrBlank() }
            .sortedBy { entry ->
                PERSON_ORDER.indexOf(entry.key).takeIf { it >= 0 } ?: PERSON_ORDER.size
            }
            .mapIndexed { position, entry ->
                ConjugationEntity(
                    verbId = verbId,
                    tense = tense.code,
                    person = entry.key,
                    form = entry.value.orEmpty(),
                    position = position,
                )
            }
    }

    private suspend fun seedGrammar(
        context: Context,
        db: TeacherDatabase,
        language: Language,
        assetName: String,
    ) {
        val raw = readAsset(context, assetName) ?: return
        val pages = json.decodeFromString<List<GrammarItem>>(raw)
        if (pages.isEmpty()) return
        db.contentDao().insertGrammar(
            pages.mapIndexed { index, page ->
                GrammarPageEntity(
                    id = "${language.code}-${page.id}",
                    lang = language.code,
                    title = page.titre,
                    position = if (page.ordre > 0) page.ordre else index,
                    category = page.categorie,
                    contentMd = page.contenuMd,
                    links = page.liens.joinToString("\n"),
                )
            }
        )
        Log.i(TAG, "Pages de grammaire chargees : ${pages.size}")
    }

    private fun readAsset(context: Context, name: String): String? = runCatching {
        context.assets.open(name).bufferedReader().use { it.readText() }
    }.getOrElse {
        Log.w(TAG, "Asset absent : $name")
        null
    }
}
