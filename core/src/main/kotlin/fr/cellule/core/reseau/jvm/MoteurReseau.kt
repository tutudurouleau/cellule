package fr.cellule.core.reseau.jvm

import fr.cellule.core.reseau.Canal
import fr.cellule.core.reseau.Chiffrement
import fr.cellule.core.reseau.EcouteurNoeud
import fr.cellule.core.reseau.Identite
import fr.cellule.core.reseau.Json
import fr.cellule.core.reseau.MagasinBlobs
import fr.cellule.core.reseau.Noeud
import fr.cellule.core.reseau.Projet
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/*
 * Ce qui fait tourner un nœud sur une machine Java (Android) : un fil
 * d'exécution à lui, les connexions TCP du Wi-Fi local, l'enregistrement du
 * projet et de ses fichiers. Sur iPhone, l'équivalent sera écrit avec
 * Network.framework ; le nœud et le protocole, eux, restent les mêmes.
 */

/** AES-256-GCM de javax.crypto. */
class ChiffrementJvm : Chiffrement {
    private val hasard = SecureRandom()

    override fun aleatoire(n: Int): ByteArray = ByteArray(n).also { hasard.nextBytes(it) }

    override fun sceller(cle: ByteArray, nonce: ByteArray, clair: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(cle, "AES"), GCMParameterSpec(128, nonce))
        return c.doFinal(clair)
    }

    override fun ouvrir(cle: ByteArray, nonce: ByteArray, scelle: ByteArray): ByteArray? = try {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(cle, "AES"), GCMParameterSpec(128, nonce))
        c.doFinal(scelle)
    } catch (e: Exception) {
        null
    }
}

/** Les fichiers du projet dans un dossier, un fichier par empreinte. */
class MagasinFichiers(private val dossier: File) : MagasinBlobs {
    init {
        dossier.mkdirs()
    }

    private fun fichier(nom: String): File? = if (nom.matches(Regex("[0-9a-f]{32}"))) File(dossier, nom) else null

    override fun contient(nom: String): Boolean = fichier(nom)?.exists() == true

    override fun lire(nom: String): ByteArray? = fichier(nom)?.takeIf { it.exists() }?.readBytes()

    override fun ecrire(nom: String, octets: ByteArray) {
        val f = fichier(nom) ?: return
        val tmp = File(dossier, "$nom.tmp")
        tmp.writeBytes(octets)
        tmp.renameTo(f)
    }
}

/**
 * Un tuyau branché de l'extérieur (le Bluetooth de l'appli Android) :
 * le moteur lui donne de quoi signaler les trames reçues et la fermeture.
 */
interface Branchement {
    fun recu(trame: ByteArray)
    fun ferme()
}

/** Ce que le moteur dit à l'appli, sur son propre fil : à elle de repasser sur le fil de l'écran. */
interface EcouteurMoteur : EcouteurNoeud {
    /** Le projet vient d'être enregistré sur le disque. */
    fun enregistre() {}
}

class MoteurReseau(
    projet: Projet,
    identite: Identite,
    /** Le dossier du projet : projet.json et le sous-dossier des fichiers. */
    private val dossier: File,
    private val ecouteur: EcouteurMoteur
) {
    private val fil: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "cellule-reseau").apply { isDaemon = true }
    }
    @Volatile private var arrete = false
    private var sale = false
    private var serveur: ServerSocket? = null
    private val adressesEnCours = HashSet<String>()

    private val relais = object : EcouteurMoteur {
        override fun documentsChanges(changes: Map<String, Set<String>>, distant: Boolean) {
            sale = true
            ecouteur.documentsChanges(changes, distant)
        }
        override fun presencesChangees() = ecouteur.presencesChangees()
        override fun liensChanges() = ecouteur.liensChanges()
        override fun blobRecu(nom: String) = ecouteur.blobRecu(nom)
        override fun journal(message: String) = ecouteur.journal(message)
    }

    /** Le nœud : à ne toucher que par [sur]. */
    val noeud = Noeud(projet, identite, ChiffrementJvm(), MagasinFichiers(File(dossier, "fichiers")), relais) { System.currentTimeMillis() }

    init {
        dossier.mkdirs()
        fil.scheduleWithFixedDelay({ securise { noeud.tic() } }, 100, 100, TimeUnit.MILLISECONDS)
        fil.scheduleWithFixedDelay({ securise { if (sale) enregistrer() } }, 2, 2, TimeUnit.SECONDS)
    }

    private inline fun securise(action: () -> Unit) {
        try {
            action()
        } catch (e: Throwable) {
            runCatching { ecouteur.journal("Erreur réseau : ${e.javaClass.simpleName} ${e.message ?: ""}") }
        }
    }

    /** Fait quelque chose sur le fil du nœud ; le résultat arrive plus tard. */
    fun <T> sur(action: (Noeud) -> T): Future<T> = fil.submit<T> { action(noeud) }

    /** Pareil, sans attendre ni garder le résultat. */
    fun poster(action: (Noeud) -> Unit) {
        if (arrete) return
        fil.execute { securise { action(noeud) } }
    }

    private fun enregistrer() {
        sale = false
        val texte = noeud.projet.json().ecrire()
        val tmp = File(dossier, "projet.json.tmp")
        tmp.writeText(texte)
        tmp.renameTo(File(dossier, "projet.json"))
        ecouteur.enregistre()
    }

    /** Ouvre le port TCP où les autres se connectent ; rend son numéro. */
    fun ecouter(port: Int = 0): Int {
        arreterEcoute()
        val s = ServerSocket()
        s.reuseAddress = true
        try {
            s.bind(InetSocketAddress(port))
        } catch (e: Exception) {
            /* Port déjà pris : n'importe lequel fera l'affaire, la découverte le dira. */
            s.bind(InetSocketAddress(0))
        }
        serveur = s
        Thread({
            while (!arrete && !s.isClosed) {
                val socket = try {
                    s.accept()
                } catch (e: Exception) {
                    break
                }
                demarrerSocket(socket, entrant = true, adresse = null)
            }
        }, "cellule-ecoute").apply { isDaemon = true }.start()
        return s.localPort
    }

    val port: Int get() = serveur?.localPort ?: -1

    /** Ne plus accepter de connexions (hors ligne) ; celles ouvertes restent jusqu'à leur fermeture. */
    fun arreterEcoute() {
        runCatching { serveur?.close() }
        serveur = null
    }

    /** Se connecte à un autre appareil du Wi-Fi local (hors du fil du nœud). */
    fun connecter(hote: String, port: Int) {
        val cle = "$hote:$port"
        synchronized(adressesEnCours) {
            if (arrete || !adressesEnCours.add(cle)) return
        }
        Thread({
            try {
                val socket = Socket()
                socket.connect(InetSocketAddress(hote, port), 5_000)
                demarrerSocket(socket, entrant = false, adresse = cle)
            } catch (e: Exception) {
                synchronized(adressesEnCours) { adressesEnCours.remove(cle) }
            }
        }, "cellule-connexion").apply { isDaemon = true }.start()
    }

    /** Vrai si une connexion vers cette adresse est ouverte ou en cours. */
    fun connecteA(hote: String, port: Int): Boolean = synchronized(adressesEnCours) { "$hote:$port" in adressesEnCours }

    private fun demarrerSocket(socket: Socket, entrant: Boolean, adresse: String?) {
        socket.tcpNoDelay = true
        socket.keepAlive = true
        val sortie = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
        val entree = DataInputStream(BufferedInputStream(socket.getInputStream()))
        val file = LinkedBlockingQueue<ByteArray>()
        val fin = ByteArray(0)
        var lien: Noeud.Lien? = null
        val canal = object : Canal {
            override val entrant = entrant
            override val nature = "Wi-Fi"
            override val rapide = true
            @Volatile var ferme = false
            override fun envoyer(trame: ByteArray) {
                if (!ferme) file.offer(trame)
            }
            override fun fermer() {
                if (ferme) return
                ferme = true
                file.offer(fin)
                runCatching { socket.close() }
            }
        }
        fun signalerFin() {
            canal.fermer()
            if (adresse != null) synchronized(adressesEnCours) { adressesEnCours.remove(adresse) }
            poster { n -> lien?.let { n.canalFerme(it) } }
        }
        poster { n -> lien = n.canalOuvert(canal) }
        Thread({
            try {
                while (true) {
                    val t = file.take()
                    if (t === fin) break
                    sortie.writeInt(t.size)
                    sortie.write(t)
                    if (file.isEmpty()) sortie.flush()
                }
            } catch (e: Exception) {
                signalerFin()
            }
        }, "cellule-envoi").apply { isDaemon = true }.start()
        Thread({
            try {
                while (true) {
                    val n = entree.readInt()
                    if (n < 0 || n > TRAME_MAX) break
                    val t = ByteArray(n)
                    entree.readFully(t)
                    poster { noeud -> lien?.let { noeud.trameRecue(it, t) } }
                }
            } catch (e: Exception) {
                /* Fin de connexion. */
            }
            signalerFin()
        }, "cellule-reception").apply { isDaemon = true }.start()
    }

    /** Branche un tuyau venu d'ailleurs (Bluetooth). */
    fun brancher(canal: Canal): Branchement {
        var lien: Noeud.Lien? = null
        poster { n -> lien = n.canalOuvert(canal) }
        return object : Branchement {
            override fun recu(trame: ByteArray) = poster { n -> lien?.let { n.trameRecue(it, trame) } }
            override fun ferme() = poster { n -> lien?.let { n.canalFerme(it) } }
        }
    }

    /** Ferme tout et enregistre. Le moteur ne resservira plus. */
    fun arreter() {
        if (arrete) return
        val f = fil.submit {
            securise { noeud.fermerTout() }
            securise { enregistrer() }
        }
        runCatching { f.get(3, TimeUnit.SECONDS) }
        arrete = true
        runCatching { serveur?.close() }
        fil.shutdown()
    }

    companion object {
        const val TRAME_MAX = 4 * 1024 * 1024

        /** Relit le projet enregistré dans un dossier ; null s'il n'y en a pas. */
        fun charger(dossier: File, moi: String): Projet? {
            val f = File(dossier, "projet.json")
            if (!f.exists()) return null
            return runCatching { Projet.depuis(Json.lire(f.readText()), moi) }.getOrNull()
        }

        /** Enregistre un projet sans moteur (création, invitation acceptée). */
        fun enregistrerSansMoteur(dossier: File, projet: Projet) {
            dossier.mkdirs()
            val tmp = File(dossier, "projet.json.tmp")
            tmp.writeText(projet.json().ecrire())
            tmp.renameTo(File(dossier, "projet.json"))
        }
    }
}
