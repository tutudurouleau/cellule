package fr.cellule.core.reseau

/**
 * Un projet partagé : son nom, sa clé secrète, ses documents.
 *
 * La clé (16 octets tirés au hasard à la création) ne circule que par
 * l'invitation : QR code ou texte. Qui ne l'a pas ne peut ni se connecter
 * ni lire ce qui passe. L'identifiant public s'en déduit : c'est lui que les
 * téléphones annoncent sur le Wi-Fi ou en Bluetooth pour se reconnaître.
 */
class Projet(
    val cle: ByteArray,
    var nom: String,
    /** Cet appareil. */
    val moi: String
) {
    val id: String = idDepuisCle(cle)
    private val documents = LinkedHashMap<String, Document>()

    /**
     * L'horloge de cet appareil pour ce projet : hybride, jamais en arrière de
     * ce qu'on a vu (Lamport), et calée sur l'heure quand elle est en avance.
     * Deux personnes déconnectées qui touchent la même chose : c'est la
     * dernière dans le temps qui gagne, comme on s'y attend.
     */
    var horloge: Long = 0
        private set

    /** L'heure en millisecondes ; le nœud y met la sienne. Zéro : horloge de Lamport pure. */
    var montre: () -> Long = { 0L }

    fun document(id: String): Document? = documents[id]

    fun documents(): List<Document> = documents.values.toList()

    fun ouCree(id: String): Document = documents.getOrPut(id) { Document(id) }

    /** Une nouvelle horloge pour une écriture locale : plus grande que tout ce qu'on a vu. */
    fun tic(): Horloge {
        horloge = maxOf(horloge + 1, montre())
        return Horloge(horloge, moi)
    }

    private fun observer(e: Entree) {
        e.derniere?.let { if (it.compteur > horloge) horloge = it.compteur }
    }

    /**
     * Écrit des champs ; seuls ceux qui changent reçoivent une horloge.
     * Rend l'entrée partielle à diffuser, ou null si rien n'a changé.
     */
    fun modifier(docId: String, cle: String, valeurs: Map<String, Json>): Entree? {
        val doc = ouCree(docId)
        val avant = doc.entree(cle)
        val vivante = avant?.existe == true
        val changes = valeurs.filter { (k, v) -> !vivante || avant?.valeur(k) != v }
        if (changes.isEmpty()) return null
        val h = tic()
        /* Une entrée supprimée qu'on réécrit : tous ses champs repartent, pas seulement ceux qui changent. */
        val delta = Entree(changes.mapValues { Champ(it.value, h) })
        doc.fusionner(cle, delta)
        return delta
    }

    /** Supprime une entrée ; rend l'entrée à diffuser, ou null si elle n'existait pas. */
    fun supprimer(docId: String, cle: String): Entree? {
        val doc = documents[docId] ?: return null
        if (doc.entree(cle)?.existe != true) return null
        val delta = Entree(emptyMap(), tic())
        doc.fusionner(cle, delta)
        return delta
    }

    /** Fusionne une entrée reçue ; vrai si elle apporte du nouveau. */
    fun fusionner(docId: String, cle: String, recue: Entree): Boolean {
        observer(recue)
        return ouCree(docId).fusionner(cle, recue)
    }

    fun empreintes(): Map<String, String> = documents.mapValues { it.value.empreinte }

    fun json(): Json.Objet = Json.objet(
        "format" to Json.nombre(1),
        "nom" to Json.texte(nom),
        "cle" to Json.texte(Empreintes.base64(cle)),
        "horloge" to Json.nombre(horloge),
        "documents" to Json.Objet(documents.mapValues { it.value.json() })
    )

    companion object {
        fun idDepuisCle(cle: ByteArray): String =
            Empreintes.hex(Empreintes.sha256("cellule-projet:".encodeToByteArray() + cle).copyOf(8))

        /**
         * L'UUID que les téléphones du projet annoncent en Bluetooth : tiré de
         * l'identifiant public, mis en forme d'UUID version 4 pour passer partout.
         */
        fun uuidBluetooth(idPublic: String): String {
            val o = Empreintes.sha256("cellule-ble:$idPublic").copyOf(16)
            o[6] = ((o[6].toInt() and 0x0F) or 0x40).toByte()
            o[8] = ((o[8].toInt() and 0x3F) or 0x80).toByte()
            val h = Empreintes.hex(o)
            return h.substring(0, 8) + "-" + h.substring(8, 12) + "-" + h.substring(12, 16) + "-" + h.substring(16, 20) + "-" + h.substring(20, 32)
        }

        /** Relit un projet enregistré ; null si le texte n'en est pas un. */
        fun depuis(j: Json?, moi: String): Projet? {
            val o = j as? Json.Objet ?: return null
            val cle = o.texte("cle")?.let { Empreintes.depuisBase64(it) }?.takeIf { it.size >= 16 } ?: return null
            val p = Projet(cle, o.texte("nom") ?: "Projet", moi)
            p.horloge = o.entier("horloge") ?: 0
            o.objet("documents")?.champs?.forEach { (id, d) -> p.documents[id] = Document.depuis(id, d) }
            /* Une horloge jamais en retard sur ce qu'on a déjà écrit. */
            p.documents.values.forEach { d -> d.toutesLesCles().forEach { k -> d.entree(k)?.let { p.observer(it) } } }
            return p
        }
    }
}

/**
 * Ce qu'il faut pour rejoindre un projet : son nom et sa clé, plus, en
 * secours, les adresses où joindre celui qui invite quand la découverte
 * automatique du Wi-Fi est bloquée (réseau d'école, par exemple).
 */
data class Invitation(val nom: String, val cle: ByteArray, val adresses: List<String> = emptyList()) {

    val idProjet: String get() = Projet.idDepuisCle(cle)

    fun texte(): String {
        val base = "$PREFIXE:1:" + Empreintes.base64(nom.encodeToByteArray()) + ":" + Empreintes.base64(cle)
        return if (adresses.isEmpty()) base else base + ":" + adresses.joinToString(",")
    }

    override fun equals(other: Any?): Boolean =
        other is Invitation && other.nom == nom && other.cle.contentEquals(cle) && other.adresses == adresses

    override fun hashCode(): Int = nom.hashCode() * 31 + cle.contentHashCode()

    companion object {
        const val PREFIXE = "CELLULE-PROJET"

        /** Retrouve une invitation dans un texte collé ou lu dans un QR code. */
        fun lire(texte: String): Invitation? {
            val m = Regex("$PREFIXE:1:([A-Za-z0-9_-]*):([A-Za-z0-9_-]+)(?::([0-9A-Za-z.:,\\[\\]%-]+))?").find(texte) ?: return null
            val nom = Empreintes.depuisBase64(m.groupValues[1])?.decodeToString() ?: return null
            val cle = Empreintes.depuisBase64(m.groupValues[2])?.takeIf { it.size >= 16 } ?: return null
            val adresses = m.groupValues[3].split(',').map { it.trim() }.filter { it.isNotEmpty() }
            return Invitation(nom.ifBlank { "Projet" }, cle, adresses)
        }
    }
}
