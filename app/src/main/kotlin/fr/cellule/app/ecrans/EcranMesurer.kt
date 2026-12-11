@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package fr.cellule.app.ecrans

import fr.cellule.app.BlancSurImage
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import fr.cellule.app.CadreJson
import fr.cellule.app.ChiffreEnorme
import fr.cellule.app.ChiffreGrand
import fr.cellule.app.Corps
import fr.cellule.app.DepotCinema
import fr.cellule.app.Detail
import fr.cellule.app.EtatApplication
import fr.cellule.app.Gouttiere
import fr.cellule.app.Interligne
import fr.cellule.app.FiltresJson
import fr.cellule.app.Reglages
import fr.cellule.app.mesure.CapteurAmbiance
import fr.cellule.app.mesure.CapteurCap
import fr.cellule.app.mesure.Localisation
import fr.cellule.app.mesure.MoteurCamera
import fr.cellule.app.mesure.declinaisonMagnetique
import fr.cellule.app.mesure.enLieu
import fr.cellule.app.mesure.soleilEn
import fr.cellule.core.Boussole
import fr.cellule.core.CarnetCinema
import fr.cellule.core.ExpositionPlan
import fr.cellule.core.MATIERES
import fr.cellule.core.Numerotation
import fr.cellule.core.PELLICULES
import fr.cellule.core.Photometrie
import fr.cellule.core.Posemetre
import fr.cellule.core.SENSIBILITES
import fr.cellule.core.SeuilsZebras
import fr.cellule.core.Situations
import fr.cellule.core.T_STOPS
import fr.cellule.core.Tournage
import fr.cellule.core.ZONES
import fr.cellule.core.Zones
import fr.cellule.core.conseilLatitude
import fr.cellule.core.coupleConseille
import fr.cellule.core.libelleDiaphs
import fr.cellule.core.libelleOuverture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import fr.cellule.core.Cadreur
import fr.cellule.core.nombreCourt
import fr.cellule.core.VerdictScintillement
import fr.cellule.core.Scintillement
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.min

enum class ModeMesure(val libelle: String) {
    SPOT("Spot"), MOYENNE("Moyenne"), INCIDENT("Incident")
}

private data class Memoire(val etiquette: String, val ev: Double)

/** Ce qu'on affiche, et d'où ça vient — la provenance compte autant que le chiffre. */
private data class Lecture(
    val ev: Double?,
    val provenance: String,
    val etat: String = "",
    val alerte: Boolean = false
)

/**
 * Le posemètre : un viseur plein écran, un panneau d'information qui flotte
 * par-dessus et se replie. Comme dans un appareil photo, le cadre prime — les
 * détails ne s'affichent qu'à la demande.
 */
@Composable
fun EcranMesurer(
    reglages: Reglages,
    etat: EtatApplication,
    cinema: DepotCinema,
    /** Vrai dans l'onglet Cinéma : cellule de tournage, cadre et capture de plan. */
    modeCinema: Boolean = false,
    /** Ce que l'onglet Cinéma pose en haut (son sélecteur de vue). */
    enTete: (@Composable () -> Unit)? = null,
    /** Le même sélecteur, en colonne, pour le paysage : il reste visible panneau replié. */
    enTeteVertical: (@Composable () -> Unit)? = null
) {

    val contexte = LocalContext.current
    val proprietaire = LocalLifecycleOwner.current

    var mode by remember { mutableStateOf(ModeMesure.SPOT) }
    /* Photo ou tournage : la mesure est la même, c'est ce qu'on en tire qui change.
       Le tournage vit dans son propre onglet, Cinéma. */
    val tournage = modeCinema
    var autorisee by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(contexte, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val demandeur = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { accorde -> autorisee = accorde }

    val moteur = remember { MoteurCamera(contexte) }
    val capteur = remember { CapteurAmbiance(contexte) }
    val cap = remember { CapteurCap(contexte) }
    val localisation = remember { Localisation(contexte) }
    val portee = rememberCoroutineScope()
    val vue = remember {
        PreviewView(contexte).apply {
            scaleType = PreviewView.ScaleType.FIT_CENTER
            /* SurfaceView (le mode par défaut) compose sur une couche matérielle à
               part : selon les appareils, elle peut passer devant les contrôles
               placés au-dessus dans l'arbre Compose dès que la hiérarchie change de
               forme. TextureView se dessine normalement, dans l'ordre habituel. */
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    SideEffect { moteur.plageVideo = reglages.plageVideo }
    val avecCamera = mode != ModeMesure.INCIDENT

    /* Tourner l'écran relance la caméra : l'analyse et la photo reprennent
       alors le sens de l'affichage, et le spot reste sous le doigt. */
    val orientationEcran = androidx.compose.ui.platform.LocalConfiguration.current.orientation
    val rotationEcran = androidx.compose.ui.platform.LocalView.current.display?.rotation ?: 0
    DisposableEffect(autorisee, avecCamera, orientationEcran) {
        if (autorisee && avecCamera) {
            moteur.demarrer(proprietaire, vue)
            /* Le cap et la tenue du téléphone ne servent qu'à la capture de plan. */
            cap.demarrer()
        }
        onDispose {
            moteur.arreter()
            cap.arreter()
        }
    }
    DisposableEffect(mode) {
        if (mode == ModeMesure.INCIDENT) capteur.demarrer()
        onDispose { capteur.arreter() }
    }
    /* Les outils d'image n'existent qu'en tournage, caméra allumée : en
       sortir les éteint. */
    LaunchedEffect(tournage, avecCamera) {
        if (!tournage || !avecCamera) moteur.eteindreOutils()
        moteur.seuilsZebras = SeuilsZebras(reglages.zebraHaut, reglages.zebraMoyen)
    }

    val exposition = moteur.exposition
    val spot = moteur.spot
    val incidente = capteur.lecture
    val pellicule = PELLICULES.firstOrNull { it.nom == reglages.pellicule } ?: PELLICULES[1]

    /* ── La lecture, et pourquoi elle vaut ce qu'elle vaut ─────────────── */
    val lecture: Lecture = when {
        moteur.erreur != null && avecCamera -> Lecture(null, "—", moteur.erreur!!, true)

        mode == ModeMesure.INCIDENT -> when {
            !capteur.disponible ->
                Lecture(null, "incident", "Cet appareil n'a pas de capteur de luminosité ambiante.", true)
            incidente == null ->
                Lecture(null, "incident", "En attente du capteur…")
            incidente.sature -> Lecture(
                incidente.ev100, "incident",
                "Capteur saturé : il bute à ${fmtLux(incidente.luxMax.toDouble())}. Passe en réfléchi.", true
            )
            incidente.tropFaible -> Lecture(
                incidente.ev100, "incident",
                "Trop sombre pour ce capteur : la quantification dépasse la mesure.", true
            )
            else -> Lecture(incidente.ev100, "incident")
        }

        exposition == null ->
            Lecture(null, mode.libelle.lowercase(), if (autorisee) "En attente de la caméra…" else "")

        mode == ModeMesure.MOYENNE -> Lecture(
            Posemetre.ev100Moyen(exposition, reglages.etalonnage), "moyenne du cadre",
            if (!moteur.aeStable && !moteur.gele) "L'exposition se cale…" else ""
        )

        else -> {
            val brut =
                if (spot != null) Posemetre.ev100Spot(exposition, spot, reglages.etalonnage)
                else Double.NaN
            when {
                brut.isNaN() -> Lecture(
                    Posemetre.ev100Moyen(exposition, reglages.etalonnage),
                    "moyenne — spot indisponible",
                    "Le disque ne rend rien d'exploitable : c'est la moyenne du cadre qui s'affiche.", true
                )
                spot != null && !spot.fiable -> Lecture(
                    brut, "spot",
                    "Disque cramé ou bouché — élargis-le ou vise ailleurs.", true
                )
                !moteur.aeStable && !moteur.gele -> Lecture(brut, "spot", "L'exposition se cale…")
                else -> Lecture(brut, "spot")
            }
        }
    }

    val ev100 = lecture.ev
    var evRetenu by remember { mutableStateOf<Double?>(null) }
    var memoires by remember { mutableStateOf(listOf<Memoire>()) }
    var etalonnageOuvert by remember { mutableStateOf(false) }
    var diagnosticVisible by remember { mutableStateOf(false) }
    var detailsOuverts by remember { mutableStateOf(false) }

    val ancre = evRetenu ?: ev100
    val evExposition = evRetenu ?: ev100
    val vitesseVoulue =
        if (reglages.vitesseReference > 0) reglages.vitesseReference else 1.0 / reglages.iso
    val couple = evExposition?.let {
        coupleConseille(it + Photometrie.decalageIso(reglages.iso), vitesseVoulue)
    }

    val filtresCine = remember(reglages.cineFiltres) { FiltresJson.lire(reglages.cineFiltres) }
    val reglageCine = reglageTournage(reglages, filtresCine)
    val resultatCine = if (tournage) evExposition?.let {
        Tournage.calculer(it, reglageCine, T_STOPS.getOrNull(reglages.cineTVoulu))
    } else null

    /* ── La capture de plan ────────────────────────────────────────────── */
    val cadreTravail = remember(reglages.cineCadre) { CadreJson.lireTexte(reglages.cineCadre) }
    var planOuvert by remember { mutableStateOf<Long?>(null) }
    var captureEnCours by remember { mutableStateOf(false) }
    var avisCapture by remember { mutableStateOf("") }
    var cadreOuvert by remember { mutableStateOf(false) }

    /* ── Recadré à la focale ───────────────────────────────────────────
       Le zoom de la caméra du téléphone resserre l'image jusqu'à ce que le
       cadre de la caméra simulée la remplisse ; au-delà de son zoom maximal,
       l'aperçu s'agrandit encore à l'écran (moins net). Le noir masque le
       reste : on ne voit que l'image de la focale. */
    val recadre = tournage && reglages.cineRecadre && cadreTravail.complet && avecCamera
    val fractionsCadre = if (recadre) moteur.champPhoto(cap.tenue.couche)?.let { Cadreur.fractions(it, cadreTravail) } else null
    val agrandissement = fractionsCadre?.let { (l, h) ->
        val m = maxOf(l, h)
        if (m <= 0.0 || m > 1.0) 1f else (1.0 / m).toFloat().coerceIn(1f, 4f)
    } ?: 1f
    LaunchedEffect(recadre, cadreTravail, moteur.cameraActive, cap.tenue.couche) {
        if (!recadre) {
            if (moteur.zoomDemande != 1f) moteur.reglerZoom(1f.coerceIn(moteur.zoomMinimal, moteur.zoomMaximal))
            return@LaunchedEffect
        }
        /* Le champ et le zoom appliqué viennent de la même image : leur
           rapport donne directement le bon zoom, sans s'empiler d'une
           retouche à l'autre. On revérifie quand même : le premier zoom
           peut tomber pendant un changement de module. */
        repeat(4) {
            delay(450)
            val champ = moteur.champPhoto(cap.tenue.couche) ?: return@repeat
            val (l, h) = Cadreur.fractions(champ, cadreTravail) ?: return@repeat
            val m = maxOf(l, h)
            if (m <= 0.0) return@repeat
            val vise = (moteur.zoomApplique / m).toFloat().coerceIn(moteur.zoomMinimal, moteur.zoomMaximal)
            if (kotlin.math.abs(vise - moteur.zoomApplique.toFloat()) > 0.01f) moteur.reglerZoom(vise)
        }
    }


    /** Le modèle du prochain plan : rangé dans le jour courant, numéroté à la suite. */
    fun nouveauPlan(): fr.cellule.core.Plan {
        val numerotation = runCatching { Numerotation.valueOf(reglages.cineNumerotation) }
            .getOrDefault(Numerotation.SEQUENCE)
        val jourId = reglages.cineJourCourant.toLongOrNull()
            ?.takeIf { id -> cinema.donnees.jours.any { it.identifiant == id } }
        val precedent = cinema.plans.filter { it.jourId == jourId }.maxByOrNull { it.identifiant }
        return CarnetCinema.suivant(precedent, numerotation).copy(
            identifiant = System.currentTimeMillis(),
            jourId = jourId,
            cadre = cadreTravail
        )
    }

    val faireCapture: () -> Unit = {
        if (!captureEnCours) {
            captureEnCours = true
            avisCapture = ""
            val tenue = cap.tenue
            val champ = moteur.champPhoto(tenue.couche)
            val capMagnetique = cap.capMagnetique
            val instant = ZonedDateTime.now()
            val exposition = if (tournage) ExpositionPlan(
                ev100 = evExposition,
                tournage = true,
                cadence = reglageCine.cadence,
                angle = reglageCine.angle,
                ei = reglageCine.ei,
                ouverture = resultatCine?.tProche?.libelle ?: "",
                tempsPose = Tournage.libelleTempsPose(reglageCine.tempsPose),
                filtres = resumeFiltres(reglageCine)
            ) else ExpositionPlan(
                ev100 = evExposition,
                tournage = false,
                ei = reglages.iso,
                ouverture = couple?.let { libelleOuverture(it.ouverture) } ?: "",
                tempsPose = couple?.vitesse?.libelle ?: ""
            )
            val camera = moteur.libelleCameraActive()
            /* Recadré : la photo ne garde que le cadre de la focale, et son champ devient celui de la caméra simulée. */
            val traceCapture = if (recadre) champ?.let { Cadreur.tracer(it, cadreTravail) }?.takeIf { !it.tropLarge } else null
            moteur.capturer(tenue.rotation) { uri, erreurPrise ->
              portee.launch {
                val rapportRecadre = if (uri != null && traceCapture != null) withContext(Dispatchers.IO) {
                    PhotosPlans.recadrer(contexte, uri.toString(), traceCapture.capteur)
                } else null
                captureEnCours = false
                val erreur = erreurPrise
                    ?: if (traceCapture != null && uri != null && rapportRecadre == null) "La photo est gardée entière : le recadrage a échoué." else null
                val plan = nouveauPlan().copy(
                    date = instant.toLocalDate().toString(),
                    heure = instant.format(DateTimeFormatter.ofPattern("HH:mm")),
                    photo = uri?.toString() ?: "",
                    rapportPhoto = rapportRecadre ?: if (tenue.couche) 4.0 / 3.0 else 3.0 / 4.0,
                    exposition = exposition,
                    cap = capMagnetique,
                    champ = if (rapportRecadre != null && traceCapture != null)
                        fr.cellule.core.ChampPhoto(traceCapture.champHorizontal, traceCapture.champVertical) else champ,
                    cameraTelephone = camera
                )
                cinema.enregistrer(plan)
                avisCapture = erreur ?: ""
                planOuvert = plan.identifiant
                /* La position arrive quand elle arrive : le plan est déjà noté,
                   elle le complète — avec le soleil, et le cap ramené au nord vrai. */
                localisation.obtenir { position ->
                    if (position != null) {
                        val lieu = position.enLieu()
                        cinema.modifier(plan.identifiant) {
                            it.copy(
                                lieu = lieu,
                                soleil = soleilEn(lieu.latitude, lieu.longitude, instant),
                                cap = capMagnetique?.let { c -> Boussole.normaliser(c + declinaisonMagnetique(lieu)) }
                            )
                        }
                        portee.launch {
                            val adresse = withContext(Dispatchers.IO) {
                                localisation.adresse(lieu.latitude, lieu.longitude)
                            }
                            if (adresse.isNotBlank()) {
                                cinema.modifier(plan.identifiant) { it.copy(lieu = it.lieu?.copy(adresse = adresse)) }
                            }
                        }
                    }
                }
              }
            }
        }
    }
    val demandeCapture = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { faireCapture() }
    val surCapture: () -> Unit = {
        val manquantes = buildList {
            /* La localisation n'est proposée d'office qu'une fois : un refus est une réponse. */
            if (!localisation.autorisee() && !reglages.lieuDemande) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(contexte, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                PackageManager.PERMISSION_GRANTED
            ) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
        if (manquantes.isNotEmpty()) {
            reglages.lieuDemande = true
            demandeCapture.launch(manquantes.toTypedArray())
        } else faireCapture()
    }
    val importeur = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            /* Sans cette permission durable, la photo ne se relirait plus au prochain lancement. */
            runCatching {
                contexte.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val base = nouveauPlan()
            portee.launch {
                val plan = withContext(Dispatchers.IO) {
                    val lu = PhotosPlans.planDepuisGalerie(contexte, uri, base)
                    lu.lieu?.let { l ->
                        val quand = runCatching {
                            java.time.LocalDateTime.parse(lu.date + "T" + lu.heure + ":00")
                                .atZone(java.time.ZoneId.systemDefault())
                        }.getOrNull()
                        if (quand != null) lu.copy(soleil = soleilEn(l.latitude, l.longitude, quand)) else lu
                    } ?: lu
                }
                cinema.enregistrer(plan)
                avisCapture = ""
                planOuvert = plan.identifiant
            }
        }
    }

    val paysage = fr.cellule.app.LocalPaysage.current
    var panneauReplie by remember { mutableStateOf(true) }
    val enHaut: @Composable () -> Unit = {
        /* ── Mode, en haut ────────────────────────────────────────────── */
        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = Gouttiere, vertical = 8.dp)
        ) {
            if (enTete != null) {
                enTete()
                Spacer(Modifier.height(4.dp))
            }
            /* Au cinéma, le mode de mesure passe dans les détails : l'image d'abord. */
            if (!tournage) ChoixSegmente(
                options = ModeMesure.entries.toList(),
                selection = mode,
                libelle = { it.libelle },
                surChoix = { mode = it }
            )
        }
    }
    val viseur: @Composable (Modifier) -> Unit = { m ->
        /* ── Le viseur ──────────────────────────────────────────────────
           Il occupe tout ce qu'il reste une fois le sélecteur du haut et
           le panneau du bas posés : jamais recouvert, jamais chevauché.
           Le cadre réellement mesuré garde exactement les proportions du
           capteur (moteur.rapportApercu), ce qui garantit que le point
           touché tombe sur le pixel visé. */
        Box(m.clipToBounds()) {
            if (avecCamera && autorisee) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    /* Surtout pas de fillMaxSize() avant aspectRatio() : il fige la
                       hauteur autant que la largeur, aucune taille ne peut alors
                       satisfaire à la fois les contraintes et le ratio, et Compose
                       retombe sur « largeur maximale, hauteur déduite » — sans
                       plafonner cette hauteur. Tant que le viseur occupait tout
                       l'écran la hauteur déduite y tenait ; depuis qu'il le partage,
                       elle le dépassait et l'image débordait par-dessus le sélecteur.
                       Sans fillMaxSize, les contraintes restent lâches et aspectRatio
                       choisit de lui-même le côté limitant. */
                    Box(
                        Modifier
                            .aspectRatio(moteur.rapportApercu)
                            .graphicsLayer { scaleX = agrandissement; scaleY = agrandissement }
                    ) {
                        AndroidView(
                            factory = { vue },
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectTapGestures { position: Offset ->
                                        moteur.viser(
                                            position.x / size.width.toFloat(),
                                            position.y / size.height.toFloat()
                                        )
                                    }
                                }
                        )
                        if (mode == ModeMesure.SPOT) {
                            val teinte = MaterialTheme.colorScheme.primary
                            Canvas(Modifier.fillMaxSize()) {
                                val centre = Offset(moteur.cibleU * size.width, moteur.cibleV * size.height)
                                val r = moteur.rayon * min(size.width, size.height)
                                drawCircle(Color.Black.copy(alpha = 0.55f), r + 1.5f, centre, style = Stroke(width = 5f))
                                drawCircle(teinte, r, centre, style = Stroke(width = 2.5f))
                                drawCircle(teinte, 2.5f, centre)
                            }
                        }
                        if (tournage) {
                            CadreSurApercu(moteur, cadreTravail, cap.tenue, recadre = reglages.cineRecadre, rotationEcran = rotationEcran)
                            CalquesTournage(moteur)
                        }
                    }
                }
                if (tournage) BarreFocale(reglages) { reglages.cineVue = VueCinema.MATERIEL.name }
                if (mode == ModeMesure.SPOT && !tournage) {
                    /* En bas de l'image, sous le pouce : la taille du spot se règle
                       sans lâcher le cadrage. Fond sombre translucide pour rester
                       lisible sur n'importe quelle scène. */
                    Row(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = Gouttiere, vertical = 10.dp)
                            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(50))
                            .padding(start = 16.dp, end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Spot", style = Detail, color = BlancSurImage)
                        Spacer(Modifier.width(12.dp))
                        /* Le petit disque, puis le grand : on voit dans quel sens on va. */
                        Canvas(Modifier.size(10.dp)) { drawCircle(BlancSurImage.copy(alpha = 0.8f), size.minDimension / 4f) }
                        Slider(
                            value = moteur.rayon,
                            onValueChange = { moteur.reglerRayon(it) },
                            valueRange = 0.02f..0.25f,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = BlancSurImage.copy(alpha = 0.28f),
                                activeTickColor = Color.Transparent,
                                inactiveTickColor = Color.Transparent
                            ),
                            modifier = Modifier.weight(1f).height(44.dp).padding(horizontal = 6.dp)
                        )
                        Canvas(Modifier.size(18.dp)) { drawCircle(BlancSurImage.copy(alpha = 0.8f), size.minDimension / 2f, style = Stroke(1.5.dp.toPx())) }
                    }
                }
            } else if (!avecCamera) {
                /* Mode incident : pas de flux caméra, un fond qui évoque le
                   capteur d'ambiance plutôt qu'un écran mort. */
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                    Color.Black
                                )
                            )
                        )
                )
            }

            /* ── Demande d'accès, si nécessaire ───────────────────────── */
            if (avecCamera && !autorisee) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(Gouttiere),
                    verticalArrangement = Arrangement.Center
                ) {
                    Carte(
                        titre = "Accès à la caméra",
                        sousTitre = "La mesure réfléchie lit les métadonnées d'exposition : temps de pose, sensibilité, ouverture. Aucune image n'est enregistrée ni transmise."
                    ) {
                        BoutonPlat("Autoriser la caméra", accent = true) {
                            demandeur.launch(Manifest.permission.CAMERA)
                        }
                    }
                }
            }
        }
    }
    val panneau: @Composable (Modifier) -> Unit = { m ->
        /* ── Le panneau flottant du bas ───────────────────────────────── */
        PanneauFlottant(m.animateContentSize()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 68.dp), verticalAlignment = Alignment.CenterVertically) {
                /* L'aiguille dit l'ordre de grandeur avant même qu'on lise le chiffre. */
                if (!tournage) CadranEV(ev100, Modifier.padding(end = 10.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            if (ev100 != null) fmt(ev100) else "––,–",
                            style = ChiffreEnorme,
                            color = if (ev100 != null) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.outline
                        )
                        Text(
                            " EV",
                            style = Corps,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 9.dp)
                        )
                    }
                    /* Au cinéma, l'état tient sur cette ligne, de hauteur fixe : un
                       message qui apparaît ne doit jamais faire bouger le viseur. */
                    val alerteBattement = if (tournage && reglages.cineAlerteScintillement &&
                        Scintillement.verdict(reglageCine.cadence, reglageCine.angle, reglages.cineSecteur) == VerdictScintillement.RISQUE
                    ) "battement possible sur secteur ${nombreCourt(reglages.cineSecteur, 0)} Hz" else ""
                    val etatCine = if (tournage) avisCapture.ifBlank { lecture.etat.ifBlank { alerteBattement } } else ""
                    Text(
                        if (etatCine.isNotBlank()) lecture.provenance + " · " + etatCine else lecture.provenance,
                        style = Detail,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        color = if (tournage && (avisCapture.isNotBlank() || (lecture.alerte && etatCine.isNotBlank()) || (alerteBattement.isNotBlank() && etatCine == alerteBattement)))
                            MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (tournage) LectureTournage(resultatCine, reglageCine)
                else Column(horizontalAlignment = Alignment.End) {
                    Text(
                        couple?.let { libelleOuverture(it.ouverture) } ?: "f/—",
                        style = ChiffreGrand,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        couple?.vitesse?.libelle ?: "—",
                        style = ChiffreGrand,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "${reglages.iso} ISO",
                        style = Detail,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!tournage) BandeauEtat(lecture.etat, lecture.alerte)
            Spacer(Modifier.height(4.dp))

            LigneBoutons {
                if (avecCamera) {
                    BoutonPlat(if (moteur.gele) "Libérer" else "Figer", accent = moteur.gele) {
                        moteur.basculerGel()
                    }
                }
                if (tournage) {
                    BoutonPlat(
                        if (captureEnCours) "Capture…" else "Capturer",
                        actif = !captureEnCours && avecCamera && autorisee,
                        accent = true,
                        modifier = Modifier.weight(1f)
                    ) { if (!captureEnCours && avecCamera && autorisee) surCapture() }
                } else if (ev100 != null) {
                    BoutonPlat("Au carnet", accent = true, modifier = Modifier.weight(1f)) {
                        etat.derniereMesure = ev100
                        etat.dernierReglage = if (tournage) {
                            resultatCine?.let { resumeTournage(it, reglageCine) } ?: ""
                        } else couple?.let {
                            "${libelleOuverture(it.ouverture)} · ${it.vitesse.libelle}"
                        } ?: ""
                    }
                }
                BoutonPlat(if (detailsOuverts) "Replier" else "Détails") {
                    detailsOuverts = !detailsOuverts
                }
            }

            AnimatedVisibility(
                visible = detailsOuverts,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(top = Interligne)
                ) {
                    Separateur()

                    if (tournage) {
                        ReglagesViseurCinema(reglages, moteur, mode) { mode = it }
                        DetailsTournage(
                            reglages, moteur, ev100, reglageCine, resultatCine, avecCamera && autorisee,
                            cadre = cadreTravail,
                            surCadre = { cadreOuvert = true },
                            surImport = { importeur.launch(arrayOf("image/*")) }
                        )
                    } else {
                        /* Ligne fixes : ce que doit dire l'appareil. */
                        Ligne(
                            "Niveau",
                            ev100?.let { fmtLux(Photometrie.lux(it)) } ?: "—",
                            ev100?.let { Situations.nom(it) } ?: " "
                        )
                        Ligne(
                            "Diaph exact",
                            couple?.let { libelleOuverture(it.ouvertureExacte) } ?: "—",
                            couple?.let { "l'arrondi au diaph plein coûte ${libelleDiaphs(it.ecartDiaphs)}" } ?: " "
                        )
                        Ligne(
                            "L'appareil expose à",
                            exposition?.let { "${libelleOuverture(it.ouverture)} · ${it.iso} ISO" } ?: "—",
                            exposition?.let {
                                fmt(it.tempsPoseSec * 1000, 2) + " ms" +
                                    if (reglages.etalonnage != 0.0) "  ·  étalonnage ${signe(reglages.etalonnage, 2)}" else ""
                            } ?: " "
                        )

                        if (avecCamera) {
                            Separateur()
                            Etiquette("Caméra du téléphone")
                            Spacer(Modifier.height(6.dp))
                            ChoixModules(moteur)
                            DiagnosticCameras(moteur)
                            Separateur()
                            Etiquette("Pellicule")
                            Spacer(Modifier.height(8.dp))
                            LigneBoutons {
                                Deroulant("Chargée", PELLICULES, pellicule, { it.nom }, Modifier.weight(1.6f)) {
                                    reglages.pellicule = it.nom
                                    reglages.iso = it.iso
                                }
                                Deroulant("Exposée à", SENSIBILITES, reglages.iso, { "$it ISO" }, Modifier.weight(1f)) {
                                    reglages.iso = it
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Deroulant(
                                "Vitesse de référence",
                                listOf(0.0, 1 / 1000.0, 1 / 500.0, 1 / 250.0, 1 / 125.0, 1 / 60.0, 1 / 50.0, 1 / 30.0),
                                reglages.vitesseReference,
                                {
                                    when (it) {
                                        0.0 -> "1/ISO"
                                        1 / 50.0 -> "1/50 ciné"
                                        else -> "1/" + Math.round(1 / it)
                                    }
                                },
                                Modifier.fillMaxWidth()
                            ) { reglages.vitesseReference = it }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                conseilLatitude(pellicule.type),
                                style = Detail,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            BoutonPlat("Étalonner", modifier = Modifier.padding(top = 10.dp)) {
                                etalonnageOuvert = true
                            }
                        }

                        if (ev100 != null) {
                            Separateur()
                            Etiquette("Zones")
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Place l'ombre la plus sombre où tu veux encore de la matière en zone III.",
                                style = Detail,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            if (ancre != null) {
                                val zoneCourante = 5 + (ev100 - ancre)
                                val z = Zones.zoneLaPlusProche(zoneCourante)
                                Ligne("Lecture en cours", "zone ${z.chiffre}", z.rendu, accent = true)
                            }
                            if (evRetenu != null) {
                                Ligne("Exposition retenue", "EV " + fmt(evRetenu!!), "tout s'y rapporte")
                            }
                            Spacer(Modifier.height(8.dp))
                            LigneBoutons {
                                Deroulant("Placer en", ZONES, ZONES[5], { "zone " + it.chiffre }, Modifier.weight(1f)) {
                                    evRetenu = Zones.expositionPourPlacer(ev100, it)
                                }
                                if (evRetenu != null) BoutonPlat("Libérer") { evRetenu = null }
                            }
                            Spacer(Modifier.height(8.dp))
                            LigneBoutons {
                                BoutonPlat("Mémoriser", modifier = Modifier.weight(1f)) {
                                    memoires = memoires + Memoire("Lecture ${memoires.size + 1}", ev100)
                                }
                                if (memoires.isNotEmpty()) BoutonPlat("Effacer") { memoires = emptyList() }
                            }
                            memoires.forEach { m ->
                                val z = if (ancre != null) 5 + (m.ev - ancre) else Double.NaN
                                Ligne(
                                    m.etiquette, "EV " + fmt(m.ev),
                                    if (z.isNaN()) null else "zone ${Zones.zoneLaPlusProche(z).chiffre}"
                                )
                            }
                            if (memoires.size >= 2) {
                                val amplitude = memoires.maxOf { it.ev } - memoires.minOf { it.ev }
                                Text(
                                    "Amplitude : ${fmt(amplitude)} diaphs. " + when {
                                        amplitude <= 5 -> "Tout tient, même en inversible."
                                        amplitude <= 9 -> "Le négatif encaisse sans broncher."
                                        else -> "Au-delà de la plage du support : tu choisis ce que tu sacrifies."
                                    },
                                    style = Detail,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (avecCamera && autorisee) {
                            Separateur()
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Etiquette("Diagnostic")
                                BoutonPlat(if (diagnosticVisible) "Masquer" else "Afficher") {
                                    diagnosticVisible = !diagnosticVisible
                                }
                            }
                            if (diagnosticVisible) {
                                Spacer(Modifier.height(8.dp))
                                val d = moteur.diagnostic
                                if (d == null) {
                                    Text("Aucune image analysée pour l'instant.", style = Detail)
                                } else {
                                    Ligne("Image analysée", "${d.largeur} × ${d.hauteur}", "rotation ${d.rotation}°")
                                    Ligne("Pas de ligne / pixel", "${d.pasDeLigne} / ${d.pasDePixel}", "${d.octets} octets reçus")
                                    Ligne(
                                        "Visée à l'écran",
                                        "${fmt(moteur.cibleU.toDouble(), 2)} · ${fmt(moteur.cibleV.toDouble(), 2)}",
                                        "sur le capteur : ${fmt(d.cibleCapteurX.toDouble(), 2)} · ${fmt(d.cibleCapteurY.toDouble(), 2)}"
                                    )
                                    Ligne(
                                        "Échantillons du disque", "${d.echantillons}",
                                        spot?.let {
                                            "moyenne linéaire ${fmt(it.moyenneLineaire, 4)} · " +
                                                "cramés ${Math.round(it.fractionCramee * 100)} % · " +
                                                "bouchés ${Math.round(it.fractionBouchee * 100)} %"
                                        }
                                    )
                                    Ligne("Proportions de l'aperçu", fmt(moteur.rapportApercu.toDouble(), 3))
                                    Ligne("Exposition automatique", if (moteur.aeStable) "calée" else "en recherche")
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }

    /* En paysage, l'image prend tout l'écran. Par-dessus, une petite colonne
       translucide : ouverture, vitesse, EV, déclencheur. Une touche déplie le
       panneau complet en volet latéral, par-dessus l'image, et fait revenir
       la barre des onglets ; une autre le referme. */
    if (paysage) {
        DisposableEffect(panneauReplie) {
            etat.navMasquee = panneauReplie
            onDispose { etat.navMasquee = false }
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            viseur(Modifier.fillMaxSize())
            if (panneauReplie) {
                Column(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .navigationBarsPadding()
                        .padding(end = 12.dp)
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(28.dp))
                        .padding(horizontal = 10.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        when {
                            !tournage -> couple?.let { libelleOuverture(it.ouverture) } ?: "f/—"
                            resultatCine == null -> "T—"
                            resultatCine.horsBague && resultatCine.tExact < 1.0 -> "< T1"
                            resultatCine.horsBague && resultatCine.tExact > 32.0 -> "> T32"
                            else -> resultatCine.tProche.libelle
                        },
                        style = Corps,
                        maxLines = 1,
                        color = BlancSurImage
                    )
                    Text(
                        if (tournage) Tournage.libelleTempsPose(reglageCine.tempsPose) else couple?.vitesse?.libelle ?: "—",
                        style = Detail,
                        maxLines = 1,
                        color = BlancSurImage.copy(alpha = 0.85f)
                    )
                    Text(
                        (if (ev100 != null) fmt(ev100) else "––") + " EV",
                        style = Detail,
                        maxLines = 1,
                        color = BlancSurImage.copy(alpha = 0.7f)
                    )
                    if (tournage) {
                        Box(
                            Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(50))
                                .background(BlancSurImage.copy(alpha = 0.9f))
                                .clickable(enabled = !captureEnCours && avecCamera && autorisee) { surCapture() }
                                .padding(5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                    if (avecCamera) {
                        Text(
                            if (moteur.gele) "Libérer" else "Figer",
                            style = Detail,
                            color = if (moteur.gele) MaterialTheme.colorScheme.primary else BlancSurImage,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { moteur.basculerGel() }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Text(
                        "Plus",
                        style = Detail,
                        color = BlancSurImage,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(BlancSurImage.copy(alpha = 0.16f))
                            .clickable { panneauReplie = false }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                if (avisCapture.isNotBlank()) {
                    Text(
                        avisCapture,
                        style = Detail,
                        color = BlancSurImage,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(12.dp)
                            .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            } else {
                Column(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .width(340.dp)
                        .fillMaxHeight()
                        .background(
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                            RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp)
                        )
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState())
                ) {
                    BoutonPlat("Refermer, voir l'image", modifier = Modifier.fillMaxWidth().padding(start = Gouttiere, end = Gouttiere, top = 8.dp)) {
                        panneauReplie = true
                    }
                    enHaut()
                    panneau(Modifier.fillMaxWidth())
                }
            }
        }
    } else {
        Column(Modifier.fillMaxSize().background(Color.Black)) {
            enHaut()
            viseur(Modifier.weight(1f).fillMaxWidth())
            panneau(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 92.dp))
        }
    }

    if (cadreOuvert) FeuilleCadreDeTravail(reglages) { cadreOuvert = false }
    planOuvert?.let { id -> FeuillePlan(cinema, id, avisCapture) { planOuvert = null } }

    /* ── Étalonnage, en feuille plutôt qu'en boîte de dialogue ─────────── */
    if (etalonnageOuvert) {
        var matiere by remember { mutableStateOf(MATIERES.first { it.reflectance == 0.18 }) }
        var reference by remember { mutableStateOf("") }
        FeuilleEtalonnage(
            matiere = matiere,
            surMatiere = { matiere = it },
            reference = reference,
            surReference = { reference = it },
            etalonnageActuel = reglages.etalonnage,
            plageVideo = reglages.plageVideo,
            surPlageVideo = { reglages.plageVideo = it },
            peutEnregistrer = exposition != null && spot != null,
            onEnregistrer = {
                val cible = reference.replace(',', '.').toDoubleOrNull()
                val e = exposition
                val s = spot
                if (cible != null && e != null && s != null) {
                    reglages.etalonnage = Posemetre.etalonnageDepuis(e, s, cible, matiere.reflectance)
                }
                etalonnageOuvert = false
            },
            onReinitialiser = { reglages.etalonnage = 0.0; etalonnageOuvert = false },
            onFermer = { etalonnageOuvert = false }
        )
    }
}

@Composable
private fun FeuilleEtalonnage(
    matiere: fr.cellule.core.Matiere,
    surMatiere: (fr.cellule.core.Matiere) -> Unit,
    reference: String,
    surReference: (String) -> Unit,
    etalonnageActuel: Double,
    plageVideo: Boolean,
    surPlageVideo: (Boolean) -> Unit,
    peutEnregistrer: Boolean,
    onEnregistrer: () -> Unit,
    onReinitialiser: () -> Unit,
    onFermer: () -> Unit
) {
    val etat = androidx.compose.material3.rememberModalBottomSheetState()
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onFermer,
        sheetState = etat,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        dragHandle = { Poignee() }
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Gouttiere + 2.dp, vertical = 6.dp)) {
            Text("Étalonner", style = ChiffreGrand, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(Interligne))
            Text(
                "Vise une surface dont tu connais la nature et indique ce qu'annonce une cellule en qui tu as confiance. Le décalage sera retiré de toutes les lectures.",
                style = Detail,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(Interligne + 2.dp))
            Deroulant("Matière visée", MATIERES, matiere, { it.nom }, Modifier.fillMaxWidth()) { surMatiere(it) }
            Spacer(Modifier.height(Interligne))
            Champ(reference, "EV₁₀₀ de référence", Modifier.fillMaxWidth()) { surReference(it) }
            if (etalonnageActuel != 0.0) {
                Spacer(Modifier.height(Interligne))
                Text(
                    "Étalonnage actuel : ${signe(etalonnageActuel, 2)} diaph.",
                    style = Detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Separateur()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = plageVideo, onCheckedChange = surPlageVideo)
                Text(
                    "Plan de luminance en plage vidéo (16-235)",
                    style = Detail,
                    modifier = Modifier.padding(start = Interligne)
                )
            }
            Text(
                "Si la charte grise lit toujours à côté d'un demi-diaph environ, essaie l'autre plage avant de rattraper à l'étalonnage.",
                style = Detail,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(Interligne + 4.dp))
            LigneBoutons {
                BoutonPlat("Réinitialiser", modifier = Modifier.weight(1f), surClic = onReinitialiser)
                BoutonPlat("Enregistrer", accent = true, actif = peutEnregistrer, modifier = Modifier.weight(1f), surClic = onEnregistrer)
            }
            Spacer(Modifier.height(Gouttiere))
        }
    }
}
