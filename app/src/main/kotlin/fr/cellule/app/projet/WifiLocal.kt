package fr.cellule.app.projet

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import fr.cellule.core.reseau.jvm.MoteurReseau
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * Le Wi-Fi local : même réseau, ou partage de connexion d'un des téléphones.
 *
 * Chaque téléphone ouvre un port TCP et s'annonce en mDNS / DNS-SD (le
 * Bonjour d'Apple : un iPhone le verra de la même façon), avec
 * l'identifiant public du projet. Ceux du même projet se connectent : le
 * plus petit identifiant appelle tout de suite, l'autre au bout de quelques
 * secondes s'il n'a pas été appelé (un réseau qui ne laisse passer que dans
 * un sens). Quand la découverte est bloquée (réseau d'école), l'adresse
 * affichée dans l'écran Projet ou l'invitation suffit.
 */
class WifiLocal(
    private val contexte: Context,
    private val moteur: MoteurReseau,
    private val projetId: String,
    private val appareil: String,
    private val journal: (String) -> Unit
) {
    private val nsd = contexte.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val boucle = Handler(Looper.getMainLooper())
    private var verrou: WifiManager.MulticastLock? = null
    private var inscription: NsdManager.RegistrationListener? = null
    private var decouverte: NsdManager.DiscoveryListener? = null
    private val aResoudre = ArrayDeque<NsdServiceInfo>()
    private var resolution = false
    private var arrete = false

    /** Les téléphones du projet trouvés : appareil → adresse, port, première fois vu. */
    private data class Connu(val hote: String, val port: Int, val vuA: Long)
    private val connus = HashMap<String, Connu>()

    fun demarrer() {
        val port = moteur.ecouter(PORT)
        Reseau.adresses = adressesLocales().map { "$it:$port" }
        runCatching {
            val wifi = contexte.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            verrou = wifi.createMulticastLock("cellule").apply {
                setReferenceCounted(false)
                acquire()
            }
        }
        annoncer(port)
        chercher()
        boucle.postDelayed(entretien, 4_000)
        journal("En ligne sur le Wi-Fi (port $port)")
    }

    fun arreter() {
        arrete = true
        boucle.removeCallbacksAndMessages(null)
        inscription?.let { runCatching { nsd.unregisterService(it) } }
        inscription = null
        decouverte?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        decouverte = null
        runCatching { verrou?.release() }
        verrou = null
        moteur.arreterEcoute()
        Reseau.adresses = emptyList()
    }

    private fun annoncer(port: Int) {
        val info = NsdServiceInfo().apply {
            serviceName = "Cellule " + appareil.take(6)
            serviceType = TYPE
            setPort(port)
            setAttribute("p", projetId)
            setAttribute("d", appareil)
        }
        val l = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {}
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                journal("Annonce Wi-Fi impossible (code $errorCode) : donne ton adresse à la main")
            }
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
        inscription = l
        runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, l) }
            .onFailure { journal("Annonce Wi-Fi impossible : ${it.message}") }
    }

    private fun chercher() {
        decouverte?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        val l = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                journal("Recherche Wi-Fi impossible (code $errorCode)")
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (!serviceInfo.serviceType.contains("_cellule")) return
                if (serviceInfo.serviceName == "Cellule " + appareil.take(6)) return
                boucle.post {
                    aResoudre.addLast(serviceInfo)
                    resoudreSuivant()
                }
            }
            override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
        }
        decouverte = l
        runCatching { nsd.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, l) }
            .onFailure { journal("Recherche Wi-Fi impossible : ${it.message}") }
    }

    /** Android ne résout qu'un service à la fois : une file. */
    private fun resoudreSuivant() {
        if (resolution || arrete) return
        val s = aResoudre.removeFirstOrNull() ?: return
        resolution = true
        @Suppress("DEPRECATION")
        runCatching {
            nsd.resolveService(s, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    boucle.post {
                        resolution = false
                        if (errorCode == NsdManager.FAILURE_ALREADY_ACTIVE) boucle.postDelayed({
                            aResoudre.addLast(s)
                            resoudreSuivant()
                        }, 500)
                        else resoudreSuivant()
                    }
                }

                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    val attrs = serviceInfo.attributes
                    val projet = attrs["p"]?.decodeToString()
                    val dev = attrs["d"]?.decodeToString()
                    val hote = serviceInfo.host?.hostAddress
                    val port = serviceInfo.port
                    boucle.post {
                        resolution = false
                        if (projet == projetId && dev != null && dev != appareil && hote != null && port > 0) {
                            val neuf = !connus.containsKey(dev)
                            connus[dev] = Connu(hote, port, connus[dev]?.vuA ?: System.currentTimeMillis())
                            if (neuf) journal("Trouvé sur le Wi-Fi : $hote")
                            appeler(dev)
                        }
                        resoudreSuivant()
                    }
                }
            })
        }.onFailure {
            resolution = false
            boucle.post { resoudreSuivant() }
        }
    }

    private fun appeler(dev: String) {
        val c = connus[dev] ?: return
        val patience = System.currentTimeMillis() - c.vuA > 3_000
        moteur.poster { n ->
            if (!n.estRelie(dev) && (appareil < dev || patience) && !moteur.connecteA(c.hote, c.port)) moteur.connecter(c.hote, c.port)
        }
    }

    /** Toutes les cinq secondes : rappeler ceux qu'on a perdus ; chaque minute, relancer la recherche. */
    private var tours = 0
    private val entretien = object : Runnable {
        override fun run() {
            if (arrete) return
            connus.keys.toList().forEach { appeler(it) }
            tours++
            if (tours % 12 == 0) {
                chercher()
                Reseau.adresses = adressesLocales().map { "$it:${moteur.port}" }
            }
            boucle.postDelayed(this, 5_000)
        }
    }

    companion object {
        const val TYPE = "_cellule._tcp"
        /** Le port préféré : le même d'une fois sur l'autre, pour que l'adresse donnée reste bonne. */
        const val PORT = 47_316

        fun adressesLocales(): List<String> = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .filter { it.isSiteLocalAddress }
                .mapNotNull { it.hostAddress }
                .distinct()
        }.getOrDefault(emptyList())
    }
}
