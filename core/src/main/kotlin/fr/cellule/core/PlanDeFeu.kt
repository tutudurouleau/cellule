package fr.cellule.core

import kotlin.math.abs
import kotlin.math.sqrt

/*
 * Le plan de feu : numéros des projecteurs, légende sans doublon, portée
 * dessinée des faisceaux, et l'aimantation d'un élément sur ses voisins.
 */

/** Une ligne du tableau des projecteurs (la feuille de patch). */
data class LignePatch(
    val element: ElementSol,
    val numero: Int,
    val modele: String,
    val puissanceW: Double?,
    val gelatine: String,
    val circuit: String,
    val hauteur: Double?
)

/** Le résultat d'une aimantation : la position retenue, et les lignes guides à tracer (x ou y, en mètres). */
data class Alignement(val x: Double, val y: Double, val guideX: Double? = null, val guideY: Double? = null)

/** Les calques du plan : on les cache un par un, et le décor se verrouille. */
enum class Calque(val libelle: String) {
    DECOR("Décor"), LUMIERE("Lumière"), CAMERA("Caméra et jeu"), MACHINERIE("Machinerie"), ANNOTATIONS("Annotations")
}

/** Les sous-types qu'on pose depuis la palette : machinerie, décor, énergie. Tailles de départ, modifiables. */
enum class ObjetSol(val libelle: String, val type: TypeElement, val largeur: Double, val profondeur: Double, val location: String? = null) {
    CSTAND("C-stand", TypeElement.MACHINERIE, 0.9, 0.9, "C-stand"),
    PIED_LOURD("Pied lourd", TypeElement.MACHINERIE, 1.2, 1.2, "Pied lourd (wind-up, U126)"),
    CADRE_6("Cadre 6×6", TypeElement.MACHINERIE, 1.83, 0.1, "Cadre butterfly 6×6 sur pieds"),
    CADRE_12("Cadre 12×12", TypeElement.MACHINERIE, 3.66, 0.1, "Cadre butterfly 12×12 sur pieds"),
    FLOPPY("Floppy", TypeElement.MACHINERIE, 1.2, 0.06, "Floppy"),
    BORNIOL("Borniol", TypeElement.MACHINERIE, 3.0, 0.06, "Borniol / mur noir"),
    PRATICABLE("Praticable", TypeElement.MACHINERIE, 2.0, 1.0, "Praticable"),
    ECHAFAUDAGE("Échafaudage", TypeElement.MACHINERIE, 2.0, 1.0, "Échafaudage"),
    DOLLY("Dolly", TypeElement.MACHINERIE, 1.2, 0.8, "Dolly"),
    GRUE("Grue / jib", TypeElement.MACHINERIE, 3.0, 0.5, "Grue ou jib"),
    GROUPE("Groupe", TypeElement.ENERGIE, 1.2, 0.7),
    ARMOIRE("Armoire", TypeElement.ENERGIE, 0.6, 0.4),
    TABLE("Table", TypeElement.MEUBLE, 1.4, 0.8),
    CHAISE("Chaise", TypeElement.MEUBLE, 0.45, 0.45),
    LIT("Lit", TypeElement.MEUBLE, 1.4, 1.9),
    CANAPE("Canapé", TypeElement.MEUBLE, 1.9, 0.9),
    VOITURE("Voiture", TypeElement.MEUBLE, 1.8, 4.3),
    ESCALIER("Escalier", TypeElement.MEUBLE, 1.0, 2.5),
    ARBRE("Arbre", TypeElement.MEUBLE, 2.0, 2.0);

    companion object {
        fun de(nom: String): ObjetSol? = entries.firstOrNull { it.name == nom }
    }
}

object PlanDeFeu {
    fun calque(t: TypeElement): Calque = when (t) {
        TypeElement.MUR, TypeElement.FENETRE, TypeElement.PORTE, TypeElement.MEUBLE -> Calque.DECOR
        TypeElement.PROJECTEUR, TypeElement.REFLECTEUR, TypeElement.DIFFUSION, TypeElement.DRAPEAU, TypeElement.ENERGIE -> Calque.LUMIERE
        TypeElement.CAMERA, TypeElement.COMEDIEN -> Calque.CAMERA
        TypeElement.RAIL, TypeElement.MACHINERIE -> Calque.MACHINERIE
        TypeElement.REPERE -> Calque.ANNOTATIONS
    }

    fun masques(plan: PlanSol): Set<Calque> =
        plan.calquesMasques.split(",").mapNotNull { n -> Calque.entries.firstOrNull { it.name == n.trim() } }.toSet()

    /** Cache ou montre un calque. */
    fun montrer(plan: PlanSol, calque: Calque, visible: Boolean): PlanSol {
        val m = if (visible) masques(plan) - calque else masques(plan) + calque
        return plan.copy(calquesMasques = Calque.entries.filter { it in m }.joinToString(",") { it.name })
    }

    /** Les éléments des calques visibles. */
    fun visibles(plan: PlanSol): List<ElementSol> {
        val m = masques(plan)
        return if (m.isEmpty()) plan.elements else plan.elements.filter { calque(it.type) !in m }
    }

    /** Ceux qu'on peut attraper : visibles, et hors du décor s'il est verrouillé. */
    fun saisissables(plan: PlanSol): List<ElementSol> =
        visibles(plan).filter { !plan.decorVerrouille || calque(it.type) != Calque.DECOR }

    /**
     * Une porte ou une fenêtre posée en ([x], [y]) s'accroche au mur le plus proche, à [tolerance] mètres :
     * rend sa place sur l'axe du mur (sans dépasser ses bouts) et la rotation du mur, ou null.
     */
    fun accrocher(x: Double, y: Double, murs: List<ElementSol>, tolerance: Double): Triple<Double, Double, Double>? =
        murs.filter { it.type == TypeElement.MUR }.mapNotNull { m ->
            val r = Math.toRadians(m.rotation)
            val ux = Math.cos(r)
            val uy = Math.sin(r)
            val le = ((x - m.x) * ux + (y - m.y) * uy).coerceIn(-m.largeur / 2, m.largeur / 2)
            val px = m.x + ux * le
            val py = m.y + uy * le
            val d = Math.hypot(x - px, y - py)
            if (d <= tolerance) d to Triple(px, py, m.rotation) else null
        }.minByOrNull { it.first }?.second

    /** L'éclairement où l'on arrête de dessiner un faisceau. */
    const val LUX_LIMITE = 100.0
    const val PORTEE_DEFAUT = 6.0
    const val PORTEE_MAX = 30.0

    private fun projecteurs(plan: PlanSol) = plan.elements.filter { it.type == TypeElement.PROJECTEUR }

    /**
     * L'encombrement de départ d'un projecteur vu de dessus (sa largeur, en mètres), par forme.
     * Ordres de grandeur, pas des cotes de fabricant : affichés « approx. », à corriger par élément.
     */
    fun tailleApprox(s: SymboleProjecteur): Double = when (s) {
        SymboleProjecteur.FRESNEL -> 0.4
        SymboleProjecteur.OUVERT -> 0.35
        SymboleProjecteur.DECOUPE -> 0.35
        SymboleProjecteur.PAR -> 0.45
        SymboleProjecteur.PANNEAU -> 0.7
        SymboleProjecteur.TUBE -> 1.2
        SymboleProjecteur.BANQUE -> 1.3
        SymboleProjecteur.BALLON -> 1.0
        SymboleProjecteur.BOITE -> 0.9
        SymboleProjecteur.AUTRE -> 0.5
    }

    /** La taille après un changement de modèle ou de symbole : celle de la nouvelle forme, sauf si on l'avait saisie. */
    fun tailleApres(e: ElementSol, avant: SymboleProjecteur, apres: SymboleProjecteur): Double =
        if (abs(e.largeur - 0.5) < 1e-9 || abs(e.largeur - tailleApprox(avant)) < 1e-9) tailleApprox(apres) else e.largeur

    /** Le numéro de chaque projecteur : celui qu'on lui a donné, sinon le premier libre, dans l'ordre d'ajout. */
    fun numeros(plan: PlanSol): Map<Long, Int> {
        val pris = projecteurs(plan).mapNotNull { it.numero }.toMutableSet()
        var suivant = 1
        return projecteurs(plan).associate { e ->
            e.identifiant to (e.numero ?: run {
                while (suivant in pris) suivant++
                pris.add(suivant)
                suivant
            })
        }
    }

    /** Le numéro du prochain projecteur posé. */
    fun prochainNumero(plan: PlanSol): Int = (numeros(plan).values.maxOrNull() ?: 0) + 1

    /** 1, 2, 3… dans l'ordre d'ajout. */
    fun renumeroter(plan: PlanSol): PlanSol {
        var n = 0
        return plan.copy(elements = plan.elements.map { if (it.type == TypeElement.PROJECTEUR) it.copy(numero = ++n) else it })
    }

    /** Les formes et les sources présentes sur le plan, chacune une seule fois, dans l'ordre des énumérations. */
    fun legende(plan: PlanSol, modele: (ElementSol) -> Projecteur?): Pair<List<SymboleProjecteur>, List<SourceLampe>> {
        val p = projecteurs(plan)
        val formes = p.map { SymbolesPlan.symbole(it, modele(it)) }.toSet()
        val sources = p.mapNotNull { SymbolesPlan.source(it, modele(it)) }.toSet()
        return SymboleProjecteur.entries.filter { it in formes } to SourceLampe.entries.filter { it in sources }
    }

    /** Jusqu'où dessiner le faisceau : là où il ne donne plus que [LUX_LIMITE] ; sans photométrie, [PORTEE_DEFAUT]. */
    fun portee(intensiteCd: Double?, pertesDiaphs: Double = 0.0): Double {
        if (intensiteCd == null || intensiteCd <= 0.0) return PORTEE_DEFAUT
        val utile = intensiteCd / Math.pow(2.0, pertesDiaphs)
        return sqrt(utile / LUX_LIMITE).coerceIn(1.0, PORTEE_MAX)
    }

    fun portee(e: ElementSol, choisi: Projecteur?): Double = portee(Sol.intensite(e, choisi), e.pertesDiaphs)

    fun tableau(plan: PlanSol, modele: (ElementSol) -> Projecteur?): List<LignePatch> {
        val n = numeros(plan)
        return projecteurs(plan).map { e ->
            val m = modele(e)
            LignePatch(e, n[e.identifiant] ?: 0, e.nom.ifBlank { m?.nomComplet ?: "Projecteur" }, m?.puissanceW ?: e.puissanceW, e.gelatine, e.circuit, e.hauteur)
        }.sortedBy { it.numero }
    }

    /** Cale ([x], [y]) sur le x ou le y du voisin le plus proche, à [tolerance] mètres près. */
    fun aligner(x: Double, y: Double, voisins: List<ElementSol>, tolerance: Double): Alignement {
        val gx = voisins.map { it.x }.filter { abs(it - x) <= tolerance }.minByOrNull { abs(it - x) }
        val gy = voisins.map { it.y }.filter { abs(it - y) <= tolerance }.minByOrNull { abs(it - y) }
        return Alignement(gx ?: x, gy ?: y, gx, gy)
    }

    /** Une rotation calée sur le multiple de [pas] degrés le plus proche, à [tolerance] degrés près. */
    fun calerRotation(r: Double, pas: Double = 15.0, tolerance: Double = 4.0): Double {
        val proche = Math.round(r / pas) * pas
        return Boussole.normaliser(if (abs(r - proche) <= tolerance) proche else r)
    }

    /** Le point est-il dans le contour tracé au doigt (lasso libre) ? Le contour se referme tout seul. */
    fun dansContour(x: Double, y: Double, contour: List<Pair<Double, Double>>): Boolean {
        if (contour.size < 3) return false
        var dedans = false
        var j = contour.size - 1
        for (i in contour.indices) {
            val (xi, yi) = contour[i]
            val (xj, yj) = contour[j]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) dedans = !dedans
            j = i
        }
        return dedans
    }

    /** Les couleurs qu'on peut donner à un élément du plan. */
    val COULEURS = listOf("#E53935", "#FB8C00", "#F4C20D", "#43A047", "#00ACC1", "#1E88E5", "#8E24AA", "#D81B60", "#6D4C41", "#546E7A")

    /** « #RRGGBB » en couleur opaque (0xFFRRGGBB) ; null si vide ou mal écrit. */
    fun couleurRvb(texte: String): Int? {
        val t = texte.trim().removePrefix("#")
        if (t.length != 6) return null
        val v = t.toIntOrNull(16) ?: return null
        return v or (0xFF shl 24)
    }
}
