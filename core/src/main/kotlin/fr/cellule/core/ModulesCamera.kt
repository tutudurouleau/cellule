package fr.cellule.core

import kotlin.math.abs

/**
 * Un module photo du téléphone, tel que le système le laisse voir.
 *
 * Trois sortes : une caméra publique simple (un objectif) ; une caméra
 * « logique » qui regroupe plusieurs objectifs et passe de l'un à l'autre
 * avec le zoom ([logique]) ; un objectif d'une caméra logique pris seul
 * ([physique] renseigné), sans zoom, mais avec tout son champ.
 */
data class ModuleCamera(
    /** La caméra publique qu'on ouvre. */
    val id: String,
    /** L'objectif imposé dans cette caméra logique, ou null. */
    val physique: String? = null,
    val focaleMm: Double,
    /** Équivalent 24×36 sur la diagonale, comme les fiches techniques. */
    val equivalent: Double?,
    val miseAuPointFixe: Boolean = false,
    val monochrome: Boolean = false,
    val logique: Boolean = false
) {
    /** Ce qui l'identifie de façon unique : une caméra, ou une caméra et son objectif. */
    val cle: String
        get() = if (physique == null) id else "$id/$physique"

    val libelle: String
        get() {
            if (logique) return "Auto"
            val base = equivalent?.let { "${Math.round(it)} mm" } ?: "caméra ${physique ?: id}"
            return base + (if (monochrome) " · N&B" else "") + (if (miseAuPointFixe) " · MAP fixe" else "")
        }
}

object ModulesCamera {

    /** Deux entrées qui désignent le même objectif. */
    fun memeOptique(a: ModuleCamera, b: ModuleCamera): Boolean {
        val ea = a.equivalent ?: return false
        val eb = b.equivalent ?: return false
        return abs(a.focaleMm - b.focaleMm) < 0.02 && abs(ea - eb) < 0.6
    }

    /**
     * La liste à proposer : « Auto » d'abord, puis du plus large au plus long.
     *
     * Un objectif qu'on peut ouvrir directement comme caméra publique n'est
     * pas proposé une seconde fois comme objectif d'une caméra logique : la
     * caméra publique garde son zoom. Un objectif partagé par deux caméras
     * logiques n'apparaît qu'une fois.
     */
    fun ranger(modules: List<ModuleCamera>): List<ModuleCamera> {
        val directs = modules.filter { it.physique == null }
        return modules
            .filter { m -> m.physique == null || directs.none { d -> !d.logique && memeOptique(d, m) } }
            .distinctBy { it.physique ?: "#" + it.id }
            .sortedWith(compareBy<ModuleCamera>({ !it.logique }, { it.equivalent ?: it.focaleMm }))
    }
}
