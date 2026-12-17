package fr.cellule.core.reseau

/*
 * Un téléphone dans le réseau du projet : à la fois émetteur, récepteur et
 * relais.
 *
 * Le nœud ne connaît pas le tuyau. Wi-Fi, Bluetooth ou autre, un tuyau lui
 * donne des « canaux » qui portent des trames (des paquets d'octets entiers,
 * dans l'ordre). Tout le reste se passe ici, et se teste sans téléphone :
 *
 * 1. La poignée de main. Chacun annonce son appareil, l'identifiant public
 *    du projet et un nombre tiré au hasard ; chacun prouve qu'il connaît la
 *    clé du projet (HMAC-SHA256) sans jamais l'envoyer. Les deux en tirent
 *    des clés de session (HKDF) et tout ce qui suit est chiffré et
 *    authentifié (AES-256-GCM, compteurs qui ne reviennent jamais en arrière).
 *
 * 2. Le direct. Une écriture locale part tout de suite vers tous les
 *    voisins, qui la relaient à leurs voisins (inondation, avec un nombre de
 *    sauts limité et chaque message reconnu à son identifiant pour ne jamais
 *    tourner en rond). Deux téléphones à 20 m qui ne s'entendent pas se
 *    parlent par celui du milieu.
 *
 * 3. Le rattrapage. Un message perdu, un téléphone qui revient d'une pause :
 *    toutes les dix secondes et à chaque connexion, voisins comparent les
 *    empreintes de leurs documents, puis de leurs entrées, et s'envoient ce
 *    qui diffère. Rien ne se perd, même sans le direct.
 *
 * 4. La présence. Qui est là, ce qu'il a sélectionné, ce qu'il regarde, par
 *    combien de relais il passe : renvoyé toutes les trois secondes et à
 *    chaque changement, oublié au bout de douze sans nouvelles.
 *
 * 5. Les fichiers (photos de repérage). Nommés par leur empreinte, demandés
 *    morceau par morceau à un voisin qui les a ; chaque téléphone qui les
 *    reçoit peut les redonner à son tour.
 *
 * Un seul fil d'exécution doit appeler le nœud.
 */

/** Un tuyau ouvert vers un autre appareil, qui porte des trames entières, dans l'ordre. */
interface Canal {
    /** Vrai si c'est l'autre appareil qui a ouvert la connexion. */
    val entrant: Boolean

    /** « Wi-Fi », « Bluetooth »… pour l'affichage. */
    val nature: String

    /** Vrai pour un tuyau à haut débit : les photos passent de préférence par lui. */
    val rapide: Boolean

    fun envoyer(trame: ByteArray)
    fun fermer()
}

/** Le chiffrement fourni par la plateforme (javax.crypto sur Android, CryptoKit sur iPhone). */
interface Chiffrement {
    fun aleatoire(n: Int): ByteArray

    /** AES-256-GCM, nonce de 12 octets : rend le chiffré suivi de l'étiquette de 16 octets. */
    fun sceller(cle: ByteArray, nonce: ByteArray, clair: ByteArray): ByteArray

    /** L'inverse ; null si le message a été altéré ou si la clé n'est pas la bonne. */
    fun ouvrir(cle: ByteArray, nonce: ByteArray, scelle: ByteArray): ByteArray?
}

/** Où dorment les fichiers du projet, rangés par leur empreinte. */
interface MagasinBlobs {
    fun contient(nom: String): Boolean
    fun lire(nom: String): ByteArray?
    fun ecrire(nom: String, octets: ByteArray)
}

class MagasinMemoire : MagasinBlobs {
    private val m = HashMap<String, ByteArray>()
    override fun contient(nom: String) = m.containsKey(nom)
    override fun lire(nom: String) = m[nom]
    override fun ecrire(nom: String, octets: ByteArray) {
        m[nom] = octets
    }
}

/** Cet appareil, tel que les autres le voient. */
data class Identite(val appareil: String, val nom: String, val couleur: Long)

/** Ce qu'un appareil du projet fait en ce moment. */
data class Presence(
    val appareil: String,
    val nom: String,
    val couleur: Long,
    /** Le document qu'il a ouvert (un plan), ou null. */
    val doc: String?,
    /** Les clés des entrées qu'il a sélectionnées dans ce document. */
    val selection: List<String>,
    /** Ce qu'il regarde : centre x, centre y et largeur visible, en mètres ; vide si rien. */
    val vue: List<Double>,
    val activite: String,
    /** Les appareils auxquels il est relié directement. */
    val voisins: List<String>,
    /** 1 : relié directement ; 2 : par un relais ; etc. */
    val sauts: Int,
    val vuA: Long
)

data class InfoLien(
    val numero: Int,
    val appareil: String?,
    val nom: String,
    val nature: String,
    val etabli: Boolean,
    val depuis: Long
)

/** Ce que le nœud signale à l'appli. Appelé sur le fil du nœud. */
interface EcouteurNoeud {
    /** Des entrées ont changé : document → clés. [distant] : l'écriture vient d'un autre appareil. */
    fun documentsChanges(changes: Map<String, Set<String>>, distant: Boolean) {}
    fun presencesChangees() {}
    fun liensChanges() {}
    fun blobRecu(nom: String) {}
    fun journal(message: String) {}
}

class Noeud(
    val projet: Projet,
    identite: Identite,
    private val chiffrement: Chiffrement,
    private val blobs: MagasinBlobs,
    private val ecouteur: EcouteurNoeud,
    /** L'heure en millisecondes (remplaçable dans les tests). */
    private val temps: () -> Long
) {
    var identite: Identite = identite
        private set

    /** Un tuyau et l'état de sa poignée de main. */
    class Lien internal constructor(val numero: Int, val canal: Canal, val ouvertA: Long) {
        var appareil: String? = null
            internal set
        var nom: String = ""
            internal set
        var etabli: Boolean = false
            internal set
        internal var ferme = false
        internal var monNonce = ByteArray(0)
        internal var sonNonce: ByteArray? = null
        internal var preuveAttendue: ByteArray? = null
        internal var cleEnvoi: ByteArray? = null
        internal var cleReception: ByteArray? = null
        internal var compteurEnvoi = 0L
        internal var compteurReception = -1L
        internal var dernierEtat = Long.MIN_VALUE / 2
        internal var derniereReception = ouvertA
        internal val resumesEnvoyes = HashMap<String, Long>()

        /** Qui a ouvert ce tuyau. */
        internal fun initiateur(moi: String): String? = if (canal.entrant) appareil else moi
    }

    private val liens = ArrayList<Lien>()
    private var prochainNumero = 1
    private var compteurMessages = 0L
    private val vus = object : LinkedHashMap<String, Boolean>(1024, 0.75f, false) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?) = size > 20_000
    }

    private val presences = HashMap<String, Presence>()
    private var maDoc: String? = null
    private var maSelection: List<String> = emptyList()
    private var maVue: List<Double> = emptyList()
    private var monActivite = ""
    private var presenceSale = true
    private var dernierePresence = Long.MIN_VALUE / 2

    private class Transfert(val nom: String, val lien: Lien, var activite: Long) {
        var total = -1
        val morceaux = HashMap<Int, ByteArray>()
        val demandes = HashSet<Int>()
    }

    private val manquants = LinkedHashSet<String>()
    private val transferts = HashMap<String, Transfert>()
    private val refus = HashMap<String, HashMap<Int, Long>>()
    private var blobEnCache: Pair<String, ByteArray>? = null

    init {
        projet.montre = temps
        projet.documents().forEach { d -> chercherBlobs(d.id, d.toutesLesCles()) }
    }

    /* ── Ce que l'appli demande ─────────────────────────────────────────── */

    fun changerIdentite(nouvelle: Identite) {
        identite = nouvelle
        presenceSale = true
    }

    /**
     * Écrit des entrées d'un document (null : supprimer l'entrée) et diffuse
     * aussitôt ce qui change. Rend les clés qui ont vraiment changé.
     */
    fun ecrire(docId: String, changements: Map<String, Map<String, Json>?>): Set<String> {
        val deltas = LinkedHashMap<String, Entree>()
        for ((cle, valeurs) in changements) {
            val d = if (valeurs == null) projet.supprimer(docId, cle) else projet.modifier(docId, cle, valeurs)
            if (d != null) deltas[cle] = d
        }
        if (deltas.isEmpty()) return emptySet()
        val id = nouvelId()
        vus[id] = true
        val message = Json.objet(
            "t" to Json.texte("op"),
            "id" to Json.texte(id),
            "ttl" to Json.nombre(SAUTS),
            "doc" to Json.texte(docId),
            "e" to Json.Objet(deltas.mapValues { it.value.json() })
        )
        liens.filter { it.etabli }.forEach { envoyer(it, message) }
        ecouteur.documentsChanges(mapOf(docId to deltas.keys), distant = false)
        return deltas.keys
    }

    /** Range un fichier dans le projet ; rend son nom (son empreinte). */
    fun ajouterBlob(octets: ByteArray): String {
        val nom = Empreintes.nom(octets)
        if (!blobs.contient(nom)) blobs.ecrire(nom, octets)
        manquants.remove(nom)
        return nom
    }

    fun aLeBlob(nom: String): Boolean = blobs.contient(nom)

    /** Ce que fait cet appareil, pour les autres : diffusé au plus vite, dix fois par seconde au plus. */
    fun presence(doc: String?, selection: List<String>, vue: List<Double>, activite: String = monActivite) {
        if (doc == maDoc && selection == maSelection && vue == maVue && activite == monActivite) return
        maDoc = doc
        maSelection = selection
        maVue = vue
        monActivite = activite
        presenceSale = true
    }

    fun presences(): List<Presence> = presences.values.sortedBy { it.nom.lowercase() }

    fun liens(): List<InfoLien> = liens.map { InfoLien(it.numero, it.appareil, it.nom, it.canal.nature, it.etabli, it.ouvertA) }

    fun estRelie(appareil: String): Boolean = liens.any { it.etabli && it.appareil == appareil }

    /** Les fichiers qu'on attend encore. */
    fun blobsManquants(): Set<String> = manquants.toSet()

    /* ── Ce que les tuyaux signalent ────────────────────────────────────── */

    /** Un tuyau vient de s'ouvrir : la poignée de main commence. */
    fun canalOuvert(canal: Canal): Lien {
        val l = Lien(prochainNumero++, canal, temps())
        l.monNonce = chiffrement.aleatoire(16)
        liens.add(l)
        envoyerClair(
            l, Json.objet(
                "t" to Json.texte("bonjour"),
                "app" to Json.texte("cellule"),
                "proto" to Json.nombre(PROTOCOLE),
                "dev" to Json.texte(identite.appareil),
                "nom" to Json.texte(identite.nom),
                "projet" to Json.texte(projet.id),
                "n" to Json.texte(Empreintes.base64(l.monNonce))
            )
        )
        ecouteur.liensChanges()
        return l
    }

    fun canalFerme(l: Lien) {
        if (l.ferme) return
        l.ferme = true
        val etait = l.etabli
        l.etabli = false
        liens.remove(l)
        transferts.values.removeAll { it.lien === l }
        if (etait) ecouteur.journal("Déconnecté de ${l.nom.ifBlank { l.appareil ?: "?" }} (${l.canal.nature})")
        ecouteur.liensChanges()
    }

    fun trameRecue(l: Lien, trame: ByteArray) {
        if (l.ferme || trame.isEmpty()) return
        l.derniereReception = temps()
        try {
            when (trame[0].toInt()) {
                TRAME_CLAIRE -> {
                    if (l.etabli) return fermer(l, "message en clair après la poignée de main")
                    val j = Json.lire(trame.copyOfRange(1, trame.size).decodeToString()) as? Json.Objet ?: return fermer(l, "trame illisible")
                    poigneeDeMain(l, j)
                }
                TRAME_SCELLEE -> {
                    if (!l.etabli || trame.size < 9 + 16) return fermer(l, "trame scellée inattendue")
                    var compteur = 0L
                    for (k in 1..8) compteur = (compteur shl 8) or (trame[k].toLong() and 0xff)
                    if (compteur <= l.compteurReception) return
                    val clair = chiffrement.ouvrir(l.cleReception!!, nonce(compteur), trame.copyOfRange(9, trame.size))
                        ?: return fermer(l, "trame altérée")
                    l.compteurReception = compteur
                    val j = Json.lire(clair.decodeToString()) as? Json.Objet ?: return
                    message(l, j)
                }
                else -> fermer(l, "trame inconnue")
            }
        } catch (e: JsonInvalide) {
            fermer(l, "JSON invalide")
        }
    }

    /** À appeler souvent (dix fois par seconde) : rattrapage, présence, fichiers, délais. */
    fun tic() {
        val t = temps()
        for (l in liens.toList()) {
            if (!l.etabli && t - l.ouvertA > DELAI_POIGNEE) fermer(l, "poignée de main trop longue")
            else if (l.etabli && t - l.derniereReception > DELAI_SILENCE) fermer(l, "plus de nouvelles")
            else if (l.etabli && t - l.dernierEtat >= PERIODE_ETAT) envoyerEtat(l)
        }
        if ((presenceSale && t - dernierePresence >= 100) || t - dernierePresence >= PERIODE_PRESENCE) diffuserPresence()
        if (presences.values.removeAll { t - it.vuA > OUBLI_PRESENCE }) ecouteur.presencesChangees()
        ticBlobs(t)
    }

    fun fermerTout() {
        liens.toList().forEach { l ->
            if (l.etabli) envoyer(l, Json.objet("t" to Json.texte("au-revoir")))
            fermer(l, null)
        }
    }

    /* ── Poignée de main ────────────────────────────────────────────────── */

    private fun poigneeDeMain(l: Lien, j: Json.Objet) {
        when (j.texte("t")) {
            "bonjour" -> {
                if (j.texte("app") != "cellule") return fermer(l, "pas une appli Cellule")
                val proto = j.entier("proto") ?: 0
                if (proto < PROTOCOLE_MIN) return refuser(l, "version", "Cette version de Cellule est trop ancienne pour l'autre appareil.")
                if (j.texte("projet") != projet.id) return refuser(l, "projet", "Pas le même projet.")
                val dev = j.texte("dev") ?: return fermer(l, "appareil inconnu")
                if (dev == identite.appareil) return fermer(l, null)
                val n = j.texte("n")?.let { Empreintes.depuisBase64(it) }?.takeIf { it.size >= 16 } ?: return fermer(l, "nonce absent")
                l.appareil = dev
                l.nom = j.texte("nom") ?: ""
                l.sonNonce = n
                val a = identite.appareil + ":" + Empreintes.base64(l.monNonce)
                val b = dev + ":" + Empreintes.base64(n)
                val (x, y) = if (a < b) a to b else b to a
                val transcript = Empreintes.sha256("cellule1|${projet.id}|$x|$y")
                l.preuveAttendue = Empreintes.hmac(projet.cle, "preuve|$dev|".encodeToByteArray() + transcript)
                val cles = Empreintes.hkdf(projet.cle, transcript, "cellule1 session".encodeToByteArray(), 64)
                val premiere = cles.copyOfRange(0, 32)
                val seconde = cles.copyOfRange(32, 64)
                if (identite.appareil < dev) {
                    l.cleEnvoi = premiere; l.cleReception = seconde
                } else {
                    l.cleEnvoi = seconde; l.cleReception = premiere
                }
                val preuve = Empreintes.hmac(projet.cle, "preuve|${identite.appareil}|".encodeToByteArray() + transcript)
                envoyerClair(l, Json.objet("t" to Json.texte("preuve"), "mac" to Json.texte(Empreintes.base64(preuve))))
            }
            "preuve" -> {
                val attendue = l.preuveAttendue ?: return fermer(l, "preuve avant bonjour")
                val mac = j.texte("mac")?.let { Empreintes.depuisBase64(it) } ?: return fermer(l, "preuve absente")
                if (!Empreintes.egales(mac, attendue)) return refuser(l, "cle", "Clé du projet différente.")
                l.etabli = true
                ecouteur.journal("Relié à ${l.nom.ifBlank { l.appareil ?: "?" }} (${l.canal.nature})")
                if (!garderUnSeulLien(l)) return
                envoyerEtat(l)
                presenceSale = true
                ecouteur.liensChanges()
            }
            "refus" -> {
                ecouteur.journal("Refusé par l'autre appareil : " + (j.texte("texte") ?: j.texte("raison") ?: "?"))
                fermer(l, null)
            }
            else -> fermer(l, "message inattendu pendant la poignée de main")
        }
    }

    /**
     * Deux tuyaux vers le même appareil (Wi-Fi et Bluetooth, ou deux qui se
     * sont ouverts en même temps) : on garde le plus rapide, puis celui ouvert
     * par le plus petit identifiant — les deux côtés font le même choix.
     * Rend faux si c'est [nouveau] qui vient d'être fermé.
     */
    private fun garderUnSeulLien(nouveau: Lien): Boolean {
        val autre = liens.firstOrNull { it !== nouveau && it.etabli && it.appareil == nouveau.appareil } ?: return true
        val petit = minOf(identite.appareil, nouveau.appareil ?: "")
        fun rang(l: Lien) = (if (l.canal.rapide) 2 else 0) + (if (l.initiateur(identite.appareil) == petit) 1 else 0)
        val (garde, jete) = when {
            rang(nouveau) > rang(autre) -> nouveau to autre
            rang(nouveau) < rang(autre) -> autre to nouveau
            nouveau.numero < autre.numero -> nouveau to autre
            else -> autre to nouveau
        }
        fermer(jete, null)
        return garde === nouveau
    }

    private fun refuser(l: Lien, raison: String, texte: String) {
        envoyerClair(l, Json.objet("t" to Json.texte("refus"), "raison" to Json.texte(raison), "texte" to Json.texte(texte)))
        ecouteur.journal("Connexion refusée : $texte")
        fermer(l, null)
    }

    private fun fermer(l: Lien, raison: String?) {
        if (l.ferme) return
        if (raison != null) ecouteur.journal("Fermé : $raison")
        runCatching { l.canal.fermer() }
        canalFerme(l)
    }

    /* ── Messages ───────────────────────────────────────────────────────── */

    private fun message(l: Lien, j: Json.Objet) {
        when (j.texte("t")) {
            "etat" -> recevoirEtat(l, j)
            "resume" -> recevoirResume(l, j)
            "entrees" -> {
                val doc = j.texte("doc") ?: return
                fusionnerEtSignaler(doc, j.objet("e"))
            }
            "op", "presence" -> {
                val id = j.texte("id") ?: return
                if (vus.containsKey(id)) return
                vus[id] = true
                val ttl = (j.entier("ttl") ?: 1).toInt()
                if (j.texte("t") == "op") {
                    val doc = j.texte("doc") ?: return
                    fusionnerEtSignaler(doc, j.objet("e"))
                } else recevoirPresence(j, ttl)
                if (ttl > 1) {
                    val relais = Json.Objet(j.champs + ("ttl" to Json.nombre(ttl - 1)))
                    liens.filter { it.etabli && it !== l }.forEach { envoyer(it, relais) }
                }
            }
            "blob?" -> donnerMorceau(l, j)
            "blob" -> recevoirMorceau(l, j)
            "sans-blob" -> {
                val nom = j.texte("h") ?: return
                refus.getOrPut(nom) { HashMap() }[l.numero] = temps()
                if (transferts[nom]?.lien === l) transferts.remove(nom)
            }
            "au-revoir" -> fermer(l, null)
        }
    }

    private fun fusionnerEtSignaler(doc: String, e: Json.Objet?) {
        val changees = HashSet<String>()
        e?.champs?.forEach { (cle, v) ->
            val entree = Entree.depuis(v) ?: return@forEach
            if (projet.fusionner(doc, cle, entree)) changees.add(cle)
        }
        if (changees.isEmpty()) return
        chercherBlobs(doc, changees)
        ecouteur.documentsChanges(mapOf(doc to changees), distant = true)
    }

    private fun envoyerEtat(l: Lien) {
        l.dernierEtat = temps()
        envoyer(l, Json.objet("t" to Json.texte("etat"), "docs" to Json.Objet(projet.empreintes().mapValues { Json.texte(it.value) })))
    }

    private fun recevoirEtat(l: Lien, j: Json.Objet) {
        val leurs = j.objet("docs")?.champs?.mapValues { (it.value as? Json.Texte)?.valeur } ?: return
        val miennes = projet.empreintes()
        (leurs.keys + miennes.keys).forEach { doc -> if (leurs[doc] != miennes[doc]) envoyerResume(l, doc) }
    }

    private fun envoyerResume(l: Lien, doc: String) {
        l.resumesEnvoyes[doc] = temps()
        val r = projet.document(doc)?.resume() ?: emptyMap()
        envoyer(l, Json.objet("t" to Json.texte("resume"), "doc" to Json.texte(doc), "e" to Json.Objet(r.mapValues { Json.texte(it.value) })))
    }

    private fun recevoirResume(l: Lien, j: Json.Objet) {
        val doc = j.texte("doc") ?: return
        val leurs = j.objet("e")?.champs?.mapValues { (it.value as? Json.Texte)?.valeur } ?: emptyMap()
        val d = projet.document(doc)
        val miennes = d?.resume() ?: emptyMap()
        /* Ce que j'ai et qui leur manque, ou qui diffère : je l'envoie. */
        val aEnvoyer = miennes.filter { (k, v) -> leurs[k] != v }.keys
        if (d != null) {
            aEnvoyer.chunked(LOT).forEach { lot ->
                envoyer(l, Json.objet(
                    "t" to Json.texte("entrees"),
                    "doc" to Json.texte(doc),
                    "e" to Json.Objet(lot.associateWith { d.entree(it)!!.json() })
                ))
            }
        }
        /* Ce qu'ils ont et qui me manque : mon résumé le leur dira. */
        val ilsOntPlus = leurs.keys.any { it !in miennes }
        if ((aEnvoyer.isNotEmpty() || ilsOntPlus) && temps() - (l.resumesEnvoyes[doc] ?: Long.MIN_VALUE / 2) > 5_000) envoyerResume(l, doc)
    }

    /* ── Présence ───────────────────────────────────────────────────────── */

    private fun diffuserPresence() {
        presenceSale = false
        dernierePresence = temps()
        val id = nouvelId()
        vus[id] = true
        val m = Json.objet(
            "t" to Json.texte("presence"),
            "id" to Json.texte(id),
            "ttl" to Json.nombre(SAUTS),
            "dev" to Json.texte(identite.appareil),
            "nom" to Json.texte(identite.nom),
            "couleur" to Json.nombre(identite.couleur),
            "doc" to (maDoc?.let { Json.texte(it) } ?: Json.Nul),
            "sel" to Json.textes(maSelection),
            "vue" to Json.liste(maVue.map { Json.nombre(it) }),
            "act" to Json.texte(monActivite),
            "voisins" to Json.textes(liens.filter { it.etabli }.mapNotNull { it.appareil }.distinct())
        )
        liens.filter { it.etabli }.forEach { envoyer(it, m) }
    }

    private fun recevoirPresence(j: Json.Objet, ttl: Int) {
        val dev = j.texte("dev") ?: return
        if (dev == identite.appareil) return
        presences[dev] = Presence(
            appareil = dev,
            nom = j.texte("nom") ?: "",
            couleur = j.entier("couleur") ?: 0xFF888888,
            doc = j.texte("doc"),
            selection = j.tableau("sel")?.elements?.mapNotNull { (it as? Json.Texte)?.valeur } ?: emptyList(),
            vue = j.tableau("vue")?.elements?.mapNotNull { (it as? Json.Nombre)?.valeur } ?: emptyList(),
            activite = j.texte("act") ?: "",
            voisins = j.tableau("voisins")?.elements?.mapNotNull { (it as? Json.Texte)?.valeur } ?: emptyList(),
            sauts = (SAUTS - ttl + 1).coerceAtLeast(1),
            vuA = temps()
        )
        ecouteur.presencesChangees()
    }

    /* ── Fichiers ───────────────────────────────────────────────────────── */

    private fun chercherBlobs(doc: String, cles: Collection<String>) {
        val d = projet.document(doc) ?: return
        for (cle in cles) {
            val e = d.entree(cle) ?: continue
            if (!e.existe) continue
            for ((nomChamp, champ) in e.champs) {
                if (!nomChamp.startsWith("blob")) continue
                val nom = (champ.valeur as? Json.Texte)?.valeur ?: continue
                if (nom.length == 32 && !blobs.contient(nom)) manquants.add(nom)
            }
        }
    }

    private fun ticBlobs(t: Long) {
        transferts.values.removeAll { t - it.activite > DELAI_TRANSFERT }
        if (transferts.size >= 2) return
        for (nom in manquants.toList()) {
            if (transferts.size >= 2) break
            if (transferts.containsKey(nom)) continue
            val refuses = refus[nom]?.filterValues { t - it < ATTENTE_REFUS }?.keys ?: emptySet()
            val l = liens.filter { it.etabli && it.numero !in refuses }.maxByOrNull { if (it.canal.rapide) 1 else 0 } ?: break
            val tr = Transfert(nom, l, t)
            transferts[nom] = tr
            tr.demandes.add(0)
            envoyer(l, Json.objet("t" to Json.texte("blob?"), "h" to Json.texte(nom), "i" to Json.nombre(0)))
        }
    }

    private fun donnerMorceau(l: Lien, j: Json.Objet) {
        val nom = j.texte("h") ?: return
        val i = (j.entier("i") ?: 0).toInt()
        val octets = blobEnCache?.takeIf { it.first == nom }?.second ?: blobs.lire(nom)?.also { blobEnCache = nom to it }
        if (octets == null) {
            envoyer(l, Json.objet("t" to Json.texte("sans-blob"), "h" to Json.texte(nom)))
            return
        }
        val n = maxOf(1, (octets.size + MORCEAU - 1) / MORCEAU)
        if (i !in 0 until n) return
        val debut = i * MORCEAU
        val morceau = octets.copyOfRange(debut, minOf(octets.size, debut + MORCEAU))
        envoyer(l, Json.objet(
            "t" to Json.texte("blob"),
            "h" to Json.texte(nom),
            "i" to Json.nombre(i),
            "n" to Json.nombre(n),
            "d" to Json.texte(Empreintes.base64(morceau))
        ))
    }

    private fun recevoirMorceau(l: Lien, j: Json.Objet) {
        val nom = j.texte("h") ?: return
        val tr = transferts[nom]?.takeIf { it.lien === l } ?: return
        val i = (j.entier("i") ?: return).toInt()
        val n = (j.entier("n") ?: return).toInt()
        if (n <= 0 || n > MAX_MORCEAUX || i !in 0 until n) return
        val d = j.texte("d")?.let { Empreintes.depuisBase64(it) } ?: return
        tr.activite = temps()
        tr.total = n
        tr.morceaux[i] = d
        tr.demandes.remove(i)
        if (tr.morceaux.size == n) {
            val tout = ByteArray(tr.morceaux.values.sumOf { it.size })
            var p = 0
            for (k in 0 until n) {
                val m = tr.morceaux[k] ?: return
                m.copyInto(tout, p)
                p += m.size
            }
            transferts.remove(nom)
            if (Empreintes.nom(tout) != nom) {
                refus.getOrPut(nom) { HashMap() }[l.numero] = temps()
                ecouteur.journal("Fichier reçu altéré, redemandé ailleurs")
                return
            }
            blobs.ecrire(nom, tout)
            manquants.remove(nom)
            ecouteur.blobRecu(nom)
            return
        }
        /* Quatre morceaux en route à la fois. */
        var k = 0
        while (tr.demandes.size < 4 && k < n) {
            if (!tr.morceaux.containsKey(k) && k !in tr.demandes) {
                tr.demandes.add(k)
                envoyer(l, Json.objet("t" to Json.texte("blob?"), "h" to Json.texte(nom), "i" to Json.nombre(k)))
            }
            k++
        }
    }

    /* ── Envoi ──────────────────────────────────────────────────────────── */

    private fun nouvelId(): String = identite.appareil + ":" + (++compteurMessages) + ":" + temps().toString(36)

    private fun nonce(compteur: Long): ByteArray {
        val n = ByteArray(12)
        for (k in 0 until 8) n[11 - k] = (compteur ushr (8 * k)).toByte()
        return n
    }

    private fun envoyerClair(l: Lien, j: Json) {
        if (l.ferme) return
        l.canal.envoyer(byteArrayOf(TRAME_CLAIRE.toByte()) + j.ecrire().encodeToByteArray())
    }

    private fun envoyer(l: Lien, j: Json) {
        if (!l.etabli || l.ferme) return
        val c = ++l.compteurEnvoi
        val scelle = chiffrement.sceller(l.cleEnvoi!!, nonce(c), j.ecrire().encodeToByteArray())
        val trame = ByteArray(9 + scelle.size)
        trame[0] = TRAME_SCELLEE.toByte()
        for (k in 0 until 8) trame[8 - k] = (c ushr (8 * k)).toByte()
        scelle.copyInto(trame, 9)
        l.canal.envoyer(trame)
    }

    companion object {
        /** La version du protocole ; voir docs/v6/PROTOCOLE.md. */
        const val PROTOCOLE = 1
        const val PROTOCOLE_MIN = 1
        const val SAUTS = 8
        const val TRAME_CLAIRE = 1
        const val TRAME_SCELLEE = 2
        const val PERIODE_ETAT = 10_000L
        const val PERIODE_PRESENCE = 3_000L
        const val OUBLI_PRESENCE = 12_000L
        const val DELAI_POIGNEE = 15_000L
        const val DELAI_SILENCE = 35_000L
        const val DELAI_TRANSFERT = 20_000L
        const val LOT = 100
        const val MORCEAU = 24 * 1024
        const val MAX_MORCEAUX = 1200
        /** Un voisin qui n'avait pas un fichier : on le lui redemande après ce délai (il l'a peut-être reçu entre-temps). */
        const val ATTENTE_REFUS = 4_000L
    }
}
