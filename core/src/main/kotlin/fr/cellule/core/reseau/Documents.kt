package fr.cellule.core.reseau

/*
 * Les données partagées d'un projet, faites pour fusionner sans conflit.
 *
 * Un projet est un ensemble de documents (un plan de feu, un dossier de
 * repérages, le fil des messages). Un document est un ensemble d'entrées
 * (un projecteur, une photo), et une entrée un ensemble de champs (x, y,
 * gélatine…). Chaque champ porte l'horloge de sa dernière écriture : une
 * horloge de Lamport et l'appareil qui a écrit. À la fusion, champ par champ,
 * la plus grande horloge gagne. Deux personnes qui touchent le même
 * projecteur, l'une sa place, l'autre sa gélatine : les deux changements
 * restent. Toucher le même champ en même temps : le dernier gagne, partout
 * pareil.
 *
 * La fusion est commutative, associative et idempotente : peu importe
 * l'ordre d'arrivée, les doublons, les relais — tous les appareils qui ont
 * vu les mêmes écritures ont le même état, octet pour octet.
 */

/** Le moment d'une écriture : compteur de Lamport, puis appareil pour départager. */
data class Horloge(val compteur: Long, val appareil: String) : Comparable<Horloge> {
    override fun compareTo(other: Horloge): Int =
        if (compteur != other.compteur) compteur.compareTo(other.compteur) else appareil.compareTo(other.appareil)

    fun json(): Json = Json.Tableau(listOf(Json.Nombre(compteur.toDouble()), Json.Texte(appareil)))

    override fun toString() = "$compteur.$appareil"

    companion object {
        fun depuis(j: Json?): Horloge? {
            val t = (j as? Json.Tableau)?.elements ?: return null
            if (t.size != 2) return null
            val c = (t[0] as? Json.Nombre)?.valeur?.toLong() ?: return null
            val a = (t[1] as? Json.Texte)?.valeur ?: return null
            return Horloge(c, a)
        }
    }
}

data class Champ(val valeur: Json, val horloge: Horloge)

/** Une entrée : ses champs, et sa suppression éventuelle. */
class Entree(val champs: Map<String, Champ>, val suppression: Horloge? = null) {

    /** Elle existe tant qu'une écriture est plus récente que sa suppression. */
    val existe: Boolean
        get() = suppression == null || champs.values.any { it.horloge > suppression }

    val derniere: Horloge?
        get() = (champs.values.map { it.horloge } + listOfNotNull(suppression)).maxOrNull()

    fun valeur(champ: String): Json? = champs[champ]?.valeur

    fun valeurs(): Map<String, Json> = champs.mapValues { it.value.valeur }

    fun fusion(autre: Entree): Entree {
        val c = HashMap(champs)
        for ((k, v) in autre.champs) {
            val a = c[k]
            if (a == null || v.horloge > a.horloge || (v.horloge == a.horloge && v.valeur.ecrire() > a.valeur.ecrire())) c[k] = v
        }
        val s = listOfNotNull(suppression, autre.suppression).maxOrNull()
        return Entree(c, s)
    }

    /** Ce qui distingue cette entrée : ses horloges, pas ses valeurs (une horloge = une écriture). */
    val empreinte: String by lazy {
        val s = StringBuilder()
        champs.keys.sorted().forEach { s.append(it).append('=').append(champs.getValue(it).horloge).append(';') }
        suppression?.let { s.append("~").append(it) }
        Empreintes.hex(Empreintes.sha256(s.toString()).copyOf(8))
    }

    fun json(): Json.Objet {
        val c = champs.mapValues { (_, v) ->
            Json.Tableau(listOf(v.valeur, Json.Nombre(v.horloge.compteur.toDouble()), Json.Texte(v.horloge.appareil)))
        }
        val m = LinkedHashMap<String, Json>()
        m["c"] = Json.Objet(c)
        suppression?.let { m["s"] = it.json() }
        return Json.Objet(m)
    }

    override fun equals(other: Any?): Boolean = other is Entree && other.champs == champs && other.suppression == suppression
    override fun hashCode(): Int = champs.hashCode() * 31 + (suppression?.hashCode() ?: 0)

    companion object {
        fun depuis(j: Json?): Entree? {
            val o = j as? Json.Objet ?: return null
            val c = HashMap<String, Champ>()
            o.objet("c")?.champs?.forEach { (k, v) ->
                val t = (v as? Json.Tableau)?.elements ?: return@forEach
                if (t.size != 3) return@forEach
                val n = (t[1] as? Json.Nombre)?.valeur?.toLong() ?: return@forEach
                val a = (t[2] as? Json.Texte)?.valeur ?: return@forEach
                c[k] = Champ(t[0], Horloge(n, a))
            }
            return Entree(c, Horloge.depuis(o["s"]))
        }
    }
}

/** Un document du projet : des entrées rangées par clé. */
class Document(val id: String) {
    private val entrees = HashMap<String, Entree>()
    private var empreinteCache: String? = null

    fun entree(cle: String): Entree? = entrees[cle]

    /** Les clés des entrées qui existent (les supprimées sont gardées pour la fusion, mais cachées). */
    fun cles(): List<String> = entrees.filterValues { it.existe }.keys.sorted()

    fun toutesLesCles(): Set<String> = entrees.keys

    /** Fusionne une entrée reçue ; vrai si quelque chose a changé. */
    fun fusionner(cle: String, recue: Entree): Boolean {
        val avant = entrees[cle]
        val apres = avant?.fusion(recue) ?: recue
        if (apres == avant) return false
        entrees[cle] = apres
        empreinteCache = null
        return true
    }

    val nombre: Int get() = entrees.size

    /** Le résumé du document : chaque clé et l'empreinte de son entrée. */
    fun resume(): Map<String, String> = entrees.mapValues { it.value.empreinte }

    val empreinte: String
        get() = empreinteCache ?: run {
            val s = StringBuilder()
            entrees.keys.sorted().forEach { s.append(it).append(':').append(entrees.getValue(it).empreinte).append(';') }
            Empreintes.hex(Empreintes.sha256(s.toString()).copyOf(8)).also { empreinteCache = it }
        }

    /** Les métadonnées du document (genre, titre) : l'entrée « meta ». */
    val meta: Entree? get() = entrees[META]
    val genre: String? get() = (meta?.valeur("genre") as? Json.Texte)?.valeur
    val titre: String get() = (meta?.valeur("titre") as? Json.Texte)?.valeur ?: ""
    val existe: Boolean get() = meta?.existe == true

    fun json(): Json.Objet = Json.Objet(entrees.mapValues { it.value.json() })

    /** Une copie figée, à lire depuis un autre fil (l'écran) pendant que le nœud continue. */
    fun copie(): Document {
        val d = Document(id)
        d.entrees.putAll(entrees)
        d.empreinteCache = empreinteCache
        return d
    }

    companion object {
        const val META = "meta"

        fun depuis(id: String, j: Json?): Document {
            val d = Document(id)
            (j as? Json.Objet)?.champs?.forEach { (k, v) -> Entree.depuis(v)?.let { d.entrees[k] = it } }
            return d
        }
    }
}
