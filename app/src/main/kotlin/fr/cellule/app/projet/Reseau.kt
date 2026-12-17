package fr.cellule.app.projet

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import fr.cellule.app.PlansSol
import fr.cellule.core.PlanSol
import fr.cellule.core.reseau.Document
import fr.cellule.core.reseau.DossierPartage
import fr.cellule.core.reseau.Empreintes
import fr.cellule.core.reseau.FilPartage
import fr.cellule.core.reseau.Identite
import fr.cellule.core.reseau.InfoLien
import fr.cellule.core.reseau.Invitation
import fr.cellule.core.reseau.Json
import fr.cellule.core.reseau.MembresPartage
import fr.cellule.core.reseau.PlanPartage
import fr.cellule.core.reseau.Presence
import fr.cellule.core.reseau.Projet
import fr.cellule.core.reseau.jvm.EcouteurMoteur
import fr.cellule.core.reseau.jvm.MoteurReseau
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Le réseau du projet, côté appli : le projet ouvert, son moteur, l'état que
 * l'écran affiche.
 *
 * Le projet ouvert tourne toujours, en ligne ou non : tout ce qu'on fait hors
 * ligne s'enregistre et part dès que les téléphones se retrouvent. « En
 * ligne » ne fait qu'ouvrir les tuyaux (Wi-Fi local, Bluetooth).
 *
 * Le moteur vit sur son propre fil ; l'écran ne lit que des copies figées
 * des documents, renvoyées à chaque changement.
 */
object Reseau {

    data class ResumeProjet(val id: String, val nom: String)

    /** Les couleurs des personnes sur le plateau : vives, distinctes des teintes de l'appli. */
    val COULEURS = listOf(0xFFE53935, 0xFFFB8C00, 0xFFF4C20D, 0xFF43A047, 0xFF00ACC1, 0xFF1E88E5, 0xFF8E24AA, 0xFFD81B60)

    private var app: Context? = null
    private lateinit var prefs: SharedPreferences
    private val principal = Handler(Looper.getMainLooper())

    var appareil: String = ""
        private set
    var nom by mutableStateOf("")
        private set
    var couleur by mutableLongStateOf(COULEURS.first())
        private set

    var projets by mutableStateOf<List<ResumeProjet>>(emptyList())
        private set
    var actif by mutableStateOf<String?>(null)
        private set
    var nomProjet by mutableStateOf("")
        private set
    var enLigne by mutableStateOf(false)
        private set
    var liens by mutableStateOf<List<InfoLien>>(emptyList())
        private set
    var presences by mutableStateOf<List<Presence>>(emptyList())
        private set
    var documents by mutableStateOf<Map<String, Document>>(emptyMap())
        private set
    var journal by mutableStateOf<List<String>>(emptyList())
        private set
    /** Monte à chaque fichier reçu : les vignettes se rechargent. */
    var fichiersRecus by mutableIntStateOf(0)
        private set
    var adresses by mutableStateOf<List<String>>(emptyList())
        internal set
    var bluetooth by mutableStateOf(false)
        private set

    /*
     * Pour chaque plan partagé, le plan tel qu'envoyé ou reçu en dernier : on
     * n'envoie que ce qui a changé depuis, champ par champ. Tout se passe sur
     * le fil de l'écran, dans le même instant que l'éditeur ouvert : la base
     * et le plan affiché ne se décalent jamais.
     */
    private val bases = HashMap<Long, PlanSol>()
    private val ecouteursPlans = HashMap<Long, (Document, Set<String>) -> Unit>()

    /** L'éditeur ouvert sur ce plan reçoit les changements des autres au moment même où ils arrivent. */
    fun ecouterPlan(planLocal: Long, f: (Document, Set<String>) -> Unit) {
        ecouteursPlans[planLocal] = f
    }

    fun oublierPlan(planLocal: Long, f: (Document, Set<String>) -> Unit) {
        if (ecouteursPlans[planLocal] === f) ecouteursPlans.remove(planLocal)
    }

    private var moteur: MoteurReseau? = null
    private var wifi: WifiLocal? = null
    private var maillageBt: Bluetooth? = null
    private val heure = SimpleDateFormat("HH:mm:ss", Locale.FRANCE)

    fun charger(contexte: Context) {
        if (app != null) return
        val c = contexte.applicationContext
        app = c
        prefs = c.getSharedPreferences("cellule_reseau", Context.MODE_PRIVATE)
        PlansSol.charger(c)
        appareil = prefs.getString("appareil", null) ?: Empreintes.hex(ByteArray(6).also { SecureRandom().nextBytes(it) }).also {
            prefs.edit().putString("appareil", it).apply()
        }
        nom = prefs.getString("nom", "") ?: ""
        couleur = prefs.getLong("couleur", COULEURS[(appareil.hashCode() and 0x7fffffff) % COULEURS.size])
        bluetooth = prefs.getBoolean("bluetooth", false)
        projets = lireListe()
        prefs.getString("actif", null)?.takeIf { id -> projets.any { it.id == id } }?.let { ouvrir(it) }
    }

    private fun dossier(id: String) = File(app!!.filesDir, "projets/$id")

    /** Le fichier d'une photo du projet ouvert, s'il est déjà là. */
    fun fichier(nomBlob: String): File? {
        val id = actif ?: return null
        if (!nomBlob.matches(Regex("[0-9a-f]{32}"))) return null
        return File(dossier(id), "fichiers/$nomBlob").takeIf { it.exists() }
    }

    private fun lireListe(): List<ResumeProjet> = runCatching {
        val o = JSONObject(prefs.getString("projets", "{}") ?: "{}")
        o.keys().asSequence().map { ResumeProjet(it, o.optString(it)) }.filter { File(dossier(it.id), "projet.json").exists() }.toList()
    }.getOrDefault(emptyList()).sortedBy { it.nom.lowercase() }

    private fun ecrireListe(l: List<ResumeProjet>) {
        val o = JSONObject()
        l.forEach { o.put(it.id, it.nom) }
        prefs.edit().putString("projets", o.toString()).apply()
        projets = l.sortedBy { it.nom.lowercase() }
    }

    /* ── Qui je suis ────────────────────────────────────────────────────── */

    fun changerIdentite(nouveauNom: String, nouvelleCouleur: Long) {
        nom = nouveauNom.trim().take(30)
        couleur = nouvelleCouleur
        prefs.edit().putString("nom", nom).putLong("couleur", couleur).apply()
        moteur?.poster { n ->
            n.changerIdentite(identite())
            n.ecrire(MembresPartage.ID, mapOf(appareil to MembresPartage.champs(nom, couleur)))
        }
    }

    private fun identite() = Identite(appareil, nom.ifBlank { "Téléphone" }, couleur)

    /* ── Projets ────────────────────────────────────────────────────────── */

    /** Crée un projet, avec un premier dossier de repérages, et l'ouvre. */
    fun creer(nomDuProjet: String) {
        val cle = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val p = Projet(cle, nomDuProjet.trim().ifBlank { "Projet" }, appareil)
        MoteurReseau.enregistrerSansMoteur(dossier(p.id), p)
        ecrireListe(projets + ResumeProjet(p.id, p.nom))
        ouvrir(p.id)
        nouveauDossier("Repérages")
    }

    /** Rejoint le projet d'une invitation (ou rouvre celui qu'on a déjà) et se met en ligne. */
    fun rejoindre(inv: Invitation) {
        if (projets.none { it.id == inv.idProjet }) {
            val p = Projet(inv.cle, inv.nom, appareil)
            MoteurReseau.enregistrerSansMoteur(dossier(p.id), p)
            ecrireListe(projets + ResumeProjet(p.id, p.nom))
        }
        ouvrir(inv.idProjet)
        passerEnLigne()
        inv.adresses.forEach { a ->
            val h = a.substringBeforeLast(':')
            val port = a.substringAfterLast(':').toIntOrNull() ?: return@forEach
            moteur?.connecter(h, port)
        }
    }

    fun ouvrir(id: String) {
        val c = app ?: return
        if (actif == id && moteur != null) return
        fermerMoteur()
        val projet = MoteurReseau.charger(dossier(id), appareil) ?: return
        val m = lancerMoteur(projet)
        moteur = m
        actif = id
        nomProjet = projet.nom
        prefs.edit().putString("actif", id).apply()
        documents = runCatching { m.sur { n -> n.projet.documents().associate { it.id to it.copie() } }.get(3, TimeUnit.SECONDS) }.getOrDefault(emptyMap())
        m.poster { n -> n.ecrire(MembresPartage.ID, mapOf(appareil to MembresPartage.champs(identite().nom, couleur))) }
        if (prefs.getBoolean("enLigne:$id", false)) passerEnLigne()
        ServiceReseau.mettreAJour(c)
    }

    private fun lancerMoteur(projet: Projet): MoteurReseau {
        lateinit var m: MoteurReseau
        m = MoteurReseau(projet, identite(), dossier(projet.id), object : EcouteurMoteur {
            override fun documentsChanges(changes: Map<String, Set<String>>, distant: Boolean) {
                val copies = changes.keys.mapNotNull { m.noeud.projet.document(it)?.copie() }
                principal.post { if (moteur === m) recevoirDocuments(copies, changes, distant) }
            }
            override fun presencesChangees() {
                val p = m.noeud.presences()
                principal.post { if (moteur === m) presences = p }
            }
            override fun liensChanges() {
                val l = m.noeud.liens()
                principal.post {
                    if (moteur === m) {
                        liens = l
                        app?.let { ServiceReseau.mettreAJour(it) }
                    }
                }
            }
            override fun blobRecu(nom: String) {
                principal.post { fichiersRecus++ }
            }
            override fun journal(message: String) {
                val ligne = heure.format(Date()) + "  " + message
                principal.post { journal = (journal + ligne).takeLast(80) }
            }
        })
        return m
    }

    private fun fermerMoteur() {
        wifi?.arreter()
        wifi = null
        maillageBt?.arreter()
        maillageBt = null
        moteur?.arreter()
        moteur = null
        enLigne = false
        liens = emptyList()
        presences = emptyList()
        documents = emptyMap()
        bases.clear()
        actif = null
    }

    /** Oublie le projet sur ce téléphone. Les plans de feu restent dans tes plans, détachés. */
    fun quitter(id: String) {
        val c = app ?: return
        if (actif == id) {
            fermerMoteur()
            prefs.edit().remove("actif").apply()
        }
        dossier(id).deleteRecursively()
        prefs.edit().remove("plans:$id").remove("ignores:$id").remove("enLigne:$id").apply()
        ecrireListe(projets.filterNot { it.id == id })
        ServiceReseau.mettreAJour(c)
    }

    fun invitation(): Invitation? {
        val m = moteur ?: return null
        val cle = runCatching { m.sur { it.projet.cle }.get(2, TimeUnit.SECONDS) }.getOrNull() ?: return null
        return Invitation(nomProjet, cle, if (enLigne) adresses else emptyList())
    }

    fun renommerProjet(nouveau: String) {
        val id = actif ?: return
        val n = nouveau.trim().ifBlank { return }
        nomProjet = n
        moteur?.poster { it.projet.nom = n }
        ecrireListe(projets.map { if (it.id == id) it.copy(nom = n) else it })
    }

    /* ── En ligne ───────────────────────────────────────────────────────── */

    fun passerEnLigne() {
        val c = app ?: return
        val m = moteur ?: return
        val id = actif ?: return
        if (enLigne) return
        enLigne = true
        prefs.edit().putBoolean("enLigne:$id", true).apply()
        wifi = WifiLocal(c, m, id, appareil) { message -> principal.post { journal = (journal + heure.format(Date()) + "  " + message).takeLast(80) } }
            .also { it.demarrer() }
        if (bluetooth) demarrerBluetooth()
        ServiceReseau.mettreAJour(c)
    }

    fun passerHorsLigne() {
        val c = app ?: return
        actif?.let { prefs.edit().putBoolean("enLigne:$it", false).apply() }
        wifi?.arreter()
        wifi = null
        maillageBt?.arreter()
        maillageBt = null
        enLigne = false
        moteur?.poster { it.fermerTout() }
        ServiceReseau.mettreAJour(c)
    }

    fun connecterA(adresse: String): Boolean {
        val h = adresse.trim().substringBeforeLast(':')
        val port = adresse.trim().substringAfterLast(':').toIntOrNull() ?: return false
        if (h.isBlank()) return false
        moteur?.connecter(h, port) ?: return false
        return true
    }

    fun changerBluetooth(oui: Boolean) {
        bluetooth = oui
        prefs.edit().putBoolean("bluetooth", oui).apply()
        if (!enLigne) return
        if (oui) demarrerBluetooth() else {
            maillageBt?.arreter()
            maillageBt = null
        }
    }

    private fun demarrerBluetooth() {
        val c = app ?: return
        val m = moteur ?: return
        val id = actif ?: return
        if (maillageBt != null) return
        maillageBt = Bluetooth(c, m, id, appareil) { message -> principal.post { journal = (journal + heure.format(Date()) + "  " + message).takeLast(80) } }
            .also { it.demarrer() }
    }

    /** Le nombre de personnes vues sur le plateau. */
    val nombreDePresents: Int get() = presences.size

    /* ── Documents ──────────────────────────────────────────────────────── */

    private fun recevoirDocuments(copies: List<Document>, changes: Map<String, Set<String>>, distant: Boolean) {
        documents = documents + copies.associateBy { it.id }
        if (!distant) return
        for (doc in copies) {
            if (doc.genre == PlanPartage.GENRE || doc.id.startsWith("plan:")) appliquerPlanDistant(doc, changes[doc.id] ?: emptySet())
        }
    }

    /** Écrit dans un document du projet ouvert. */
    fun ecrire(docId: String, changementsDoc: Map<String, Map<String, Json>?>) {
        moteur?.poster { it.ecrire(docId, changementsDoc) }
    }

    fun nouveauDossier(titre: String): String {
        val id = "dossier:" + Empreintes.hex(ByteArray(6).also { SecureRandom().nextBytes(it) })
        ecrire(id, mapOf(Document.META to DossierPartage.meta(titre.trim().ifBlank { "Dossier" })))
        return id
    }

    fun envoyerMessage(texte: String) {
        val t = texte.trim().ifBlank { return }
        val date = System.currentTimeMillis()
        ecrire(FilPartage.ID, mapOf(
            Document.META to mapOf("genre" to Json.texte(FilPartage.GENRE), "titre" to Json.texte("Fil")),
            "m:$date-$appareil" to FilPartage.champs(t, appareil, date)
        ))
    }

    /** Range une photo dans le projet (hors du fil de l'écran) ; rend son empreinte. */
    fun ajouterFichier(octets: ByteArray): String? =
        runCatching { moteur?.sur { it.ajouterBlob(octets) }?.get(10, TimeUnit.SECONDS) }.getOrNull()

    fun nomDe(appareilId: String): String =
        if (appareilId == appareil) (nom.ifBlank { "Moi" })
        else presences.firstOrNull { it.appareil == appareilId }?.nom
            ?: MembresPartage.membres(documents[MembresPartage.ID]).firstOrNull { it.appareil == appareilId }?.nom
            ?: "Quelqu'un"

    fun couleurDe(appareilId: String): Long =
        if (appareilId == appareil) couleur
        else presences.firstOrNull { it.appareil == appareilId }?.couleur
            ?: MembresPartage.membres(documents[MembresPartage.ID]).firstOrNull { it.appareil == appareilId }?.couleur
            ?: 0xFF888888

    /* ── Plans de feu partagés ──────────────────────────────────────────── */

    private fun liensPlans(): MutableMap<String, Long> {
        val id = actif ?: return mutableMapOf()
        val o = runCatching { JSONObject(prefs.getString("plans:$id", "{}") ?: "{}") }.getOrDefault(JSONObject())
        return o.keys().asSequence().associateWith { o.optLong(it) }.toMutableMap()
    }

    private fun ecrireLiensPlans(m: Map<String, Long>) {
        val id = actif ?: return
        val o = JSONObject()
        m.forEach { (k, v) -> o.put(k, v) }
        prefs.edit().putString("plans:$id", o.toString()).apply()
        versionLiens++
    }

    /** Monte quand un plan est partagé ou détaché : les écrans relisent. */
    var versionLiens by mutableIntStateOf(0)
        private set

    private fun ignores(): Set<String> = actif?.let { prefs.getStringSet("ignores:$it", emptySet()) } ?: emptySet()

    /** Le document du projet ouvert qui porte ce plan local, s'il est partagé. */
    fun docDuPlan(planLocal: Long): String? = liensPlans().entries.firstOrNull { it.value == planLocal }?.key

    fun planDuDoc(docId: String): Long? = liensPlans()[docId]

    /** Partage un de mes plans au projet ouvert. */
    fun partagerPlan(plan: PlanSol): String? {
        if (moteur == null) return null
        docDuPlan(plan.identifiant)?.let { return it }
        val docId = "plan:" + Empreintes.hex(ByteArray(6).also { SecureRandom().nextBytes(it) })
        ecrireLiensPlans(liensPlans() + (docId to plan.identifiant))
        publierPlan(plan)
        return docId
    }

    /** Envoie ce qui a changé dans un plan partagé (rien s'il ne l'est pas). */
    fun publierPlan(plan: PlanSol) {
        val docId = docDuPlan(plan.identifiant) ?: return
        val m = moteur ?: return
        val base = bases[plan.identifiant] ?: documents[docId]?.let { PlanPartage.plan(it, plan) }
        val ecritures = PlanPartage.changementsDepuis(base, plan)
        bases[plan.identifiant] = plan
        if (ecritures.isNotEmpty()) m.poster { n -> n.ecrire(docId, ecritures) }
    }

    /** Détache un plan local du projet : il reste chez moi, les autres le gardent. */
    fun detacherPlan(planLocal: Long) {
        val id = actif ?: return
        val docId = docDuPlan(planLocal) ?: return
        bases.remove(planLocal)
        ecrireLiensPlans(liensPlans() - docId)
        prefs.edit().putStringSet("ignores:$id", ignores() + docId).apply()
    }

    /** Reprend un plan du projet qu'on avait détaché (ou jamais reçu) : il revient dans mes plans. */
    fun reprendrePlan(docId: String): Long? {
        val id = actif ?: return null
        prefs.edit().putStringSet("ignores:$id", ignores() - docId).apply()
        planDuDoc(docId)?.let { return it }
        val doc = documents[docId] ?: return null
        return creerPlanLocal(doc)
    }

    private fun creerPlanLocal(doc: Document): Long {
        val base = PlanSol(System.currentTimeMillis(), doc.titre.ifBlank { "Plan partagé" })
        val p = PlanPartage.plan(doc, base)
        PlansSol.appliquerDistant(p)
        bases[p.identifiant] = p
        ecrireLiensPlans(liensPlans() + (doc.id to p.identifiant))
        return p.identifiant
    }

    private fun appliquerPlanDistant(doc: Document, cles: Set<String>) {
        val local = planDuDoc(doc.id)
        if (local == null) {
            if (doc.id in ignores() || !doc.existe) return
            creerPlanLocal(doc)
            return
        }
        val p = PlansSol.plan(local)
        if (p == null) {
            ecrireLiensPlans(liensPlans() - doc.id)
            return
        }
        PlansSol.appliquerDistant(PlanPartage.appliquer(p, doc, cles))
        bases[local]?.let { bases[local] = PlanPartage.appliquer(it, doc, cles) }
        ecouteursPlans[local]?.invoke(doc, cles)
    }

    /** Ce que je fais dans un plan, pour les autres : ma sélection et ce que je regarde. */
    fun presencePlan(planLocal: Long?, selection: Collection<Long>, vue: List<Double>) {
        val m = moteur ?: return
        val docId = planLocal?.let { docDuPlan(it) }
        val titre = planLocal?.let { PlansSol.plan(it)?.nom } ?: ""
        m.poster { it.presence(docId, selection.map { s -> PlanPartage.cleElement(s) }, if (docId == null) emptyList() else vue, if (docId == null) "" else "sur « $titre »") }
    }

    /** Ceux qui sont sur ce plan en ce moment. */
    fun surLePlan(planLocal: Long): List<Presence> {
        val docId = docDuPlan(planLocal) ?: return emptyList()
        return presences.filter { it.doc == docId }
    }
}
