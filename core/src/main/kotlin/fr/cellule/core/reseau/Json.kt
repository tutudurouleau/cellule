package fr.cellule.core.reseau

/*
 * Un JSON minimal, en Kotlin pur : le réseau du projet l'écrit et le relit
 * sur Android aujourd'hui, sur iPhone demain, sans bibliothèque Java.
 *
 * L'écriture est canonique : clés d'objet triées, nombres entiers sans
 * « .0 ». Deux appareils qui ont la même valeur écrivent les mêmes octets.
 */
sealed class Json {
    data class Objet(val champs: Map<String, Json>) : Json() {
        operator fun get(cle: String): Json? = champs[cle]
        fun texte(cle: String): String? = (champs[cle] as? Texte)?.valeur
        fun nombre(cle: String): Double? = (champs[cle] as? Nombre)?.valeur
        fun entier(cle: String): Long? = nombre(cle)?.toLong()
        fun booleen(cle: String): Boolean? = (champs[cle] as? Booleen)?.valeur
        fun objet(cle: String): Objet? = champs[cle] as? Objet
        fun tableau(cle: String): Tableau? = champs[cle] as? Tableau
    }

    data class Tableau(val elements: List<Json>) : Json()
    data class Texte(val valeur: String) : Json()
    data class Nombre(val valeur: Double) : Json()
    data class Booleen(val valeur: Boolean) : Json()
    object Nul : Json() {
        override fun toString() = "Nul"
    }

    /** Le texte JSON, canonique. */
    fun ecrire(): String = StringBuilder().also { EcritureJson.ecrire(this, it) }.toString()

    companion object {
        fun lire(texte: String): Json = LectureJson(texte).tout()

        fun objet(vararg paires: Pair<String, Json>): Objet = Objet(paires.toMap())
        fun texte(s: String): Json = Texte(s)
        fun nombre(n: Double): Json = Nombre(n)
        fun nombre(n: Long): Json = Nombre(n.toDouble())
        fun nombre(n: Int): Json = Nombre(n.toDouble())
        fun booleen(b: Boolean): Json = Booleen(b)
        fun ouNul(n: Double?): Json = if (n == null) Nul else Nombre(n)
        fun liste(elements: List<Json>): Json = Tableau(elements)
        fun textes(elements: Collection<String>): Json = Tableau(elements.map { Texte(it) })
    }
}

internal object EcritureJson {
    fun ecrire(j: Json, s: StringBuilder) {
        when (j) {
            is Json.Objet -> {
                s.append('{')
                var premier = true
                for (cle in j.champs.keys.sorted()) {
                    if (!premier) s.append(',')
                    premier = false
                    chaine(cle, s)
                    s.append(':')
                    ecrire(j.champs.getValue(cle), s)
                }
                s.append('}')
            }
            is Json.Tableau -> {
                s.append('[')
                j.elements.forEachIndexed { i, e ->
                    if (i > 0) s.append(',')
                    ecrire(e, s)
                }
                s.append(']')
            }
            is Json.Texte -> chaine(j.valeur, s)
            is Json.Nombre -> s.append(nombre(j.valeur))
            is Json.Booleen -> s.append(if (j.valeur) "true" else "false")
            Json.Nul -> s.append("null")
        }
    }

    /** Entier sans « .0 » tant qu'il est exact ; sinon l'écriture la plus courte qui se relit à l'identique. */
    fun nombre(v: Double): String {
        if (v.isNaN() || v.isInfinite()) return "null"
        if (v == kotlin.math.floor(v) && kotlin.math.abs(v) < 9.0e15) return v.toLong().toString()
        return v.toString()
    }

    fun chaine(t: String, s: StringBuilder) {
        s.append('"')
        for (c in t) {
            when (c) {
                '"' -> s.append("\\\"")
                '\\' -> s.append("\\\\")
                '\n' -> s.append("\\n")
                '\r' -> s.append("\\r")
                '\t' -> s.append("\\t")
                '\b' -> s.append("\\b")
                '\u000C' -> s.append("\\f")
                else -> if (c < ' ') {
                    s.append("\\u")
                    val h = c.code.toString(16)
                    repeat(4 - h.length) { s.append('0') }
                    s.append(h)
                } else s.append(c)
            }
        }
        s.append('"')
    }
}

/** Erreur de lecture : le texte reçu n'est pas du JSON valable. */
class JsonInvalide(message: String) : Exception(message)

internal class LectureJson(private val t: String) {
    private var i = 0

    fun tout(): Json {
        val v = valeur(0)
        blancs()
        if (i != t.length) throw JsonInvalide("Caractères en trop à la position $i")
        return v
    }

    private fun blancs() {
        while (i < t.length && (t[i] == ' ' || t[i] == '\n' || t[i] == '\r' || t[i] == '\t')) i++
    }

    private fun valeur(profondeur: Int): Json {
        if (profondeur > 64) throw JsonInvalide("Trop d'imbrications")
        blancs()
        if (i >= t.length) throw JsonInvalide("Fin inattendue")
        return when (val c = t[i]) {
            '{' -> objet(profondeur)
            '[' -> tableau(profondeur)
            '"' -> Json.Texte(chaine())
            't' -> mot("true", Json.Booleen(true))
            'f' -> mot("false", Json.Booleen(false))
            'n' -> mot("null", Json.Nul)
            else -> if (c == '-' || c in '0'..'9') nombre() else throw JsonInvalide("Caractère inattendu « $c » à la position $i")
        }
    }

    private fun mot(m: String, v: Json): Json {
        if (!t.startsWith(m, i)) throw JsonInvalide("Mot inconnu à la position $i")
        i += m.length
        return v
    }

    private fun objet(profondeur: Int): Json {
        i++
        val champs = LinkedHashMap<String, Json>()
        blancs()
        if (i < t.length && t[i] == '}') {
            i++
            return Json.Objet(champs)
        }
        while (true) {
            blancs()
            if (i >= t.length || t[i] != '"') throw JsonInvalide("Clé attendue à la position $i")
            val cle = chaine()
            blancs()
            if (i >= t.length || t[i] != ':') throw JsonInvalide("« : » attendu à la position $i")
            i++
            champs[cle] = valeur(profondeur + 1)
            blancs()
            if (i >= t.length) throw JsonInvalide("Objet non fermé")
            when (t[i]) {
                ',' -> i++
                '}' -> {
                    i++
                    return Json.Objet(champs)
                }
                else -> throw JsonInvalide("« , » ou « } » attendu à la position $i")
            }
        }
    }

    private fun tableau(profondeur: Int): Json {
        i++
        val elements = ArrayList<Json>()
        blancs()
        if (i < t.length && t[i] == ']') {
            i++
            return Json.Tableau(elements)
        }
        while (true) {
            elements.add(valeur(profondeur + 1))
            blancs()
            if (i >= t.length) throw JsonInvalide("Tableau non fermé")
            when (t[i]) {
                ',' -> i++
                ']' -> {
                    i++
                    return Json.Tableau(elements)
                }
                else -> throw JsonInvalide("« , » ou « ] » attendu à la position $i")
            }
        }
    }

    private fun chaine(): String {
        i++
        val s = StringBuilder()
        while (true) {
            if (i >= t.length) throw JsonInvalide("Texte non fermé")
            val c = t[i++]
            when (c) {
                '"' -> return s.toString()
                '\\' -> {
                    if (i >= t.length) throw JsonInvalide("Échappement incomplet")
                    when (val e = t[i++]) {
                        '"' -> s.append('"')
                        '\\' -> s.append('\\')
                        '/' -> s.append('/')
                        'b' -> s.append('\b')
                        'f' -> s.append('\u000C')
                        'n' -> s.append('\n')
                        'r' -> s.append('\r')
                        't' -> s.append('\t')
                        'u' -> {
                            if (i + 4 > t.length) throw JsonInvalide("\\u incomplet")
                            val code = t.substring(i, i + 4).toIntOrNull(16) ?: throw JsonInvalide("\\u invalide")
                            s.append(code.toChar())
                            i += 4
                        }
                        else -> throw JsonInvalide("Échappement inconnu « \\$e »")
                    }
                }
                else -> s.append(c)
            }
        }
    }

    private fun nombre(): Json {
        val debut = i
        if (t[i] == '-') i++
        while (i < t.length && (t[i] in '0'..'9' || t[i] == '.' || t[i] == 'e' || t[i] == 'E' || t[i] == '+' || t[i] == '-')) i++
        val v = t.substring(debut, i).toDoubleOrNull() ?: throw JsonInvalide("Nombre invalide à la position $debut")
        return Json.Nombre(v)
    }
}
