package fr.cellule.app.mesure

import android.content.ContentValues
import android.content.Context
import android.hardware.camera2.CameraCaptureSession
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import android.graphics.Rect
import fr.cellule.core.Cadre
import fr.cellule.core.ChampTelephone
import fr.cellule.core.DecodeurLuma
import fr.cellule.core.Equivalence
import fr.cellule.core.ExpositionCamera
import fr.cellule.core.ModuleCamera
import fr.cellule.core.ModulesCamera
import fr.cellule.core.Focales
import fr.cellule.core.OutilsImage
import fr.cellule.core.Reperes
import fr.cellule.core.ResultatSpot
import fr.cellule.core.SeuilsZebras
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * La caméra en posemètre réfléchi.
 *
 * Deux flux séparés y concourent. L'aperçu porte les métadonnées d'exposition —
 * temps de pose, sensibilité, ouverture — que l'algorithme d'exposition a
 * choisies : c'est de là que sort la mesure. L'analyse porte le plan de
 * luminance, dont on tire la valeur de la zone visée.
 *
 * Comme les deux flux ne livrent pas la même image, ils ne se correspondent que
 * lorsque l'exposition automatique a convergé. D'où [aeStable], qu'il faut
 * respecter : tant qu'elle est fausse, la lecture est en train de bouger et ne
 * vaut rien.
 */
/** Ce qu'il faut savoir pour expliquer une lecture qui ne vient pas. */
data class Diagnostic(
    val largeur: Int,
    val hauteur: Int,
    val pasDeLigne: Int,
    val pasDePixel: Int,
    val octets: Int,
    val rotation: Int,
    val cibleCapteurX: Float,
    val cibleCapteurY: Float,
    val echantillons: Int
)

/** Une caméra arrière du téléphone, telle que le système l'expose à l'appli (voir [ModuleCamera]). */
typealias CameraTelephone = ModuleCamera

/** Une ligne du diagnostic des caméras : ce que le système montre, et ce qu'on peut en faire. */
data class LigneCamera(val titre: String, val detail: String, val utilisable: Boolean)

/** Les outils d'analyse d'image : chacun ne tourne que si on l'a allumé. */
enum class OutilImage(val libelle: String) {
    FAUX_CONTRASTE("Faux contraste"),
    ZEBRAS("Zébras"),
    HISTOGRAMME("Histogramme"),
    FORME_ONDE("Forme d'onde")
}

@OptIn(ExperimentalCamera2Interop::class)
class MoteurCamera(private val contexte: Context) {

    /** Métadonnées de la dernière capture aboutie. */
    var exposition by mutableStateOf<ExpositionCamera?>(null)
        private set

    /** Analyse du disque visé. */
    var spot by mutableStateOf<ResultatSpot?>(null)
        private set

    var rotationAnalyse by mutableStateOf(0)
        private set

    /**
     * Proportions de l'image telle qu'elle s'affiche, largeur sur hauteur.
     *
     * Le cadre de l'aperçu doit les adopter exactement : si l'image y était
     * mise en boîte aux lettres, la position touchée ne correspondrait plus au
     * pixel visé, et le spot mesurerait ailleurs que là où on le voit.
     */
    var rapportApercu by mutableStateOf(3f / 4f)
        private set

    /** Dernier diagnostic d'analyse, pour comprendre une lecture qui refuse. */
    var diagnostic by mutableStateOf<Diagnostic?>(null)
        private set

    /**
     * Angle de champ courant et son équivalence 24×36.
     *
     * Elle se recalcule à chaque capture parce que rien n'y est fixe : le zoom
     * numérique recadre le capteur, et sur un téléphone à plusieurs modules
     * l'objectif change physiquement en cours de route.
     */
    var equivalence by mutableStateOf<Equivalence?>(null)
        private set

    /**
     * Le champ de l'image entière, sans ratio choisi : c'est à lui que les
     * cadres du viseur se comparent.
     */
    var champImage by mutableStateOf<Equivalence?>(null)
        private set

    /** Le zoom réellement appliqué, lu dans chaque image — pas celui qu'on a demandé. */
    var zoomApplique by mutableStateOf(1.0)
        private set

    /** La focale déclarée au zoom 1, et celle mesurée en usine quand le téléphone la publie. */
    var focaleDeclaree by mutableStateOf<Double?>(null)
        private set
    var focaleUsine by mutableStateOf<Double?>(null)
        private set

    /** Taille de la zone active du capteur, en mm (largeur, hauteur). */
    var capteurActif by mutableStateOf<Pair<Double, Double>?>(null)
        private set

    /**
     * Correction de focale propre à ce module, réglée par l'utilisateur en
     * comparant avec un appareil de référence : +0,02 la dit 2 % plus longue.
     */
    var etalonnage by mutableStateOf(0.0)
        private set

    fun reglerEtalonnage(valeur: Double) {
        val v = Math.round(valeur.coerceIn(-0.15, 0.15) * 1000) / 1000.0
        etalonnage = v
        etalonnageCourant = v
        val id = cameraActive ?: return
        try {
            preferencesChamp.edit().putFloat("etalonnage_$id", v.toFloat()).apply()
        } catch (e: Exception) {
            /* Le réglage vaut pour la séance, même s'il ne s'enregistre pas. */
        }
    }

    private val preferencesChamp by lazy { contexte.getSharedPreferences("cellule_champ", Context.MODE_PRIVATE) }

    @Volatile
    private var etalonnageCourant = 0.0

    /** La focale lue au zoom 1 : la seule qui va avec la taille de capteur publiée. */
    @Volatile
    private var focaleAuZoomUn: Double? = null
    private var focalesDeclarees: List<Double> = emptyList()

    @Volatile
    private var imageTournee = false

    var zoomDemande by mutableStateOf(1f)
        private set
    var zoomMinimal by mutableStateOf(1f)
        private set
    var zoomMaximal by mutableStateOf(1f)
        private set

    /**
     * Ratio de sortie choisi (largeur/hauteur), pour recadrer le capteur comme
     * le ferait un cadrage photo ou ciné. Null = capteur plein, sans recadrage —
     * c'est tout ce que l'appareil peut demander nativement (4:3 ou 16:9) ; tout
     * le reste est un cadre logiciel superposé, jamais un mode caméra réel.
     */
    var ratioSortie by mutableStateOf<Double?>(null)
        private set

    fun choisirRatio(ratio: Double?) {
        ratioSortie = ratio
    }

    /** Rapport largeur sur hauteur du flux, dans l'orientation du capteur. */
    @Volatile
    private var rapportCapteur = 4f / 3f

    /**
     * Celui de l'aperçu lui-même, s'il le dit : c'est l'image qu'on regarde,
     * et le seul rapport qui compte pour les cadres dessinés dessus.
     */
    @Volatile
    private var rapportFluxApercu: Float? = null
    private var capteurLargeurMm = 0.0
    private var capteurHauteurMm = 0.0
    private var zoneActive: Rect? = null

    fun reglerZoom(ratio: Float) {
        /* Un objectif imposé seul n'a pas de zoom : celui de la caméra logique
           ne s'appliquerait pas à son image, et le champ calculé mentirait. */
        if (physiqueActive != null) {
            zoomDemande = 1f
            return
        }
        val borne = ratio.coerceIn(zoomMinimal, zoomMaximal)
        zoomDemande = borne
        try {
            camera?.cameraControl?.setZoomRatio(borne)
        } catch (e: Exception) {
            /* Certains appareils refusent une valeur pourtant annoncée. */
        }
    }

    fun pincer(facteur: Float) = reglerZoom(zoomDemande * facteur)

    private var apercuCourant: Preview? = null
    private var analyseCourante: ImageAnalysis? = null
    private var rotationVoulue: Int? = null
    private var ecouteEcranPosee = false

    /* Un passage direct de paysage à paysage inversé ne change pas la
       configuration : seul l'écran le dit. */
    private val ecouteEcran = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {}
        override fun onDisplayRemoved(displayId: Int) {}
        override fun onDisplayChanged(displayId: Int) {
            val ecran = derniereVue?.display ?: return
            if (ecran.displayId == displayId && ecran.rotation != rotationVoulue) orienter(ecran.rotation)
        }
    }

    /**
     * L'écran a tourné (Surface.ROTATION_…). L'activité ne se recrée pas : sans
     * ce signal, l'analyse garderait l'ancienne orientation, et le cadre de
     * l'aperçu — donc tous les cadres dessinés dessus — n'aurait plus les
     * proportions de l'image.
     */
    fun orienter(rotationEcran: Int) {
        rotationVoulue = rotationEcran
        try {
            apercuCourant?.targetRotation = rotationEcran
            analyseCourante?.targetRotation = rotationEcran
        } catch (e: Exception) {
            /* L'aperçu garde son orientation ; la prochaine relance la reprendra. */
        }
    }

    /** L'exposition automatique a convergé : les deux flux se correspondent. */
    var aeStable by mutableStateOf(false)
        private set

    var erreur by mutableStateOf<String?>(null)
        private set

    /** Position visée, en coordonnées d'écran normalisées. */
    var cibleU by mutableStateOf(0.5f)
        private set
    var cibleV by mutableStateOf(0.5f)
        private set

    var rayon by mutableStateOf(0.055f)
        private set

    /** Lecture figée : ni les métadonnées ni le spot ne bougent plus. */
    var gele by mutableStateOf(false)
        private set

    var plageVideo: Boolean = true
        set(valeur) {
            field = valeur
            decodeur = DecodeurLuma(plageVideo = valeur)
        }

    /* ── Les caméras du téléphone ──────────────────────────────────────── */

    /** Les caméras arrière que le téléphone expose, de la plus large à la plus longue. */
    var cameras by mutableStateOf<List<CameraTelephone>>(emptyList())
        private set

    /** Celle qui tourne en ce moment. */
    var cameraActive by mutableStateOf<String?>(null)
        private set

    /** Dit pourquoi une caméra choisie n'a pas pu s'ouvrir. */
    var avisCamera by mutableStateOf("")
        private set

    private var cameraChoisie: String? = null
    private var dernierProprietaire: LifecycleOwner? = null
    private var derniereVue: PreviewView? = null

    /** L'objectif imposé dans une caméra logique, quand on en a choisi un. */
    @Volatile
    private var physiqueActive: String? = null

    /** Un objectif seul qui ne tient pas trois flux : on retente sans la photo pleine définition. */
    private var physiqueSansCapture = false

    /** Passe sur un autre module du téléphone (ultra grand-angle, téléobjectif…), par sa [ModuleCamera.cle]. */
    fun choisirCamera(cle: String) {
        if (cle == cameraActive) return
        cameraChoisie = cle
        physiqueSansCapture = false
        avisCamera = ""
        relancer()
    }

    private val gestionnaireCameras: CameraManager?
        get() = contexte.getSystemService(Context.CAMERA_SERVICE) as? CameraManager

    /** L'image d'un objectif imposé : ses métadonnées à lui, quand le téléphone les donne. */
    @Suppress("DEPRECATION")
    private fun resultatPhysique(result: TotalCaptureResult): CaptureResult? {
        val p = physiqueActive ?: return null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return try {
            result.physicalCameraResults[p]
        } catch (e: Exception) {
            null
        }
    }

    private fun relancer() {
        val p = dernierProprietaire ?: return
        val v = derniereVue ?: return
        exposition = null
        spot = null
        equivalence = null
        champImage = null
        aeStable = false
        if (gele) gele = false
        demarrer(p, v)
    }

    /* ── Les outils d'image ────────────────────────────────────────────── */

    /** Les outils allumés. Vide : aucune analyse supplémentaire n'a lieu. */
    var outils by mutableStateOf<Set<OutilImage>>(emptySet())
        private set

    @Volatile
    private var outilsActifs: Set<OutilImage> = emptySet()

    @Volatile
    var seuilsZebras: SeuilsZebras = SeuilsZebras()

    /** Faux contraste et zébras, à dessiner par-dessus l'aperçu. */
    var calque by mutableStateOf<ImageBitmap?>(null)
        private set

    var histogramme by mutableStateOf<IntArray?>(null)
        private set

    /** La forme d'onde, déjà rendue en image. */
    var onde by mutableStateOf<ImageBitmap?>(null)
        private set

    private var dernierOutil = 0L

    fun basculerOutil(outil: OutilImage) {
        regleOutils(if (outil in outils) outils - outil else outils + outil)
    }

    fun eteindreOutils() = regleOutils(emptySet())

    private fun regleOutils(nouveaux: Set<OutilImage>) {
        outils = nouveaux
        outilsActifs = nouveaux
        if (OutilImage.FAUX_CONTRASTE !in nouveaux && OutilImage.ZEBRAS !in nouveaux) calque = null
        if (OutilImage.HISTOGRAMME !in nouveaux) histogramme = null
        if (OutilImage.FORME_ONDE !in nouveaux) onde = null
    }

    private var decodeur = DecodeurLuma(plageVideo = true)
    private val principal = Handler(Looper.getMainLooper())
    private var executeur: ExecutorService? = null
    private var fournisseur: ProcessCameraProvider? = null
    private var camera: Camera? = null

    /** Repli quand l'appareil ne publie pas LENS_APERTURE, cas des optiques fixes. */
    private var ouvertureParDefaut = 1.8

    fun viser(u: Float, v: Float) {
        cibleU = u.coerceIn(0f, 1f)
        cibleV = v.coerceIn(0f, 1f)
    }

    fun reglerRayon(r: Float) {
        rayon = r.coerceIn(0.02f, 0.30f)
    }

    /**
     * Fige la lecture. On verrouille aussi l'exposition côté matériel quand
     * c'est possible : sans cela l'appareil continue de se réajuster et les
     * métadonnées cessent de correspondre à l'image analysée.
     */
    fun basculerGel() {
        gele = !gele
        appliquerOptions()
    }

    /**
     * L'aperçu tourne aussi vite que le téléphone le permet (60 images par
     * seconde au plus) : la cadence de tournage choisie ne sert qu'aux
     * calculs. Imposée à l'aperçu, elle le faisait saccader dès qu'on bougeait.
     */
    private var plageImages: android.util.Range<Int>? = null

    /** La cadence réelle de l'aperçu, quand le téléphone l'a annoncée. */
    var imagesParSeconde by mutableStateOf<Int?>(null)
        private set

    private fun choisirPlageImages(cam: Camera) {
        plageImages = try {
            Camera2CameraInfo.from(cam.cameraInfo)
                .getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
                ?.filter { it.upper <= 60 }
                /* La plus rapide, puis la plus stable : [60, 60] avant [15, 60]. */
                ?.maxWithOrNull(compareBy<android.util.Range<Int>>({ it.upper }, { it.lower }))
        } catch (e: Exception) {
            null
        }
        imagesParSeconde = plageImages?.upper
    }

    /** Verrou d'exposition et cadence de l'aperçu, posés ensemble : chaque envoi remplace le précédent. */
    private fun appliquerOptions() {
        try {
            camera?.cameraControl?.let { controle ->
                val options = CaptureRequestOptions.Builder()
                    .setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, gele)
                plageImages?.let { options.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
                Camera2CameraControl.from(controle).setCaptureRequestOptions(options.build())
            }
        } catch (e: Exception) {
            /* Le gel logiciel suffit, et le téléphone garde sa cadence : ce ne sont que des conforts. */
        }
    }

    fun demarrer(proprietaire: LifecycleOwner, vue: PreviewView) {
        erreur = null
        dernierProprietaire = proprietaire
        derniereVue = vue
        vue.display?.rotation?.let { rotationVoulue = it }
        if (!ecouteEcranPosee) {
            try {
                (contexte.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager)
                    ?.registerDisplayListener(ecouteEcran, principal)
                ecouteEcranPosee = true
            } catch (e: Exception) {
                /* Sans écoute, l'orientation reste celle du démarrage. */
            }
        }
        val executeurLocal = executeur ?: Executors.newSingleThreadExecutor().also { executeur = it }
        val futur = ProcessCameraProvider.getInstance(contexte)
        futur.addListener({
            try {
                val provider = futur.get()
                fournisseur = provider

                val selecteur = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .build()

                if (cameras.isEmpty()) cameras = recenser(provider)
                val module = cameras.firstOrNull { it.cle == cameraChoisie }
                val physique = module?.physique?.takeIf { Build.VERSION.SDK_INT >= Build.VERSION_CODES.P }
                physiqueActive = physique

                val constructeurApercu = Preview.Builder().setResolutionSelector(selecteur)
                Camera2Interop.Extender(constructeurApercu).setSessionCaptureCallback(rappelCapture)
                if (physique != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) Camera2Interop.Extender(constructeurApercu).setPhysicalCameraId(physique)
                val apercu = constructeurApercu.build()
                apercu.setSurfaceProvider(vue.surfaceProvider)
                rotationVoulue?.let { apercu.targetRotation = it }
                apercuCourant = apercu

                val constructeurAnalyse = ImageAnalysis.Builder()
                    .setResolutionSelector(selecteur)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                if (physique != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) Camera2Interop.Extender(constructeurAnalyse).setPhysicalCameraId(physique)
                val analyse = constructeurAnalyse.build()
                analyse.setAnalyzer(executeurLocal) { image -> analyser(image) }
                rotationVoulue?.let { analyse.targetRotation = it }
                analyseCourante = analyse

                val voulue = module?.id
                val choix = if (voulue != null) {
                    CameraSelector.Builder()
                        .addCameraFilter { infos ->
                            infos.filter { info ->
                                try {
                                    Camera2CameraInfo.from(info).cameraId == voulue
                                } catch (e: Exception) {
                                    false
                                }
                            }
                        }
                        .build()
                } else CameraSelector.DEFAULT_BACK_CAMERA

                /* La photo pleine définition du plan. Certains téléphones
                   anciens ne tiennent pas trois flux à la fois : on garde alors
                   la mesure, et la capture dira qu'elle n'est pas possible. */
                val constructeurCapture = ImageCapture.Builder()
                    .setResolutionSelector(selecteur)
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                if (physique != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) Camera2Interop.Extender(constructeurCapture).setPhysicalCameraId(physique)
                val capture = constructeurCapture.build()

                provider.unbindAll()
                val cam = if (physique != null && physiqueSansCapture) {
                    captureImage = null
                    provider.bindToLifecycle(proprietaire, choix, apercu, analyse)
                } else try {
                    provider.bindToLifecycle(proprietaire, choix, apercu, analyse, capture)
                        .also { captureImage = capture }
                } catch (e: IllegalArgumentException) {
                    captureImage = null
                    provider.unbindAll()
                    provider.bindToLifecycle(proprietaire, choix, apercu, analyse)
                }
                camera = cam
                rapportFluxApercu = try {
                    apercu.resolutionInfo?.cropRect?.let { r ->
                        if (r.width() > 0 && r.height() > 0) r.width().toFloat() / r.height() else null
                    }
                } catch (e: Exception) {
                    null
                }
                cameraActive = module?.cle ?: try {
                    Camera2CameraInfo.from(cam.cameraInfo).cameraId
                } catch (e: Exception) {
                    null
                }
                surveillerObjectif(cam, proprietaire, physique)
                ouvertureParDefaut = ouvertureDeLOptique(cam) ?: 1.8
                relevePlanFocal(cam)
                choisirPlageImages(cam)
                appliquerOptions()
            } catch (e: Exception) {
                if (cameraChoisie != null) {
                    /* Certains modules annoncés refusent de s'ouvrir seuls : on
                       le dit, et on revient à la caméra principale. */
                    cameraChoisie = null
                    physiqueActive = null
                    avisCamera = "Cette caméra refuse de s'ouvrir seule sur ce téléphone : retour à la principale."
                    demarrer(proprietaire, vue)
                } else {
                    erreur = "Caméra indisponible : ${e.message ?: e.javaClass.simpleName}"
                }
            }
        }, ContextCompat.getMainExecutor(contexte))
    }

    fun arreter() {
        try {
            fournisseur?.unbindAll()
        } catch (e: Exception) {
            /* rien à faire : on s'arrête de toute façon */
        }
        camera = null
        captureImage = null
        apercuCourant = null
        analyseCourante = null
        if (ecouteEcranPosee) {
            try {
                (contexte.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager)
                    ?.unregisterDisplayListener(ecouteEcran)
            } catch (e: Exception) {
                /* rien à faire */
            }
            ecouteEcranPosee = false
        }
        executeur?.shutdown()
        executeur = null
        dernierProprietaire = null
        derniereVue = null
    }

    private var captureImage: ImageCapture? = null

    /** Le champ de la photo qu'on prendrait maintenant, selon que le téléphone est couché ou debout. */
    fun champPhoto(couche: Boolean): fr.cellule.core.ChampPhoto? {
        val e = champImage ?: return null
        /* L'équivalence est donnée dans le sens du capteur : son grand côté
           est la largeur d'une photo couchée, la hauteur d'une photo debout. */
        return if (couche) fr.cellule.core.ChampPhoto(e.angleHorizontal, e.angleVertical)
        else fr.cellule.core.ChampPhoto(e.angleVertical, e.angleHorizontal)
    }

    /** Libellé de la caméra qui tourne, pour le noter avec le plan. */
    fun libelleCameraActive(): String {
        val c = cameras.firstOrNull { it.cle == cameraActive }
        val e = champImage
        return listOfNotNull(
            if (e != null) "équivalent 24×36 ${Math.round(e.equivalentGrandCote)} mm (grand côté), " +
                "${Math.round(e.equivalentDiagonal)} mm (diagonale)"
            else c?.equivalent?.let { "équivalent ${Math.round(it)} mm (diagonale)" },
            focaleDeclaree?.let { "focale réelle ${String.format(Locale.FRANCE, "%.2f", it)} mm" },
            if (Math.abs(zoomApplique - 1.0) > 0.02) "zoom ×" + String.format(Locale.FRANCE, "%.2f", zoomApplique) else null,
            if (etalonnage != 0.0) "étalonnage " + String.format(Locale.FRANCE, "%+.1f", etalonnage * 100) + " %" else null
        ).joinToString(" · ")
    }

    /**
     * Prend la photo du plan en pleine définition et la range dans la galerie,
     * album « Cellule ». [rotationCible] est la tenue du téléphone
     * (Surface.ROTATION_0, _90 ou _270) : la photo sort dans le bon sens.
     * Rend l'adresse de la photo, ou la raison de l'échec.
     */
    fun capturer(rotationCible: Int, surResultat: (Uri?, String?) -> Unit) {
        val capture = captureImage
        if (capture == null) {
            surResultat(null, "Ce téléphone ne laisse pas prendre la photo pendant la mesure.")
            return
        }
        try {
            capture.targetRotation = rotationCible
            val nom = "Cellule_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".jpg"
            val valeurs = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, nom)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Cellule")
                } else {
                    @Suppress("DEPRECATION")
                    val dossier = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Cellule"
                    )
                    dossier.mkdirs()
                    put(MediaStore.MediaColumns.DATA, File(dossier, nom).absolutePath)
                }
            }
            val options = ImageCapture.OutputFileOptions.Builder(
                contexte.contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, valeurs
            ).build()
            capture.takePicture(
                options,
                ContextCompat.getMainExecutor(contexte),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(resultat: ImageCapture.OutputFileResults) {
                        surResultat(resultat.savedUri, if (resultat.savedUri == null) "La photo est enregistrée, mais la galerie n'a pas rendu son adresse." else null)
                    }

                    override fun onError(e: ImageCaptureException) {
                        surResultat(null, "La photo n'a pas pu être enregistrée dans la galerie.")
                    }
                }
            )
        } catch (e: Exception) {
            surResultat(null, "La photo n'a pas pu être prise.")
        }
    }

    /**
     * Un objectif imposé peut refuser la configuration après coup (trop de
     * flux pour lui seul) : la caméra le signale par son état. On retente
     * sans la photo pleine définition, puis on revient à la principale.
     */
    private fun surveillerObjectif(cam: Camera, proprietaire: LifecycleOwner, physique: String?) {
        try {
            cam.cameraInfo.cameraState.removeObservers(proprietaire)
            if (physique == null) return
            /* L'état est collant : le dernier connu revient aussitôt, erreur
               comprise. Seul un état nouveau compte. */
            val dejaLa = cam.cameraInfo.cameraState.value
            cam.cameraInfo.cameraState.observe(proprietaire) { etat ->
                if (etat === dejaLa || etat.error == null || physiqueActive != physique) return@observe
                if (!physiqueSansCapture) {
                    physiqueSansCapture = true
                    avisCamera = "Cet objectif ne tient pas la photo pleine définition en même temps : la capture de plan est coupée sur lui."
                } else {
                    cameraChoisie = null
                    physiqueSansCapture = false
                    avisCamera = "Ce téléphone refuse d'ouvrir cet objectif seul : retour à la caméra principale."
                }
                relancer()
            }
        } catch (e: Exception) {
            /* Sans surveillance, une erreur restera visible à l'écran. */
        }
    }

    /** Un module d'après ses caractéristiques, ou null s'il ne sait pas faire d'image (capteur de profondeur). */
    private fun module(id: String, physique: String?, car: CameraCharacteristics, logique: Boolean): ModuleCamera? {
        val capacites = car.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
        if (capacites.isNotEmpty() &&
            CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE !in capacites
        ) return null
        val focale = car.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            ?.firstOrNull()?.toDouble()?.takeIf { it > 0.0 } ?: return null
        val taille = car.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val matrice = car.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
        val active = car.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
        val equivalent = if (taille != null && taille.width > 0f && taille.height > 0f) {
            val l = ChampTelephone.zoneActiveMm(taille.width.toDouble(), matrice?.width ?: 0, active?.width() ?: 0)
            val h = ChampTelephone.zoneActiveMm(taille.height.toDouble(), matrice?.height ?: 0, active?.height() ?: 0)
            Focales.equivalence(Cadre(l, h), focale).equivalentDiagonal
        } else null
        val fixe = car.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) == 0f
        val mono = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MONOCHROME in capacites
        return ModuleCamera(id, physique, focale, equivalent, fixe, mono, logique)
    }

    private fun estLogique(car: CameraCharacteristics): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            (car.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0))
                .contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA) &&
            car.physicalCameraIds.size > 1

    /**
     * Les modules arrière que l'appli peut ouvrir : les caméras publiques, et
     * les objectifs regroupés derrière une caméra logique (Android 9 et plus).
     * Beaucoup de téléphones cachent leurs modules secondaires aux applications
     * tierces : on ne montre que ce que le système veut bien exposer.
     */
    private fun recenser(provider: ProcessCameraProvider): List<CameraTelephone> {
        val gestionnaire = gestionnaireCameras
        val trouves = mutableListOf<ModuleCamera>()
        provider.availableCameraInfos.forEach { info ->
            try {
                val c2 = Camera2CameraInfo.from(info)
                val id = c2.cameraId
                val car = gestionnaire?.getCameraCharacteristics(id) ?: return@forEach
                if (car.get(CameraCharacteristics.LENS_FACING) != CameraMetadata.LENS_FACING_BACK) return@forEach
                val logique = estLogique(car)
                module(id, null, car, logique)?.let { trouves += it }
                if (logique && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    car.physicalCameraIds.forEach { p ->
                        try {
                            module(id, p, gestionnaire.getCameraCharacteristics(p), false)?.let { trouves += it }
                        } catch (e: Exception) {
                            /* Objectif annoncé mais illisible : on le laisse. */
                        }
                    }
                }
            } catch (e: Exception) {
                /* Une caméra illisible n'empêche pas les autres. */
            }
        }
        return ModulesCamera.ranger(trouves)
    }

    /**
     * Tout ce que le système dit de ses caméras, pour comprendre ce qu'on
     * peut ouvrir. On essaie aussi les numéros qu'il ne liste pas : certains
     * téléphones y cachent leurs modules secondaires. Appel lent (plusieurs
     * dizaines de questions au système) : hors du fil principal.
     */
    fun diagnosticCameras(): List<LigneCamera> {
        val gestionnaire = gestionnaireCameras ?: return listOf(LigneCamera("Caméras", "Service caméra indisponible.", false))
        val lignes = mutableListOf<LigneCamera>()
        val connus = mutableSetOf<String>()
        val listees = try {
            gestionnaire.cameraIdList.toList()
        } catch (e: Exception) {
            emptyList()
        }
        val ouvrables = cameras.map { it.cle }.toSet()
        listees.forEach { id ->
            connus += id
            val car = try {
                gestionnaire.getCameraCharacteristics(id)
            } catch (e: Exception) {
                null
            } ?: return@forEach
            val logique = estLogique(car)
            val physiques = if (logique && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) car.physicalCameraIds.toList() else emptyList()
            val zoom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                car.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)?.let {
                    "zoom ×" + nombre(it.lower.toDouble(), 1) + " à ×" + nombre(it.upper.toDouble(), 1)
                }
            } else null
            lignes += LigneCamera(
                "Caméra $id · ${face(car)}" + if (logique) " · logique" else "",
                listOfNotNull(
                    resume(car),
                    zoom,
                    if (physiques.isNotEmpty()) "regroupe les objectifs " + physiques.joinToString(", ") else null
                ).joinToString(" · "),
                id in ouvrables
            )
            physiques.forEach { p ->
                connus += p
                val cp = try {
                    gestionnaire.getCameraCharacteristics(p)
                } catch (e: Exception) {
                    null
                }
                lignes += LigneCamera(
                    "  Objectif $p, dans la caméra $id",
                    cp?.let { resume(it) } ?: "illisible",
                    ouvrables.contains("$id/$p")
                )
            }
        }
        val essais = (0..20).map { it.toString() } + (60..63).map { it.toString() } + (100..103).map { it.toString() }
        val caches = mutableListOf<String>()
        essais.filter { it !in connus }.forEach { id ->
            val car = try {
                gestionnaire.getCameraCharacteristics(id)
            } catch (e: Exception) {
                null
            } ?: return@forEach
            caches += id
            lignes += LigneCamera("Caméra $id · ${face(car)} · non listée", resume(car), false)
        }
        lignes += LigneCamera(
            "Numéros essayés hors de la liste",
            "${essais.count { it !in connus }} essayés : " +
                if (caches.isEmpty()) "le système n'en montre aucun." else "il répond pour " + caches.joinToString(", ") + ".",
            false
        )
        return lignes
    }

    private fun face(car: CameraCharacteristics): String = when (car.get(CameraCharacteristics.LENS_FACING)) {
        CameraMetadata.LENS_FACING_BACK -> "arrière"
        CameraMetadata.LENS_FACING_FRONT -> "avant"
        else -> "externe"
    }

    private fun nombre(x: Double, decimales: Int): String = String.format(Locale.FRANCE, "%.${decimales}f", x)

    private fun resume(car: CameraCharacteristics): String {
        val capacites = car.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
        val image = capacites.isEmpty() || CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE in capacites
        val focales = car.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
        val taille = car.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val matrice = car.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
        val eq = module("?", null, car, false)?.equivalent
        return listOfNotNull(
            focales?.takeIf { it.isNotEmpty() }?.joinToString(" / ", prefix = "focale ", postfix = " mm") { nombre(it.toDouble(), 2) },
            eq?.let { "≈ ${Math.round(it)} mm éq. (diagonale)" },
            taille?.let { "capteur " + nombre(it.width.toDouble(), 2) + " × " + nombre(it.height.toDouble(), 2) + " mm" },
            matrice?.let { nombre(it.width.toDouble() * it.height / 1e6, 0) + " Mpx" },
            if (car.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) == 0f) "mise au point fixe" else null,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MONOCHROME in capacites
            ) "noir et blanc" else null,
            if (!image) "ne fait pas d'image (profondeur)" else null
        ).joinToString(" · ")
    }

    /** Taille physique du capteur et débattement de zoom : invariants de l'appareil. */
    private fun relevePlanFocal(cam: Camera) {
        val id = cameraActive
        val lu = if (id != null) try {
            preferencesChamp.getFloat("etalonnage_$id", 0f).toDouble()
        } catch (e: Exception) {
            0.0
        } else 0.0
        etalonnage = lu
        etalonnageCourant = lu
        try {
            val info = Camera2CameraInfo.from(cam.cameraInfo)
            /* Objectif imposé : ce sont ses caractéristiques à lui qui font le champ. */
            val carObjectif = physiqueActive?.let { gestionnaireCameras?.getCameraCharacteristics(it) }
            fun <T> lire(cle: CameraCharacteristics.Key<T>): T? =
                if (carObjectif != null) carObjectif.get(cle) else info.getCameraCharacteristic(cle)
            val physique = lire(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
            val matrice = lire(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
            val active = lire(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
            zoneActive = active
            focaleAuZoomUn = null
            capteurLargeurMm = 0.0
            capteurHauteurMm = 0.0
            capteurActif = null
            if (physique != null && physique.width > 0f && physique.height > 0f) {
                /* La taille publiée couvre toute la matrice ; l'image n'en lit que la zone active. */
                capteurLargeurMm = ChampTelephone.zoneActiveMm(physique.width.toDouble(), matrice?.width ?: 0, active?.width() ?: 0)
                capteurHauteurMm = ChampTelephone.zoneActiveMm(physique.height.toDouble(), matrice?.height ?: 0, active?.height() ?: 0)
                capteurActif = capteurLargeurMm to capteurHauteurMm
            }
            focalesDeclarees = lire(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                ?.map { it.toDouble() }?.filter { it > 0.0 } ?: emptyList()
            focaleDeclaree = focalesDeclarees.singleOrNull()
            focaleUsine = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && physique != null && matrice != null) {
                lire(CameraCharacteristics.LENS_INTRINSIC_CALIBRATION)
                    ?.firstOrNull()?.toDouble()
                    ?.let { ChampTelephone.focaleEtalonneeMm(it, physique.width.toDouble(), matrice.width) }
            } else null
        } catch (e: Exception) {
            /* Sans ces caractéristiques, l'onglet des focales le dira. */
        }
        if (physiqueActive != null) {
            zoomMinimal = 1f
            zoomMaximal = 1f
            zoomDemande = 1f
            try {
                cam.cameraControl.setZoomRatio(1f)
            } catch (e: Exception) {
                /* Le zoom de la caméra logique ne touche de toute façon pas l'objectif imposé. */
            }
        } else try {
            cam.cameraInfo.zoomState.value?.let {
                zoomMinimal = it.minZoomRatio
                zoomMaximal = it.maxZoomRatio
                zoomDemande = it.zoomRatio
            }
        } catch (e: Exception) {
            zoomMinimal = 1f
            zoomMaximal = 1f
        }
    }

    private fun ouvertureDeLOptique(cam: Camera): Double? = try {
        val p = physiqueActive
        (if (p != null) gestionnaireCameras?.getCameraCharacteristics(p)?.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)
        else Camera2CameraInfo.from(cam.cameraInfo).getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES))
            ?.firstOrNull()?.toDouble()
    } catch (e: Exception) {
        null
    }

    /** Correction d'exposition actuellement demandée à l'appareil, en diaphs. */
    private fun compensation(): Double = try {
        val etat = camera?.cameraInfo?.exposureState
        if (etat != null && etat.isExposureCompensationSupported) {
            etat.exposureCompensationIndex * etat.exposureCompensationStep.toDouble()
        } else 0.0
    } catch (e: Exception) {
        0.0
    }

    @Volatile
    private var derniereLecture = 0L

    private val rappelCapture = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: CaptureRequest,
            result: TotalCaptureResult
        ) {
            if (gele) return
            /* L'aperçu peut tourner à 60 images par seconde : les chiffres,
               eux, n'ont pas besoin de changer plus de dix fois par seconde,
               et chaque mise à jour redessine l'écran. */
            val maintenant = SystemClock.elapsedRealtime()
            if (maintenant - derniereLecture < 100) return
            derniereLecture = maintenant
            /* Le champ d'abord : il ne dépend pas de l'exposition, et un
               téléphone qui tait son temps de pose ne doit pas le priver de cadres. */
            val champ = calculeChamp(result)
            if (champ != null) principal.post {
                equivalence = champ.cadre
                champImage = champ.image
                zoomApplique = champ.zoom
                focaleDeclaree = champ.focale
            }
            /* Objectif imposé : son exposition à lui, quand le téléphone la détaille. */
            val objectif = resultatPhysique(result)
            val temps = objectif?.get(CaptureResult.SENSOR_EXPOSURE_TIME)
                ?: result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: return
            val sensibilite = objectif?.get(CaptureResult.SENSOR_SENSITIVITY)
                ?: result.get(CaptureResult.SENSOR_SENSITIVITY) ?: return
            val ouverture = (objectif?.get(CaptureResult.LENS_APERTURE) ?: result.get(CaptureResult.LENS_APERTURE))
                ?.toDouble() ?: ouvertureParDefaut

            /* Certains appareils appliquent un gain numérique supplémentaire
               après dématriçage : il compte comme de la sensibilité. */
            val amplification = result.get(CaptureResult.CONTROL_POST_RAW_SENSITIVITY_BOOST) ?: 100
            val isoEffectif = (sensibilite * amplification / 100).coerceAtLeast(1)

            /* Seuls deux états signifient que l'exposition bouge encore. Tous
               les autres sont calés — y compris FLASH_REQUIRED, qui veut dire
               « convergé, mais un flash aiderait » et qui est l'état permanent
               en intérieur. Énumérer les états instables plutôt que les stables
               évite de rejeter à tort tout ce qu'on n'avait pas prévu. */
            val etatAe = result.get(CaptureResult.CONTROL_AE_STATE)
            val stable = etatAe != CaptureResult.CONTROL_AE_STATE_SEARCHING &&
                etatAe != CaptureResult.CONTROL_AE_STATE_PRECAPTURE

            val lecture = ExpositionCamera(ouverture, temps, isoEffectif, compensation())
            principal.post {
                if (!gele) {
                    exposition = lecture
                    aeStable = stable
                }
            }
        }
    }

    /** Ce qu'une image dit de son champ : avec le ratio choisi, sans, et le zoom appliqué. */
    private class LectureChamp(val cadre: Equivalence, val image: Equivalence, val zoom: Double, val focale: Double)

    /**
     * La focale du zoom 1, la zone active du capteur et la part qu'en montre
     * l'image donnent l'angle de champ ; le reste n'est que géométrie.
     * Voir [ChampTelephone] pour les pièges qu'on évite ici.
     */
    private fun calculeChamp(result: TotalCaptureResult): LectureChamp? {
        if (capteurLargeurMm <= 0.0 || capteurHauteurMm <= 0.0) return null
        /* Objectif imposé : sa propre image, son propre recadrage, pas de zoom. */
        val imposee = physiqueActive != null
        val source: CaptureResult = resultatPhysique(result) ?: result
        val lue = if (imposee && source === result) null
        else source.get(CaptureResult.LENS_FOCAL_LENGTH)?.toDouble()?.takeIf { it > 0.0 }
        val rapportZoom = if (!imposee && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
            result.get(CaptureResult.CONTROL_ZOOM_RATIO)?.toDouble() else null
        if (lue != null && (rapportZoom == null || Math.abs(rapportZoom - 1.0) < 0.005)) focaleAuZoomUn = lue
        val focale = focaleAuZoomUn ?: focalesDeclarees.firstOrNull()?.takeIf { imposee || focalesDeclarees.size == 1 }
            ?: lue ?: return null
        val active = zoneActive
        val recadrage = if (imposee && source === result) null else source.get(CaptureResult.SCALER_CROP_REGION)
        val fl = if (recadrage != null && active != null && active.width() > 0)
            recadrage.width().toDouble() / active.width() else 1.0
        val fh = if (recadrage != null && active != null && active.height() > 0)
            recadrage.height().toDouble() / active.height() else 1.0
        val fraction = ChampTelephone.fractionVue(fl, fh, rapportZoom)
        val image = ChampTelephone.equivalence(
            focale, capteurLargeurMm, capteurHauteurMm, fraction,
            (rapportFluxApercu ?: rapportCapteur).toDouble(), etalonnageCourant
        )
        val ratio = ratioSortie
        /* Le ratio se découpe dans l'image affichée, dans le sens de l'écran. */
        val cadre = if (ratio == null) image else Focales.equivalence(
            Focales.cadreUtile(
                image.cadre.largeurMm, image.cadre.hauteurMm, 1.0, 1.0,
                ChampTelephone.rapportDansLeSensDuCapteur(ratio, imageTournee)
            ),
            image.focaleReelleMm
        )
        return LectureChamp(cadre, image, 1.0 / fraction.coerceIn(0.001, 4.0), focale)
    }

    private fun analyser(image: ImageProxy) {
        try {
            if (gele) return
            val plan = image.planes[0]
            val tampon = plan.buffer
            val octets = ByteArray(tampon.remaining())
            tampon.get(octets)

            val rotation = image.imageInfo.rotationDegrees
            val (x, y) = Reperes.ecranVersCapteur(cibleU, cibleV, rotation)
            val resultat = decodeur.analyser(
                luma = octets,
                largeur = image.width,
                hauteur = image.height,
                rowStride = plan.rowStride,
                pixelStride = plan.pixelStride,
                centreX = x,
                centreY = y,
                rayonRelatif = rayon
            )
            rapportCapteur = image.width.toFloat() / image.height.toFloat()
            imageTournee = rotation % 180 == 90
            /* Le cadre de l'aperçu prend les proportions de l'image affichée.
               Si l'aperçu n'a pas celles de l'analyse (rare), c'est l'aperçu qui
               gagne : les cadres dessinés dessus doivent tomber juste. */
            val brut = rapportFluxApercu ?: rapportCapteur
            val rapport = if (rotation % 180 == 90) 1f / brut else brut
            val diag = Diagnostic(
                largeur = image.width,
                hauteur = image.height,
                pasDeLigne = plan.rowStride,
                pasDePixel = plan.pixelStride,
                octets = octets.size,
                rotation = rotation,
                cibleCapteurX = x,
                cibleCapteurY = y,
                echantillons = resultat.echantillons
            )
            principal.post {
                if (!gele) {
                    rotationAnalyse = rotation
                    rapportApercu = rapport
                    spot = resultat
                    diagnostic = diag
                }
            }
            analyserOutils(octets, image.width, image.height, plan.rowStride, plan.pixelStride, rotation)
        } catch (e: Exception) {
            /* Une image ratée n'est pas une panne : la suivante arrive. */
        } finally {
            image.close()
        }
    }

    /**
     * Faux contraste, zébras, histogramme, forme d'onde. Rien ne se calcule
     * tant qu'aucun outil n'est allumé, et jamais plus de huit fois par
     * seconde : c'est assez pour l'œil, et ça ménage la batterie.
     */
    private fun analyserOutils(
        octets: ByteArray, largeur: Int, hauteur: Int, pasDeLigne: Int, pasDePixel: Int, rotation: Int
    ) {
        val actifs = outilsActifs
        if (actifs.isEmpty()) return
        val maintenant = SystemClock.elapsedRealtime()
        if (maintenant - dernierOutil < 125) return
        dernierOutil = maintenant

        val grille = OutilsImage.grille(
            octets, largeur, hauteur, pasDeLigne, pasDePixel, rotation, plageVideo, grandCote = 160
        )
        var nouveauCalque: ImageBitmap? = null
        if (OutilImage.FAUX_CONTRASTE in actifs || OutilImage.ZEBRAS in actifs) {
            val couleurs = if (OutilImage.FAUX_CONTRASTE in actifs) OutilsImage.fauxContraste(grille)
            else IntArray(grille.largeur * grille.hauteur)
            if (OutilImage.ZEBRAS in actifs) {
                val rayures = OutilsImage.zebras(grille, seuilsZebras)
                for (i in rayures.indices) if (rayures[i] != OutilsImage.TRANSPARENT) couleurs[i] = rayures[i]
            }
            nouveauCalque = Bitmap.createBitmap(couleurs, grille.largeur, grille.hauteur, Bitmap.Config.ARGB_8888)
                .asImageBitmap()
        }
        val nouvelHistogramme =
            if (OutilImage.HISTOGRAMME in actifs) OutilsImage.histogramme(grille, CLASSES_HISTOGRAMME) else null
        var nouvelleOnde: ImageBitmap? = null
        if (OutilImage.FORME_ONDE in actifs) {
            val comptes = OutilsImage.formeDOnde(grille, COLONNES_ONDE, NIVEAUX_ONDE)
            /* Une colonne de l'image tombe sur quelques niveaux : dès qu'un
               niveau rassemble un huitième de la colonne, il est pleinement lumineux. */
            val plein = maxOf(1, grille.hauteur * grille.largeur / COLONNES_ONDE / 8)
            val pixels = IntArray(comptes.size) { i ->
                val alpha = (comptes[i] * 255 / plein).coerceIn(0, 255)
                (alpha shl 24) or 0x00F3EEE6
            }
            nouvelleOnde = Bitmap.createBitmap(pixels, COLONNES_ONDE, NIVEAUX_ONDE, Bitmap.Config.ARGB_8888)
                .asImageBitmap()
        }
        principal.post {
            val encore = outils
            if (OutilImage.FAUX_CONTRASTE in encore || OutilImage.ZEBRAS in encore) calque = nouveauCalque
            if (OutilImage.HISTOGRAMME in encore) histogramme = nouvelHistogramme
            if (OutilImage.FORME_ONDE in encore) onde = nouvelleOnde
        }
    }

    companion object {
        const val CLASSES_HISTOGRAMME = 64
        const val COLONNES_ONDE = 96
        const val NIVEAUX_ONDE = 51
    }
}
