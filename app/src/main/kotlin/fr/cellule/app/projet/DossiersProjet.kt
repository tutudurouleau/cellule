package fr.cellule.app.projet

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.location.LocationManager
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import fr.cellule.app.Corps
import fr.cellule.app.Detail
import fr.cellule.app.Interligne
import fr.cellule.app.Reglages
import fr.cellule.app.ecrans.BoutonPlat
import fr.cellule.app.ecrans.Carte
import fr.cellule.app.ecrans.Champ
import fr.cellule.app.ecrans.FenetreCarte
import fr.cellule.app.ecrans.LigneBoutons
import fr.cellule.core.reseau.Document
import fr.cellule.core.reseau.DossierPartage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.SecureRandom

/*
 * Un dossier du projet : notes, photos de repérage, lieux. Les photos sont
 * réduites (1600 px de grand côté) avant de partir : assez pour un repérage,
 * assez léger pour le Bluetooth.
 */

private fun nouvelleCle(): String = DossierPartage.PREFIXE + System.currentTimeMillis().toString(36) +
    "-" + fr.cellule.core.reseau.Empreintes.hex(ByteArray(3).also { SecureRandom().nextBytes(it) })

/** Une photo prête à partir : réduite, redressée, en JPEG. */
private fun preparerPhoto(contexte: Context, uri: Uri): ByteArray? = runCatching {
    val r = contexte.contentResolver
    val bornes = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bornes) }
    val grand = maxOf(bornes.outWidth, bornes.outHeight)
    if (grand <= 0) return null
    var echantillon = 1
    while (grand / (echantillon * 2) >= 1600) echantillon *= 2
    val brute = r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = echantillon }) } ?: return null
    val rotation = runCatching {
        r.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
    }.getOrDefault(0f)
    val f = minOf(1f, 1600f / maxOf(brute.width, brute.height))
    val m = Matrix().apply {
        if (f < 1f) postScale(f, f)
        if (rotation != 0f) postRotate(rotation)
    }
    val image = if (f < 1f || rotation != 0f) Bitmap.createBitmap(brute, 0, 0, brute.width, brute.height, m, true) else brute
    ByteArrayOutputStream().also { image.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
}.getOrNull()

/** Une vignette d'une photo du projet, chargée hors du fil de l'écran. */
@Composable
internal fun VignetteProjet(nomBlob: String, modifier: Modifier, tailleMax: Int = 900) {
    var image by remember(nomBlob) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(nomBlob, Reseau.fichiersRecus) {
        if (image != null) return@LaunchedEffect
        image = withContext(Dispatchers.IO) {
            val f = Reseau.fichier(nomBlob) ?: return@withContext null
            runCatching {
                val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.path, b)
                var s = 1
                while (maxOf(b.outWidth, b.outHeight) / (s * 2) >= tailleMax) s *= 2
                BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })?.asImageBitmap()
            }.getOrNull()
        }
    }
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        val i = image
        if (i != null) Image(i, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Text("Photo en route…", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun PageDossier(doc: Document, reglages: Reglages, retour: () -> Unit) {
    val contexte = LocalContext.current
    val portee = rememberCoroutineScope()
    val elements = DossierPartage.elements(doc)
    var edition by remember { mutableStateOf<DossierPartage.Element?>(null) }
    var carte by remember { mutableStateOf(false) }
    var occupe by remember { mutableStateOf(false) }
    var renommer by remember { mutableStateOf(false) }
    var supprimer by remember { mutableStateOf(false) }

    fun ajouterPhoto(uri: Uri) {
        occupe = true
        portee.launch {
            val nom = withContext(Dispatchers.IO) { preparerPhoto(contexte, uri)?.let { Reseau.ajouterFichier(it) } }
            occupe = false
            if (nom != null) {
                val e = DossierPartage.Element(nouvelleCle(), DossierPartage.Genre.PHOTO, "", "", nom, null, null, System.currentTimeMillis(), Reseau.appareil)
                Reseau.ecrire(doc.id, mapOf(e.cle to DossierPartage.champs(e)))
                edition = e
            }
        }
    }
    val fichierPhoto = remember { File(contexte.cacheDir, "images/reperage.jpg") }
    val prise = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) ajouterPhoto(Uri.fromFile(fichierPhoto)) }
    val galerie = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) ajouterPhoto(uri) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) {
            fichierPhoto.parentFile?.mkdirs()
            prise.launch(FileProvider.getUriForFile(contexte, contexte.packageName + ".partage", fichierPhoto))
        }
    }

    TitrePage(doc.titre) { retour() }
    Carte {
        LigneBoutons {
            BoutonPlat("Photo", accent = true, modifier = Modifier.weight(1f)) {
                if (ContextCompat.checkSelfPermission(contexte, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    fichierPhoto.parentFile?.mkdirs()
                    prise.launch(FileProvider.getUriForFile(contexte, contexte.packageName + ".partage", fichierPhoto))
                } else camera.launch(Manifest.permission.CAMERA)
            }
            BoutonPlat("Galerie", modifier = Modifier.weight(1f)) { galerie.launch("image/*") }
        }
        Spacer(Modifier.height(Interligne))
        LigneBoutons {
            BoutonPlat("Note", modifier = Modifier.weight(1f)) {
                edition = DossierPartage.Element(nouvelleCle(), DossierPartage.Genre.NOTE, "", "", "", null, null, System.currentTimeMillis(), Reseau.appareil)
            }
            BoutonPlat("Lieu", modifier = Modifier.weight(1f)) { carte = true }
        }
        if (occupe) Text("Préparation de la photo…", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(Interligne))
        LigneBoutons {
            BoutonPlat("Renommer", modifier = Modifier.weight(1f)) { renommer = true }
            BoutonPlat("Supprimer", modifier = Modifier.weight(1f)) { supprimer = true }
        }
    }
    if (elements.isEmpty()) {
        Carte { Text("Vide pour l'instant : une photo, une note ou un lieu, et toute l'équipe le voit.", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    elements.forEach { e ->
        Carte(modifier = Modifier.clickable { edition = e }) {
            if (e.blob.isNotBlank()) {
                VignetteProjet(e.blob, Modifier.fillMaxWidth().aspectRatio(4f / 3f))
                Spacer(Modifier.height(8.dp))
            }
            if (e.titre.isNotBlank()) Text(e.titre, style = Corps.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
            if (e.texte.isNotBlank()) Text(e.texte, style = Corps, color = MaterialTheme.colorScheme.onSurface)
            if (e.latitude != null && e.longitude != null) {
                Text(
                    "Ouvrir le lieu (${"%.5f".format(java.util.Locale.US, e.latitude)}, ${"%.5f".format(java.util.Locale.US, e.longitude)}) ↗",
                    style = Detail, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp).clickable {
                        val geo = Uri.parse("geo:${e.latitude},${e.longitude}?q=${e.latitude},${e.longitude}(${Uri.encode(e.titre.ifBlank { "Lieu" })})")
                        runCatching { contexte.startActivity(Intent(Intent.ACTION_VIEW, geo)) }
                    }
                )
            }
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                PointCouleur(Reseau.couleurDe(e.auteur), 9.dp)
                Spacer(Modifier.width(6.dp))
                Text(e.genre.libelle + " · " + Reseau.nomDe(e.auteur) + " · " + quand(e.date), style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    edition?.let { e -> EditionElement(e, { edition = null }) { maj ->
        if (maj == null) Reseau.ecrire(doc.id, mapOf(e.cle to null))
        else Reseau.ecrire(doc.id, mapOf(e.cle to DossierPartage.champs(maj)))
        edition = null
    } }
    if (carte) {
        val depart = remember { dernierePosition(contexte) }
        FenetreCarte(depart?.first ?: 48.8566, depart?.second ?: 2.3522, onFermer = { carte = false }) { lat, lon ->
            carte = false
            edition = DossierPartage.Element(nouvelleCle(), DossierPartage.Genre.LIEU, "", "", "", lat, lon, System.currentTimeMillis(), Reseau.appareil)
        }
    }
    if (renommer) {
        var n by remember { mutableStateOf(doc.titre) }
        AlertDialog(
            onDismissRequest = { renommer = false },
            title = { Text("Renommer le dossier") },
            text = { Champ(n, "Nom", Modifier.fillMaxWidth()) { n = it } },
            confirmButton = {
                TextButton(onClick = {
                    Reseau.ecrire(doc.id, mapOf(Document.META to DossierPartage.meta(n)))
                    renommer = false
                }) { Text("Renommer") }
            },
            dismissButton = { TextButton(onClick = { renommer = false }) { Text("Annuler") } }
        )
    }
    if (supprimer) {
        AlertDialog(
            onDismissRequest = { supprimer = false },
            title = { Text("Supprimer « ${doc.titre} » ?") },
            text = { Text("Le dossier disparaît pour toute l'équipe.", style = Corps) },
            confirmButton = {
                TextButton(onClick = {
                    Reseau.ecrire(doc.id, mapOf(Document.META to null))
                    supprimer = false
                    retour()
                }) { Text("Supprimer", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { supprimer = false }) { Text("Annuler") } }
        )
    }
}

@Composable
private fun EditionElement(e: DossierPartage.Element, fermer: () -> Unit, surFin: (DossierPartage.Element?) -> Unit) {
    var titre by remember(e.cle) { mutableStateOf(e.titre) }
    var texte by remember(e.cle) { mutableStateOf(e.texte) }
    var effacer by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = fermer,
        title = { Text(e.genre.libelle) },
        text = {
            Column {
                if (e.blob.isNotBlank()) {
                    VignetteProjet(e.blob, Modifier.fillMaxWidth().height(160.dp), 600)
                    Spacer(Modifier.height(8.dp))
                }
                Champ(titre, if (e.genre == DossierPartage.Genre.LIEU) "Nom du lieu" else "Titre", Modifier.fillMaxWidth()) { titre = it }
                Spacer(Modifier.height(8.dp))
                Champ(texte, "Notes", Modifier.fillMaxWidth().height(120.dp), surUneLigne = false) { texte = it }
                if (effacer) Text("Touche encore « Retirer » pour l'enlever du dossier, pour tout le monde.", style = Detail, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = { TextButton(onClick = { surFin(e.copy(titre = titre.trim(), texte = texte.trim())) }) { Text("Enregistrer") } },
        dismissButton = {
            TextButton(onClick = { if (effacer) surFin(null) else effacer = true }) { Text("Retirer", color = MaterialTheme.colorScheme.error) }
        }
    )
}

/** La dernière position connue du téléphone, si la permission est donnée. */
private fun dernierePosition(contexte: Context): Pair<Double, Double>? {
    if (ContextCompat.checkSelfPermission(contexte, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(contexte, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
    ) return null
    val lm = contexte.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    return runCatching {
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { lm.getLastKnownLocation(it) }
            .maxByOrNull { it.time }
            ?.let { it.latitude to it.longitude }
    }.getOrNull()
}
