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

object PlanDeFeu {
    /** L'éclairement où l'on arrête de dessiner un faisceau. */
    const val LUX_LIMITE = 100.0
    const val PORTEE_DEFAUT = 6.0
    const val PORTEE_MAX = 30.0

    private fun projecteurs(plan: PlanSol) = plan.elements.filter { it.type == TypeElement.PROJECTEUR }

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
}
