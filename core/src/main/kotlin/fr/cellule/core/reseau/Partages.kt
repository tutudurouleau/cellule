package fr.cellule.core.reseau

import fr.cellule.core.ElementSol
import fr.cellule.core.PlanSol
import fr.cellule.core.TypeElement

/*
 * Ce que l'appli range dans les documents du projet : les plans de feu, les
 * dossiers (repérages, notes, lieux), le fil des messages, les membres.
 * Les noms des champs sont ceux des plans enregistrés sur le téléphone et
 * de l'éditeur PC : un seul vocabulaire partout.
 */

/** Un plan de feu partagé : l'entrée « p » pour le plan, une entrée « e:<id> » par élément. */
object PlanPartage {
    const val GENRE = "plan"
    const val PROPRIETES = "p"
    private const val PREFIXE = "e:"

    fun cleElement(id: Long) = PREFIXE + id

    fun idElement(cle: String): Long? = if (cle.startsWith(PREFIXE)) cle.substring(PREFIXE.length).toLongOrNull() else null

    private fun texte(s: String): Json = Json.Texte(s)
    private fun n(d: Double): Json = Json.Nombre(d)
    private fun b(v: Boolean): Json = Json.Booleen(v)

    fun champsElement(e: ElementSol): Map<String, Json> = mapOf(
        "type" to texte(e.type.name),
        "x" to n(e.x), "y" to n(e.y), "rot" to n(e.rotation),
        "l" to n(e.largeur), "p" to n(e.profondeur),
        "h" to Json.ouNul(e.hauteur),
        "nom" to texte(e.nom), "etape" to Json.nombre(e.etape),
        "focale" to Json.ouNul(e.focaleMm), "cl" to Json.ouNul(e.capteurLargeurMm), "ch" to Json.ouNul(e.capteurHauteurMm),
        "desq" to n(e.desanamorphose), "incl" to n(e.inclinaison), "plans" to texte(e.plans),
        "projo" to texte(e.projecteur), "spot" to b(e.spot),
        "lux" to Json.ouNul(e.luxReference), "dref" to Json.ouNul(e.distanceReference), "faisceau" to Json.ouNul(e.faisceau),
        "pertes" to n(e.pertesDiaphs), "circuit" to texte(e.circuit), "watts" to Json.ouNul(e.puissanceW),
        "symbole" to texte(e.symbole), "lampe" to texte(e.lampe), "gelatine" to texte(e.gelatine),
        "notes" to texte(e.notes), "num" to (e.numero?.let { Json.nombre(it) } ?: Json.Nul),
        "objet" to texte(e.objet), "couleur" to texte(e.couleur)
    )

    fun element(id: Long, c: Map<String, Json>): ElementSol? {
        fun t(k: String) = (c[k] as? Json.Texte)?.valeur ?: ""
        fun r(k: String) = (c[k] as? Json.Nombre)?.valeur
        fun bo(k: String) = (c[k] as? Json.Booleen)?.valeur ?: false
        val type = runCatching { TypeElement.valueOf(t("type")) }.getOrNull() ?: return null
        return ElementSol(
            identifiant = id, type = type,
            x = r("x") ?: 0.0, y = r("y") ?: 0.0, rotation = r("rot") ?: 0.0,
            largeur = r("l") ?: 0.5, profondeur = r("p") ?: 0.5, hauteur = r("h"),
            nom = t("nom"), etape = r("etape")?.toInt() ?: 1,
            focaleMm = r("focale"), capteurLargeurMm = r("cl"), capteurHauteurMm = r("ch"),
            desanamorphose = r("desq") ?: 1.0, inclinaison = r("incl") ?: 0.0, plans = t("plans"),
            projecteur = t("projo"), spot = bo("spot"),
            luxReference = r("lux"), distanceReference = r("dref"), faisceau = r("faisceau"),
            pertesDiaphs = r("pertes") ?: 0.0, circuit = t("circuit"), puissanceW = r("watts"),
            symbole = t("symbole"), lampe = t("lampe"), gelatine = t("gelatine"),
            notes = t("notes"), numero = r("num")?.toInt()?.takeIf { it > 0 },
            objet = t("objet"), couleur = t("couleur")
        )
    }

    /*
     * La grille, les faisceaux, les détails et les calques cachés sont des
     * préférences d'affichage : chacun les règle chez soi sans les imposer
     * aux autres. Tout le reste du plan est partagé.
     */
    fun champsPlan(p: PlanSol): Map<String, Json> = mapOf(
        "nom" to texte(p.nom), "pas" to n(p.pasGrille), "aimanter" to b(p.aimanter),
        "circuitNom" to texte(p.circuitNom), "legende" to b(p.legende), "nord" to n(p.nordDeg),
        "soleil" to b(p.soleil), "date" to texte(p.date), "heure" to texte(p.heure),
        "lat" to Json.ouNul(p.latitude), "lon" to Json.ouNul(p.longitude), "carte" to b(p.carte),
        "plafond" to Json.ouNul(p.plafond), "notes" to texte(p.notes), "symEchelle" to b(p.symbolesEchelle),
        "verrou" to b(p.decorVerrouille), "lieu" to texte(p.lieu), "chefOp" to texte(p.chefOperateur)
    )

    fun appliquerProprietes(p: PlanSol, c: Map<String, Json>): PlanSol {
        fun t(k: String, d: String) = (c[k] as? Json.Texte)?.valeur ?: d
        fun r(k: String, d: Double) = (c[k] as? Json.Nombre)?.valeur ?: d
        fun bo(k: String, d: Boolean) = (c[k] as? Json.Booleen)?.valeur ?: d
        fun ou(k: String, d: Double?) = if (c.containsKey(k)) (c[k] as? Json.Nombre)?.valeur else d
        return p.copy(
            nom = t("nom", p.nom), pasGrille = r("pas", p.pasGrille), aimanter = bo("aimanter", p.aimanter),
            circuitNom = t("circuitNom", p.circuitNom), legende = bo("legende", p.legende), nordDeg = r("nord", p.nordDeg),
            soleil = bo("soleil", p.soleil), date = t("date", p.date), heure = t("heure", p.heure),
            latitude = ou("lat", p.latitude), longitude = ou("lon", p.longitude), carte = bo("carte", p.carte),
            plafond = ou("plafond", p.plafond), notes = t("notes", p.notes), symbolesEchelle = bo("symEchelle", p.symbolesEchelle),
            decorVerrouille = bo("verrou", p.decorVerrouille), lieu = t("lieu", p.lieu), chefOperateur = t("chefOp", p.chefOperateur)
        )
    }

    /** Les écritures qui amènent le document à l'état du plan (null : supprimer). */
    fun changements(plan: PlanSol, doc: Document?): Map<String, Map<String, Json>?> {
        val r = LinkedHashMap<String, Map<String, Json>?>()
        fun siDifferent(cle: String, champs: Map<String, Json>) {
            val e = doc?.entree(cle)
            if (e == null || !e.existe || champs.any { (k, v) -> e.valeur(k) != v }) r[cle] = champs
        }
        siDifferent(Document.META, mapOf("genre" to texte(GENRE), "titre" to texte(plan.nom)))
        siDifferent(PROPRIETES, champsPlan(plan))
        val presents = HashSet<String>()
        plan.elements.forEach { e ->
            val cle = cleElement(e.identifiant)
            presents.add(cle)
            siDifferent(cle, champsElement(e))
        }
        doc?.cles()?.forEach { cle -> if (cle.startsWith(PREFIXE) && cle !in presents) r[cle] = null }
        return r
    }

    /**
     * Ce que j'ai changé depuis [base] (le plan tel qu'envoyé ou reçu en
     * dernier) : champ par champ, rien de plus. Un champ que je n'ai pas
     * touché n'est jamais renvoyé, même si un autre l'a changé entre-temps et
     * que je ne l'ai pas encore reçu : sa modification reste. Sans base, tout
     * part.
     */
    fun changementsDepuis(base: PlanSol?, plan: PlanSol): Map<String, Map<String, Json>?> {
        if (base == null) return changements(plan, null)
        val r = LinkedHashMap<String, Map<String, Json>?>()
        fun ecart(cle: String, avant: Map<String, Json>?, apres: Map<String, Json>) {
            val d = if (avant == null) apres else apres.filter { (k, v) -> avant[k] != v }
            if (d.isNotEmpty()) r[cle] = d
        }
        if (base.nom != plan.nom) r[Document.META] = mapOf("genre" to texte(GENRE), "titre" to texte(plan.nom))
        ecart(PROPRIETES, champsPlan(base), champsPlan(plan))
        val avant = base.elements.associateBy { it.identifiant }
        plan.elements.forEach { e -> ecart(cleElement(e.identifiant), avant[e.identifiant]?.let { champsElement(it) }, champsElement(e)) }
        val restants = plan.elements.mapTo(HashSet()) { it.identifiant }
        base.elements.forEach { if (it.identifiant !in restants) r[cleElement(it.identifiant)] = null }
        return r
    }

    /** Le plan tel que le document le décrit, sur la base d'un plan local (identifiant, jour, affichage). */
    fun plan(doc: Document, base: PlanSol): PlanSol {
        val props = doc.entree(PROPRIETES)?.valeurs() ?: emptyMap()
        val elements = doc.cles().mapNotNull { cle ->
            val id = idElement(cle) ?: return@mapNotNull null
            element(id, doc.entree(cle)!!.valeurs())
        }.sortedBy { it.identifiant }
        return appliquerProprietes(base, props).copy(elements = elements)
    }

    /** Applique au plan affiché les seules entrées qui viennent de changer : le reste ne bouge pas. */
    fun appliquer(plan: PlanSol, doc: Document, cles: Set<String>): PlanSol {
        var p = plan
        if (Document.META in cles) doc.titre.takeIf { it.isNotBlank() }?.let { p = p.copy(nom = it) }
        if (PROPRIETES in cles) doc.entree(PROPRIETES)?.let { p = appliquerProprietes(p, it.valeurs()) }
        val els = p.elements.toMutableList()
        for (cle in cles) {
            val id = idElement(cle) ?: continue
            val e = doc.entree(cle)
            val i = els.indexOfFirst { it.identifiant == id }
            val nouveau = if (e != null && e.existe) element(id, e.valeurs()) else null
            when {
                nouveau == null && i >= 0 -> els.removeAt(i)
                nouveau != null && i >= 0 -> els[i] = nouveau
                nouveau != null -> els.add(nouveau)
            }
        }
        return p.copy(elements = els)
    }
}

/** Un dossier du projet : repérages, lieux, notes. Une entrée « i:<id> » par élément. */
object DossierPartage {
    const val GENRE = "dossier"
    const val PREFIXE = "i:"

    enum class Genre(val libelle: String) { NOTE("Note"), PHOTO("Photo"), LIEU("Lieu") }

    data class Element(
        val cle: String,
        val genre: Genre,
        val titre: String,
        val texte: String,
        /** L'empreinte de la photo, ou vide. */
        val blob: String,
        val latitude: Double?,
        val longitude: Double?,
        val date: Long,
        val auteur: String
    )

    fun elements(doc: Document): List<Element> = doc.cles().filter { it.startsWith(PREFIXE) }.mapNotNull { cle ->
        val c = doc.entree(cle)!!.valeurs()
        fun t(k: String) = (c[k] as? Json.Texte)?.valeur ?: ""
        Element(
            cle = cle,
            genre = runCatching { Genre.valueOf(t("genre")) }.getOrDefault(Genre.NOTE),
            titre = t("titre"), texte = t("texte"), blob = t("blob"),
            latitude = (c["lat"] as? Json.Nombre)?.valeur, longitude = (c["lon"] as? Json.Nombre)?.valeur,
            date = (c["date"] as? Json.Nombre)?.valeur?.toLong() ?: 0L, auteur = t("auteur")
        )
    }.sortedByDescending { it.date }

    fun champs(e: Element): Map<String, Json> = mapOf(
        "genre" to Json.texte(e.genre.name), "titre" to Json.texte(e.titre), "texte" to Json.texte(e.texte),
        "blob" to Json.texte(e.blob), "lat" to Json.ouNul(e.latitude), "lon" to Json.ouNul(e.longitude),
        "date" to Json.nombre(e.date), "auteur" to Json.texte(e.auteur)
    )

    fun meta(titre: String): Map<String, Json> = mapOf("genre" to Json.texte(GENRE), "titre" to Json.texte(titre))
}

/** Le fil des messages du projet : un seul document, une entrée par message. */
object FilPartage {
    const val ID = "fil"
    const val GENRE = "fil"

    data class Message(val cle: String, val texte: String, val auteur: String, val date: Long)

    fun messages(doc: Document?): List<Message> = doc?.cles()?.filter { it.startsWith("m:") }?.map { cle ->
        val c = doc.entree(cle)!!.valeurs()
        Message(cle, (c["texte"] as? Json.Texte)?.valeur ?: "", (c["auteur"] as? Json.Texte)?.valeur ?: "", (c["date"] as? Json.Nombre)?.valeur?.toLong() ?: 0L)
    }?.sortedBy { it.date } ?: emptyList()

    fun champs(texte: String, auteur: String, date: Long): Map<String, Json> =
        mapOf("texte" to Json.texte(texte), "auteur" to Json.texte(auteur), "date" to Json.nombre(date))
}

/** Les membres du projet, même absents : leur nom et leur couleur, pour signer ce qu'ils ont fait. */
object MembresPartage {
    const val ID = "membres"

    data class Membre(val appareil: String, val nom: String, val couleur: Long)

    fun membres(doc: Document?): List<Membre> = doc?.cles()?.filter { it != Document.META }?.map { cle ->
        val c = doc.entree(cle)!!.valeurs()
        Membre(cle, (c["nom"] as? Json.Texte)?.valeur ?: "", (c["couleur"] as? Json.Nombre)?.valeur?.toLong() ?: 0xFF888888)
    }?.sortedBy { it.nom.lowercase() } ?: emptyList()

    fun champs(nom: String, couleur: Long): Map<String, Json> = mapOf("nom" to Json.texte(nom), "couleur" to Json.nombre(couleur))
}
