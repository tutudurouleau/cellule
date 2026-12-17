package fr.cellule.app.ecrans

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import fr.cellule.app.LocalPaysage
import fr.cellule.app.LocalModeRouge
import fr.cellule.app.filtreRouge
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import fr.cellule.app.IconeLumiere
import fr.cellule.app.TitreCarte
import fr.cellule.app.sol.FAMILLES_SOL
import fr.cellule.app.sol.IconeAjouterSol
import fr.cellule.app.sol.IconeAnnulerSol
import fr.cellule.app.sol.IconeCalculerSol
import fr.cellule.app.sol.IconeDupliquerSol
import fr.cellule.app.sol.IconeExporterSol
import fr.cellule.app.sol.IconeMenuSol
import fr.cellule.app.sol.IconeMoinsSol
import fr.cellule.app.sol.IconeRegleSol
import fr.cellule.app.sol.IconeRetablirSol
import fr.cellule.app.sol.IconeSuivanteSol
import fr.cellule.app.sol.IconeSupprimerSol
import fr.cellule.app.sol.IconeToutVoirSol
import fr.cellule.app.sol.iconeType
import fr.cellule.app.sol.nomCourt
import fr.cellule.core.Historique
import fr.cellule.core.CIRCUITS
import fr.cellule.core.ListeLocation
import fr.cellule.core.ListeTournage
import fr.cellule.core.Region
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import fr.cellule.app.CadreJson
import fr.cellule.app.ChiffreGrand
import fr.cellule.app.Corps
import fr.cellule.app.DepotCinema
import fr.cellule.app.Detail
import fr.cellule.app.ExportPdf
import fr.cellule.app.FiltresJson
import fr.cellule.app.Gouttiere
import fr.cellule.app.Interligne
import fr.cellule.app.MonMateriel
import fr.cellule.app.PlansSol
import fr.cellule.app.Reglages
import fr.cellule.app.mesure.CapteurCap
import fr.cellule.app.mesure.Localisation
import fr.cellule.app.mesure.TuilesOsm
import fr.cellule.app.mesure.declinaisonMagnetique
import fr.cellule.app.sol.DessinCote
import androidx.compose.foundation.layout.aspectRatio
import fr.cellule.core.MaterielCine
import fr.cellule.app.sol.DessinVueCamera
import fr.cellule.app.sol.DessinSol
import fr.cellule.app.sol.ImageSol
import fr.cellule.app.sol.OptionsDessin
import fr.cellule.app.sol.VueSol
import fr.cellule.app.sol.soleilDuPlan
import fr.cellule.core.Boussole
import fr.cellule.core.DESANAMORPHOSES
import fr.cellule.core.Eclairage
import fr.cellule.core.ElementSol
import fr.cellule.core.FORMATS_PELLICULE
import fr.cellule.core.LieuPlan
import fr.cellule.core.PlanSol
import fr.cellule.core.SaisieMateriel
import fr.cellule.core.Sol
import fr.cellule.core.Tournage
import fr.cellule.core.TypeElement
import fr.cellule.core.SymboleProjecteur
import fr.cellule.core.SymbolesPlan
import fr.cellule.core.SourceLampe
import fr.cellule.core.Unites
import fr.cellule.core.nombreCourt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import fr.cellule.app.projet.Reseau
import fr.cellule.core.reseau.Document
import fr.cellule.core.reseau.PlanPartage
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import fr.cellule.app.sol.IconeAffichageSol
import fr.cellule.app.sol.IconeReglagesSol
import fr.cellule.app.sol.IconeTableauSol
import fr.cellule.app.sol.IconeTournerSol
import fr.cellule.app.sol.PaletteSol
import fr.cellule.app.sol.PoseSol
import fr.cellule.core.Calque
import fr.cellule.core.PlanDeFeu
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * L'éditeur du plan au sol, en plein écran.
 *
 * En haut : le retour, le nom du plan (on le touche pour le renommer),
 * annuler, rétablir et le menu. Puis trois onglets — Dessus, Caméra, Côté —
 * qui montrent le même plan sous trois angles, chacun en plein espace.
 *
 * Sur la toile, un doigt sur un élément le déplace, sur sa pastille verte le
 * fait tourner, ailleurs fait glisser le plan ; deux doigts zooment. En bas,
 * une barre d'outils fixe ; un élément touché la remplace par son
 * inspecteur, qui ne prend jamais plus de la moitié de l'écran : le plan
 * reste visible au-dessus. Rien ne défile sur le côté.
 */

private enum class FeuilleSol { OPTIONS, LISTE, EXPORT, ENVOI, DEMANDE }

private enum class VuePlan(val libelle: String) { DESSUS("Dessus"), CAMERA("Caméra"), COTE("Côté") }

private enum class PanneauSol { AJOUTER, LUMIERE, AFFICHAGE, TABLEAU }

/** L'élément sous le doigt, s'il y en a un — les gens et les machines avant le décor. */
private fun toucher(plan: PlanSol, vue: VueSol, px: Float, py: Float): ElementSol? {
    val x = vue.versPlanX(px)
    val y = vue.versPlanY(py)
    val tolerance = (34f / vue.echelle).toDouble()
    val prioritaires = listOf(TypeElement.COMEDIEN, TypeElement.CAMERA, TypeElement.PROJECTEUR, TypeElement.REPERE)
    val candidats = PlanDeFeu.saisissables(plan).sortedBy { if (it.type in prioritaires) 0 else 1 }
    return candidats.firstOrNull { e ->
        if (e.type in prioritaires) hypot(x - e.x, y - e.y) <= maxOf(0.35, tolerance)
        else {
            val r = Math.toRadians(e.rotation)
            val dx = x - e.x
            val dy = y - e.y
            val lx = dx * cos(r) + dy * sin(r)
            val ly = -dx * sin(r) + dy * cos(r)
            abs(lx) <= e.largeur / 2 + tolerance && abs(ly) <= maxOf(e.profondeur, 0.1) / 2 + tolerance
        }
    }
}

/** L'anneau d'un groupe à l'écran : centre x, centre y et rayon, en pixels ; null s'il est vide. */
private fun cercleGroupe(elements: List<ElementSol>, vue: VueSol, texte: Float, aLEchelle: Boolean): FloatArray? {
    if (elements.isEmpty()) return null
    val cx = elements.map { vue.sx(it.x) }.average().toFloat()
    val cy = elements.map { vue.sy(it.y) }.average().toFloat()
    val r = elements.maxOf { hypot(vue.sx(it.x) - cx, vue.sy(it.y) - cy) + DessinSol.rayonSelection(it, vue, texte, aLEchelle) }
    return floatArrayOf(cx, cy, r + 14f)
}

private fun zoomer(v: VueSol, facteur: Float, centre: Offset, glisse: Offset): VueSol {
    val e = (v.echelle * facteur).coerceIn(6f, 800f)
    val f = e / v.echelle
    return VueSol(e, centre.x - (centre.x - v.origineX) * f + glisse.x, centre.y - (centre.y - v.origineY) * f + glisse.y)
}

/*
 * L'identifiant d'un élément neuf : l'heure en millièmes de milliseconde, plus
 * un tirage. Deux téléphones du projet qui posent un projecteur au même
 * instant ne se marchent pas dessus. Reste sous 2^53 : l'éditeur PC le lit.
 */
private fun nouvelId(): Long = System.currentTimeMillis() * 1000 + kotlin.random.Random.nextInt(1000)

/** Un élément neuf, au centre de la vue, avec des dimensions de départ raisonnables. */
private fun nouvelElement(type: TypeElement, plan: PlanSol, x: Double, y: Double, reglages: Reglages): ElementSol {
    val id = nouvelId()
    val base = ElementSol(id, type, x, y)
    return when (type) {
        TypeElement.CAMERA -> {
            val cadre = CadreJson.lireTexte(reglages.cineCadre)
            val defaut = FORMATS_PELLICULE.first()
            base.copy(
                nom = Sol.prochaineCamera(plan),
                hauteur = Sol.HAUTEUR_CAMERA,
                focaleMm = cadre.focaleMm ?: 35.0,
                capteurLargeurMm = cadre.capteurLargeurMm ?: defaut.largeurMm,
                capteurHauteurMm = cadre.capteurHauteurMm ?: defaut.hauteurMm,
                desanamorphose = cadre.desanamorphose
            )
        }
        TypeElement.COMEDIEN -> {
            val n = plan.elements.filter { it.type == TypeElement.COMEDIEN }.map { it.nom }.distinct().size + 1
            base.copy(nom = "Rôle $n", hauteur = Sol.HAUTEUR_VISAGE, rotation = 180.0)
        }
        TypeElement.PROJECTEUR -> base.copy(hauteur = Sol.HAUTEUR_PROJECTEUR, rotation = 180.0, numero = PlanDeFeu.prochainNumero(plan))
        TypeElement.REFLECTEUR -> base.copy(largeur = 1.0, profondeur = 0.05)
        TypeElement.DIFFUSION -> base.copy(largeur = 1.2, profondeur = 0.05)
        TypeElement.DRAPEAU -> base.copy(largeur = 0.6, profondeur = 0.05)
        TypeElement.RAIL -> base.copy(largeur = 3.0, profondeur = 0.6)
        TypeElement.MUR -> base.copy(largeur = 3.0, profondeur = 0.15)
        TypeElement.FENETRE -> base.copy(largeur = 1.2, profondeur = 0.15)
        TypeElement.PORTE -> base.copy(largeur = 0.9, profondeur = 0.1)
        TypeElement.MEUBLE -> base.copy(largeur = 1.2, profondeur = 0.6, nom = "Meuble")
        TypeElement.REPERE -> base.copy(nom = "Repère", largeur = 0.3, profondeur = 0.3)
        TypeElement.ENERGIE -> base.copy(nom = "Groupe", largeur = 0.6, profondeur = 0.4)
        TypeElement.MACHINERIE -> base.copy(nom = "Machinerie", largeur = 1.0, profondeur = 1.0)
    }
}

@Composable
fun EditeurPlanSol(id: Long, reglages: Reglages, cinema: DepotCinema, onFermer: () -> Unit) {
    val enregistre = PlansSol.plan(id)
    if (enregistre == null) {
        onFermer()
        return
    }
    var plan by remember(id) { mutableStateOf(enregistre) }
    /* Annuler / rétablir : un point d'arrêt quand le doigt se lève, ou 600 ms après une saisie. */
    var historique by remember(id) { mutableStateOf(Historique(enregistre)) }
    var geste by remember { mutableStateOf(false) }
    /* Change à chaque glissé et à chaque annulation : les champs x, y, hauteur se relisent alors. */
    var version by remember { mutableIntStateOf(0) }
    /* Enregistré un peu après le dernier geste : pas à chaque image d'un glissé. */
    LaunchedEffect(plan) {
        delay(400)
        PlansSol.enregistrer(plan)
    }
    LaunchedEffect(plan, geste) {
        if (geste) return@LaunchedEffect
        delay(600)
        historique = historique.valider(plan)
    }
    val fermer: () -> Unit = {
        PlansSol.enregistrer(plan)
        onFermer()
    }
    var selection by remember { mutableStateOf<Long?>(null) }
    /* Le projecteur qu'on déplace par le calcul, le sujet de départ, et sa place proposée. */
    var deplacer by remember { mutableStateOf<Long?>(null) }
    var sujetDeplacement by remember { mutableStateOf<Long?>(null) }
    var fantome by remember { mutableStateOf<ElementSol?>(null) }
    var vue by remember { mutableStateOf<VueSol?>(null) }
    var taille by remember { mutableStateOf(IntSize.Zero) }
    var feuille by remember { mutableStateOf<FeuilleSol?>(null) }
    var panneau by remember { mutableStateOf<PanneauSol?>(null) }
    var vuePlan by remember { mutableStateOf(VuePlan.DESSUS) }
    var regle by remember { mutableStateOf(false) }
    var pointsRegle by remember { mutableStateOf<List<Pair<Double, Double>>>(emptyList()) }
    var menu by remember { mutableStateOf(false) }
    var renommer by remember { mutableStateOf(false) }
    var supprimer by remember { mutableStateOf(false) }
    var grand by remember { mutableStateOf(false) }
    /* La sélection multiple (appui long, lasso) ; vide : c'est [selection] qui compte. */
    var groupe by remember { mutableStateOf<Set<Long>>(emptySet()) }
    /* Les réglages de l'élément choisi : ouverts par un double-toucher ou par la barre flottante. */
    var reglagesOuverts by remember { mutableStateOf(false) }
    /* L'élément choisi dans la palette, qui attend qu'on touche sa place. */
    var aPoser by remember { mutableStateOf<PoseSol?>(null) }
    /* L'élément qu'on fait glisser depuis la palette, et où est le doigt. */
    var glisse by remember { mutableStateOf<Pair<PoseSol, Offset>?>(null) }
    var origineToile by remember { mutableStateOf(Offset.Zero) }
    /* Le tracé des murs : le dernier angle posé. */
    var traceMur by remember { mutableStateOf(false) }
    var dernierAngle by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var guideX by remember { mutableStateOf<Double?>(null) }
    var guideY by remember { mutableStateOf<Double?>(null) }
    /* Le lasso libre : le trait du doigt, en pixels. */
    var lasso by remember { mutableStateOf<List<Offset>?>(null) }
    /* Les réglages communs d'une sélection multiple. */
    var reglagesGroupe by remember { mutableStateOf(false) }
    LaunchedEffect(groupe.size > 1) { if (groupe.size <= 1) reglagesGroupe = false }
    /* La cellule en direct : ce que le projecteur choisi donne aux comédiens, avec le réglage de la caméra. */
    val reglageCamera = remember(reglages.cineCadence, reglages.cineAngle, reglages.cineEi, reglages.cineNd, reglages.cineFiltres) {
        reglageTournage(reglages, FiltresJson.lire(reglages.cineFiltres))
    }
    val vibration = LocalHapticFeedback.current
    val palette = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) PaletteSol.SOMBRE else PaletteSol.CLAIRE
    var versionTuiles by remember { mutableIntStateOf(0) }
    val contexte = LocalContext.current
    val densite = LocalDensity.current
    val taillePolice = with(densite) { 15.sp.toPx() }
    val metres = reglages.lumiereMetres
    val hauteurPanneau = LocalConfiguration.current.screenHeightDp.dp * (if (grand) 0.72f else 0.4f)
    val couleurRegle = MaterialTheme.colorScheme.primary
    val paysage = LocalPaysage.current
    fun longueur(m: Double) = if (metres) nombreCourt(m, 2) + " m" else nombreCourt(Unites.pieds(m), 1) + " ft"

    val annuler: () -> Unit = {
        val (h, p) = historique.annuler(plan)
        historique = h
        plan = p
        fantome = null
        version++
    }
    val refaire: () -> Unit = {
        val (h, p) = historique.refaire(plan)
        historique = h
        plan = p
        version++
    }
    val poserA: (PoseSol, Double, Double) -> Unit = { t, x, y ->
        val px = if (plan.aimanter) Sol.caler(x, plan.pasGrille) else x
        val py = if (plan.aimanter) Sol.caler(y, plan.pasGrille) else y
        var n = nouvelElement(t.type, plan, px, py, reglages)
        t.objet?.let { o -> n = n.copy(objet = o.name, nom = o.libelle, largeur = o.largeur, profondeur = o.profondeur) }
        /* Une porte ou une fenêtre s'accroche au mur le plus proche. */
        if (n.type == TypeElement.PORTE || n.type == TypeElement.FENETRE) {
            PlanDeFeu.accrocher(px, py, plan.elements, 0.5)?.let { a -> n = n.copy(x = a.first, y = a.second, rotation = a.third) }
        }
        plan = plan.copy(elements = plan.elements + n)
        selection = n.identifiant
        groupe = emptySet()
        aPoser = null
        vibration.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    val toutFermer: () -> Unit = {
        reglagesOuverts = false
        panneau = null
        deplacer = null
        fantome = null
    }
    /* Les éléments visés par la barre flottante : le groupe, sinon l'élément choisi. */
    fun cibles(): List<ElementSol> =
        if (groupe.isNotEmpty()) plan.elements.filter { it.identifiant in groupe } else listOfNotNull(selection?.let { plan.element(it) })
    val choisir: (List<Long>) -> Unit = { ids ->
        if (ids.size == 1) {
            selection = ids.first()
            groupe = emptySet()
        } else {
            selection = null
            groupe = ids.toSet()
        }
    }
    val dupliquer: () -> Unit = {
        val base = nouvelId()
        var numero = PlanDeFeu.prochainNumero(plan)
        val copies = cibles().mapIndexed { i, e ->
            e.copy(identifiant = base + i, x = e.x + 0.5, y = e.y + 0.5, numero = if (e.type == TypeElement.PROJECTEUR) numero++ else null)
        }
        plan = plan.copy(elements = plan.elements + copies)
        choisir(copies.map { it.identifiant })
    }
    val tourner90: () -> Unit = {
        val c = cibles()
        if (c.isNotEmpty()) {
            val cx = c.map { it.x }.average()
            val cy = c.map { it.y }.average()
            val ids = c.map { it.identifiant }.toSet()
            plan = plan.copy(elements = plan.elements.map { e ->
                if (e.identifiant !in ids) e
                else e.copy(x = cx - (e.y - cy), y = cy + (e.x - cx), rotation = Boussole.normaliser(e.rotation + 90))
            })
            version++
        }
    }
    val supprimerChoisis: () -> Unit = {
        val ids = cibles().map { it.identifiant }.toSet()
        plan = plan.copy(elements = plan.elements.filterNot { it.identifiant in ids })
        selection = null
        groupe = emptySet()
        reglagesOuverts = false
    }
    val zoom: (Float) -> Unit = { f ->
        vue?.let { v -> vue = zoomer(v, f, Offset(taille.width / 2f, taille.height / 2f), Offset.Zero) }
    }

    /* ── Le plan partagé au projet ─────────────────────────────────────── */
    val docPartage = remember(id, Reseau.versionLiens, Reseau.actif) { Reseau.docDuPlan(id) }
    /* Ceux qui ont ce plan ouvert en ce moment, et celui qu'on suit. */
    val autres = if (docPartage == null) emptyList() else Reseau.presences.filter { it.doc == docPartage }
    var suivi by remember { mutableStateOf<String?>(null) }
    var menuPresents by remember { mutableStateOf(false) }
    /* Ce que je fais part presque tout de suite : on se voit bouger en direct. */
    LaunchedEffect(plan, docPartage) {
        if (docPartage == null) return@LaunchedEffect
        delay(80)
        Reseau.publierPlan(plan)
    }
    /* Ce que font les autres arrive ici, dans le même instant que dans mes plans : rien de ce que je fais n'est perdu. */
    DisposableEffect(id) {
        val f: (Document, Set<String>) -> Unit = { doc, cles ->
            val p = PlanPartage.appliquer(plan, doc, cles)
            plan = p
            /* Annuler ne défait que mes gestes, jamais ceux des autres. */
            historique = historique.appliquerPartout { PlanPartage.appliquer(it, doc, cles) }
            selection = selection?.takeIf { p.element(it) != null }
            groupe = groupe.filter { p.element(it) != null }.toSet()
            if (selection?.let { PlanPartage.cleElement(it) in cles } == true) version++
        }
        Reseau.ecouterPlan(id, f)
        onDispose { Reseau.oublierPlan(id, f) }
    }
    /* Ma présence : ce que j'ai choisi, et ce que je regarde (centre et largeur, en mètres). */
    LaunchedEffect(docPartage, selection, groupe, vue, taille) {
        if (docPartage == null) return@LaunchedEffect
        delay(120)
        val v = vue
        val regard = if (v != null && taille.width > 0) listOf(v.versPlanX(taille.width / 2f), v.versPlanY(taille.height / 2f), taille.width / v.echelle.toDouble()) else emptyList()
        Reseau.presencePlan(id, if (groupe.isNotEmpty()) groupe else setOfNotNull(selection), regard)
    }
    DisposableEffect(id) { onDispose { Reseau.presencePlan(null, emptyList(), emptyList()) } }
    /* Suivre quelqu'un : ma vue prend la sienne, à la largeur de mon écran. */
    val regardSuivi = autres.firstOrNull { it.appareil == suivi }?.vue
    LaunchedEffect(regardSuivi, taille) {
        val r = regardSuivi ?: return@LaunchedEffect
        if (r.size < 3 || r[2] <= 0.0 || taille.width == 0) return@LaunchedEffect
        val e = (taille.width / r[2]).toFloat().coerceIn(6f, 800f)
        vue = VueSol(e, (taille.width / 2f - r[0] * e).toFloat(), (taille.height / 2f - r[1] * e).toFloat())
    }
    val peinture = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }

    /* Le fond de carte : les tuiles manquantes se chargent hors du fil principal. */
    LaunchedEffect(plan.carte, plan.latitude, plan.longitude, plan.nordDeg, vue, taille) {
        val v = vue ?: return@LaunchedEffect
        if (!plan.carte || taille.width == 0) return@LaunchedEffect
        delay(250)
        val manquantes = DessinSol.tuilesNecessaires(plan, taille.width, taille.height, v)
            .filter { TuilesOsm.enMemoire(it[0], it[1], it[2]) == null }
        if (manquantes.isEmpty()) return@LaunchedEffect
        withContext(Dispatchers.IO) { manquantes.forEach { TuilesOsm.tuile(contexte, it[0], it[1], it[2]) } }
        versionTuiles++
    }

    Dialog(onDismissRequest = fermer, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        /* Le retour du téléphone défait d'abord ce qui est ouvert, puis ferme l'éditeur. */
        BackHandler(enabled = deplacer != null || selection != null || groupe.isNotEmpty() || panneau != null || regle || traceMur || aPoser != null) {
            when {
                deplacer != null -> {
                    deplacer = null
                    fantome = null
                }
                aPoser != null -> aPoser = null
                traceMur -> {
                    traceMur = false
                    dernierAngle = null
                }
                reglagesOuverts && selection != null -> reglagesOuverts = false
                reglagesGroupe && groupe.size > 1 -> reglagesGroupe = false
                panneau != null -> panneau = null
                selection != null || groupe.isNotEmpty() -> {
                    selection = null
                    groupe = emptySet()
                }
                else -> {
                    regle = false
                    pointsRegle = emptyList()
                }
            }
        }
        /* Une fenêtre à part : le filtre du mode rouge s'y applique aussi. */
        Surface(Modifier.fillMaxSize().filtreRouge(LocalModeRouge.current), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                /* ── La barre du haut ───────────────────────────────────── */
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "‹",
                        style = ChiffreGrand,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable { fermer() }.padding(horizontal = 12.dp)
                    )
                    Text(
                        plan.nom,
                        style = TitreCarte,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { renommer = true }.padding(horizontal = 6.dp, vertical = 10.dp)
                    )
                    if (docPartage != null) {
                        Box {
                            Row(
                                Modifier.clip(RoundedCornerShape(50)).clickable { menuPresents = true }.padding(horizontal = 8.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy((-3).dp)
                            ) {
                                if (autres.isEmpty()) Box(Modifier.size(12.dp).border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape))
                                autres.take(4).forEach { p ->
                                    Box(
                                        Modifier.size(14.dp).clip(CircleShape).background(Color(p.couleur))
                                            .border(if (p.appareil == suivi) 2.dp else 1.dp, MaterialTheme.colorScheme.background, CircleShape)
                                    )
                                }
                            }
                            DropdownMenu(expanded = menuPresents, onDismissRequest = { menuPresents = false }) {
                                if (autres.isEmpty()) DropdownMenuItem(
                                    text = { Text("Partagé au projet « ${Reseau.nomProjet} ». Personne d'autre sur ce plan pour l'instant.", style = Detail) },
                                    onClick = { menuPresents = false }
                                )
                                autres.forEach { p ->
                                    DropdownMenuItem(
                                        text = { Text(if (p.appareil == suivi) "Ne plus suivre ${p.nom}" else "Suivre ${p.nom}", style = Corps) },
                                        leadingIcon = { Box(Modifier.size(12.dp).clip(CircleShape).background(Color(p.couleur))) },
                                        onClick = {
                                            suivi = if (p.appareil == suivi) null else p.appareil
                                            menuPresents = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    BoutonIconeSol(IconeAnnulerSol, "Annuler", actif = historique.peutAnnuler(plan), surClic = annuler)
                    BoutonIconeSol(IconeRetablirSol, "Rétablir", actif = historique.peutRefaire, surClic = refaire)
                    Box {
                        BoutonIconeSol(IconeMenuSol, "Menu") { menu = true }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Réglages du plan", style = Corps) }, onClick = {
                                menu = false
                                feuille = FeuilleSol.OPTIONS
                            })
                            DropdownMenuItem(text = { Text("Liste et électricité", style = Corps) }, onClick = {
                                menu = false
                                feuille = FeuilleSol.LISTE
                            })
                            DropdownMenuItem(text = { Text("Exporter", style = Corps) }, onClick = {
                                menu = false
                                feuille = FeuilleSol.EXPORT
                            })
                            DropdownMenuItem(text = { Text("Demande au loueur (PDF)", style = Corps) }, onClick = {
                                menu = false
                                feuille = FeuilleSol.DEMANDE
                            })
                            DropdownMenuItem(text = { Text("Envoyer le plan (QR, texte)", style = Corps) }, onClick = {
                                menu = false
                                feuille = FeuilleSol.ENVOI
                            })
                            if (Reseau.actif != null) {
                                if (docPartage == null) DropdownMenuItem(text = { Text("Partager au projet « ${Reseau.nomProjet} »", style = Corps) }, onClick = {
                                    menu = false
                                    Reseau.partagerPlan(plan)
                                })
                                else DropdownMenuItem(text = { Text("Ne plus partager (les autres le gardent)", style = Corps) }, onClick = {
                                    menu = false
                                    suivi = null
                                    Reseau.detacherPlan(plan.identifiant)
                                })
                            }
                            DropdownMenuItem(text = { Text("Supprimer le plan", style = Corps, color = MaterialTheme.colorScheme.error) }, onClick = {
                                menu = false
                                supprimer = true
                            })
                        }
                    }
                }
                /* Les vues Caméra et Côté sont masquées le temps d'être reprises : seul le plan vu de dessus s'affiche. */

                when (vuePlan) {
                    VuePlan.DESSUS -> {
                        /* ── La toile ───────────────────────────────────── */
                        val toile: @Composable (Modifier) -> Unit = { m ->
                        Box(
                            m
                                .clipToBounds()
                                .onGloballyPositioned { origineToile = it.positionInRoot() }
                                .onSizeChanged {
                                    taille = it
                                    if (vue == null && it.width > 0) {
                                        vue = VueSol.ajustee(plan, it.width.toFloat(), it.height.toFloat(), 40f)
                                    }
                                }
                                .pointerInput(Unit) {
                                    val seuil = viewConfiguration.touchSlop
                                    var dernierToucher = 0L
                                    var dernierTouche: Long? = null
                                    awaitEachGesture {
                                        /* Un toucher déjà pris par un bouton posé sur le plan n'est pas pour le plan. */
                                        val premier = awaitFirstDown()
                                        val v0 = vue ?: return@awaitEachGesture
                                        val bas = premier.position
                                        val outil = regle || traceMur || aPoser != null
                                        val sousLeDoigt = if (outil) null else toucher(plan, v0, bas.x, bas.y)
                                        /* 0 : glisser le plan ; 1 : déplacer ; 2 : tourner ; 3 : allonger par un bout ; 4 : lasso ; 5 : tourner le groupe. */
                                        var mode = 0
                                        var bout = 0
                                        /* Les poignées de l'élément choisi passent avant tout le reste. */
                                        val choisi = if (outil) null else selection?.let { plan.element(it) }
                                        if (choisi != null) {
                                            val (hx, hy) = DessinSol.poigneeRotation(choisi, v0, taillePolice, plan.symbolesEchelle)
                                            if (hypot(bas.x - hx, bas.y - hy) < 48f) mode = 2
                                            else if (choisi.type.enTrait) DessinSol.bouts(choisi, v0).forEachIndexed { i, (bx, by) ->
                                                if (mode == 0 && hypot(bas.x - bx, bas.y - by) < 48f) {
                                                    mode = 3
                                                    bout = if (i == 0) -1 else 1
                                                }
                                            }
                                        }
                                        /* L'anneau d'un groupe : sa poignée, à droite, le fait tourner autour de son centre. */
                                        val anneau = if (outil || groupe.size < 2) null
                                        else cercleGroupe(plan.elements.filter { it.identifiant in groupe }, v0, taillePolice, plan.symbolesEchelle)
                                        if (anneau != null && hypot(bas.x - (anneau[0] + anneau[2]), bas.y - anneau[1]) < 48f) mode = 5
                                        /* On attend de savoir : un toucher, un appui long, ou un glissé au-delà du seuil. */
                                        var total = Offset.Zero
                                        var leve = false
                                        var deuxDoigts = false
                                        val attente = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                            while (true) {
                                                val ev = awaitPointerEvent()
                                                if (ev.changes.count { it.pressed } >= 2) {
                                                    deuxDoigts = true
                                                    break
                                                }
                                                val ch = ev.changes.firstOrNull { it.id == premier.id }
                                                if (ch == null || !ch.pressed) {
                                                    leve = true
                                                    break
                                                }
                                                total += ch.positionChange()
                                                if (total.getDistance() > seuil) break
                                            }
                                            true
                                        }
                                        if (leve) {
                                            /* Un simple toucher. */
                                            val px = v0.versPlanX(bas.x)
                                            val py = v0.versPlanY(bas.y)
                                            val maintenant = System.currentTimeMillis()
                                            val double = maintenant - dernierToucher < 350
                                            val ap = aPoser
                                            when {
                                                regle -> pointsRegle = if (pointsRegle.size >= 2) listOf(px to py) else pointsRegle + (px to py)
                                                traceMur -> if (double) {
                                                    traceMur = false
                                                    dernierAngle = null
                                                } else {
                                                    var x = px
                                                    var y = py
                                                    val d = dernierAngle
                                                    if (d != null) {
                                                        /* Les murs s'enchaînent, aimantés aux angles droits. */
                                                        val r = PlanDeFeu.calerRotation(Sol.rotationVers(d.first, d.second, x, y), 15.0, 6.0)
                                                        val l = hypot(x - d.first, y - d.second)
                                                        val (ux, uy) = Sol.direction(r)
                                                        x = d.first + ux * l
                                                        y = d.second + uy * l
                                                    }
                                                    if (plan.aimanter) {
                                                        x = Sol.caler(x, plan.pasGrille)
                                                        y = Sol.caler(y, plan.pasGrille)
                                                    }
                                                    if (d != null && hypot(x - d.first, y - d.second) > 0.05) {
                                                        val mur = ElementSol(
                                                            nouvelId(), TypeElement.MUR, (d.first + x) / 2, (d.second + y) / 2,
                                                            rotation = Boussole.normaliser(Math.toDegrees(atan2(y - d.second, x - d.first))),
                                                            largeur = hypot(x - d.first, y - d.second), profondeur = 0.15
                                                        )
                                                        plan = plan.copy(elements = plan.elements + mur)
                                                    }
                                                    dernierAngle = x to y
                                                }
                                                ap != null -> poserA(ap, px, py)
                                                sousLeDoigt != null -> {
                                                    if (double && dernierTouche == sousLeDoigt.identifiant) reglagesOuverts = true
                                                    selection = sousLeDoigt.identifiant
                                                    groupe = emptySet()
                                                    panneau = null
                                                }
                                                else -> {
                                                    selection = null
                                                    groupe = emptySet()
                                                    reglagesOuverts = false
                                                }
                                            }
                                            dernierToucher = maintenant
                                            dernierTouche = sousLeDoigt?.identifiant
                                            return@awaitEachGesture
                                        }
                                        if (attente == null && !outil && mode == 0) {
                                            /* Appui long : sélection multiple, ou lasso dans le vide. */
                                            vibration.performHapticFeedback(HapticFeedbackType.LongPress)
                                            if (sousLeDoigt != null) {
                                                val base = if (groupe.isEmpty()) setOfNotNull(selection) else groupe
                                                val id = sousLeDoigt.identifiant
                                                choisir((if (id in base) base - id else base + id).toList())
                                                reglagesOuverts = false
                                                mode = 1
                                            } else mode = 4
                                        } else if (mode == 0 && sousLeDoigt != null && !deuxDoigts) {
                                            /* On attrape l'élément : il vient sous le doigt, le plan ne bouge pas. */
                                            mode = 1
                                            if (sousLeDoigt.identifiant !in groupe) {
                                                groupe = emptySet()
                                                selection = sousLeDoigt.identifiant
                                                panneau = null
                                            }
                                            vibration.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        geste = true
                                        val mobiles = if (groupe.isNotEmpty()) groupe else setOfNotNull(selection)
                                        val departs = plan.elements.filter { it.identifiant in mobiles }.associateBy { it.identifiant }
                                        val prise = sousLeDoigt?.let { departs[it.identifiant] } ?: departs.values.firstOrNull()
                                        total = Offset.Zero
                                        do {
                                            val evenement = awaitPointerEvent()
                                            val appuyes = evenement.changes.filter { it.pressed }
                                            val v = vue ?: v0
                                            if (appuyes.size >= 2) {
                                                /* Deux doigts : zoom et déplacement du plan, quoi qu'on ait commencé. */
                                                vue = zoomer(v, evenement.calculateZoom(), evenement.calculateCentroid(), evenement.calculatePan())
                                                mode = 0
                                                lasso = null
                                                suivi = null
                                            } else if (appuyes.size == 1) {
                                                val doigt = appuyes[0]
                                                val d = doigt.positionChange()
                                                if (d != Offset.Zero) {
                                                    total += d
                                                    when (mode) {
                                                        1 -> if (prise != null) {
                                                            var nx = prise.x + total.x / v.echelle
                                                            var ny = prise.y + total.y / v.echelle
                                                            if (plan.aimanter) {
                                                                nx = Sol.caler(nx, plan.pasGrille)
                                                                ny = Sol.caler(ny, plan.pasGrille)
                                                            } else {
                                                                /* Aimanté aux voisins : les lignes guides le montrent. */
                                                                val a = PlanDeFeu.aligner(nx, ny, plan.elements.filter { it.identifiant !in mobiles }, 12.0 / v.echelle)
                                                                nx = a.x
                                                                ny = a.y
                                                                guideX = a.guideX
                                                                guideY = a.guideY
                                                            }
                                                            /* Portes et fenêtres glissent le long du mur voisin. */
                                                            val accroche = if (mobiles.size == 1 && (prise.type == TypeElement.PORTE || prise.type == TypeElement.FENETRE))
                                                                PlanDeFeu.accrocher(nx, ny, plan.elements, 0.5) else null
                                                            if (accroche != null) {
                                                                nx = accroche.first
                                                                ny = accroche.second
                                                                guideX = null
                                                                guideY = null
                                                            }
                                                            val dx = nx - prise.x
                                                            val dy = ny - prise.y
                                                            plan = plan.copy(elements = plan.elements.map { e ->
                                                                departs[e.identifiant]?.let { o -> e.copy(x = o.x + dx, y = o.y + dy, rotation = accroche?.third ?: e.rotation) } ?: e
                                                            })
                                                        }
                                                        2 -> if (choisi != null) plan.element(choisi.identifiant)?.let { e ->
                                                            val r = PlanDeFeu.calerRotation(Sol.rotationVers(e.x, e.y, v.versPlanX(doigt.position.x), v.versPlanY(doigt.position.y)))
                                                            plan = plan.remplacer(e.copy(rotation = r))
                                                        }
                                                        3 -> if (choisi != null) {
                                                            /* Le bout opposé ne bouge pas ; celui-ci suit le doigt. */
                                                            val r0 = Math.toRadians(choisi.rotation)
                                                            val fx = choisi.x - bout * cos(r0) * choisi.largeur / 2
                                                            val fy = choisi.y - bout * sin(r0) * choisi.largeur / 2
                                                            var ex = v.versPlanX(doigt.position.x)
                                                            var ey = v.versPlanY(doigt.position.y)
                                                            if (plan.aimanter) {
                                                                ex = Sol.caler(ex, plan.pasGrille)
                                                                ey = Sol.caler(ey, plan.pasGrille)
                                                            }
                                                            val l = hypot(ex - fx, ey - fy)
                                                            if (l > 0.05) {
                                                                val brut = Boussole.normaliser(Math.toDegrees(atan2((ey - fy) * bout, (ex - fx) * bout)))
                                                                val rot = PlanDeFeu.calerRotation(brut)
                                                                if (rot != brut) {
                                                                    ex = fx + bout * cos(Math.toRadians(rot)) * l
                                                                    ey = fy + bout * sin(Math.toRadians(rot)) * l
                                                                }
                                                                plan = plan.remplacer(choisi.copy(x = (fx + ex) / 2, y = (fy + ey) / 2, largeur = l, rotation = rot))
                                                            }
                                                        }
                                                        5 -> if (anneau != null) {
                                                            /* Le groupe tourne autour de son centre, aimanté à 15°. */
                                                            val a0 = atan2((bas.y - anneau[1]).toDouble(), (bas.x - anneau[0]).toDouble())
                                                            val a1 = atan2((doigt.position.y - anneau[1]).toDouble(), (doigt.position.x - anneau[0]).toDouble())
                                                            val delta = PlanDeFeu.calerRotation(Math.toDegrees(a1 - a0))
                                                            val rd = Math.toRadians(delta)
                                                            val gx = departs.values.map { it.x }.average()
                                                            val gy = departs.values.map { it.y }.average()
                                                            plan = plan.copy(elements = plan.elements.map { e ->
                                                                departs[e.identifiant]?.let { o ->
                                                                    e.copy(
                                                                        x = gx + (o.x - gx) * cos(rd) - (o.y - gy) * sin(rd),
                                                                        y = gy + (o.x - gx) * sin(rd) + (o.y - gy) * cos(rd),
                                                                        rotation = Boussole.normaliser(o.rotation + delta)
                                                                    )
                                                                } ?: e
                                                            })
                                                        }
                                                        4 -> {
                                                            /* Le lasso suit le doigt, à main levée. */
                                                            val trait = lasso ?: listOf(bas)
                                                            if ((trait.last() - doigt.position).getDistance() > 6f) lasso = trait + doigt.position
                                                        }
                                                        else -> {
                                                            vue = v.copy(origineX = v.origineX + d.x, origineY = v.origineY + d.y)
                                                            suivi = null
                                                        }
                                                    }
                                                }
                                            }
                                            evenement.changes.forEach { if (it.positionChanged()) it.consume() }
                                        } while (evenement.changes.any { it.pressed })
                                        lasso?.let { trait ->
                                            val v = vue ?: v0
                                            val contour = trait.map { it.x.toDouble() to it.y.toDouble() }
                                            if (contour.size >= 3) choisir(
                                                PlanDeFeu.saisissables(plan)
                                                    .filter { PlanDeFeu.dansContour(v.sx(it.x).toDouble(), v.sy(it.y).toDouble(), contour) }
                                                    .map { it.identifiant }
                                            )
                                        }
                                        lasso = null
                                        guideX = null
                                        guideY = null
                                        version++
                                        geste = false
                                    }
                                }
                        ) {
                            Canvas(Modifier.fillMaxSize()) {
                                val v = vue ?: return@Canvas
                                /* Relire ce compteur : une tuile arrivée redessine le plan. */
                                if (versionTuiles < 0) return@Canvas
                                drawIntoCanvas { toile ->
                                    DessinSol.dessiner(
                                        toile.nativeCanvas, plan, size.width.toInt(), size.height.toInt(), v,
                                        OptionsDessin(
                                            selection = selection,
                                            groupe = groupe,
                                            palette = palette,
                                            guideX = guideX,
                                            guideY = guideY,
                                            cotes = traceMur,
                                            texte = taillePolice,
                                            metres = metres,
                                            tuile = if (plan.carte) { z, x, y -> TuilesOsm.enMemoire(z, x, y) } else null,
                                            projecteurs = { MonMateriel.projecteur(it) },
                                            fantome = fantome
                                        )
                                    )
                                }
                            }
                            /* La règle et le tracé des murs, par-dessus le plan. */
                            Canvas(Modifier.fillMaxSize()) {
                                val v = vue ?: return@Canvas
                                if (regle) {
                                    val points = pointsRegle.map { Offset(v.sx(it.first), v.sy(it.second)) }
                                    if (points.size == 2) drawLine(couleurRegle, points[0], points[1], strokeWidth = 4f, cap = StrokeCap.Round)
                                    points.forEach { drawCircle(couleurRegle, radius = 9f, center = it) }
                                }
                                if (traceMur) dernierAngle?.let { drawCircle(couleurRegle, radius = 11f, center = Offset(v.sx(it.first), v.sy(it.second))) }
                                /* L'anneau du groupe, et sa poignée de rotation à droite. */
                                if (groupe.size > 1) cercleGroupe(plan.elements.filter { it.identifiant in groupe }, v, taillePolice, plan.symbolesEchelle)?.let { a ->
                                    drawCircle(couleurRegle.copy(alpha = 0.35f), radius = a[2], center = Offset(a[0], a[1]), style = Stroke(width = 2f))
                                    drawCircle(couleurRegle, radius = 13f, center = Offset(a[0] + a[2], a[1]))
                                }
                                lasso?.let { trait ->
                                    if (trait.size >= 2) {
                                        val chemin = androidx.compose.ui.graphics.Path().apply {
                                            moveTo(trait[0].x, trait[0].y)
                                            trait.drop(1).forEach { lineTo(it.x, it.y) }
                                            close()
                                        }
                                        drawPath(chemin, couleurRegle.copy(alpha = 0.10f))
                                        drawPath(chemin, couleurRegle, style = Stroke(width = 2.5f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(14f, 10f))))
                                    }
                                }
                                /* Ce que les autres ont choisi : un anneau à leur couleur, leur nom au-dessus. */
                                autres.forEach { p ->
                                    val leurs = p.selection.mapNotNull { k -> PlanPartage.idElement(k)?.let { plan.element(it) } }
                                    if (leurs.isEmpty()) return@forEach
                                    val c = Color(p.couleur)
                                    leurs.forEach { e ->
                                        drawCircle(
                                            c, radius = DessinSol.rayonSelection(e, v, taillePolice, plan.symbolesEchelle) + 7f,
                                            center = Offset(v.sx(e.x), v.sy(e.y)), style = Stroke(width = 3.5f)
                                        )
                                    }
                                    val haut = leurs.minBy { v.sy(it.y) }
                                    val tx = v.sx(haut.x)
                                    val ty = v.sy(haut.y) - DessinSol.rayonSelection(haut, v, taillePolice, plan.symbolesEchelle) - 14f
                                    peinture.textSize = taillePolice * 0.78f
                                    val l = peinture.measureText(p.nom)
                                    val hTexte = peinture.textSize
                                    drawRoundRect(c, topLeft = Offset(tx - l / 2 - 10f, ty - hTexte - 6f), size = androidx.compose.ui.geometry.Size(l + 20f, hTexte + 14f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(hTexte))
                                    peinture.color = if (c.luminance() > 0.5f) android.graphics.Color.BLACK else android.graphics.Color.WHITE
                                    drawContext.canvas.nativeCanvas.drawText(p.nom, tx - l / 2, ty, peinture)
                                }
                            }
                            val ap = aPoser
                            val consigne: Pair<String, String>? = when {
                                regle -> when (pointsRegle.size) {
                                    0 -> "Règle : touche un premier point"
                                    1 -> "Touche le second point"
                                    else -> {
                                        val (a, b) = pointsRegle
                                        "Distance : " + longueur(hypot(b.first - a.first, b.second - a.second))
                                    }
                                } to "Fermer"
                                traceMur -> (if (dernierAngle == null) "Mur : touche le premier angle" else "Touche l'angle suivant") to "Terminer"
                                ap != null -> ("Touche l'endroit où poser : " + ap.nom) to "Annuler"
                                suivi != null -> ("Tu suis " + (autres.firstOrNull { it.appareil == suivi }?.nom ?: "quelqu'un qui est parti")) to "Arrêter"
                                else -> null
                            }
                            if (consigne != null) {
                                Row(
                                    Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 10.dp, start = 12.dp, end = 12.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                        .padding(start = 14.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(consigne.first, style = Corps, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Text(
                                        consigne.second,
                                        style = Corps,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .clickable {
                                                regle = false
                                                pointsRegle = emptyList()
                                                traceMur = false
                                                dernierAngle = null
                                                aPoser = null
                                                suivi = null
                                            }
                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                    )
                                }
                            }
                            /* « Tout voir », à portée de pouce ; le zoom se fait à deux doigts. */
                            Box(Modifier.align(Alignment.TopEnd).padding(top = 64.dp, end = 10.dp)) {
                                BoutonRondSol(IconeToutVoirSol, "Tout voir") {
                                    suivi = null
                                    vue = VueSol.ajustee(plan, taille.width.toFloat(), taille.height.toFloat(), 40f)
                                }
                            }
                            /* La barre flottante de l'élément choisi : au-dessus de lui, cachée pendant le geste. */
                            val vb = vue
                            val visees = cibles()
                            if (vb != null && visees.isNotEmpty() && !geste && deplacer == null && !reglagesOuverts && !(reglagesGroupe && visees.size > 1)) {
                                val nombre = 4
                                val largeurBarre = with(densite) { (44 * nombre + 8).dp.toPx() }
                                val hauteurBarre = with(densite) { 44.dp.toPx() }
                                val marge = with(densite) { 14.dp.toPx() }
                                val milieu = visees.map { vb.sx(it.x) }.average().toFloat()
                                val haut = visees.minOf { vb.sy(it.y) - DessinSol.rayonSelection(it, vb, taillePolice, plan.symbolesEchelle) }
                                val bas = visees.maxOf { vb.sy(it.y) + DessinSol.rayonSelection(it, vb, taillePolice, plan.symbolesEchelle) }
                                val bx = (milieu - largeurBarre / 2).coerceIn(8f, maxOf(8f, taille.width - largeurBarre - 8f))
                                val by = if (haut - hauteurBarre - marge >= 8f) haut - hauteurBarre - marge else bas + marge * 2.5f
                                Row(
                                    Modifier
                                        .offset { IntOffset(bx.roundToInt(), by.roundToInt()) }
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(50))
                                        .padding(horizontal = 4.dp)
                                ) {
                                    BoutonIconeSol(IconeDupliquerSol, "Dupliquer", surClic = dupliquer)
                                    BoutonIconeSol(IconeTournerSol, "Tourner de 90°", surClic = tourner90)
                                    if (visees.size == 1) BoutonIconeSol(IconeReglagesSol, "Réglages") { reglagesOuverts = true }
                                    else BoutonIconeSol(IconeReglagesSol, "Réglages du groupe") { reglagesGroupe = true }
                                    BoutonIconeSol(IconeSupprimerSol, "Supprimer", surClic = supprimerChoisis)
                                }
                            }
                            /* La cellule en direct : le projecteur choisi, ce qu'il donne à chaque comédien. Se relit pendant qu'on le déplace. */
                            val projoChoisi = if (reglagesOuverts || groupe.isNotEmpty()) null
                            else selection?.let { plan.element(it) }?.takeIf { it.type == TypeElement.PROJECTEUR }
                            if (vb != null && projoChoisi != null) {
                                plan.elements.filter { it.type == TypeElement.COMEDIEN }.forEach { s ->
                                    val a = Sol.apports(plan, s) { MonMateriel.projecteur(it) }.firstOrNull { it.projecteur.identifiant == projoChoisi.identifiant }
                                        ?: return@forEach
                                    val lux = a.lux ?: 0.0
                                    val texte = when {
                                        !a.dansFaisceau -> "hors du faisceau"
                                        a.lux == null || lux <= 0.0 -> return@forEach
                                        else -> {
                                            val l: Double = lux
                                            Tournage.tStopLePlusProche(Tournage.ouvertureExacte(Eclairage.ev100(l), reglageCamera)).libelle + " · " +
                                                (if (reglages.lumiereLux) nombreCourt(l, 0) + " lx" else nombreCourt(Unites.fc(l), 1) + " fc")
                                        }
                                    }
                                    val cx = vb.sx(s.x)
                                    val cy = vb.sy(s.y) + DessinSol.rayonSelection(s, vb, taillePolice, plan.symbolesEchelle) + 8f
                                    Text(
                                        texte,
                                        style = Detail.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (a.dansFaisceau) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        modifier = Modifier
                                            .layout { m, c ->
                                                val pl = m.measure(c.copy(minWidth = 0, minHeight = 0))
                                                layout(pl.width, pl.height) { pl.place((cx - pl.width / 2f).roundToInt(), cy.roundToInt()) }
                                            }
                                            .clip(RoundedCornerShape(50))
                                            .background(if (a.dansFaisceau) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            /* L'élément qu'on glisse depuis la palette, un peu au-dessus du doigt. */
                            glisse?.let { (t, p) ->
                                Icon(
                                    iconeType(t.type), contentDescription = null, tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .offset { IntOffset((p.x - origineToile.x).roundToInt() - 48, (p.y - origineToile.y).roundToInt() - 158) }
                                        .size(with(densite) { 96f.toDp() })
                                )
                            }
                        }
                        }

                        /* ── En bas (ou à droite en paysage) : outils, ou l'inspecteur ─ */
                        val e = if (reglagesOuverts) selection?.let { plan.element(it) } else null
                        val aDeplacer = deplacer?.let { plan.element(it) }?.takeIf { it.type == TypeElement.PROJECTEUR }
                        val duGroupe = if (reglagesGroupe && groupe.size > 1 && e == null && aDeplacer == null) plan.elements.filter { it.identifiant in groupe } else emptyList()
                        val panneauOuvert = aDeplacer != null || e != null || panneau != null || duGroupe.isNotEmpty()
                        val contenuPanneau: @Composable ColumnScope.() -> Unit = {
                            when {
                                aDeplacer != null -> {
                                    BlocDeplacerProjecteur(
                                        plan, aDeplacer, reglages,
                                        sujetInitial = sujetDeplacement,
                                        surPlafond = { plan = plan.copy(plafond = it) },
                                        surApercu = { fantome = it },
                                        surAppliquer = {
                                            plan = plan.remplacer(it)
                                            version++
                                        },
                                        surFermer = {
                                            deplacer = null
                                            fantome = null
                                        }
                                    )
                                }
                                e != null -> {
                                    Inspecteur(
                                        e, plan, metres, reglages, version,
                                        surChangement = { plan = plan.remplacer(it) },
                                        surDupliquer = {
                                            val copie = e.copy(identifiant = nouvelId(), x = e.x + 0.5, y = e.y + 0.5, numero = if (e.type == TypeElement.PROJECTEUR) PlanDeFeu.prochainNumero(plan) else null)
                                            plan = plan.copy(elements = plan.elements + copie)
                                            selection = copie.identifiant
                                        },
                                        surPositionSuivante = {
                                            val (dx, dy) = Sol.direction(e.rotation)
                                            val autres = plan.elements.filter { it.type == e.type && it.nom.trim() == e.nom.trim() }
                                            val suivante = e.copy(
                                                identifiant = nouvelId(),
                                                x = e.x + dx * 1.0, y = e.y + dy * 1.0,
                                                etape = (autres.maxOfOrNull { it.etape } ?: e.etape) + 1
                                            )
                                            plan = plan.copy(elements = plan.elements + suivante)
                                            selection = suivante.identifiant
                                        },
                                        surCalculer = { sujet ->
                                            sujetDeplacement = sujet
                                            deplacer = e.identifiant
                                        },
                                        surSupprimer = {
                                            plan = plan.sans(e.identifiant)
                                            selection = null
                                            reglagesOuverts = false
                                        },
                                        surFini = { reglagesOuverts = false }
                                    )
                                }
                                duGroupe.isNotEmpty() -> {
                                    PanneauGroupe(duGroupe, metres, fermer = { reglagesGroupe = false }) { f ->
                                        plan = plan.copy(elements = plan.elements.map { if (it.identifiant in groupe) f(it) else it })
                                    }
                                }
                                panneau == PanneauSol.AJOUTER -> {
                                    GrilleAjouter(
                                        surType = {
                                            aPoser = it
                                            regle = false
                                            traceMur = false
                                            selection = null
                                            groupe = emptySet()
                                            panneau = null
                                        },
                                        surGlisse = { t, p -> glisse = t to p },
                                        surLache = {
                                            val v = vue
                                            glisse?.let { (t, p) ->
                                                /* L'élément tombe là où on le voit : un peu au-dessus du doigt. */
                                                val lx = p.x - origineToile.x
                                                val ly = p.y - origineToile.y - 110f
                                                if (v != null && lx >= 0f && ly >= 0f && lx <= taille.width && ly <= taille.height) {
                                                    poserA(t, v.versPlanX(lx), v.versPlanY(ly))
                                                    panneau = null
                                                }
                                            }
                                            glisse = null
                                        },
                                        fermer = { panneau = null }
                                    )
                                }
                                panneau == PanneauSol.AFFICHAGE -> {
                                    PanneauAffichage(plan, { plan = it }, surLumiere = { panneau = PanneauSol.LUMIERE }, fermer = { panneau = null })
                                }
                                panneau == PanneauSol.TABLEAU -> {
                                    PanneauTableau(plan, metres, selection, fermer = { panneau = null }) { choisi ->
                                        selection = choisi.identifiant
                                        groupe = emptySet()
                                        vue?.let { v -> vue = v.copy(origineX = taille.width / 2f - (choisi.x * v.echelle).toFloat(), origineY = taille.height / 2f - (choisi.y * v.echelle).toFloat()) }
                                    }
                                }
                                panneau == PanneauSol.LUMIERE -> {
                                    ContenuLumiereSol(plan, reglages, fermer = { panneau = null }) { projo, sujet ->
                                        panneau = null
                                        selection = projo
                                        sujetDeplacement = sujet
                                        deplacer = projo
                                    }
                                }
                            }
                        }
                        val barreOutils: @Composable () -> Unit = {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                val quitterOutils = {
                                    regle = false
                                    pointsRegle = emptyList()
                                    traceMur = false
                                    dernierAngle = null
                                    aPoser = null
                                }
                                OutilSol(IconeAjouterSol, "Ajouter", Modifier.weight(1f)) {
                                    quitterOutils()
                                    panneau = PanneauSol.AJOUTER
                                }
                                OutilSol(iconeType(TypeElement.MUR), "Mur", Modifier.weight(1f), actif = traceMur) {
                                    val actif = traceMur
                                    quitterOutils()
                                    traceMur = !actif
                                    selection = null
                                    groupe = emptySet()
                                }
                                OutilSol(IconeRegleSol, "Règle", Modifier.weight(1f), actif = regle) {
                                    val actif = regle
                                    quitterOutils()
                                    regle = !actif
                                    selection = null
                                    groupe = emptySet()
                                }
                                OutilSol(IconeAffichageSol, "Affichage", Modifier.weight(1f)) {
                                    quitterOutils()
                                    panneau = PanneauSol.AFFICHAGE
                                }
                                OutilSol(IconeTableauSol, "Tableau", Modifier.weight(1f)) {
                                    quitterOutils()
                                    panneau = PanneauSol.TABLEAU
                                }
                            }
                        }
                        if (paysage) {
                            Row(Modifier.weight(1f).fillMaxWidth()) {
                                Column(Modifier.weight(1f).fillMaxHeight()) {
                                    toile(Modifier.weight(1f).fillMaxWidth())
                                    if (!panneauOuvert) barreOutils()
                                }
                                if (panneauOuvert) PanneauCoteSol(contenuPanneau)
                            }
                        } else {
                            toile(Modifier.weight(1f).fillMaxWidth())
                            if (panneauOuvert) PanneauBasSol(hauteurPanneau, { grand = !grand }, toutFermer, contenuPanneau) else barreOutils()
                        }
                    }
                    VuePlan.CAMERA -> PanneauVueCamera(plan, reglages, Modifier.weight(1f)) { plan = plan.remplacer(it) }
                    VuePlan.COTE -> PanneauVueCote(plan, reglages, Modifier.weight(1f))
                }
            }
        }

        when (feuille) {
            FeuilleSol.OPTIONS -> FeuilleOptionsSol(plan, cinema, { plan = it }, onSupprimer = {
                PlansSol.supprimer(plan.identifiant)
                onFermer()
            }) { feuille = null }
            FeuilleSol.LISTE -> FeuilleListeSol(plan, reglages, { plan = it }) { feuille = null }
            FeuilleSol.EXPORT -> FeuilleExportSol(plan, cinema, metres, versDemande = { feuille = FeuilleSol.DEMANDE }) { feuille = null }
            FeuilleSol.DEMANDE -> FeuilleDemandeLocation(
                reglages,
                ListeTournage.complete(plan, PlansSol::modele, { MonMateriel.projecteur(it.projecteur) }, PlansSol::puissance),
                listOf(plan), metres, plansParDefaut = false
            ) { feuille = null }
            FeuilleSol.ENVOI -> FeuilleSolBase("Envoyer le plan", { feuille = null }) { fr.cellule.app.sol.ContenuEnvoiPlan(plan) }
            null -> {}
        }
        if (renommer) {
            var nom by remember { mutableStateOf(plan.nom) }
            AlertDialog(
                onDismissRequest = { renommer = false },
                title = { Text("Renommer le plan", style = TitreCarte) },
                text = { Champ(nom, "Nom du plan", Modifier.fillMaxWidth()) { nom = it } },
                confirmButton = {
                    TextButton(onClick = {
                        plan = plan.copy(nom = nom.trim().ifBlank { plan.nom })
                        renommer = false
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { renommer = false }) { Text("Annuler") } }
            )
        }
        if (supprimer) {
            AlertDialog(
                onDismissRequest = { supprimer = false },
                title = { Text("Supprimer ce plan au sol ?", style = TitreCarte) },
                text = { Text("« ${plan.nom} » et tous ses éléments seront effacés.", style = Corps) },
                confirmButton = {
                    TextButton(onClick = {
                        PlansSol.supprimer(plan.identifiant)
                        onFermer()
                    }) { Text("Supprimer", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { supprimer = false }) { Text("Garder") } }
            )
        }
    }
}

/* ── Les petites pièces de l'éditeur ───────────────────────────────────── */

/** Un bouton-icône de la barre du haut. */
@Composable
private fun BoutonIconeSol(icone: ImageVector, description: String, actif: Boolean = true, surClic: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(50)).clickable(enabled = actif) { surClic() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icone,
            contentDescription = description,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (actif) 1f else 0.3f),
            modifier = Modifier.size(22.dp)
        )
    }
}

/** Un bouton rond flottant sur la toile. */
@Composable
private fun BoutonRondSol(icone: ImageVector, description: String, surClic: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(50))
            .clickable { surClic() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icone, contentDescription = description, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
    }
}

/** Un outil : son icône, son nom dessous. */
@Composable
private fun OutilSol(icone: ImageVector, texte: String, modifier: Modifier, actif: Boolean = false, erreur: Boolean = false, surClic: () -> Unit) {
    val encre = when {
        erreur -> MaterialTheme.colorScheme.error
        actif -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (actif) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .clickable { surClic() }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icone, contentDescription = null, tint = encre, modifier = Modifier.size(22.dp))
        Text(texte, style = Detail.copy(fontSize = 10.5.sp, lineHeight = 13.sp), color = encre, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Le panneau du bas : 40 % de l'écran au plus ; on tire la poignée vers le bas pour le fermer, vers le haut (ou on la touche) pour l'agrandir. */
@Composable
private fun PanneauBasSol(hauteurMax: Dp, basculer: () -> Unit, fermer: () -> Unit, contenu: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = hauteurMax)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    var cumul = 0f
                    detectVerticalDragGestures(
                        onDragStart = { cumul = 0f },
                        onDragEnd = { if (cumul > 50f) fermer() else if (cumul < -50f) basculer() }
                    ) { changement, d ->
                        changement.consume()
                        cumul += d
                    }
                }
                .clickable { basculer() }
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) { Poignee() }
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = Gouttiere, end = Gouttiere, bottom = 10.dp),
            content = contenu
        )
    }
}

/** En paysage, le panneau passe à droite : la toile garde toute la hauteur. */
@Composable
private fun PanneauCoteSol(contenu: @Composable ColumnScope.() -> Unit) {
    val largeur = (LocalConfiguration.current.screenWidthDp * 0.42f).dp.coerceAtMost(400.dp)
    Column(
        Modifier
            .width(largeur)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp))
            .verticalScroll(rememberScrollState())
            .padding(Gouttiere),
        content = contenu
    )
}

/** « Ajouter » : on touche un élément puis sa place sur le plan, ou on le maintient et on le glisse jusqu'à sa place. */
@Composable
private fun ColumnScope.GrilleAjouter(
    surType: (PoseSol) -> Unit,
    surGlisse: (PoseSol, Offset) -> Unit,
    surLache: () -> Unit,
    fermer: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Ajouter", style = TitreCarte, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        BoutonPlat("Fermer", surClic = fermer)
    }
    Text(
        "Touche un élément, puis l'endroit où le poser. Ou maintiens-le et fais-le glisser sur le plan.",
        style = Detail,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    FAMILLES_SOL.forEach { (famille, types) ->
        Etiquette(famille, Modifier.padding(top = 10.dp, bottom = 6.dp))
        types.chunked(4).forEach { rangee ->
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            rangee.forEach { t ->
                var coin by remember { mutableStateOf(Offset.Zero) }
                Column(
                    Modifier
                        .weight(1f)
                        .onGloballyPositioned { coin = it.positionInRoot() }
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .pointerInput(t) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { surGlisse(t, coin + it) },
                                onDragEnd = { surLache() },
                                onDragCancel = { surLache() }
                            ) { changement, _ ->
                                changement.consume()
                                surGlisse(t, coin + changement.position)
                            }
                        }
                        .clickable { surType(t) }
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(iconeType(t.type), contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(
                        t.nom,
                        style = Detail.copy(fontSize = 11.sp, lineHeight = 13.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
            repeat(4 - rangee.size) { Spacer(Modifier.weight(1f)) }
        }
        }
    }
}

/** « Affichage » : ce que le plan montre, et les aides au placement. */
@Composable
private fun ColumnScope.PanneauAffichage(plan: PlanSol, surChangement: (PlanSol) -> Unit, surLumiere: () -> Unit, fermer: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Affichage", style = TitreCarte, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        BoutonPlat("Fermer", surClic = fermer)
    }
    LigneInterrupteur("Tous les faisceaux", plan.faisceaux) { surChangement(plan.copy(faisceaux = it)) }
    LigneInterrupteur("Détails sous les projecteurs", plan.details) { surChangement(plan.copy(details = it)) }
    LigneInterrupteur("Légende", plan.legende) { surChangement(plan.copy(legende = it)) }
    LigneInterrupteur("Symboles à l'échelle (taille approx.)", plan.symbolesEchelle) { surChangement(plan.copy(symbolesEchelle = it)) }
    LigneInterrupteur("Grille", plan.grille) { surChangement(plan.copy(grille = it)) }
    LigneInterrupteur("Aimanter à la grille", plan.aimanter) { surChangement(plan.copy(aimanter = it)) }
    LigneInterrupteur("Soleil", plan.soleil) { surChangement(plan.copy(soleil = it)) }
    Etiquette("Calques", Modifier.padding(top = 10.dp, bottom = 4.dp))
    val masques = PlanDeFeu.masques(plan)
    Calque.entries.forEach { calque ->
        LigneInterrupteur(calque.libelle, calque !in masques) { surChangement(PlanDeFeu.montrer(plan, calque, it)) }
    }
    LigneInterrupteur("Verrouiller le décor", plan.decorVerrouille) { surChangement(plan.copy(decorVerrouille = it)) }
    Spacer(Modifier.height(6.dp))
    LigneBoutons {
        BoutonPlat("Lux sur les comédiens", surClic = surLumiere)
        BoutonPlat("Renuméroter dans l'ordre") { surChangement(PlanDeFeu.renumeroter(plan)) }
    }
}

/** Le tableau des projecteurs (la feuille de patch) : toucher une ligne choisit le projecteur sur le plan. */
@Composable
private fun ColumnScope.PanneauTableau(plan: PlanSol, metres: Boolean, choisi: Long?, fermer: () -> Unit, surChoix: (ElementSol) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Projecteurs", style = TitreCarte, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        BoutonPlat("Fermer", surClic = fermer)
    }
    val lignes = PlanDeFeu.tableau(plan) { e -> if (e.projecteur.isBlank()) null else MonMateriel.projecteur(e.projecteur) }
    if (lignes.isEmpty()) {
        Text("Aucun projecteur sur ce plan.", style = Corps, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val colonnes = listOf(0.6f, 3f, 1.4f, 1.6f, 0.8f, 1.2f)
    @Composable
    fun ligne(cases: List<String>, couleur: Color, fond: Color, surClic: (() -> Unit)?) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(fond)
                .then(if (surClic != null) Modifier.clickable { surClic() } else Modifier)
                .padding(horizontal = 6.dp, vertical = 7.dp)
        ) {
            cases.forEachIndexed { i, texte ->
                Text(texte, style = Detail, color = couleur, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(colonnes[i]))
            }
        }
    }
    ligne(listOf("N°", "Modèle", "Puiss.", "Gélatine", "Circ.", "Haut."), MaterialTheme.colorScheme.onSurfaceVariant, Color.Transparent, null)
    lignes.forEach { l ->
        ligne(
            listOf(
                l.numero.toString(), l.modele, l.puissanceW?.let { SymbolesPlan.puissance(it) } ?: "—", l.gelatine.ifBlank { "—" }, l.circuit.ifBlank { "—" },
                l.hauteur?.let { if (metres) nombreCourt(it, 2) + " m" else nombreCourt(Unites.pieds(it), 1) + " ft" } ?: "—"
            ),
            MaterialTheme.colorScheme.onSurface,
            if (l.element.identifiant == choisi) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
        ) { surChoix(l.element) }
    }
}

/* ── Les réglages d'un élément ─────────────────────────────────────────── */

/** Un champ de longueur, affiché en mètres ou en pieds, rendu en mètres. */
@Composable
internal fun ChampLongueur(valeur: Double?, intitule: String, metres: Boolean, cle: Any, modifier: Modifier, surValeur: (Double?) -> Unit) {
    var t by remember(cle, metres) { mutableStateOf(valeur?.let { nombreCourt(if (metres) it else Unites.pieds(it), 2) } ?: "") }
    Champ(t, intitule + if (metres) " (m)" else " (ft)", modifier) {
        t = it
        surValeur(SaisieMateriel.lireNombre(it)?.let { v -> if (metres) v else Unites.metres(v) })
    }
}

@Composable
private fun ChampReel(valeur: Double?, intitule: String, cle: Any, modifier: Modifier, surValeur: (Double?) -> Unit) {
    var t by remember(cle) { mutableStateOf(valeur?.let { nombreCourt(it, 2) } ?: "") }
    Champ(t, intitule, modifier) {
        t = it
        surValeur(it.trim().replace(',', '.').toDoubleOrNull())
    }
}

/**
 * L'inspecteur d'un élément : en-tête, actions, puis ses réglages en
 * onglets — Position, Réglages (selon le type), Lumière (projecteur).
 */
@Composable
private fun ColumnScope.Inspecteur(
    e: ElementSol,
    plan: PlanSol,
    metres: Boolean,
    reglages: Reglages,
    version: Int,
    surChangement: (ElementSol) -> Unit,
    surDupliquer: () -> Unit,
    surPositionSuivante: () -> Unit,
    surCalculer: (Long?) -> Unit,
    surSupprimer: () -> Unit,
    surFini: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(iconeType(e.type), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(e.libelle.ifBlank { e.type.libelle }, style = TitreCarte, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(e.type.libelle, style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        BoutonPlat("OK", accent = true, surClic = surFini)
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth()) {
        OutilSol(IconeDupliquerSol, "Dupliquer", Modifier.weight(1f), surClic = surDupliquer)
        if (e.type.enMouvement) OutilSol(IconeSuivanteSol, "Suivante", Modifier.weight(1f), surClic = surPositionSuivante)
        if (e.type == TypeElement.PROJECTEUR) OutilSol(IconeCalculerSol, "Calculer", Modifier.weight(1f)) { surCalculer(null) }
        OutilSol(IconeSupprimerSol, "Supprimer", Modifier.weight(1f), erreur = true, surClic = surSupprimer)
    }
    val onglets = buildList {
        add("Position")
        if (e.type != TypeElement.COMEDIEN && e.type != TypeElement.REPERE) add("Réglages")
        if (e.type == TypeElement.PROJECTEUR) add("Lumière")
    }
    var onglet by remember(e.identifiant) { mutableStateOf("Position") }
    val actuel = if (onglet in onglets) onglet else "Position"
    Spacer(Modifier.height(4.dp))
    Onglets(onglets, actuel, { it }) { onglet = it }
    Spacer(Modifier.height(Interligne))
    when (actuel) {
        "Position" -> ReglagesPosition(e, metres, version, surChangement)
        "Réglages" -> ReglagesType(e, metres, reglages, surChangement)
        else -> LumiereDuProjecteur(plan, e, reglages) { sujet -> surCalculer(sujet) }
    }
    RangeeCouleurs(e.couleur) { surChangement(e.copy(couleur = it)) }
}

/** Les couleurs d'un élément : « A » rend celle de son type. [valeur] null : la sélection en mélange plusieurs. */
@Composable
private fun ColumnScope.RangeeCouleurs(valeur: String?, surChoix: (String) -> Unit) {
    Spacer(Modifier.height(Interligne))
    Text("Couleur sur le plan", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val auto = valeur != null && valeur.isBlank()
        Box(
            Modifier.size(32.dp).clip(CircleShape)
                .border(if (auto) 2.5.dp else 1.dp, if (auto) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                .clickable { surChoix("") },
            contentAlignment = Alignment.Center
        ) { Text("A", style = Detail, color = MaterialTheme.colorScheme.onSurface) }
        PlanDeFeu.COULEURS.forEach { c ->
            val choisie = valeur != null && valeur.equals(c, ignoreCase = true)
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(Color(PlanDeFeu.couleurRvb(c) ?: 0))
                    .border(if (choisie) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                    .clickable { surChoix(c) }
            )
        }
    }
}

/** La valeur commune à tous, ou null s'ils diffèrent. */
private fun <T> commune(elements: List<ElementSol>, f: (ElementSol) -> T): T? = elements.map(f).distinct().singleOrNull()

/** Les réglages d'une sélection multiple : ce qu'on change s'applique à tous. */
@Composable
private fun ColumnScope.PanneauGroupe(elements: List<ElementSol>, metres: Boolean, fermer: () -> Unit, surChangement: ((ElementSol) -> ElementSol) -> Unit) {
    val cle = elements.map { it.identifiant }.toSet()
    val projos = elements.filter { it.type == TypeElement.PROJECTEUR }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("${elements.size} éléments", style = TitreCarte, color = MaterialTheme.colorScheme.onSurface)
            Text(
                elements.groupingBy { it.type }.eachCount().entries.joinToString(" · ") { (t, n) -> t.libelle + " ×" + n },
                style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2
            )
        }
        BoutonPlat("OK", accent = true, surClic = fermer)
    }
    Spacer(Modifier.height(6.dp))
    Text("Ce que tu changes ici s'applique à tout le groupe.", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    RangeeCouleurs(commune(elements) { it.couleur }) { c -> surChangement { it.copy(couleur = c) } }

    /* Aligner, répartir : les positions se calculent sur le groupe entier, puis s'appliquent. */
    fun placer(f: (List<ElementSol>) -> Map<Long, Pair<Double, Double>>) {
        val pos = f(elements)
        surChangement { e -> pos[e.identifiant]?.let { (x, y) -> e.copy(x = x, y = y) } ?: e }
    }
    Spacer(Modifier.height(Interligne))
    Text("Placer", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
    LigneBoutons {
        BoutonPlat("Aligner ↔", modifier = Modifier.weight(1f)) {
            placer { l -> val y = l.map { it.y }.average(); l.associate { it.identifiant to (it.x to y) } }
        }
        BoutonPlat("Aligner ↕", modifier = Modifier.weight(1f)) {
            placer { l -> val x = l.map { it.x }.average(); l.associate { it.identifiant to (x to it.y) } }
        }
        BoutonPlat("Répartir", modifier = Modifier.weight(1f)) {
            placer { l ->
                /* Le long de leur plus grande étendue, à pas égal entre les deux extrêmes. */
                val enX = (l.maxOf { it.x } - l.minOf { it.x }) >= (l.maxOf { it.y } - l.minOf { it.y })
                val tries = l.sortedBy { if (enX) it.x else it.y }
                val a = tries.first()
                val b = tries.last()
                val n = (tries.size - 1).coerceAtLeast(1)
                tries.mapIndexed { i, e -> e.identifiant to (a.x + (b.x - a.x) * i / n to a.y + (b.y - a.y) * i / n) }.toMap()
            }
        }
    }

    if (projos.isNotEmpty()) {
        Spacer(Modifier.height(Interligne))
        Text(if (projos.size == 1) "Le projecteur" else "Les ${projos.size} projecteurs", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        val gelCommune = commune(projos) { it.gelatine }
        var gel by remember(cle) { mutableStateOf(gelCommune ?: "") }
        Champ(gel, "Gélatine", Modifier.fillMaxWidth(), indication = if (gelCommune == null) "différentes : tape pour toutes les changer" else "1/2 CTO, 216…") {
            gel = it
            surChangement { e -> if (e.type == TypeElement.PROJECTEUR) e.copy(gelatine = it.trim()) else e }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(Interligne)) {
            val circuitCommun = commune(projos) { it.circuit }
            var circuit by remember(cle) { mutableStateOf(circuitCommun ?: "") }
            Champ(circuit, "Circuit", Modifier.weight(1f), indication = if (circuitCommun == null) "différents" else "A, B…") {
                circuit = it
                surChangement { e -> if (e.type == TypeElement.PROJECTEUR) e.copy(circuit = it.trim().uppercase()) else e }
            }
            ChampLongueur(commune(projos) { it.hauteur }, "Hauteur", metres, cle, Modifier.weight(1f)) { h ->
                if (h != null) surChangement { e -> if (e.type == TypeElement.PROJECTEUR) e.copy(hauteur = h) else e }
            }
        }
    }
}

@Composable
private fun ColumnScope.ReglagesPosition(e: ElementSol, metres: Boolean, version: Int, surChangement: (ElementSol) -> Unit) {
    val cle = e.identifiant
    var nom by remember(cle) { mutableStateOf(e.nom) }
    LigneBoutons {
        Champ(nom, if (e.type == TypeElement.CAMERA) "Caméra (lettre)" else "Nom", Modifier.weight(1.4f)) {
            nom = it
            surChangement(e.copy(nom = it))
        }
        if (e.type.enMouvement) {
            ChampReel(e.etape.toDouble(), "Position n°", cle, Modifier.weight(1f)) { v -> v?.let { surChangement(e.copy(etape = it.roundToInt().coerceAtLeast(1))) } }
        }
    }
    Spacer(Modifier.height(6.dp))
    LigneBoutons {
        ChampLongueur(e.x, "x", metres, "$cle-x-$version", Modifier.weight(1f)) { v -> v?.let { surChangement(e.copy(x = it)) } }
        ChampLongueur(e.y, "y", metres, "$cle-y-$version", Modifier.weight(1f)) { v -> v?.let { surChangement(e.copy(y = it)) } }
    }
    if (e.type == TypeElement.CAMERA || e.type == TypeElement.COMEDIEN || e.type == TypeElement.PROJECTEUR) {
        Spacer(Modifier.height(6.dp))
        ChampLongueur(e.hauteur, if (e.type == TypeElement.COMEDIEN) "Hauteur du visage" else "Hauteur", metres, "$cle-h-$version", Modifier.fillMaxWidth()) {
            surChangement(e.copy(hauteur = it))
        }
    }
    Spacer(Modifier.height(6.dp))
    Text("Orientation " + nombreCourt(e.rotation, 0) + "°", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Slider(value = e.rotation.toFloat(), onValueChange = { surChangement(e.copy(rotation = (it / 5).roundToInt() * 5.0)) }, valueRange = 0f..355f)
}

@Composable
private fun ColumnScope.ReglagesType(e: ElementSol, metres: Boolean, reglages: Reglages, surChangement: (ElementSol) -> Unit) {
    val cle = e.identifiant
    when (e.type) {
        TypeElement.CAMERA -> {
            LigneBoutons {
                ChampReel(e.focaleMm, "Focale (mm)", cle, Modifier.weight(1f)) { surChangement(e.copy(focaleMm = it?.takeIf { f -> f > 0 })) }
                ChampReel(e.inclinaison, "Inclinaison (°)", cle, Modifier.weight(1f)) { surChangement(e.copy(inclinaison = it ?: 0.0)) }
            }
            Spacer(Modifier.height(6.dp))
            LigneBoutons {
                ChampReel(e.capteurLargeurMm, "Capteur L (mm)", cle, Modifier.weight(1f)) { surChangement(e.copy(capteurLargeurMm = it?.takeIf { f -> f > 0 })) }
                ChampReel(e.capteurHauteurMm, "H (mm)", cle, Modifier.weight(1f)) { surChangement(e.copy(capteurHauteurMm = it?.takeIf { f -> f > 0 })) }
            }
            Spacer(Modifier.height(6.dp))
            Deroulant("Anamorphose", DESANAMORPHOSES, e.desanamorphose, { if (it == 1.0) "×1" else "×" + nombreCourt(it, 1) }, Modifier.fillMaxWidth()) {
                surChangement(e.copy(desanamorphose = it))
            }
            Spacer(Modifier.height(6.dp))
            var plans by remember(cle) { mutableStateOf(e.plans) }
            Champ(plans, "Plans tournés d'ici", Modifier.fillMaxWidth(), indication = "3, 4, 7") { plans = it; surChangement(e.copy(plans = it)) }
            Sol.champHorizontal(e)?.let {
                Text("Champ " + nombreCourt(it, 0) + "° × " + nombreCourt(Sol.champVertical(e) ?: 0.0, 0) + "°", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
        }
        TypeElement.PROJECTEUR -> {
            LigneBoutons {
                ChampReel(e.numero?.toDouble(), "N° (vide : automatique)", cle, Modifier.weight(1f)) { surChangement(e.copy(numero = it?.toInt()?.takeIf { n -> n > 0 })) }
                ChampReel(e.largeur, "Taille approx. (m)", listOf(cle, e.projecteur, e.symbole), Modifier.weight(1f)) { surChangement(e.copy(largeur = it?.takeIf { l -> l > 0 } ?: 0.5)) }
            }
            Spacer(Modifier.height(6.dp))
            val cles = listOf("") + MonMateriel.tousLesProjecteurs.map { it.identifiant }
            Deroulant("Projecteur", cles, e.projecteur.takeIf { it in cles } ?: "", { c ->
                if (c.isBlank()) "Saisie directe" else MonMateriel.projecteur(c)?.let { MonMateriel.libelle(it) } ?: ""
            }, Modifier.fillMaxWidth()) { id ->
                /* La taille suit la forme du nouveau modèle, sauf si on l'avait saisie à la main. */
                val nouveau = e.copy(projecteur = id)
                val avant = SymbolesPlan.symbole(e, MonMateriel.projecteur(e.projecteur))
                val apres = SymbolesPlan.symbole(nouveau, MonMateriel.projecteur(id))
                surChangement(nouveau.copy(largeur = PlanDeFeu.tailleApres(e, avant, apres)))
            }
            Spacer(Modifier.height(6.dp))
            val choisi = MonMateriel.projecteur(e.projecteur)
            if (choisi != null) {
                var fiche by remember(cle) { mutableStateOf(false) }
                BoutonPlat("Fiche du projecteur", modifier = Modifier.padding(bottom = 6.dp)) { fiche = true }
                if (fiche) FeuilleFicheProjecteur(choisi, reglages) { fiche = false }
                if (choisi.mesure(true) != null && choisi.mesure(false) != null) {
                    ChoixSegmente(listOf(false, true), e.spot, { if (it) "Serré" else "Ouvert" }) { surChangement(e.copy(spot = it)) }
                    Spacer(Modifier.height(6.dp))
                }
            } else {
                LigneBoutons {
                    ChampReel(e.luxReference, "Lux", cle, Modifier.weight(1f)) { surChangement(e.copy(luxReference = it)) }
                    ChampLongueur(e.distanceReference, "à", metres, cle, Modifier.weight(1f)) { surChangement(e.copy(distanceReference = it)) }
                    ChampReel(e.faisceau, "Faisceau (°)", cle, Modifier.weight(1f)) { surChangement(e.copy(faisceau = it?.takeIf { a -> a in 1.0..179.0 })) }
                }
                Spacer(Modifier.height(6.dp))
            }
            /* Le symbole du plan de feu et la source : ceux du modèle, sauf choix contraire. */
            val symboleModele = choisi?.let { SymbolesPlan.symbole(it) }
            val sourceModele = choisi?.let { SymbolesPlan.source(it) }
            LigneBoutons {
                Deroulant(
                    "Symbole", listOf("") + SymboleProjecteur.entries.map { it.name }, e.symbole,
                    { n -> SymboleProjecteur.entries.firstOrNull { it.name == n }?.libelle ?: ("Auto" + (symboleModele?.let { " : " + it.libelle } ?: "")) },
                    Modifier.weight(1.2f)
                ) { n ->
                    val nouveau = e.copy(symbole = n)
                    surChangement(nouveau.copy(largeur = PlanDeFeu.tailleApres(e, SymbolesPlan.symbole(e, choisi), SymbolesPlan.symbole(nouveau, choisi))))
                }
                Deroulant(
                    "Source", listOf("") + SourceLampe.entries.map { it.name }, e.lampe,
                    { n -> SourceLampe.entries.firstOrNull { it.name == n }?.let { "${it.lettre} · ${it.libelle}" } ?: ("Auto" + (sourceModele?.let { " : " + it.lettre } ?: "")) },
                    Modifier.weight(1f)
                ) { surChangement(e.copy(lampe = it)) }
            }
            Spacer(Modifier.height(6.dp))
            LigneBoutons {
                var gel by remember(cle) { mutableStateOf(e.gelatine) }
                Champ(gel, "Gélatine", Modifier.weight(1.2f), indication = "1/2 CTO, 216…") { gel = it; surChangement(e.copy(gelatine = it)) }
                Deroulant("Courantes", listOf("") + SymbolesPlan.GELATINES, "", { if (it.isBlank()) "—" else it }, Modifier.weight(1f)) {
                    if (it.isNotBlank()) {
                        val g = if (e.gelatine.isBlank()) it else e.gelatine + " + " + it
                        gel = g
                        surChangement(e.copy(gelatine = g))
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            ChampReel(e.pertesDiaphs, "Pertes : gélatines, diffusion (diaphs)", cle, Modifier.fillMaxWidth()) { surChangement(e.copy(pertesDiaphs = it ?: 0.0)) }
            Spacer(Modifier.height(6.dp))
            /* Pour la liste et le bilan électrique (menu ⋯). */
            val wattsFiche = choisi?.puissanceW
            LigneBoutons {
                var circuit by remember(cle) { mutableStateOf(e.circuit) }
                Champ(circuit, "Circuit (A, B…)", Modifier.weight(1f)) {
                    circuit = it
                    surChangement(e.copy(circuit = it))
                }
                if (wattsFiche == null) {
                    ChampReel(e.puissanceW, "Puissance (W)", cle, Modifier.weight(1f)) { surChangement(e.copy(puissanceW = it?.takeIf { w -> w > 0 })) }
                } else {
                    Text(
                        nombreCourt(wattsFiche, 0) + " W, d'après sa fiche",
                        style = Detail,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f).align(Alignment.CenterVertically)
                    )
                }
            }
        }
        TypeElement.COMEDIEN, TypeElement.REPERE, TypeElement.ENERGIE -> {}
        else -> {
            LigneBoutons {
                ChampLongueur(e.largeur, "Longueur", metres, cle, Modifier.weight(1f)) { v -> v?.let { surChangement(e.copy(largeur = it.coerceIn(0.05, 100.0))) } }
                ChampLongueur(e.profondeur, if (e.type == TypeElement.MEUBLE) "Profondeur" else "Épaisseur", metres, cle, Modifier.weight(1f)) { v ->
                    v?.let { surChangement(e.copy(profondeur = it.coerceIn(0.01, 100.0))) }
                }
            }
        }
    }
}

/** Ce qu'un projecteur apporte à chaque comédien, et de quoi le déplacer pour l'un d'eux. */
@Composable
private fun ColumnScope.LumiereDuProjecteur(plan: PlanSol, projo: ElementSol, reglages: Reglages, surAjuster: (Long) -> Unit) {
    val sujets = plan.elements.filter { it.type == TypeElement.COMEDIEN }
    val metres = reglages.lumiereMetres
    val enLux = reglages.lumiereLux
    fun eclair(l: Double) = if (enLux) nombreCourt(l, 0) + " lux" else nombreCourt(Unites.fc(l), 1) + " fc"
    fun dist(m: Double) = if (metres) nombreCourt(m, 2) + " m" else nombreCourt(Unites.pieds(m), 1) + " ft"
    if (sujets.isEmpty()) {
        Text("Pose un comédien pour voir ce que ce projecteur lui apporte.", style = Corps, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    sujets.forEach { s ->
        val a = Sol.apports(plan, s) { MonMateriel.projecteur(it) }.firstOrNull { it.projecteur.identifiant == projo.identifiant }
        Ligne(
            s.libelle,
            a?.lux?.let { eclair(it) } ?: "lux inconnus",
            listOfNotNull(
                a?.let { dist(it.distance) },
                a?.position,
                if (a != null && !a.dansFaisceau) "hors du faisceau (" + nombreCourt(a.horsAxe, 0) + "° de l'axe)" else null
            ).joinToString(" · ")
        )
        BoutonPlat("Déplacer pour ${s.libelle}…", modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) { surAjuster(s.identifiant) }
    }
}

/* ── Les feuilles ──────────────────────────────────────────────────────── */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeuilleSolBase(titre: String, onFermer: () -> Unit, contenu: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onFermer,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        dragHandle = { Poignee() }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Gouttiere + 2.dp, vertical = 6.dp)
        ) {
            Text(titre, style = ChiffreGrand, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(Interligne))
            contenu()
            Spacer(Modifier.height(Gouttiere * 2))
        }
    }
}

@Composable
private fun LigneInterrupteur(texte: String, valeur: Boolean, surChangement: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(texte, style = Corps, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Switch(checked = valeur, onCheckedChange = surChangement)
    }
}

@Composable
private fun FeuilleOptionsSol(
    plan: PlanSol,
    cinema: DepotCinema,
    surChangement: (PlanSol) -> Unit,
    onSupprimer: () -> Unit,
    onFermer: () -> Unit
) {
    val contexte = LocalContext.current
    val localisation = remember { Localisation(contexte) }
    val boussole = remember { CapteurCap(contexte) }
    var cap by remember { mutableStateOf<Double?>(null) }
    var avis by remember { mutableStateOf("") }
    var supprimer by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        boussole.demarrer()
        onDispose { boussole.arreter() }
    }
    LaunchedEffect(Unit) {
        while (true) {
            cap = boussole.capMagnetique
            delay(300)
        }
    }
    val chercher: () -> Unit = {
        avis = "Recherche de ta position…"
        localisation.obtenir { p ->
            if (p == null) avis = "Position introuvable : essaie dehors."
            else {
                avis = ""
                surChangement(plan.copy(latitude = p.latitude, longitude = p.longitude))
            }
        }
    }
    val demande = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) chercher() else avis = "Sans la localisation, tape les coordonnées."
    }

    FeuilleSolBase("Réglages du plan", onFermer) {
        var nom by remember { mutableStateOf(plan.nom) }
        Champ(nom, "Nom du plan", Modifier.fillMaxWidth()) { nom = it; surChangement(plan.copy(nom = it)) }
        Spacer(Modifier.height(Interligne))
        val jours = listOf<Long?>(null) + cinema.donnees.jours.map { it.identifiant }
        Deroulant("Rangé dans", jours, plan.jourId.takeIf { it in jours }, { j ->
            if (j == null) "Aucun jour" else cinema.donnees.jours.first { it.identifiant == j }.let { jr ->
                (cinema.donnees.projets.firstOrNull { it.identifiant == jr.projetId }?.nom?.let { "$it › " } ?: "") + jr.intitule
            }
        }, Modifier.fillMaxWidth()) { surChangement(plan.copy(jourId = it)) }

        Separateur()
        Etiquette("Affichage")
        /* Le cartouche du plan imprimé. */
        var lieu by remember { mutableStateOf(plan.lieu) }
        var chef by remember { mutableStateOf(plan.chefOperateur) }
        Champ(lieu, "Lieu (cartouche du PDF)", Modifier.fillMaxWidth()) { lieu = it; surChangement(plan.copy(lieu = it)) }
        Spacer(Modifier.height(6.dp))
        Champ(chef, "Chef opérateur", Modifier.fillMaxWidth()) { chef = it; surChangement(plan.copy(chefOperateur = it)) }
        Spacer(Modifier.height(6.dp))
        LigneInterrupteur("Grille", plan.grille) { surChangement(plan.copy(grille = it)) }
        if (plan.grille) {
            ChoixSegmente(listOf(0.25, 0.5, 1.0, 2.0), plan.pasGrille, { nombreCourt(it, 2) + " m" }) { surChangement(plan.copy(pasGrille = it)) }
            LigneInterrupteur("Aimanter à la grille", plan.aimanter) { surChangement(plan.copy(aimanter = it)) }
        }
        LigneInterrupteur("Légende", plan.legende) { surChangement(plan.copy(legende = it)) }

        Separateur()
        Etiquette("Lieu et nord")
        Spacer(Modifier.height(6.dp))
        LigneBoutons {
            BoutonPlat("Ma position", modifier = Modifier.weight(1f)) {
                if (localisation.autorisee()) chercher()
                else demande.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }
        }
        var coord by remember { mutableStateOf(listOfNotNull(plan.latitude, plan.longitude).joinToString(", ") { nombreCourt(it, 5).replace(',', '.') }) }
        Spacer(Modifier.height(6.dp))
        Champ(coord, "Latitude, longitude", Modifier.fillMaxWidth(), indication = "43.6045, 1.4440") {
            coord = it
            fr.cellule.core.Lieux.lireCoordonnees(it)?.let { (la, lo) -> surChangement(plan.copy(latitude = la, longitude = lo)) }
        }
        Text(
            avis.ifBlank { plan.latitude?.let { LieuPlan(it, plan.longitude ?: 0.0).coordonnees } ?: "Aucun lieu : le soleil et la carte en ont besoin." },
            style = Detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )
        Spacer(Modifier.height(Interligne))
        val declinaison = plan.latitude?.let { declinaisonMagnetique(LieuPlan(it, plan.longitude ?: 0.0)) } ?: 0.0
        val capVrai = cap?.let { Boussole.normaliser(it + declinaison) }
        Text(
            "Nord du plan : " + nombreCourt(plan.nordDeg, 0) + "° depuis le haut. Pour le caler, vise avec le dos du téléphone dans la direction du haut de ton plan, puis touche « Prendre ».",
            style = Detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        LigneBoutons {
            BoutonPlat(
                capVrai?.let { "Prendre (visée " + nombreCourt(it, 0) + "°)" } ?: "Boussole indisponible",
                actif = capVrai != null,
                accent = capVrai != null,
                modifier = Modifier.weight(1f)
            ) { capVrai?.let { surChangement(plan.copy(nordDeg = Boussole.normaliser(360 - it))) } }
        }
        Slider(value = plan.nordDeg.toFloat(), onValueChange = { surChangement(plan.copy(nordDeg = (it / 5).roundToInt() * 5.0)) }, valueRange = 0f..355f)
        if (plan.latitude == null) {
            Text("Sans lieu, la boussole donne le nord magnétique.", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LigneInterrupteur("Fond de carte (extérieur)", plan.carte) { surChangement(plan.copy(carte = it)) }
        if (plan.carte) {
            Text(
                "Carte OpenStreetMap à l'échelle, centrée sur le lieu (au point 0 du plan), tournée selon le nord. Il faut du réseau la première fois ; ensuite les tuiles restent en cache.",
                style = Detail,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Separateur()
        Etiquette("Soleil")
        LigneInterrupteur("Afficher le soleil", plan.soleil) { surChangement(plan.copy(soleil = it)) }
        var date by remember { mutableStateOf(plan.date.ifBlank { LocalDate.now().toString() }) }
        var heure by remember { mutableStateOf(plan.heure.ifBlank { LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")) }) }
        LigneBoutons {
            Champ(date, "Date (AAAA-MM-JJ)", Modifier.weight(1.3f)) { date = it; surChangement(plan.copy(date = it.trim())) }
            Champ(heure, "Heure (HH:MM)", Modifier.weight(1f)) { heure = it; surChangement(plan.copy(heure = it.trim())) }
        }
        soleilDuPlan(plan)?.let { s ->
            Ligne(
                "Soleil",
                if (s.hauteur < -0.8) "sous l'horizon" else "hauteur " + nombreCourt(s.hauteur, 0) + "°",
                "azimut " + nombreCourt(s.azimut, 0) + "° (" + Boussole.cardinal(s.azimut) + ") — calculé"
            )
        }
        ImageSol.infos(plan).filter { it.first.startsWith("Heure") }.forEach { (i, v) -> Ligne(i, "", v) }

        Separateur()
        var notes by remember { mutableStateOf(plan.notes) }
        Champ(notes, "Notes", Modifier.fillMaxWidth(), surUneLigne = false) { notes = it; surChangement(plan.copy(notes = it)) }
        Spacer(Modifier.height(Interligne))
        BoutonPlat(if (supprimer) "Confirmer : supprimer ce plan au sol" else "Supprimer ce plan au sol", erreur = supprimer, modifier = Modifier.fillMaxWidth()) {
            if (supprimer) onSupprimer() else supprimer = true
        }
    }
}

/** La lumière au sujet : ce que chaque projecteur apporte au comédien choisi, et le total. */
@Composable
private fun ColumnScope.ContenuLumiereSol(plan: PlanSol, reglages: Reglages, fermer: () -> Unit, surAjuster: (Long, Long) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Lumière au sujet", style = TitreCarte, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        BoutonPlat("Fermer", surClic = fermer)
    }
    Spacer(Modifier.height(6.dp))
    val sujets = plan.elements.filter { it.type == TypeElement.COMEDIEN }
    var sujetId by remember { mutableStateOf(sujets.firstOrNull()?.identifiant) }
    val metres = reglages.lumiereMetres
    val enLux = reglages.lumiereLux
    fun eclair(l: Double) = if (enLux) nombreCourt(l, 0) + " lux" else nombreCourt(Unites.fc(l), 1) + " fc"
    fun dist(m: Double) = if (metres) nombreCourt(m, 2) + " m" else nombreCourt(Unites.pieds(m), 1) + " ft"
    if (sujets.isEmpty()) {
        Text("Pose d'abord un comédien sur le plan.", style = Corps, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    Deroulant("Sujet", sujets.map { it.identifiant }, sujetId ?: sujets.first().identifiant, { id ->
        sujets.first { it.identifiant == id }.libelle
    }, Modifier.fillMaxWidth()) { sujetId = it }
    val sujet = sujets.firstOrNull { it.identifiant == sujetId } ?: sujets.first()
    val apports = Sol.apports(plan, sujet) { MonMateriel.projecteur(it) }
    if (apports.isEmpty()) {
        Text("Aucun projecteur sur le plan.", style = Corps, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        return
    }
    val reglage = reglageTournage(reglages, FiltresJson.lire(reglages.cineFiltres))
    Spacer(Modifier.height(6.dp))
    apports.forEach { a ->
        val nom = a.projecteur.nom.ifBlank { MonMateriel.projecteur(a.projecteur.projecteur)?.nomComplet ?: "Projecteur" }
        Ligne(
            nom,
            a.lux?.let { eclair(it) } ?: "lux inconnus",
            listOfNotNull(
                dist(a.distance),
                a.position,
                if (!a.dansFaisceau) "hors du faisceau (" + nombreCourt(a.horsAxe, 0) + "° de l'axe)" else null,
                a.lux?.takeIf { it > 0 }?.let { "seul : " + Tournage.tStopLePlusProche(Tournage.ouvertureExacte(Eclairage.ev100(it), reglage)).libelle }
            ).joinToString(" · ")
        )
    }
    val total = apports.mapNotNull { it.lux }.sum()
    if (total > 0) {
        Separateur()
        val t = Tournage.ouvertureExacte(Eclairage.ev100(total), reglage)
        Ligne("Total au visage", eclair(total), "les sources du faisceau s'additionnent", accent = true)
        Ligne("Ouverture", Tournage.tStopLePlusProche(t).libelle, "exacte T" + nombreCourt(t, 2) + " · EI ${reglage.ei}, " + Tournage.libelleTempsPose(reglage.tempsPose), accent = true)
        val face = apports.filter { it.position == "face" }.mapNotNull { it.lux }.sortedDescending()
        if (face.size >= 2 && face[1] > 0) {
            Ligne("Face / débouchage", nombreCourt(face[0] / face[1], 1) + " : 1", "les deux plus fortes sources de face")
        }
    }
    Separateur()
    Etiquette("Ajuster un projecteur sur ce sujet")
    Spacer(Modifier.height(6.dp))
    apports.forEach { a ->
        val nom = a.projecteur.nom.ifBlank { MonMateriel.projecteur(a.projecteur.projecteur)?.nomComplet ?: "Projecteur" }
        BoutonPlat("$nom ›", modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) { surAjuster(a.projecteur.identifiant, sujet.identifiant) }
    }
    Text(
        "Éclairement dans l'axe de chaque source (cellule incidente tournée vers elle), en supposant le faisceau uniforme. Les distances tiennent compte des hauteurs. Pour les sources douces et proches, vérifie à la cellule.",
        style = Detail,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp)
    )
}

/** Un message au centre d'une vue vide. */
@Composable
private fun VueVide(texte: String, modifier: Modifier) {
    Box(modifier.fillMaxWidth().padding(Gouttiere * 2), contentAlignment = Alignment.Center) {
        Text(texte, style = Corps, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/**
 * Ce que voit la caméra, en plein espace : le plan en perspective, et sous
 * l'image les réglages qui la changent — hauteur, inclinaison, orientation,
 * focale.
 */
@Composable
private fun PanneauVueCamera(plan: PlanSol, reglages: Reglages, modifier: Modifier, surChangement: (ElementSol) -> Unit) {
    val cameras = plan.elements.filter { it.type == TypeElement.CAMERA }
    var cameraId by remember { mutableStateOf(cameras.firstOrNull()?.identifiant) }
    val densite = LocalDensity.current
    val taillePolice = with(densite) { 15.sp.toPx() }
    val hauteurReglages = LocalConfiguration.current.screenHeightDp.dp * 0.42f
    if (cameras.isEmpty()) {
        VueVide("Pose d'abord une caméra sur le plan : onglet Dessus, puis Ajouter.", modifier)
        return
    }
    val camera = cameras.firstOrNull { it.identifiant == cameraId } ?: cameras.first()
    val rapport = run {
        val l = camera.capteurLargeurMm
        val h = camera.capteurHauteurMm
        if (l != null && h != null && h > 0) (l * camera.desanamorphose / h).toFloat().coerceIn(0.5f, 3f) else 1.78f
    }
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(10.dp), contentAlignment = Alignment.Center) {
            Canvas(
                Modifier
                    .aspectRatio(rapport)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
            ) {
                drawIntoCanvas { toile ->
                    DessinVueCamera.dessiner(
                        toile.nativeCanvas, plan, camera, size.width.toInt(), size.height.toInt(),
                        OptionsDessin(texte = taillePolice, metres = reglages.lumiereMetres, projecteurs = { MonMateriel.projecteur(it) })
                    )
                }
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = hauteurReglages)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Gouttiere, vertical = 10.dp)
        ) {
            val sujets = plan.elements.filter { it.type == TypeElement.COMEDIEN }
            val focales = (MaterielCine.FOCALES_COURANTES.filter { it in 10.0..200.0 } + listOfNotNull(camera.focaleMm)).distinct().sorted()
            LigneBoutons {
                if (cameras.size > 1) {
                    Deroulant("Caméra", cameras.map { it.identifiant }, camera.identifiant, { id ->
                        cameras.first { it.identifiant == id }.let { it.libelle + (it.plans.takeIf { p -> p.isNotBlank() }?.let { p -> " · plans $p" } ?: "") }
                    }, Modifier.weight(1f)) { cameraId = it }
                }
                Deroulant("Focale", focales, camera.focaleMm ?: focales.first(), { nombreCourt(it, 0) + " mm" }, Modifier.weight(1f)) {
                    surChangement(camera.copy(focaleMm = it))
                }
            }
            val hc = camera.hauteur ?: Sol.HAUTEUR_CAMERA
            Text("Hauteur de l'objectif : " + nombreCourt(hc, 2) + " m", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            Slider(value = hc.toFloat(), onValueChange = { surChangement(camera.copy(hauteur = (it * 20).roundToInt() / 20.0)) }, valueRange = 0.1f..5f)
            Text("Inclinaison : " + nombreCourt(camera.inclinaison, 0) + "°" + if (camera.inclinaison < 0) " (plongée)" else if (camera.inclinaison > 0) " (contre-plongée)" else "", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Slider(value = camera.inclinaison.toFloat(), onValueChange = { surChangement(camera.copy(inclinaison = it.roundToInt().toDouble())) }, valueRange = -60f..60f)
            Text("Orientation : " + nombreCourt(camera.rotation, 0) + "°", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Slider(value = camera.rotation.toFloat(), onValueChange = { surChangement(camera.copy(rotation = it.roundToInt().toDouble())) }, valueRange = 0f..359f)
            if (sujets.isNotEmpty()) {
                Deroulant("Viser", listOf<Long?>(null) + sujets.map { it.identifiant }, null, { id ->
                    if (id == null) "Choisir un comédien" else sujets.first { it.identifiant == id }.libelle
                }, Modifier.fillMaxWidth()) { id ->
                    val s = sujets.firstOrNull { it.identifiant == id } ?: return@Deroulant
                    val hs = s.hauteur ?: Sol.HAUTEUR_VISAGE
                    surChangement(
                        camera.copy(
                            rotation = Sol.rotationVers(camera.x, camera.y, s.x, s.y),
                            inclinaison = Math.round(Sol.inclinaisonVers(camera, hc, s, hs)).toDouble()
                        )
                    )
                }
            }
            Text(
                "Une maquette en perspective, calculée depuis le plan. Les hauteurs non saisies prennent des valeurs de décor courantes (murs 2,5 m, meubles 0,75 m) ; les comédiens se teintent de la lumière qui les touche.",
                style = Detail,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

/** La coupe le long de l'axe caméra → sujet, en plein espace. */
@Composable
private fun PanneauVueCote(plan: PlanSol, reglages: Reglages, modifier: Modifier) {
    val cameras = plan.elements.filter { it.type == TypeElement.CAMERA }
    val sujets = plan.elements.filter { it.type == TypeElement.COMEDIEN }
    var cameraId by remember { mutableStateOf(cameras.firstOrNull()?.identifiant) }
    var sujetId by remember { mutableStateOf(sujets.firstOrNull()?.identifiant) }
    val densite = LocalDensity.current
    val taillePolice = with(densite) { 15.sp.toPx() }
    if (cameras.isEmpty()) {
        VueVide("Pose d'abord une caméra sur le plan : onglet Dessus, puis Ajouter.", modifier)
        return
    }
    val camera = cameras.firstOrNull { it.identifiant == cameraId } ?: cameras.first()
    val sujet = sujets.firstOrNull { it.identifiant == sujetId }
    Column(modifier.fillMaxWidth()) {
        Canvas(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(10.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
        ) {
            drawIntoCanvas { toile ->
                DessinCote.dessiner(
                    toile.nativeCanvas, plan, camera, sujet, size.width.toInt(), size.height.toInt(),
                    OptionsDessin(texte = taillePolice, metres = reglages.lumiereMetres, projecteurs = { MonMateriel.projecteur(it) })
                )
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .padding(horizontal = Gouttiere, vertical = 10.dp)
        ) {
            LigneBoutons {
                Deroulant("Caméra", cameras.map { it.identifiant }, camera.identifiant, { id ->
                    cameras.first { it.identifiant == id }.libelle
                }, Modifier.weight(1f)) { cameraId = it }
                if (sujets.isNotEmpty()) {
                    Deroulant("Vers", sujets.map { it.identifiant }, sujetId ?: sujets.first().identifiant, { id ->
                        sujets.first { it.identifiant == id }.libelle
                    }, Modifier.weight(1f)) { sujetId = it }
                }
            }
            if (sujet != null) {
                val hc = camera.hauteur ?: Sol.HAUTEUR_CAMERA
                val hs = sujet.hauteur ?: Sol.HAUTEUR_VISAGE
                Ligne("Pour viser le visage", nombreCourt(Sol.inclinaisonVers(camera, hc, sujet, hs), 1) + "°", "inclinaison de la caméra")
            }
            Text(
                "Coupe le long de l'axe caméra → sujet : les éléments sont ramenés sur cet axe. Le champ vertical suit la focale, le capteur et l'inclinaison.",
                style = Detail,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Ce qu'il faut louer pour ce plan, et ce que porte chaque circuit. */
@Composable
private fun FeuilleListeSol(plan: PlanSol, reglages: Reglages, surChangement: (PlanSol) -> Unit, onFermer: () -> Unit) {
    val region = Region.entries.firstOrNull { it.name == reglages.lumiereRegion } ?: Region.EUROPE
    FeuilleSolBase("Liste et électricité", onFermer) {
        Etiquette("À louer pour ce plan")
        val lignes = ListeTournage.complete(plan, PlansSol::modele, { MonMateriel.projecteur(it.projecteur) }, PlansSol::puissance)
        if (lignes.isEmpty()) {
            Text("Rien à louer pour l'instant : pose des projecteurs, des cadres, un rail…", style = Corps, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        lignes.groupBy { it.categorie }.forEach { (categorie, l) ->
            Text(categorie, style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            l.forEach { Ligne(it.nom, it.combien, if (it.auto) "ajouté d'office" else null) }
        }
        if (lignes.any { it.auto }) {
            Text(
                "« Ajouté d'office » : pieds, sacs, ballasts, prolongs et consommables que demande ce que tu as posé. Ajuste-les au besoin dans la liste de location.",
                style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)
            )
        }
        if (lignes.isNotEmpty()) {
            Spacer(Modifier.height(Interligne))
            BoutonsLocation(reglages, plan.jourId ?: -plan.identifiant, lignes, listOf(plan), reglages.lumiereMetres)
        }

        Separateur()
        Etiquette("Les prolongs")
        Spacer(Modifier.height(4.dp))
        val cablage = ListeTournage.cablage(plan, PlansSol::modele, PlansSol::puissance)
        if (!cablage.mesure) {
            Text(
                "Pose un point « Énergie » sur le plan (groupe, armoire ou prise : Ajouter › Repères et énergie) : l'appli mesure alors la longueur de câble de chaque projecteur.",
                style = Corps, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            cablage.tirages.forEach { t -> Ligne(t.projecteur, "${t.calibreA} A · " + nombreCourt(t.longueurM, 0) + " m") }
            Text(
                "Distance au point d'énergie le plus proche × 1,3 pour les détours, plus la hauteur du projecteur et 3 m de marge.",
                style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)
            )
        }
        val phases = ListeTournage.phases(plan.elements, PlansSol::modele, PlansSol::puissance)
        if (phases.charges.sum() > 0) {
            Separateur()
            Etiquette("Sur les trois phases")
            Spacer(Modifier.height(4.dp))
            phases.charges.forEachIndexed { i, w ->
                Ligne("Phase L${i + 1}", nombreCourt(w, 0) + " W", phases.repartition[i].joinToString(", ").ifBlank { null })
            }
            Text(
                "Une répartition équilibrée, du plus gros projecteur au plus petit : à reprendre au branchement.",
                style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)
            )
        }

        Separateur()
        Etiquette("Électricité")
        Spacer(Modifier.height(6.dp))
        val circuit = PlansSol.circuitDe(plan, region)
        Deroulant("Chaque circuit", CIRCUITS.filter { it.region == region }, circuit, { it.nom }, Modifier.fillMaxWidth()) {
            surChangement(plan.copy(circuitNom = it.nom))
        }
        Spacer(Modifier.height(6.dp))
        val charges = ListeLocation.charges(plan, PlansSol::puissance, PlansSol::modele)
        if (charges.isEmpty()) {
            Text("Pas de projecteur sur le plan.", style = Corps, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        charges.forEach { c ->
            val reparti = c.circuit != ListeLocation.SANS_CIRCUIT
            val part = ListeLocation.partDeLaMarge(c.puissanceW, circuit)
            Ligne(
                if (reparti) "Circuit ${c.circuit}" else "Sans circuit",
                nombreCourt(c.puissanceW, 0) + " W · " + nombreCourt(ListeLocation.courant(c.puissanceW, circuit), 1) + " A",
                listOfNotNull(
                    c.sources.joinToString(", "),
                    if (reparti) nombreCourt(part * 100, 0) + " % de la charge admise" else null,
                    if (c.sansPuissance > 0) "${c.sansPuissance} sans puissance connue" else null
                ).joinToString(" · "),
                accent = reparti && part <= 1.0
            )
            if (reparti && part > 1.0) {
                Text("Trop chargé : passe une source sur un autre circuit.", style = Detail, color = MaterialTheme.colorScheme.error)
            }
        }
        val total = charges.sumOf { it.puissanceW }
        if (total > 0) {
            Separateur()
            Ligne(
                "Total", nombreCourt(total, 0) + " W",
                "groupe électrogène d'au moins " + nombreCourt(ListeLocation.groupeKva(total), 1) + " kVA (facteur 0,8, chargé à 80 %)",
                accent = true
            )
        }
        Text(
            "Donne une lettre de circuit à chaque projecteur : touche-le, puis Réglages. La charge admise est 80 % du calibre ; les puissances viennent des fiches, ou de ta saisie.",
            style = Detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
private fun FeuilleExportSol(plan: PlanSol, cinema: DepotCinema, metres: Boolean, versDemande: () -> Unit, onFermer: () -> Unit) {
    val contexte = LocalContext.current
    val portee = rememberCoroutineScope()
    var message by remember { mutableStateOf("") }
    var enCours by remember { mutableStateOf(false) }
    val jour = cinema.donnees.jours.firstOrNull { it.identifiant == plan.jourId }
    val projet = jour?.let { j -> cinema.donnees.projets.firstOrNull { it.identifiant == j.projetId } }
    val enTete = listOfNotNull(projet?.nom?.takeIf { it.isNotBlank() }, jour?.intitule).joinToString(" › ")
    FeuilleSolBase("Exporter", onFermer) {
        /* La liste seule pour le loueur : c'est la demande de location, sans le plan. */
        BoutonPlat("Liste pour le loueur (demande en PDF)", accent = true, modifier = Modifier.fillMaxWidth()) { versDemande() }
        Text(
            "La liste du matériel (avec les accessoires d'office et les prolongs), rangée par service, prête à envoyer au loueur. Coche « Joindre les plans au sol » si tu veux aussi le plan.",
            style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)
        )
        Separateur()
        Text(
            "L'image se partage d'un geste (message, mail) ; le PDF ajoute ce qu'on lit sur le plan : caméras, projecteurs, soleil, heures dorées. Les dossiers PDF d'un jour contiennent aussi ses plans au sol.",
            style = Detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(Interligne))
        LigneBoutons {
            BoutonPlat("Image", accent = true, actif = !enCours, modifier = Modifier.weight(1f)) {
                if (!enCours) {
                    enCours = true
                    message = "Fabrication de l'image…"
                    portee.launch {
                        val f = withContext(Dispatchers.IO) { runCatching { ImageSol.fichierImage(contexte, plan, metres, enTete) }.getOrNull() }
                        enCours = false
                        message = if (f == null) "L'image n'a pas pu être fabriquée." else ""
                        f?.let { runCatching { ImageSol.partager(contexte, it) }.onFailure { message = "Aucune appli n'a pu la recevoir." } }
                    }
                }
            }
            BoutonPlat("PDF", accent = true, actif = !enCours, modifier = Modifier.weight(1f)) {
                if (!enCours) {
                    enCours = true
                    message = "Fabrication du PDF…"
                    portee.launch {
                        val f = withContext(Dispatchers.IO) { runCatching { ExportPdf.planSol(contexte, plan, enTete, metres) }.getOrNull() }
                        enCours = false
                        message = if (f == null) "Le PDF n'a pas pu être fabriqué." else ""
                        f?.let { runCatching { ExportPdf.partager(contexte, it) }.onFailure { message = "Aucune appli n'a pu le recevoir." } }
                    }
                }
            }
        }
        if (message.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            BandeauEtat(message, alerte = !enCours)
        }
    }
}

/** La liste des plans au sol d'un jour (ou de tous), avec création. */
@Composable
fun ListePlansSol(reglages: Reglages, cinema: DepotCinema, jourId: Long?, tous: Boolean) {
    var ouvert by remember { mutableStateOf<Long?>(null) }
    var recevoir by remember { mutableStateOf(false) }
    val liste = if (tous) PlansSol.plans else PlansSol.plans.filter { it.jourId == jourId }
    Carte(
        titre = "Plans au sol",
        sousTitre = "Le décor vu de dessus, à l'échelle : caméras et leur champ, comédiens et leurs déplacements, projecteurs et leur faisceau, soleil."
    ) {
        if (liste.isEmpty()) Text("Aucun plan au sol pour l'instant.", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        liste.forEach { p ->
            val jour = cinema.donnees.jours.firstOrNull { it.identifiant == p.jourId }
            Column(Modifier.fillMaxWidth().clickable { ouvert = p.identifiant }.padding(vertical = 6.dp)) {
                Text(p.nom, style = Corps, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    listOfNotNull(
                        if (tous) (jour?.intitule ?: "non rangé") else null,
                        p.elements.size.toString() + " élément" + if (p.elements.size > 1) "s" else ""
                    ).joinToString(" · "),
                    style = Detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        BoutonPlat("Nouveau plan au sol", accent = true, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
            val n = PlansSol.nouveau("Plan au sol " + (PlansSol.plans.size + 1), jourId)
            ouvert = n.identifiant
        }
        BoutonPlat("Recevoir un plan (QR, texte, fichier)", modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) { recevoir = true }
    }
    if (recevoir) {
        FeuilleSolBase("Recevoir un plan", { recevoir = false }) {
            fr.cellule.app.sol.ContenuReceptionPlan(jourId) { p ->
                recevoir = false
                ouvert = p.identifiant
            }
        }
    }
    ouvert?.let { id -> EditeurPlanSol(id, reglages, cinema) { ouvert = null } }
}
