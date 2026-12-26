package com.teacher.app.data.model

/** Les langues gérées par l'app, dans l'ordre d'apprentissage choisi. */
enum class Language(
    val code: String,
    val label: String,
    val flag: String,
    val localeTag: String,
    val enabled: Boolean,
    /**
     * Android ne fournit pas de voix pour toutes les langues : le frioulan n'en
     * a aucune. Les boutons d'ecoute sont alors masques plutot qu'inertes.
     */
    val hasSpeech: Boolean = true,
) {
    RU("ru", "Russe", "\uD83C\uDDF7\uD83C\uDDFA", "ru-RU", true),
    IT("it", "Italien", "\uD83C\uDDEE\uD83C\uDDF9", "it-IT", true),
    ES("es", "Espagnol", "\uD83C\uDDEA\uD83C\uDDF8", "es-ES", false),
    PT("pt", "Portugais (Brésil)", "\uD83C\uDDE7\uD83C\uDDF7", "pt-BR", false),
    EN("en", "Anglais (UK)", "\uD83C\uDDEC\uD83C\uDDE7", "en-GB", false),
    FUR("fur", "Frioulan (Pordenone)", "\uD83E\uDD85", "fur-IT", true, hasSpeech = false);

    companion object {
        fun fromCode(code: String): Language = entries.first { it.code == code }
    }
}

/**
 * Sens de révision. Les deux sens ont une progression indépendante :
 * un mot peut être su en FR -> langue sans l'être dans l'autre sens.
 */
enum class Direction(val code: String, val label: String) {
    FR_TO_TARGET("fr2t", "Français → langue"),
    TARGET_TO_FR("t2fr", "Langue → français");

    companion object {
        fun fromCode(code: String): Direction = entries.first { it.code == code }
    }
}

enum class ItemType(val code: String) {
    WORD("mot"),
    PHRASE("phrase");

    companion object {
        fun fromCode(code: String): ItemType = entries.first { it.code == code }
    }
}

/**
 * Les temps révisables dans le module verbes.
 *
 * Toutes les langues ne les utilisent pas toutes : le russe n'en a que quatre,
 * l'italien sept. L'écran de choix n'affiche que ceux qui ont réellement des
 * conjugaisons pour la langue active.
 */
enum class Tense(
    val code: String,
    val label: String,
    private val italianLabel: String? = null,
) {
    PRESENT("present", "Présent"),
    PAST("passe", "Passé", "Passato prossimo"),
    IMPERFECT("imparfait", "Imparfait", "Imperfetto"),
    FUTURE("futur", "Futur"),
    CONDITIONAL("conditionnel", "Conditionnel"),
    SUBJUNCTIVE("subjonctif", "Subjonctif", "Congiuntivo presente"),
    IMPERATIVE("imperatif", "Impératif");

    /** Le nom du temps tel qu'on le désigne dans la langue étudiée. */
    fun labelFor(language: Language): String =
        if (language == Language.IT) italianLabel ?: label else label

    companion object {
        fun fromCode(code: String): Tense? = entries.firstOrNull { it.code == code }
    }
}

/** Une carte de révision de vocabulaire, prête à être affichée. */
data class ReviewCard(
    val conceptId: Int,
    val prompt: String,
    val answer: String,
    val pronunciation: String?,
    val example: String?,
    val exampleFr: String?,
    /** Remarque sous la reponse (forme d'une autre variete, precision d'usage). */
    val note: String?,
    val direction: Direction,
    val box: Int,
    val isNew: Boolean,
    /** Texte à faire lire par la synthèse vocale (toujours en langue cible). */
    val speakText: String,
)

/** Une carte de révision de conjugaison. */
data class VerbCard(
    val verbId: Long,
    val conceptId: Int,
    val infinitive: String,
    val meaningFr: String,
    val aspect: String?,
    val note: String?,
    val tense: Tense,
    val forms: List<Pair<String, String>>,
    val box: Int,
    val isNew: Boolean,
)

data class LanguageStats(
    val total: Int,
    val started: Int,
    val mastered: Int,
    val dueNow: Int,
)
