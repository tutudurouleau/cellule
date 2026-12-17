package fr.cellule.app.sol

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import fr.cellule.app.mesure.soleilEn
import fr.cellule.core.ElementSol
import fr.cellule.core.ObjetSol
import fr.cellule.core.PlanDeFeu
import fr.cellule.core.PlanSol
import fr.cellule.core.Projecteur
import fr.cellule.core.Sol
import fr.cellule.core.SoleilPlan
import fr.cellule.core.SymbolesPlan
import fr.cellule.core.Tuiles
import fr.cellule.core.TypeElement
import fr.cellule.core.Unites
import fr.cellule.core.nombreCourt
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/*
 * Le dessin du plan au sol, sur une toile Android : le même code sert à
 * l'écran (par la toile native de Compose), à l'image partagée et au PDF.
 * Les couleurs sont celles d'un papier, en clair, pour que le plan imprimé
 * ou envoyé se lise partout.
 */

/** Où le plan tombe sur la toile : pixels par mètre, et position du point (0, 0) du plan. */
data class VueSol(val echelle: Float, val origineX: Float, val origineY: Float) {
    fun sx(m: Double): Float = origineX + (m * echelle).toFloat()
    fun sy(m: Double): Float = origineY + (m * echelle).toFloat()
    fun versPlanX(px: Float): Double = ((px - origineX) / echelle).toDouble()
    fun versPlanY(py: Float): Double = ((py - origineY) / echelle).toDouble()

    companion object {
        /** La vue qui fait tenir tout le plan dans [largeur] × [hauteur] pixels. */
        fun ajustee(plan: PlanSol, largeur: Float, hauteur: Float, marge: Float = 0f): VueSol {
            val b = Sol.bornes(plan)
            val lm = (b[2] - b[0]).coerceAtLeast(1.0)
            val hm = (b[3] - b[1]).coerceAtLeast(1.0)
            val e = minOf((largeur - 2 * marge) / lm, (hauteur - 2 * marge) / hm).toFloat()
            val cx = (b[0] + b[2]) / 2
            val cy = (b[1] + b[3]) / 2
            return VueSol(e, (largeur / 2 - cx * e).toFloat(), (hauteur / 2 - cy * e).toFloat())
        }
    }
}

data class OptionsDessin(
    val selection: Long? = null,
    /** Taille de référence du texte, en pixels. */
    val texte: Float = 28f,
    val metres: Boolean = true,
    /** Les tuiles de carte déjà disponibles (zoom, colonne, ligne) ; null : pas de fond de carte. */
    val tuile: ((Int, Int, Int) -> Bitmap?)? = null,
    val projecteurs: (String) -> Projecteur? = { null },
    val legende: Boolean = true,
    val boussole: Boolean = true,
    /** La place proposée pour un projecteur (même identifiant), dessinée en fantôme. */
    val fantome: ElementSol? = null,
    val palette: PaletteSol = PaletteSol.CLAIRE,
    /** La sélection multiple (en plus de [selection]). */
    val groupe: Set<Long> = emptySet(),
    /** Les lignes guides de l'aimantation, en mètres. */
    val guideX: Double? = null,
    val guideY: Double? = null,
    /** Le rectangle du lasso, en pixels. */
    val lasso: RectF? = null,
    /** Vrai : la longueur de chaque mur s'écrit le long de lui. */
    val cotes: Boolean = false
)

/** Les couleurs du plan : un papier clair pour l'export, sombre à l'écran quand l'appli l'est. La couleur ne sert qu'aux sources, à la sélection, aux alertes. */
data class PaletteSol(
    val papier: Int, val carton: Int, val grille: Int, val grilleForte: Int,
    val encre: Int, val gris: Int, val selection: Int, val alerte: Int, val soleil: Int, val sombre: Boolean
) {
    companion object {
        val CLAIRE = PaletteSol(
            0xFFFCFBF9.toInt(), 0xFFFFFFFF.toInt(), 0xFFF0EEE9.toInt(), 0xFFDFDBD3.toInt(),
            0xFF2A2D32.toInt(), 0xFF7B7F86.toInt(), 0xFF1F6FEB.toInt(), 0xFFC62828.toInt(), 0xFFE0A100.toInt(), false
        )
        val SOMBRE = PaletteSol(
            0xFF15171A.toInt(), 0xFF22252A.toInt(), 0xFF1F2226.toInt(), 0xFF2D3137.toInt(),
            0xFFE3E5E9.toInt(), 0xFF8E939B.toInt(), 0xFF6CA6FF.toInt(), 0xFFEF6B6B.toInt(), 0xFFF2C14A.toInt(), true
        )
    }
}

object Couleurs {
    const val PAPIER = 0xFFFAF7F2.toInt()
    const val GRILLE = 0xFFE7E0D5.toInt()
    const val GRILLE_FORTE = 0xFFCFC4B3.toInt()
    const val ENCRE = 0xFF1A1714.toInt()
    const val GRIS = 0xFF6E665A.toInt()
    const val CAMERA = 0xFFB0283F.toInt()
    const val COMEDIEN = 0xFF2F5597.toInt()
    const val PROJECTEUR = 0xFFE08A12.toInt()
    const val MUR = 0xFF3A332B.toInt()
    const val FENETRE = 0xFF6FB3D9.toInt()
    const val PORTE = 0xFF8C6A4A.toInt()
    const val MEUBLE = 0xFFDCCFB8.toInt()
    const val REFLECTEUR = 0xFF9A9A9A.toInt()
    const val DIFFUSION = 0xFF7D8BA3.toInt()
    const val DRAPEAU = 0xFF101010.toInt()
    const val RAIL = 0xFF6E665A.toInt()
    const val REPERE = 0xFF7A3E9D.toInt()
    const val SELECTION = 0xFF0E9F6E.toInt()
    const val SOLEIL = 0xFFF2B705.toInt()
    const val ENERGIE = 0xFFC62828.toInt()

    fun de(t: TypeElement): Int = when (t) {
        TypeElement.CAMERA -> CAMERA
        TypeElement.COMEDIEN -> COMEDIEN
        TypeElement.PROJECTEUR -> PROJECTEUR
        TypeElement.REFLECTEUR -> REFLECTEUR
        TypeElement.DIFFUSION -> DIFFUSION
        TypeElement.DRAPEAU -> DRAPEAU
        TypeElement.RAIL -> RAIL
        TypeElement.MUR -> MUR
        TypeElement.FENETRE -> FENETRE
        TypeElement.PORTE -> PORTE
        TypeElement.MEUBLE -> MEUBLE
        TypeElement.REPERE -> REPERE
        TypeElement.ENERGIE -> ENERGIE
        TypeElement.MACHINERIE -> RAIL
    }
}

/** Le soleil au moment noté sur le plan, s'il a un lieu ; sinon null. */
fun soleilDuPlan(plan: PlanSol): SoleilPlan? {
    val lat = plan.latitude ?: return null
    val lon = plan.longitude ?: return null
    val jour = runCatching { LocalDate.parse(plan.date) }.getOrNull() ?: LocalDate.now()
    val heure = runCatching { LocalTime.parse(plan.heure) }.getOrNull() ?: LocalTime.now()
    return soleilEn(lat, lon, jour.atTime(heure).atZone(ZoneId.systemDefault()))
}

object DessinSol {

    private fun trait(couleur: Int, largeur: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = couleur
        style = Paint.Style.STROKE
        strokeWidth = largeur
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private fun plein(couleur: Int, alpha: Int = 255) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = couleur
        this.alpha = alpha
        style = Paint.Style.FILL
    }

    private fun texte(couleur: Int, taille: Float, gras: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = couleur
        textSize = taille
        isFakeBoldText = gras
    }

    private var pal = PaletteSol.CLAIRE
    private var reel = false

    @Synchronized
    fun dessiner(c: Canvas, planEntier: PlanSol, largeur: Int, hauteur: Int, vue: VueSol, o: OptionsDessin) {
        /* Les calques cachés ne se dessinent pas. */
        val plan = planEntier.copy(elements = PlanDeFeu.visibles(planEntier))
        pal = o.palette
        reel = plan.symbolesEchelle
        c.drawColor(pal.papier)
        if (plan.carte) fondDeCarte(c, plan, largeur, hauteur, vue, o)
        if (plan.grille) grille(c, plan, largeur, hauteur, vue)
        val choisis = o.groupe + listOfNotNull(o.selection)

        /* Le décor d'abord, puis la lumière, la caméra, et les gens par-dessus. */
        val ordre = listOf(
            TypeElement.MEUBLE, TypeElement.MUR, TypeElement.FENETRE, TypeElement.PORTE, TypeElement.RAIL, TypeElement.MACHINERIE,
            TypeElement.REFLECTEUR, TypeElement.DIFFUSION, TypeElement.DRAPEAU, TypeElement.REPERE, TypeElement.ENERGIE
        )
        ordre.forEach { t -> plan.elements.filter { it.type == t }.forEach { element(c, it, vue, o) } }
        plan.elements.filter { it.type == TypeElement.PROJECTEUR && (plan.faisceaux || it.identifiant in choisis) }.forEach { faisceau(c, it, vue, o) }
        plan.elements.filter { it.type == TypeElement.CAMERA }.forEach { cone(c, it, vue) }
        Sol.fleches(plan).forEach { (a, b) -> fleche(c, a, b, vue, o) }
        listOf(TypeElement.PROJECTEUR, TypeElement.CAMERA, TypeElement.COMEDIEN).forEach { t ->
            plan.elements.filter { it.type == t }.forEach { element(c, it, vue, o) }
        }
        etiquettes(c, plan, vue, o, choisis)
        o.fantome?.let { f -> plan.element(f.identifiant)?.let { fantome(c, it, f, vue, o) } }
        choisis.forEach { id -> plan.element(id)?.let { selection(c, it, vue, o, choisis.size == 1) } }
        /* Les lignes guides de l'aimantation, et le lasso. */
        val guide = trait(pal.selection, 1.5f).apply { pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f) }
        o.guideX?.let { c.drawLine(vue.sx(it), 0f, vue.sx(it), hauteur.toFloat(), guide) }
        o.guideY?.let { c.drawLine(0f, vue.sy(it), largeur.toFloat(), vue.sy(it), guide) }
        o.lasso?.let {
            c.drawRect(it, plein(pal.selection, 24))
            c.drawRect(it, guide)
        }

        if (o.boussole) boussole(c, plan, largeur, vue, o)
        echelleGraphique(c, hauteur, vue, o)
        if (o.legende && plan.legende) legende(c, plan, largeur, hauteur, o)
        if (plan.carte) {
            val p = texte(pal.gris, o.texte * 0.55f)
            c.drawText(Tuiles.MENTION, largeur - p.measureText(Tuiles.MENTION) - 8f, hauteur - 8f, p)
        }
    }

    /* ── Fond ──────────────────────────────────────────────────────────── */

    private fun grille(c: Canvas, plan: PlanSol, largeur: Int, hauteur: Int, vue: VueSol) {
        val pas = plan.pasGrille.coerceIn(0.1, 10.0)
        if (pas * vue.echelle < 6) return
        val fin = trait(pal.grille, 1f).apply { strokeCap = Paint.Cap.BUTT }
        val fort = trait(pal.grilleForte, 1f)
        val x0 = floor(vue.versPlanX(0f) / pas).toInt()
        val x1 = floor(vue.versPlanX(largeur.toFloat()) / pas).toInt() + 1
        val y0 = floor(vue.versPlanY(0f) / pas).toInt()
        val y1 = floor(vue.versPlanY(hauteur.toFloat()) / pas).toInt() + 1
        for (i in x0..x1) {
            val m = i * pas
            val x = vue.sx(m)
            c.drawLine(x, 0f, x, hauteur.toFloat(), if (abs(m - m.roundToInt()) < 1e-6) fort else fin)
        }
        for (j in y0..y1) {
            val m = j * pas
            val y = vue.sy(m)
            c.drawLine(0f, y, largeur.toFloat(), y, if (abs(m - m.roundToInt()) < 1e-6) fort else fin)
        }
    }

    /** Le zoom de tuiles dont le pixel est le plus proche de celui de la toile. */
    fun zoomCarte(latitude: Double, echelle: Float): Int {
        val mppVoulu = 1.0 / echelle
        val z = ln(40_075_016.686 * cos(Math.toRadians(latitude)) / (Tuiles.COTE * mppVoulu)) / ln(2.0)
        return z.roundToInt().coerceIn(12, Tuiles.ZOOM_MAX)
    }

    /** Les tuiles qui couvrent la toile : (zoom, colonne, ligne, x et y en mètres vers l'est et le sud depuis l'origine). */
    fun tuilesNecessaires(plan: PlanSol, largeur: Int, hauteur: Int, vue: VueSol): List<IntArray> {
        val lat = plan.latitude ?: return emptyList()
        val lon = plan.longitude ?: return emptyList()
        val z = zoomCarte(lat, vue.echelle)
        val mpp = Tuiles.metresParPixel(lat, z)
        /* Les coins de la toile, ramenés en mètres est / sud (plan tourné de son nord). */
        val coins = listOf(0f to 0f, largeur.toFloat() to 0f, 0f to hauteur.toFloat(), largeur.toFloat() to hauteur.toFloat()).map { (px, py) ->
            val x = vue.versPlanX(px)
            val y = vue.versPlanY(py)
            val r = Math.toRadians(-plan.nordDeg)
            (x * cos(r) - y * sin(r)) to (x * sin(r) + y * cos(r))
        }
        val ox = Tuiles.x(lon, z) * Tuiles.COTE
        val oy = Tuiles.y(lat, z) * Tuiles.COTE
        val tx0 = floor((ox + coins.minOf { it.first } / mpp) / Tuiles.COTE).toInt()
        val tx1 = floor((ox + coins.maxOf { it.first } / mpp) / Tuiles.COTE).toInt()
        val ty0 = floor((oy + coins.minOf { it.second } / mpp) / Tuiles.COTE).toInt()
        val ty1 = floor((oy + coins.maxOf { it.second } / mpp) / Tuiles.COTE).toInt()
        if ((tx1 - tx0 + 1) * (ty1 - ty0 + 1) > 48) return emptyList()
        val liste = mutableListOf<IntArray>()
        for (tx in tx0..tx1) for (ty in ty0..ty1) {
            val ligne = Tuiles.ligne(ty.toDouble(), z) ?: continue
            liste.add(intArrayOf(z, Tuiles.colonne(tx.toDouble(), z), ligne, tx, ty))
        }
        return liste
    }

    private fun fondDeCarte(c: Canvas, plan: PlanSol, largeur: Int, hauteur: Int, vue: VueSol, o: OptionsDessin) {
        val obtenir = o.tuile ?: return
        val lat = plan.latitude ?: return
        val lon = plan.longitude ?: return
        val tuiles = tuilesNecessaires(plan, largeur, hauteur, vue)
        if (tuiles.isEmpty()) return
        val z = tuiles.first()[0]
        val mpp = Tuiles.metresParPixel(lat, z)
        val ox = Tuiles.x(lon, z) * Tuiles.COTE
        val oy = Tuiles.y(lat, z) * Tuiles.COTE
        val pinceau = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = 215 }
        c.save()
        c.translate(vue.origineX, vue.origineY)
        c.rotate(plan.nordDeg.toFloat())
        val cote = (Tuiles.COTE * mpp * vue.echelle).toFloat()
        tuiles.forEach { t ->
            val image = obtenir(t[0], t[1], t[2]) ?: return@forEach
            val x = ((t[3] * Tuiles.COTE - ox) * mpp * vue.echelle).toFloat()
            val y = ((t[4] * Tuiles.COTE - oy) * mpp * vue.echelle).toFloat()
            c.drawBitmap(image, null, RectF(x, y, x + cote + 0.5f, y + cote + 0.5f), pinceau)
        }
        c.restore()
    }

    /* ── Éléments ──────────────────────────────────────────────────────── */

    private fun avecAlpha(couleur: Int, alpha: Int): Int = (couleur and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

    private fun symbolique(t: TypeElement) = t == TypeElement.PROJECTEUR || t == TypeElement.CAMERA || t == TypeElement.COMEDIEN

    /** La demi-taille d'un symbole, en pixels : fixe et lisible, ou à l'échelle (approximative) si le plan le demande. */
    fun demiSymbole(e: ElementSol, vue: VueSol, texte: Float, aLEchelle: Boolean): Float =
        if (aLEchelle) maxOf((e.largeur.coerceIn(0.1, 3.0) / 2 * vue.echelle).toFloat(), 5f) else texte * 0.78f

    private fun demi(e: ElementSol, vue: VueSol, o: OptionsDessin) = demiSymbole(e, vue, o.texte, reel)

    /** La nouvelle place d'un projecteur : un trait pointillé depuis l'ancienne, et le projecteur en transparence. */
    private fun fantome(c: Canvas, avant: ElementSol, apres: ElementSol, vue: VueSol, o: OptionsDessin) {
        c.drawLine(
            vue.sx(avant.x), vue.sy(avant.y), vue.sx(apres.x), vue.sy(apres.y),
            trait(pal.selection, 2f).apply { pathEffect = DashPathEffect(floatArrayOf(12f, 9f), 0f) }
        )
        c.saveLayerAlpha(null, 130)
        faisceau(c, apres, vue, o)
        element(c, apres, vue, o)
        c.restore()
        c.drawCircle(vue.sx(apres.x), vue.sy(apres.y), demi(apres, vue, o) * 1.5f, trait(pal.selection, 1.6f).apply { pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f) })
    }

    private fun element(c: Canvas, e: ElementSol, vue: VueSol, o: OptionsDessin) {
        val k = vue.echelle
        /* Une couleur choisie remplace l'encre : un rôle, un groupe, une équipe se reconnaissent d'un coup d'œil. */
        val encre = PlanDeFeu.couleurRvb(e.couleur) ?: pal.encre
        val fin = maxOf(1.5f, o.texte * 0.06f)
        c.save()
        c.translate(vue.sx(e.x), vue.sy(e.y))
        c.rotate(e.rotation.toFloat())
        val l = (e.largeur * k).toFloat()
        val p = (e.profondeur * k).toFloat()
        when (e.type) {
            TypeElement.CAMERA -> {
                /* Le corps, et l'objectif plein vers l'avant. */
                val u = demi(e, vue, o)
                val corps = RectF(-u * 0.6f, -u * 0.3f, u * 0.6f, u * 0.95f)
                c.drawRoundRect(corps, u * 0.12f, u * 0.12f, plein(pal.carton))
                c.drawRoundRect(corps, u * 0.12f, u * 0.12f, trait(encre, fin))
                val objectif = Path().apply {
                    moveTo(-u * 0.26f, -u * 0.3f); lineTo(-u * 0.46f, -u); lineTo(u * 0.46f, -u); lineTo(u * 0.26f, -u * 0.3f); close()
                }
                c.drawPath(objectif, plein(encre))
            }
            TypeElement.COMEDIEN -> {
                /* Vu de dessus : les épaules, la tête, et le nez qui dit le regard. */
                val u = demi(e, vue, o)
                val epaules = RectF(-u, -u * 0.4f, u, u * 0.4f)
                c.drawOval(epaules, plein(pal.carton))
                c.drawOval(epaules, trait(encre, fin))
                val nez = Path().apply { moveTo(-u * 0.22f, -u * 0.36f); lineTo(0f, -u * 0.95f); lineTo(u * 0.22f, -u * 0.36f); close() }
                c.drawPath(nez, plein(encre))
                c.drawCircle(0f, 0f, u * 0.44f, plein(encre))
            }
            TypeElement.PROJECTEUR -> {
                val modele = modele(e, o)
                SymbolesSol.dessiner(c, SymbolesPlan.symbole(e, modele), uniteProjecteur(e, vue, o), SymbolesSol.couleur(e, modele), encre, pal.carton)
            }
            TypeElement.MUR -> {
                val ep = maxOf(p, 3f)
                c.drawRect(RectF(-l / 2, -ep / 2, l / 2, ep / 2), plein(encre))
            }
            TypeElement.FENETRE -> {
                val ep = maxOf(p, 5f)
                c.drawRect(RectF(-l / 2, -ep / 2, l / 2, ep / 2), plein(pal.carton))
                c.drawRect(RectF(-l / 2, -ep / 2, l / 2, ep / 2), trait(encre, fin))
                c.drawLine(-l / 2, 0f, l / 2, 0f, trait(encre, fin))
            }
            TypeElement.PORTE -> {
                c.drawLine(-l / 2, 0f, l / 2, 0f, trait(pal.carton, maxOf(4f, p)))
                val arc = RectF(-l / 2 - l, -l, -l / 2 + l, l)
                c.drawArc(arc, 270f, 90f, false, trait(pal.gris, fin))
                c.drawLine(-l / 2, 0f, -l / 2, -l, trait(encre, fin * 1.4f))
            }
            TypeElement.MEUBLE -> {
                val cadre = RectF(-l / 2, -p / 2, l / 2, p / 2)
                val objet = ObjetSol.de(e.objet)
                when (objet) {
                    ObjetSol.ARBRE -> {
                        c.drawCircle(0f, 0f, l / 2, plein(pal.grille))
                        c.drawCircle(0f, 0f, l / 2, trait(pal.gris, fin).apply { pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f) })
                        c.drawCircle(0f, 0f, maxOf(l * 0.06f, 3f), plein(pal.gris))
                    }
                    ObjetSol.VOITURE -> {
                        c.drawRoundRect(cadre, l * 0.22f, l * 0.22f, plein(pal.grille))
                        c.drawRoundRect(cadre, l * 0.22f, l * 0.22f, trait(pal.gris, fin))
                        /* Pare-brise (l'avant est en haut) et lunette arrière. */
                        c.drawLine(-l * 0.36f, -p * 0.2f, l * 0.36f, -p * 0.2f, trait(pal.gris, fin))
                        c.drawLine(-l * 0.36f, p * 0.28f, l * 0.36f, p * 0.28f, trait(pal.gris, fin))
                    }
                    else -> {
                        c.drawRect(cadre, plein(pal.grille))
                        c.drawRect(cadre, trait(pal.gris, fin))
                        when (objet) {
                            ObjetSol.CHAISE -> c.drawLine(-l / 2, p / 2, l / 2, p / 2, trait(pal.gris, fin * 2.5f))
                            ObjetSol.CANAPE -> c.drawRect(RectF(-l / 2, p * 0.2f, l / 2, p / 2), trait(pal.gris, fin))
                            ObjetSol.LIT -> c.drawRect(RectF(-l * 0.38f, -p * 0.44f, l * 0.38f, -p * 0.28f), trait(pal.gris, fin))
                            ObjetSol.ESCALIER -> {
                                val marche = maxOf(0.28f * k, 5f)
                                var y = -p / 2 + marche
                                while (y < p / 2) {
                                    c.drawLine(-l / 2, y, l / 2, y, trait(pal.gris, fin * 0.8f))
                                    y += marche
                                }
                            }
                            else -> {}
                        }
                    }
                }
            }
            TypeElement.MACHINERIE -> {
                val cadre = RectF(-l / 2, -p / 2, l / 2, p / 2)
                when (ObjetSol.de(e.objet)) {
                    ObjetSol.CSTAND, ObjetSol.PIED_LOURD -> {
                        /* Un pied vu de dessus : trois jambes. */
                        val r = l / 2
                        listOf(-90.0, 30.0, 150.0).forEach { a ->
                            c.drawLine(0f, 0f, (cos(Math.toRadians(a)) * r).toFloat(), (sin(Math.toRadians(a)) * r).toFloat(), trait(encre, fin))
                        }
                        c.drawCircle(0f, 0f, maxOf(r * 0.16f, 3f), plein(encre))
                    }
                    ObjetSol.CADRE_6, ObjetSol.CADRE_12 -> {
                        /* La toile en pointillé, un pied à chaque bout. */
                        c.drawLine(-l / 2, 0f, l / 2, 0f, trait(encre, fin * 1.4f).apply { pathEffect = DashPathEffect(floatArrayOf(10f, 6f), 0f) })
                        val pied = maxOf(0.12f * k, 4f)
                        c.drawCircle(-l / 2, 0f, pied, trait(encre, fin))
                        c.drawCircle(l / 2, 0f, pied, trait(encre, fin))
                    }
                    ObjetSol.FLOPPY, ObjetSol.BORNIOL -> c.drawLine(-l / 2, 0f, l / 2, 0f, trait(encre, maxOf(5f, p)).apply { strokeCap = Paint.Cap.BUTT })
                    ObjetSol.DOLLY -> {
                        c.drawRoundRect(cadre, p * 0.12f, p * 0.12f, plein(pal.carton))
                        c.drawRoundRect(cadre, p * 0.12f, p * 0.12f, trait(encre, fin))
                        val roue = maxOf(p * 0.1f, 2.5f)
                        listOf(-1f, 1f).forEach { sx -> listOf(-1f, 1f).forEach { sy -> c.drawCircle(sx * l * 0.38f, sy * p * 0.36f, roue, plein(encre)) } }
                    }
                    ObjetSol.GRUE -> {
                        /* La base à un bout, le bras, la tête à l'autre. */
                        c.drawLine(-l / 2, 0f, l / 2, 0f, trait(encre, fin * 1.6f))
                        c.drawCircle(-l / 2 + p / 2, 0f, p / 2, plein(pal.carton))
                        c.drawCircle(-l / 2 + p / 2, 0f, p / 2, trait(encre, fin))
                        c.drawCircle(l / 2, 0f, maxOf(p * 0.2f, 3f), plein(encre))
                    }
                    else -> {
                        /* Praticable, échafaudage : un plateau et ses diagonales. */
                        c.drawRect(cadre, plein(pal.carton))
                        c.drawRect(cadre, trait(encre, fin))
                        c.drawLine(-l / 2, -p / 2, l / 2, p / 2, trait(pal.gris, fin * 0.8f))
                        c.drawLine(-l / 2, p / 2, l / 2, -p / 2, trait(pal.gris, fin * 0.8f))
                    }
                }
            }
            TypeElement.REFLECTEUR -> {
                val ep = maxOf(5f, 0.05f * k)
                c.drawRect(RectF(-l / 2, -ep / 2, l / 2, ep / 2), plein(pal.carton))
                c.drawRect(RectF(-l / 2, -ep / 2, l / 2, ep / 2), trait(encre, fin))
            }
            TypeElement.DIFFUSION -> {
                c.drawLine(-l / 2, 0f, l / 2, 0f, trait(encre, fin * 1.4f).apply { pathEffect = DashPathEffect(floatArrayOf(10f, 6f), 0f) })
                val t = o.texte * 0.22f
                c.drawLine(-l / 2, -t, -l / 2, t, trait(encre, fin * 1.4f))
                c.drawLine(l / 2, -t, l / 2, t, trait(encre, fin * 1.4f))
            }
            TypeElement.DRAPEAU -> c.drawLine(-l / 2, 0f, l / 2, 0f, trait(encre, maxOf(5f, 0.05f * k)).apply { strokeCap = Paint.Cap.BUTT })
            TypeElement.RAIL -> {
                val ecart = maxOf(p, 0.3f * k) / 2
                c.drawLine(-l / 2, -ecart, l / 2, -ecart, trait(encre, fin))
                c.drawLine(-l / 2, ecart, l / 2, ecart, trait(encre, fin))
                var x = -l / 2
                val pas = maxOf(0.5f * k, 8f)
                while (x <= l / 2 + 0.5f) {
                    c.drawLine(x, -ecart * 1.25f, x, ecart * 1.25f, trait(pal.gris, fin * 0.8f))
                    x += pas
                }
            }
            TypeElement.ENERGIE -> {
                /* Le point d'énergie : un boîtier et son éclair. */
                val r = maxOf(0.25f * k, o.texte * 0.6f)
                val boitier = RectF(-r, -r * 0.75f, r, r * 0.75f)
                c.drawRoundRect(boitier, r * 0.15f, r * 0.15f, plein(pal.carton))
                c.drawRoundRect(boitier, r * 0.15f, r * 0.15f, trait(encre, fin))
                val eclair = Path().apply {
                    moveTo(r * 0.15f, -r * 0.6f); lineTo(-r * 0.35f, r * 0.08f); lineTo(0f, r * 0.08f)
                    lineTo(-r * 0.15f, r * 0.6f); lineTo(r * 0.35f, -r * 0.08f); lineTo(0f, -r * 0.08f); close()
                }
                c.drawPath(eclair, plein(pal.alerte))
            }
            TypeElement.REPERE -> {
                val r = maxOf(0.15f * k, o.texte * 0.3f)
                c.drawLine(-r, -r, r, r, trait(pal.gris, fin * 1.4f))
                c.drawLine(-r, r, r, -r, trait(pal.gris, fin * 1.4f))
            }
        }
        c.restore()
        if (e.type == TypeElement.PROJECTEUR) {
            val modele = modele(e, o)
            SymbolesPlan.source(e, modele)?.let { SymbolesSol.lettre(c, it, vue.sx(e.x), vue.sy(e.y), uniteProjecteur(e, vue, o), encre, pal.carton) }
        }
    }

    /** L'unité de dessin d'un projecteur : à l'échelle, sa largeur réelle tient dans son symbole. */
    private fun uniteProjecteur(e: ElementSol, vue: VueSol, o: OptionsDessin): Float {
        val d = demi(e, vue, o)
        return if (reel) d / SymbolesSol.etendue(SymbolesPlan.symbole(e, modele(e, o))) else d
    }

    private fun modele(e: ElementSol, o: OptionsDessin): Projecteur? = if (e.projecteur.isBlank()) null else o.projecteurs(e.projecteur)

    /** Le champ de la caméra : deux traits fins, un voile à peine visible. */
    private fun cone(c: Canvas, e: ElementSol, vue: VueSol) {
        val champ = Sol.champHorizontal(e) ?: return
        val longueur = 8.0
        val chemin = Path()
        chemin.moveTo(vue.sx(e.x), vue.sy(e.y))
        listOf(e.rotation - champ / 2, e.rotation + champ / 2).forEach { r ->
            val (dx, dy) = Sol.direction(r)
            chemin.lineTo(vue.sx(e.x + dx * longueur), vue.sy(e.y + dy * longueur))
        }
        chemin.close()
        c.drawPath(chemin, plein(pal.encre, 12))
        val bord = trait(pal.gris, 1.3f).apply { pathEffect = DashPathEffect(floatArrayOf(14f, 9f), 0f) }
        listOf(e.rotation - champ / 2, e.rotation + champ / 2).forEach { r ->
            val (dx, dy) = Sol.direction(r)
            c.drawLine(vue.sx(e.x), vue.sy(e.y), vue.sx(e.x + dx * longueur), vue.sy(e.y + dy * longueur), bord)
        }
    }

    /** Le faisceau : un dégradé qui s'éteint avec la distance, plus dense au centre, jusqu'à 100 lux environ. */
    private fun faisceau(c: Canvas, e: ElementSol, vue: VueSol, o: OptionsDessin) {
        val choisi = modele(e, o)
        val angle = (Sol.faisceau(e, choisi) ?: 50.0).coerceIn(4.0, 170.0)
        val portee = (PlanDeFeu.portee(e, choisi) * vue.echelle).toFloat().coerceAtLeast(8f)
        val cx = vue.sx(e.x)
        val cy = vue.sy(e.y)
        val teinte = SymbolesSol.couleur(e, choisi)
        val force = if (pal.sombre) 1.25f else 1f
        val cercle = RectF(cx - portee, cy - portee, cx + portee, cy + portee)
        /* Trois secteurs emboîtés : les bords restent doux. */
        listOf(1.0, 0.8, 0.58).forEach { part ->
            val a = angle * part
            val pinceau = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                shader = RadialGradient(
                    cx, cy, portee,
                    intArrayOf(avecAlpha(teinte, (70 * force).toInt()), avecAlpha(teinte, (30 * force).toInt()), avecAlpha(teinte, (10 * force).toInt()), avecAlpha(teinte, 0)),
                    floatArrayOf(0f, 0.35f, 0.7f, 1f), Shader.TileMode.CLAMP
                )
            }
            c.drawArc(cercle, (e.rotation - 90 - a / 2).toFloat(), a.toFloat(), true, pinceau)
        }
    }

    private fun fleche(c: Canvas, a: ElementSol, b: ElementSol, vue: VueSol, o: OptionsDessin) {
        val x1 = vue.sx(a.x); val y1 = vue.sy(a.y)
        val x2 = vue.sx(b.x); val y2 = vue.sy(b.y)
        val longueur = kotlin.math.hypot((x2 - x1).toDouble(), (y2 - y1).toDouble()).toFloat()
        val retrait = demi(a, vue, o) * 1.25f
        if (longueur < retrait * 2 + 8) return
        val ux = (x2 - x1) / longueur
        val uy = (y2 - y1) / longueur
        val sx = x1 + ux * retrait; val sy = y1 + uy * retrait
        val ex = x2 - ux * retrait; val ey = y2 - uy * retrait
        val t = o.texte * 0.42f
        c.drawLine(sx, sy, ex - ux * t, ey - uy * t, trait(pal.encre, maxOf(1.5f, o.texte * 0.06f)))
        val pointe = Path().apply {
            moveTo(ex, ey)
            lineTo(ex - ux * t * 1.7f - uy * t * 0.6f, ey - uy * t * 1.7f + ux * t * 0.6f)
            lineTo(ex - ux * t * 1.7f + uy * t * 0.6f, ey - uy * t * 1.7f - ux * t * 0.6f)
            close()
        }
        c.drawPath(pointe, plein(pal.encre))
    }

    /** Une place libre pour [r] : décalé vers le bas tant qu'il recouvre une étiquette déjà posée. */
    private fun libre(r: RectF, poses: MutableList<RectF>): RectF {
        var essais = 0
        while (essais < 6 && poses.any { RectF.intersects(it, r) }) {
            r.offset(0f, r.height() + 2f)
            essais++
        }
        poses.add(RectF(r))
        return r
    }

    private fun ligne(c: Canvas, libelle: String, cx: Float, haut: Float, p: Paint, poses: MutableList<RectF>): Float {
        val w = p.measureText(libelle)
        val h = p.textSize * 1.25f
        val r = libre(RectF(cx - w / 2 - 5, haut, cx + w / 2 + 5, haut + h), poses)
        c.drawRoundRect(r, 5f, 5f, plein(pal.papier, 215))
        c.drawText(libelle, r.left + 5, r.bottom - h * 0.27f, p)
        return r.bottom
    }

    /** Sous un projecteur, son numéro dans un cercle ; les détails si le plan les demande. Rien ne se chevauche. */
    private fun etiquettes(c: Canvas, plan: PlanSol, vue: VueSol, o: OptionsDessin, choisis: Set<Long>) {
        val poses = mutableListOf<RectF>()
        val numeros = PlanDeFeu.numeros(plan)
        val encre = texte(pal.encre, o.texte * 0.58f)
        val gris = texte(pal.gris, o.texte * 0.5f)
        plan.elements.forEach { e ->
            val cx = vue.sx(e.x)
            val sous = if (symbolique(e.type)) demi(e, vue, o) * 1.2f + 4f
            else (maxOf(e.largeur, e.profondeur).coerceAtMost(0.6) / 2 * vue.echelle).toFloat() + o.texte * 0.3f
            val haut = vue.sy(e.y) + sous
            when (e.type) {
                TypeElement.PROJECTEUR -> {
                    val n = (numeros[e.identifiant] ?: 0).toString()
                    val r = o.texte * 0.44f
                    val rond = libre(RectF(cx - r, haut, cx + r, haut + 2 * r), poses)
                    c.drawCircle(rond.centerX(), rond.centerY(), r, plein(pal.carton))
                    c.drawCircle(rond.centerX(), rond.centerY(), r, trait(pal.encre, maxOf(1.3f, o.texte * 0.05f)))
                    val pn = texte(pal.encre, r * (if (n.length > 2) 0.85f else 1.1f), gras = true).apply { textAlign = Paint.Align.CENTER }
                    c.drawText(n, rond.centerX(), rond.centerY() + pn.textSize * 0.35f, pn)
                    if (plan.details) {
                        val m = modele(e, o)
                        var y = ligne(c, e.nom.ifBlank { m?.nom ?: "Projecteur" }, cx, rond.bottom + 2f, encre, poses)
                        val detail = SymbolesPlan.etiquette(e, m)
                        if (detail.isNotBlank()) y = ligne(c, detail, cx, y, gris, poses)
                    }
                }
                TypeElement.CAMERA -> ligne(
                    c,
                    listOfNotNull(e.libelle, e.focaleMm?.let { nombreCourt(it, 0) + " mm" }, e.plans.takeIf { it.isNotBlank() }?.let { "pl. $it" }).joinToString(" · "),
                    cx, haut, texte(pal.encre, o.texte * 0.58f, gras = true), poses
                )
                TypeElement.COMEDIEN -> ligne(c, e.libelle, cx, haut, texte(pal.encre, o.texte * 0.58f, gras = true), poses)
                TypeElement.MUR -> {
                    /* La cote du mur, quand on le trace ou qu'il est choisi. */
                    val cote = if (o.cotes || e.identifiant in choisis) nombreCourt(if (o.metres) e.largeur else Unites.pieds(e.largeur), 2) + if (o.metres) " m" else " ft" else ""
                    val libelle = listOf(e.nom, cote).filter { it.isNotBlank() }.joinToString(" · ")
                    if (libelle.isNotBlank()) ligne(c, libelle, cx, vue.sy(e.y) + o.texte * 0.3f, gris, poses)
                }
                else -> if (e.nom.isNotBlank()) ligne(c, e.nom, cx, haut, gris, poses)
            }
        }
    }

    /** Le rayon de l'anneau de sélection de [e], en pixels. */
    fun rayonSelection(e: ElementSol, vue: VueSol, texte: Float, aLEchelle: Boolean): Float =
        if (symbolique(e.type)) demiSymbole(e, vue, texte, aLEchelle) * 1.45f + 8f
        else maxOf((maxOf(e.largeur, e.profondeur) / 2 * vue.echelle).toFloat(), texte * 0.6f) + texte * 0.5f

    /** Où se trouve la poignée de rotation de [e], à l'écran : sur l'anneau, vers l'avant. */
    fun poigneeRotation(e: ElementSol, vue: VueSol, texte: Float, aLEchelle: Boolean): Pair<Float, Float> {
        val r = rayonSelection(e, vue, texte, aLEchelle)
        val (dx, dy) = Sol.direction(e.rotation)
        return (vue.sx(e.x) + (dx * r).toFloat()) to (vue.sy(e.y) + (dy * r).toFloat())
    }

    /** Les deux bouts d'un élément en trait, à l'écran : d'abord le gauche (−), puis le droit (+). */
    fun bouts(e: ElementSol, vue: VueSol): List<Pair<Float, Float>> {
        val r = Math.toRadians(e.rotation)
        val dx = cos(r) * e.largeur / 2
        val dy = sin(r) * e.largeur / 2
        return listOf(vue.sx(e.x - dx) to vue.sy(e.y - dy), vue.sx(e.x + dx) to vue.sy(e.y + dy))
    }

    private fun selection(c: Canvas, e: ElementSol, vue: VueSol, o: OptionsDessin, seul: Boolean) {
        val r = rayonSelection(e, vue, o.texte, reel)
        val x = vue.sx(e.x)
        val y = vue.sy(e.y)
        c.drawCircle(x, y, r, trait(pal.selection, 2f).apply { alpha = if (seul) 150 else 255 })
        if (!seul) return
        /* L'anneau fait tourner : sa poignée est vers l'avant. */
        val (hx, hy) = poigneeRotation(e, vue, o.texte, reel)
        val t = o.texte * 0.3f
        c.drawCircle(hx, hy, t, plein(pal.selection))
        c.drawCircle(hx, hy, t, trait(pal.carton, 2f))
        if (e.type.enTrait) bouts(e, vue).forEach { (bx, by) ->
            c.drawRect(RectF(bx - t, by - t, bx + t, by + t), plein(pal.carton))
            c.drawRect(RectF(bx - t, by - t, bx + t, by + t), trait(pal.selection, 2.5f))
        }
    }

    /* ── Repères ───────────────────────────────────────────────────────── */

    private fun boussole(c: Canvas, plan: PlanSol, largeur: Int, vue: VueSol, o: OptionsDessin) {
        val r = o.texte * 1.25f
        val cx = largeur - r - o.texte * 0.6f
        val cy = r + o.texte * 0.6f
        c.drawCircle(cx, cy, r, plein(pal.carton, 225))
        c.drawCircle(cx, cy, r, trait(pal.gris, 1.5f))
        val (nx, ny) = Sol.direction(plan.nordDeg)
        val pointe = Path().apply {
            moveTo(cx + (nx * r * 0.85).toFloat(), cy + (ny * r * 0.85).toFloat())
            lineTo(cx - (ny * r * 0.22).toFloat(), cy + (nx * r * 0.22).toFloat())
            lineTo(cx + (ny * r * 0.22).toFloat(), cy - (nx * r * 0.22).toFloat())
            close()
        }
        c.drawPath(pointe, plein(pal.encre))
        val n = texte(pal.encre, o.texte * 0.55f, gras = true)
        c.drawText("N", cx + (nx * r * 1.0).toFloat() - n.measureText("N") / 2 - (if (nx < -0.5) 8 else 0), cy + (ny * r * 1.0).toFloat() + (if (ny > 0.5) o.texte * 0.5f else -2f), n)

        if (!plan.soleil) return
        val s = soleilDuPlan(plan) ?: return
        val sx = cx - 2.6f * r
        c.drawCircle(sx, cy, r, plein(pal.carton, 225))
        c.drawCircle(sx, cy, r, trait(pal.gris, 1.5f))
        val (dx, dy) = Sol.direction(Sol.soleilSurPlan(plan.nordDeg, s.azimut))
        val px = sx + (dx * r * 0.75).toFloat()
        val py = cy + (dy * r * 0.75).toFloat()
        if (s.hauteur > -0.8) {
            c.drawCircle(px, py, r * 0.22f, plein(pal.soleil))
            /* La lumière part du soleil et traverse le plan. */
            c.drawLine(px, py, sx - (dx * r * 0.7).toFloat(), cy - (dy * r * 0.7).toFloat(), trait(pal.soleil, 3f))
        } else {
            c.drawCircle(px, py, r * 0.18f, trait(pal.gris, 2f))
        }
        val t = texte(pal.gris, o.texte * 0.45f)
        val ligne = if (s.hauteur > -0.8) nombreCourt(s.hauteur, 0) + "°" else "nuit"
        c.drawText(ligne, sx - t.measureText(ligne) / 2, cy + r + o.texte * 0.55f, t)
    }

    private fun echelleGraphique(c: Canvas, hauteur: Int, vue: VueSol, o: OptionsDessin) {
        val unite = if (o.metres) 1.0 else Unites.METRES_PAR_PIED
        val cible = 140f / vue.echelle / unite
        val puissance = 10.0.pow(floor(log10(cible)))
        val pas = listOf(1.0, 2.0, 5.0, 10.0).map { it * puissance }.minByOrNull { abs(it - cible) } ?: 1.0
        val longueur = (pas * unite * vue.echelle).toFloat()
        val x = o.texte * 0.7f
        val y = hauteur - o.texte * 0.9f
        c.drawLine(x, y, x + longueur, y, trait(pal.encre, 2f))
        c.drawLine(x, y - 8, x, y + 8, trait(pal.encre, 2f))
        c.drawLine(x + longueur, y - 8, x + longueur, y + 8, trait(pal.encre, 2f))
        val libelle = nombreCourt(pas, 2) + if (o.metres) " m" else " ft"
        c.drawText(libelle, x, y - 12, texte(pal.encre, o.texte * 0.5f))
    }

    /** La légende : une ligne par forme présente, une par source. Jamais deux fois la même. */
    private fun legende(c: Canvas, plan: PlanSol, largeur: Int, hauteur: Int, o: OptionsDessin) {
        val (formes, sources) = PlanDeFeu.legende(plan) { modele(it, o) }
        val libelles = formes.map { it.libelle } + sources.map { it.lettre + "  " + it.libelle }
        if (libelles.isEmpty()) return
        val t = texte(pal.encre, o.texte * 0.5f)
        val pas = o.texte * 0.95f
        val w = (libelles.maxOf { t.measureText(it) } + o.texte * 1.9f).coerceAtMost(largeur * 0.7f)
        val h = pas * libelles.size + o.texte * 0.4f
        val x = largeur - w - o.texte * 0.4f
        val y = hauteur - h - o.texte * 0.4f
        c.drawRoundRect(RectF(x, y, x + w, y + h), 8f, 8f, plein(pal.carton, 235))
        c.drawRoundRect(RectF(x, y, x + w, y + h), 8f, 8f, trait(pal.grilleForte, 1.2f))
        var ly = y + o.texte * 0.2f
        formes.forEach { s ->
            c.save()
            c.translate(x + o.texte * 0.7f, ly + pas * 0.5f)
            SymbolesSol.dessiner(c, s, o.texte * 0.26f, pal.gris, pal.encre, pal.carton)
            c.restore()
            c.drawText(s.libelle, x + o.texte * 1.45f, ly + pas * 0.68f, t)
            ly += pas
        }
        sources.forEach { src ->
            c.drawCircle(x + o.texte * 0.7f, ly + pas * 0.5f, o.texte * 0.2f, plein(SymbolesSol.couleur(src)))
            c.drawText(src.lettre + "  " + src.libelle, x + o.texte * 1.45f, ly + pas * 0.68f, t)
            ly += pas
        }
    }

    /** Le plan entier en image, avec un bandeau de titre : pour le partage et le PDF. */
    @Synchronized
    fun image(plan: PlanSol, largeur: Int, hauteur: Int, titre: String, sousTitre: String, o: OptionsDessin): Bitmap {
        pal = o.palette
        val image = Bitmap.createBitmap(largeur, hauteur, Bitmap.Config.ARGB_8888)
        val c = Canvas(image)
        val bandeau = o.texte * 2.6f
        c.save()
        c.translate(0f, bandeau)
        val h = (hauteur - bandeau).toInt()
        val vue = VueSol.ajustee(plan, largeur.toFloat(), h.toFloat(), o.texte * 1.5f)
        c.clipRect(0f, 0f, largeur.toFloat(), h.toFloat())
        dessiner(c, plan, largeur, h, vue, o.copy(selection = null))
        c.restore()
        c.drawRect(0f, 0f, largeur.toFloat(), bandeau, plein(pal.carton))
        c.drawLine(0f, bandeau, largeur.toFloat(), bandeau, trait(pal.grilleForte, 2f))
        c.drawText(titre, o.texte * 0.7f, o.texte * 1.25f, texte(pal.encre, o.texte * 0.95f, gras = true))
        c.drawText(sousTitre, o.texte * 0.7f, o.texte * 2.15f, texte(pal.gris, o.texte * 0.55f))
        return image
    }

    @Suppress("unused")
    private fun tangente(d: Double) = tan(Math.toRadians(d))
}
