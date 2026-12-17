package fr.cellule.app.projet

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import fr.cellule.app.Aiguillage
import fr.cellule.app.Corps
import fr.cellule.app.DepotCinema
import fr.cellule.app.Detail
import fr.cellule.app.Gouttiere
import fr.cellule.app.Interligne
import fr.cellule.app.PlansSol
import fr.cellule.app.Reglages
import fr.cellule.app.TitreCarte
import fr.cellule.app.ZoneNavFlottante
import fr.cellule.app.ecrans.BoutonPlat
import fr.cellule.app.ecrans.Carte
import fr.cellule.app.ecrans.Champ
import fr.cellule.app.ecrans.Depliable
import fr.cellule.app.ecrans.EditeurPlanSol
import fr.cellule.app.ecrans.LigneBoutons
import fr.cellule.app.ecrans.Onglets
import fr.cellule.app.ecrans.Pastille
import fr.cellule.app.sol.ScannerQr
import fr.cellule.app.sol.qr
import fr.cellule.core.reseau.DossierPartage
import fr.cellule.core.reseau.FilPartage
import fr.cellule.core.reseau.Invitation
import fr.cellule.core.reseau.PlanPartage
import fr.cellule.core.reseau.Presence
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * L'écran Projet : le réseau du plateau. Créer un projet, y inviter
 * l'équipe par un QR code, voir qui est là, partager les plans de feu, les
 * dossiers de repérage et un fil de messages. Rien ne passe par internet ni
 * par un compte : les téléphones se parlent entre eux.
 */

internal enum class PageProjet(val libelle: String) { PLATEAU("Plateau"), PLANS("Plans"), DOSSIERS("Dossiers"), FIL("Fil") }

@Composable
fun EcranProjet(reglages: Reglages, cinema: DepotCinema) {
    val contexte = LocalContext.current
    remember { Reseau.charger(contexte) }
    var page by remember { mutableStateOf(PageProjet.PLATEAU) }
    LaunchedEffect(Aiguillage.cible) {
        Aiguillage.prendre("PROJET")?.let { c -> PageProjet.entries.firstOrNull { it.name == c }?.let { page = it } }
    }
    var planOuvert by remember { mutableStateOf<Long?>(null) }
    if (Reseau.actif == null) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = ZoneNavFlottante)) {
            SansProjet()
        }
        return
    }
    val defilement = rememberScrollState()
    LaunchedEffect(page) { defilement.scrollTo(0) }
    Column(Modifier.fillMaxSize()) {
        Onglets(PageProjet.entries.toList(), page, { it.libelle }) { page = it }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(defilement).padding(bottom = ZoneNavFlottante)) {
            Spacer(Modifier.height(6.dp))
            when (page) {
                PageProjet.PLATEAU -> PagePlateau()
                PageProjet.PLANS -> PagePlans { planOuvert = it }
                PageProjet.DOSSIERS -> PageDossiers(reglages)
                PageProjet.FIL -> PageFil()
            }
        }
    }
    planOuvert?.let { id -> EditeurPlanSol(id, reglages, cinema) { planOuvert = null } }
}

/* ── Petits morceaux ────────────────────────────────────────────────────── */

@Composable
internal fun PointCouleur(couleur: Long, taille: Dp = 12.dp) {
    Box(Modifier.size(taille).clip(CircleShape).background(Color(couleur)))
}

private val heureCourte = SimpleDateFormat("HH:mm", Locale.FRANCE)
private val dateCourte = SimpleDateFormat("d MMM, HH:mm", Locale.FRANCE)

internal fun quand(ms: Long): String {
    val maintenant = System.currentTimeMillis()
    return if (maintenant - ms < 20 * 3600_000L) heureCourte.format(Date(ms)) else dateCourte.format(Date(ms))
}

@Composable
private fun ChoixCouleur(actuelle: Long, surChoix: (Long) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Reseau.COULEURS.forEach { c ->
            Box(
                Modifier
                    .size(if (c == actuelle) 30.dp else 24.dp)
                    .clip(CircleShape)
                    .background(Color(c))
                    .clickable { surChoix(c) }
            )
        }
    }
}

@Composable
private fun Identite() {
    var nom by remember { mutableStateOf(Reseau.nom) }
    Champ(nom, "Ton prénom (ce que les autres voient)", Modifier.fillMaxWidth()) {
        nom = it
        Reseau.changerIdentite(it, Reseau.couleur)
    }
    Spacer(Modifier.height(Interligne))
    Text("Ta couleur sur le plan", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
    ChoixCouleur(Reseau.couleur) { Reseau.changerIdentite(nom, it) }
}

/** Scanner un QR code d'invitation, ou coller son texte. */
@Composable
private fun Rejoindre(surRejoint: () -> Unit) {
    val contexte = LocalContext.current
    var mode by remember { mutableIntStateOf(0) }
    var colle by remember { mutableStateOf("") }
    var erreur by remember { mutableStateOf("") }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) mode = 1 }
    fun essayer(texte: String) {
        val inv = Invitation.lire(texte)
        if (inv == null) {
            erreur = "Ce n'est pas une invitation à un projet Cellule."
            return
        }
        Reseau.rejoindre(inv)
        surRejoint()
    }
    LigneBoutons {
        BoutonPlat("Scanner le QR", accent = mode == 1, modifier = Modifier.weight(1f)) {
            if (ContextCompat.checkSelfPermission(contexte, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) mode = 1
            else permission.launch(Manifest.permission.CAMERA)
        }
        BoutonPlat("Coller le texte", accent = mode == 2, modifier = Modifier.weight(1f)) { mode = 2 }
    }
    when (mode) {
        1 -> {
            Spacer(Modifier.height(Interligne))
            ScannerQr { texte -> if (texte.contains(Invitation.PREFIXE)) essayer(texte) }
            Text("Vise le QR code de l'écran Projet de celui qui t'invite.", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        }
        2 -> {
            Spacer(Modifier.height(Interligne))
            Champ(colle, "L'invitation reçue", Modifier.fillMaxWidth().height(120.dp), surUneLigne = false) { colle = it }
            Spacer(Modifier.height(6.dp))
            BoutonPlat("Rejoindre", actif = colle.isNotBlank(), accent = true, modifier = Modifier.fillMaxWidth()) { essayer(colle) }
        }
    }
    if (erreur.isNotBlank()) Text(erreur, style = Detail, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp))
}

/* ── Sans projet ────────────────────────────────────────────────────────── */

@Composable
private fun SansProjet() {
    var nomProjet by remember { mutableStateOf("") }
    Carte(
        titre = "Le réseau du plateau",
        sousTitre = "Partager les plans de feu en direct, les repérages, les lieux et un fil de messages avec ton équipe. " +
            "Les téléphones se parlent entre eux, sur le même Wi-Fi (ou le partage de connexion de l'un d'eux) " +
            "ou en Bluetooth, et se relaient : deux personnes trop loin l'une de l'autre passent par celle du milieu. " +
            "Ni compte, ni serveur, ni internet."
    ) {
        Identite()
    }
    Carte(titre = "Créer un projet", sousTitre = "Un court, un exercice, un tournage : tu inviteras l'équipe ensuite.") {
        Champ(nomProjet, "Nom du projet", Modifier.fillMaxWidth()) { nomProjet = it }
        Spacer(Modifier.height(Interligne))
        BoutonPlat("Créer", actif = nomProjet.isNotBlank(), accent = true, modifier = Modifier.fillMaxWidth()) { Reseau.creer(nomProjet) }
    }
    Carte(titre = "Rejoindre un projet", sousTitre = "Avec l'invitation de quelqu'un de l'équipe : son QR code, ou le texte qu'il t'a envoyé.") {
        Rejoindre {}
    }
    if (Reseau.projets.isNotEmpty()) {
        Carte(titre = "Mes projets") {
            Reseau.projets.forEach { p -> Pastille(p.nom, modifier = Modifier.padding(vertical = 3.dp)) { Reseau.ouvrir(p.id) } }
        }
    }
}

/* ── Plateau : qui est là, inviter, réglages ────────────────────────────── */

@Composable
private fun PagePlateau() {
    val contexte = LocalContext.current
    var renommer by remember { mutableStateOf(false) }
    var quitter by remember { mutableStateOf(false) }
    var rejoindre by remember { mutableStateOf(false) }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { Reseau.passerEnLigne() }
    val permissionsBt = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.all { it }) Reseau.changerBluetooth(true)
    }
    val directs = Reseau.liens.filter { it.etabli }

    Carte(titre = Reseau.nomProjet, sousTitre = if (Reseau.enLigne) "En ligne · ${Reseau.presences.size} autre${if (Reseau.presences.size > 1) "s" else ""} sur le plateau" else "Hors ligne : ce que tu fais s'enregistre et partira à la reconnexion.") {
        LigneBoutons {
            BoutonPlat(if (Reseau.enLigne) "Se déconnecter" else "Se mettre en ligne", accent = !Reseau.enLigne, modifier = Modifier.weight(1f)) {
                if (Reseau.enLigne) Reseau.passerHorsLigne()
                else if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(contexte, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else Reseau.passerEnLigne()
            }
            BoutonPlat("Renommer", modifier = Modifier.weight(0.6f)) { renommer = true }
        }
        if (Reseau.enLigne) {
            Text(
                "Reste en ligne écran éteint : ton téléphone continue de recevoir et de relayer pour les autres (notification « Réseau du projet »).",
                style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp)
            )
        }
    }

    Carte(titre = "Sur le plateau") {
        LignePersonne(Reseau.couleur, Reseau.nom.ifBlank { "Moi" } + " (toi)", if (Reseau.enLigne) "en ligne" else "hors ligne")
        Reseau.presences.forEach { p -> LignePersonne(p.couleur, p.nom, detailPresence(p, directs.firstOrNull { it.appareil == p.appareil }?.nature)) }
        if (Reseau.presences.isEmpty()) {
            Text(
                if (Reseau.enLigne) "Personne pour l'instant. Les autres ouvrent Cellule › Projet, rejoignent avec ton QR code et se mettent en ligne, sur le même Wi-Fi ou en Bluetooth."
                else "Mets-toi en ligne pour retrouver l'équipe.",
                style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp)
            )
        }
    }

    Carte(titre = "Inviter l'équipe", sousTitre = "Qui a cette invitation entre dans le projet et voit tout : ne la donne qu'à ton équipe.") {
        val inv = remember(Reseau.actif, Reseau.adresses, Reseau.enLigne, Reseau.nomProjet) { Reseau.invitation() }
        if (inv != null) {
            val image = remember(inv) { qr(inv.texte(), 700).asImageBitmap() }
            Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Color.White).padding(8.dp)) {
                Image(image, contentDescription = "QR code d'invitation", modifier = Modifier.fillMaxWidth().aspectRatio(1f))
            }
            Spacer(Modifier.height(Interligne))
            BoutonPlat("Envoyer l'invitation en texte", modifier = Modifier.fillMaxWidth()) {
                val envoi = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Projet « ${Reseau.nomProjet} » sur Cellule")
                    putExtra(Intent.EXTRA_TEXT, "Rejoins le projet « ${Reseau.nomProjet} » dans Cellule (Projet › Rejoindre › Coller le texte) :\n\n" + inv.texte())
                }
                contexte.startActivity(Intent.createChooser(envoi, "Envoyer l'invitation"))
            }
        }
    }

    Carte(titre = "Moi") { Identite() }

    Carte(titre = "Réseau") {
        val sansWifi = "Sans Wi-Fi commun, les téléphones se trouvent en Bluetooth et se relaient (plus lent : les photos passent mieux en Wi-Fi)."
        LigneInterrupteur("Bluetooth", Reseau.bluetooth, sansWifi) { oui ->
            if (!oui) Reseau.changerBluetooth(false)
            else {
                val demandees = if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
                else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                if (demandees.all { ContextCompat.checkSelfPermission(contexte, it) == PackageManager.PERMISSION_GRANTED }) Reseau.changerBluetooth(true)
                else permissionsBt.launch(demandees)
            }
        }
        Spacer(Modifier.height(Interligne))
        Text("Reliés directement", style = Corps, color = MaterialTheme.colorScheme.onSurface)
        if (directs.isEmpty()) Text("Aucun.", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        directs.forEach { l -> Text("• ${l.nom.ifBlank { "?" }} — ${l.nature}, depuis ${quand(l.depuis)}", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (Reseau.enLigne && Reseau.adresses.isNotEmpty()) {
            Spacer(Modifier.height(Interligne))
            Text("Ton adresse sur ce Wi-Fi : " + Reseau.adresses.joinToString(" · "), style = Detail, color = MaterialTheme.colorScheme.onSurface)
            Text("Si les téléphones ne se trouvent pas tout seuls (réseau d'école), l'autre tape cette adresse ci-dessous.", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (Reseau.enLigne) {
            var adresse by remember { mutableStateOf("") }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Champ(adresse, "Adresse d'un autre (192.168.1.20:47316)", Modifier.weight(1f)) { adresse = it }
                Spacer(Modifier.width(8.dp))
                BoutonPlat("Relier", actif = adresse.contains(':')) { if (Reseau.connecterA(adresse)) adresse = "" }
            }
        }
        Spacer(Modifier.height(Interligne))
        Depliable("Journal du réseau") {
            if (Reseau.journal.isEmpty()) Text("Rien encore.", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Reseau.journal.takeLast(30).reversed().forEach { Text(it, style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }

    Carte(titre = "Autres projets") {
        Reseau.projets.filter { it.id != Reseau.actif }.forEach { p -> Pastille(p.nom, modifier = Modifier.padding(vertical = 3.dp)) { Reseau.ouvrir(p.id) } }
        LigneBoutons {
            BoutonPlat("Rejoindre un projet", modifier = Modifier.weight(1f)) { rejoindre = !rejoindre }
            BoutonPlat("Quitter celui-ci", modifier = Modifier.weight(1f)) { quitter = true }
        }
        if (rejoindre) {
            Spacer(Modifier.height(Interligne))
            Rejoindre { rejoindre = false }
        }
        Spacer(Modifier.height(Interligne))
        var nouveau by remember { mutableStateOf("") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Champ(nouveau, "Nouveau projet", Modifier.weight(1f)) { nouveau = it }
            Spacer(Modifier.width(8.dp))
            BoutonPlat("Créer", actif = nouveau.isNotBlank()) {
                Reseau.creer(nouveau)
                nouveau = ""
            }
        }
    }

    if (renommer) {
        var n by remember { mutableStateOf(Reseau.nomProjet) }
        AlertDialog(
            onDismissRequest = { renommer = false },
            title = { Text("Renommer le projet", style = TitreCarte) },
            text = { Champ(n, "Nom", Modifier.fillMaxWidth()) { n = it } },
            confirmButton = { TextButton(onClick = { Reseau.renommerProjet(n); renommer = false }) { Text("Renommer") } },
            dismissButton = { TextButton(onClick = { renommer = false }) { Text("Annuler") } }
        )
    }
    if (quitter) {
        AlertDialog(
            onDismissRequest = { quitter = false },
            title = { Text("Quitter « ${Reseau.nomProjet} » ?", style = TitreCarte) },
            text = { Text("Le projet est effacé de ce téléphone : dossiers, photos, fil. Les plans de feu restent dans tes plans, détachés. Les autres membres gardent tout.", style = Corps) },
            confirmButton = { TextButton(onClick = { Reseau.actif?.let { Reseau.quitter(it) }; quitter = false }) { Text("Quitter", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { quitter = false }) { Text("Annuler") } }
        )
    }
}

private fun detailPresence(p: Presence, nature: String?): String {
    val chemin = when {
        nature != null -> "direct · $nature"
        p.sauts <= 1 -> "direct"
        p.sauts == 2 -> "par un relais"
        else -> "par ${p.sauts - 1} relais"
    }
    return listOf(chemin, p.activite).filter { it.isNotBlank() }.joinToString(" · ")
}

@Composable
private fun LignePersonne(couleur: Long, nom: String, detail: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        PointCouleur(couleur, 14.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(nom, style = Corps.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
            if (detail.isNotBlank()) Text(detail, style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LigneInterrupteur(texte: String, valeur: Boolean, detail: String, surChangement: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { surChangement(!valeur) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(texte, style = Corps, color = MaterialTheme.colorScheme.onSurface)
            Text(detail, style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.material3.Switch(checked = valeur, onCheckedChange = surChangement)
    }
}

/* ── Plans de feu partagés ──────────────────────────────────────────────── */

@Composable
private fun PagePlans(ouvrir: (Long) -> Unit) {
    val docs = Reseau.documents.values.filter { it.genre == PlanPartage.GENRE && it.existe }.sortedBy { it.titre.lowercase() }
    @Suppress("UNUSED_VARIABLE") val v = Reseau.versionLiens
    Carte(
        titre = "Plans de feu du projet",
        sousTitre = "Ouverts à plusieurs, ils bougent en direct : chacun voit les sélections des autres, dans leur couleur. Ils sont aussi dans tes Plans au sol."
    ) {
        if (docs.isEmpty()) Text("Aucun plan partagé pour l'instant.", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        docs.forEach { d ->
            val local = Reseau.planDuDoc(d.id)
            val presents = Reseau.presences.filter { it.doc == d.id }
            val n = d.cles().count { PlanPartage.idElement(it) != null }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                    val id = local ?: Reseau.reprendrePlan(d.id)
                    if (id != null) ouvrir(id)
                }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(d.titre.ifBlank { "Plan" }, style = Corps.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        "$n élément${if (n > 1) "s" else ""}" + if (local == null) " · pas dans tes plans : touche pour le reprendre" else "",
                        style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                presents.forEach { p ->
                    PointCouleur(p.couleur)
                    Spacer(Modifier.width(4.dp))
                }
                Text("›", style = TitreCarte, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
    val partages = Reseau.documents.keys.mapNotNull { Reseau.planDuDoc(it) }.toSet()
    val miens = PlansSol.plans.filter { it.identifiant !in partages }
    Carte(titre = "Partager un de mes plans", sousTitre = "Il rejoint le projet : les autres le reçoivent et peuvent le modifier avec toi. Le supprimer chez toi ne l'efface pas chez eux.") {
        if (miens.isEmpty()) Text("Tous tes plans sont déjà partagés, ou tu n'en as pas encore (Cinéma › Lumière › Plan au sol).", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        miens.forEach { p ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(p.nom, style = Corps, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                BoutonPlat("Partager") { Reseau.partagerPlan(p) }
            }
        }
    }
}

/* ── Le fil ─────────────────────────────────────────────────────────────── */

@Composable
private fun PageFil() {
    val messages = FilPartage.messages(Reseau.documents[FilPartage.ID])
    var texte by remember { mutableStateOf("") }
    Carte(titre = "Fil du projet", sousTitre = "Les messages restent dans le projet : qui arrive plus tard les retrouve.") {
        if (messages.isEmpty()) Text("Pas encore de message.", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        messages.takeLast(200).forEach { m ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Box(Modifier.padding(top = 4.dp)) { PointCouleur(Reseau.couleurDe(m.auteur), 10.dp) }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(Reseau.nomDe(m.auteur) + " · " + quand(m.date), style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(m.texte, style = Corps, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        Spacer(Modifier.height(Interligne))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Champ(texte, "Message", Modifier.weight(1f), surUneLigne = false) { texte = it }
            Spacer(Modifier.width(8.dp))
            BoutonPlat("Envoyer", actif = texte.isNotBlank(), accent = true) {
                Reseau.envoyerMessage(texte)
                texte = ""
            }
        }
    }
}

/* ── Dossiers ───────────────────────────────────────────────────────────── */

@Composable
private fun PageDossiers(reglages: Reglages) {
    var ouvert by remember { mutableStateOf<String?>(null) }
    val dossiers = Reseau.documents.values.filter { it.genre == DossierPartage.GENRE && it.existe }.sortedBy { it.titre.lowercase() }
    val courant = ouvert?.let { id -> dossiers.firstOrNull { it.id == id } }
    if (courant != null) {
        BackHandler { ouvert = null }
        PageDossier(courant, reglages) { ouvert = null }
        return
    }
    var nouveau by remember { mutableStateOf("") }
    Carte(titre = "Dossiers du projet", sousTitre = "Repérages, lieux, notes : photos et textes partagés avec toute l'équipe, au lieu de les envoyer par mail.") {
        if (dossiers.isEmpty()) Text("Aucun dossier.", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        dossiers.forEach { d ->
            val n = DossierPartage.elements(d).size
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { ouvert = d.id }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(d.titre, style = Corps.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
                    Text("$n élément${if (n > 1) "s" else ""}", style = Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("›", style = TitreCarte, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(Interligne))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Champ(nouveau, "Nouveau dossier", Modifier.weight(1f)) { nouveau = it }
            Spacer(Modifier.width(8.dp))
            BoutonPlat("Créer", actif = nouveau.isNotBlank()) {
                ouvert = Reseau.nouveauDossier(nouveau)
                nouveau = ""
            }
        }
    }
}

@Composable
internal fun TitrePage(texte: String, retour: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Gouttiere, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant).clickable { retour() },
            contentAlignment = Alignment.Center
        ) { Text("‹", style = TitreCarte, color = MaterialTheme.colorScheme.onSurface) }
        Spacer(Modifier.width(12.dp))
        Text(texte, style = TitreCarte, color = MaterialTheme.colorScheme.onSurface)
    }
}
