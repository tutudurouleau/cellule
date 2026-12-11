package fr.cellule.app.ecrans

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import fr.cellule.app.Detail
import fr.cellule.app.mesure.LigneCamera
import fr.cellule.app.mesure.MoteurCamera
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Les modules photo du téléphone, à choisir : « Auto » (la caméra qui passe
 * d'un objectif à l'autre avec le zoom), puis chaque objectif que le système
 * laisse ouvrir, du plus large au plus long.
 */
@Composable
fun ChoixModules(moteur: MoteurCamera, avecExplication: Boolean = true) {
    val modules = moteur.cameras
    if (modules.size > 1) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            modules.forEach { m ->
                Pastille(m.libelle, accent = m.cle == moteur.cameraActive) { moteur.choisirCamera(m.cle) }
            }
        }
        if (avecExplication) {
            Text(
                "Focales équivalentes 24×36 de chaque module (sur la diagonale, comme les fiches techniques), d'après ce que le téléphone déclare. " +
                    (if (modules.any { it.logique }) "« Auto » passe d'un objectif à l'autre avec le zoom ; un objectif choisi seul n'a pas de zoom. " else "") +
                    "En mode recadré, choisis le module dont la focale est juste en dessous de celle que tu simules.",
                style = Detail,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    } else if (avecExplication) {
        Text(
            "Ce téléphone ne montre qu'une caméra arrière aux applications" +
                (modules.firstOrNull()?.equivalent?.let { " (équivalent ${Math.round(it)} mm)" } ?: "") +
                ". Le diagnostic ci-dessous dit exactement ce qu'il laisse voir.",
            style = Detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    if (moteur.avisCamera.isNotBlank()) {
        Text(moteur.avisCamera, style = Detail, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp))
    }
}

/**
 * Ce que le système dit de toutes ses caméras, listées ou non. De quoi savoir
 * si un module manque parce que Cellule l'ignore, ou parce que le téléphone
 * le réserve à son appli photo.
 */
@Composable
fun DiagnosticCameras(moteur: MoteurCamera) {
    var ouvert by remember { mutableStateOf(false) }
    var lignes by remember { mutableStateOf<List<LigneCamera>?>(null) }
    LaunchedEffect(ouvert) {
        if (ouvert && lignes == null) {
            lignes = withContext(Dispatchers.IO) {
                try {
                    moteur.diagnosticCameras()
                } catch (e: Exception) {
                    listOf(LigneCamera("Diagnostic", "Le système n'a pas répondu.", false))
                }
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    Pastille(if (ouvert) "Replier le diagnostic" else "Diagnostic des caméras", accent = ouvert) { ouvert = !ouvert }
    if (!ouvert) return
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        val liste = lignes
        if (liste == null) {
            Text("Interrogation du système…", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        liste.forEach { l ->
            Ligne(l.titre, if (l.utilisable) "ouvrable" else "", l.detail, accent = l.utilisable)
        }
        val arriere = liste.count { it.titre.contains("arrière") && !it.titre.contains("non listée") }
        val caches = liste.any { it.titre.contains("non listée") }
        Spacer(Modifier.height(6.dp))
        Text(
            when {
                caches -> "Le système répond pour des caméras qu'il ne liste pas : elles existent, mais une appli ordinaire ne peut pas les ouvrir par la voie normale. Envoie cette page à Claude : il saura si une autre voie est possible."
                moteur.cameras.size <= 1 && arriere <= 1 -> "Une seule caméra arrière est montrée, et aucun objectif n'est regroupé derrière. Sur beaucoup de Xiaomi, le système réserve les modules secondaires à l'appli photo de la marque et à une liste d'applis autorisées : aucune autre appli ne peut les ouvrir, Cellule comprise. Le zoom reste possible, sur le module principal."
                else -> "Les lignes « ouvrable » sont proposées au-dessus. Une caméra arrière non ouvrable ne sait pas faire d'image (profondeur) ou refuse de s'ouvrir seule."
            },
            style = Detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
