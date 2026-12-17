package fr.cellule.app.projet

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelUuid
import fr.cellule.core.reseau.Canal
import fr.cellule.core.reseau.Empreintes
import fr.cellule.core.reseau.jvm.Branchement
import fr.cellule.core.reseau.jvm.MoteurReseau
import java.util.UUID

/**
 * Le Bluetooth basse consommation : le maillage sans aucun Wi-Fi.
 *
 * Chaque téléphone est à la fois « périphérique » (il s'annonce et accepte
 * qu'on se connecte à lui) et « central » (il cherche les autres et s'y
 * connecte). Il s'annonce sous un identifiant tiré de celui du projet : on
 * ne se connecte qu'aux téléphones du même projet. L'iPhone sait faire les
 * deux rôles avec CoreBluetooth, avec le même service et les mêmes
 * caractéristiques.
 *
 * Une trame du protocole (souvent plus grande qu'un paquet Bluetooth) est
 * découpée en morceaux : un octet d'en-tête (bit 7 : dernier morceau ; bits
 * 0-6 : numéro du morceau, modulo 128), puis les données. Le central écrit
 * dans la caractéristique RX du périphérique ; le périphérique répond par
 * des notifications sur TX. Une opération à la fois, comme l'exige Android.
 *
 * Le nœud du projet fait le reste : poignée de main, chiffrement, relais.
 * Un téléphone relié en Wi-Fi à un autre ne garde pas le Bluetooth vers lui
 * (le plus rapide l'emporte) ; il le garde vers ceux que le Wi-Fi n'atteint pas,
 * et relaie entre les deux.
 */
@SuppressLint("MissingPermission")
class Bluetooth(
    private val contexte: Context,
    private val moteur: MoteurReseau,
    projetId: String,
    private val appareil: String,
    private val journal: (String) -> Unit
) {
    private val gestionnaire = contexte.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adaptateur = gestionnaire.adapter
    private val fil = HandlerThread("cellule-bluetooth").apply { start() }
    private val h = Handler(fil.looper)
    private val annonce: UUID = uuidDuProjet(projetId)
    private var serveur: BluetoothGattServer? = null
    private var arrete = false

    /** Un pair Bluetooth, d'un côté ou de l'autre. */
    private inner class PairBt(val adresse: String, override val entrant: Boolean) : Canal {
        override val nature = "Bluetooth"
        override val rapide = false
        var gatt: BluetoothGatt? = null
        var device: BluetoothDevice? = null
        var mtu = 23
        var branchement: Branchement? = null
        val sortie = ArrayDeque<ByteArray>()
        var enVol = false
        var recu = java.io.ByteArrayOutputStream()
        var ferme = false
        var fermeParLeNoeud = false

        override fun envoyer(trame: ByteArray) {
            h.post {
                if (ferme) return@post
                val taille = (mtu - 3 - 1).coerceAtLeast(19)
                var i = 0
                var numero = 0
                do {
                    val n = minOf(taille, trame.size - i)
                    val dernier = i + n >= trame.size
                    val morceau = ByteArray(n + 1)
                    morceau[0] = ((if (dernier) 0x80 else 0) or (numero and 0x7f)).toByte()
                    trame.copyInto(morceau, 1, i, i + n)
                    sortie.addLast(morceau)
                    i += n
                    numero++
                } while (i < trame.size)
                pomper(this)
            }
        }

        override fun fermer() {
            h.post {
                fermeParLeNoeud = true
                couper(this)
            }
        }
    }

    private val sortants = HashMap<String, PairBt>()
    private val entrants = HashMap<String, PairBt>()
    private val repos = HashMap<String, Long>()

    fun demarrer() {
        if (adaptateur == null || !adaptateur.isEnabled) {
            journal("Bluetooth éteint : allume-le pour le maillage sans Wi-Fi")
            return
        }
        h.post {
            try {
                ouvrirServeur()
            } catch (e: SecurityException) {
                journal("Bluetooth : autorisation refusée")
            } catch (e: Exception) {
                journal("Bluetooth indisponible : ${e.message}")
            }
        }
    }

    fun arreter() {
        arrete = true
        h.post {
            runCatching { adaptateur?.bluetoothLeScanner?.stopScan(recherche) }
            runCatching { adaptateur?.bluetoothLeAdvertiser?.stopAdvertising(annonceur) }
            (sortants.values + entrants.values).toList().forEach { couper(it) }
            runCatching { serveur?.close() }
            serveur = null
            fil.quitSafely()
        }
    }

    /* ── Périphérique : on s'annonce, on accepte ────────────────────────── */

    private fun ouvrirServeur() {
        val s = gestionnaire.openGattServer(contexte, rappelsServeur) ?: run {
            journal("Bluetooth : pas de serveur GATT sur ce téléphone")
            return
        }
        serveur = s
        val service = BluetoothGattService(SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        service.addCharacteristic(
            BluetoothGattCharacteristic(
                RX,
                BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
                BluetoothGattCharacteristic.PERMISSION_WRITE
            )
        )
        val tx = BluetoothGattCharacteristic(TX, BluetoothGattCharacteristic.PROPERTY_NOTIFY, BluetoothGattCharacteristic.PERMISSION_READ)
        tx.addDescriptor(BluetoothGattDescriptor(CCCD, BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE))
        service.addCharacteristic(tx)
        s.addService(service)
    }

    private val annonceur = object : AdvertiseCallback() {
        override fun onStartFailure(errorCode: Int) {
            journal("Bluetooth : annonce impossible (code $errorCode)")
        }
    }

    private fun annoncer() {
        val pub = adaptateur?.bluetoothLeAdvertiser ?: run {
            journal("Ce téléphone ne sait pas s'annoncer en Bluetooth : il peut seulement chercher les autres")
            return
        }
        val reglages = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
            .setConnectable(true)
            .build()
        val donnees = AdvertiseData.Builder().setIncludeDeviceName(false).addServiceUuid(ParcelUuid(annonce)).build()
        runCatching { pub.startAdvertising(reglages, donnees, annonceur) }.onFailure { journal("Bluetooth : annonce impossible") }
    }

    private val rappelsServeur = object : BluetoothGattServerCallback() {
        override fun onServiceAdded(status: Int, service: BluetoothGattService?) {
            h.post {
                if (arrete) return@post
                annoncer()
                chercher()
                journal("Bluetooth prêt")
            }
        }

        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            h.post {
                if (newState == BluetoothProfile.STATE_DISCONNECTED) entrants[device.address]?.let { couper(it) }
            }
        }

        override fun onMtuChanged(device: BluetoothDevice, mtu: Int) {
            h.post { entrants[device.address]?.mtu = mtu }
        }

        override fun onDescriptorWriteRequest(
            device: BluetoothDevice, requestId: Int, descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray?
        ) {
            if (responseNeeded) runCatching { serveur?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null) }
            h.post {
                if (arrete || descriptor.uuid != CCCD) return@post
                /* Le central s'abonne aux notifications : le canal est ouvert. */
                if (entrants.containsKey(device.address)) return@post
                val p = PairBt(device.address, entrant = true)
                p.device = device
                entrants[device.address] = p
                p.branchement = moteur.brancher(p)
            }
        }

        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice, requestId: Int, characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray?
        ) {
            if (responseNeeded) runCatching { serveur?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null) }
            val v = value ?: return
            h.post { entrants[device.address]?.let { recevoirMorceau(it, v) } }
        }

        override fun onNotificationSent(device: BluetoothDevice, status: Int) {
            h.post {
                entrants[device.address]?.let {
                    it.enVol = false
                    pomper(it)
                }
            }
        }
    }

    /* ── Central : on cherche, on se connecte ───────────────────────────── */

    private fun chercher() {
        val scanner = adaptateur?.bluetoothLeScanner ?: return
        val filtre = ScanFilter.Builder().setServiceUuid(ParcelUuid(annonce)).build()
        val reglages = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_BALANCED).build()
        runCatching { scanner.startScan(listOf(filtre), reglages, recherche) }.onFailure { journal("Bluetooth : recherche impossible") }
    }

    private val recherche = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            h.post { peutEtreConnecter(device) }
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            results.forEach { r -> r.device?.let { d -> h.post { peutEtreConnecter(d) } } }
        }

        override fun onScanFailed(errorCode: Int) {
            journal("Bluetooth : recherche arrêtée (code $errorCode)")
        }
    }

    private fun peutEtreConnecter(device: BluetoothDevice) {
        if (arrete) return
        val a = device.address
        if (sortants.containsKey(a) || entrants.containsKey(a)) return
        if ((repos[a] ?: 0L) > System.currentTimeMillis()) return
        if (sortants.size >= 4) return
        val p = PairBt(a, entrant = false)
        p.device = device
        sortants[a] = p
        p.gatt = runCatching {
            if (Build.VERSION.SDK_INT >= 26) device.connectGatt(contexte, false, rappelsClient(p), BluetoothDevice.TRANSPORT_LE)
            else device.connectGatt(contexte, false, rappelsClient(p))
        }.getOrNull()
        if (p.gatt == null) sortants.remove(a)
    }

    private fun rappelsClient(p: PairBt) = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            h.post {
                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> if (!gatt.requestMtu(517)) gatt.discoverServices()
                    BluetoothProfile.STATE_DISCONNECTED -> couper(p)
                }
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            h.post {
                if (status == BluetoothGatt.GATT_SUCCESS) p.mtu = mtu
                gatt.discoverServices()
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            h.post {
                val tx = gatt.getService(SERVICE)?.getCharacteristic(TX)
                if (tx == null) {
                    repos[p.adresse] = System.currentTimeMillis() + 60_000
                    couper(p)
                    return@post
                }
                gatt.setCharacteristicNotification(tx, true)
                val d = tx.getDescriptor(CCCD) ?: return@post couper(p)
                if (Build.VERSION.SDK_INT >= 33) {
                    gatt.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                } else {
                    @Suppress("DEPRECATION")
                    d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    @Suppress("DEPRECATION")
                    gatt.writeDescriptor(d)
                }
            }
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            h.post {
                if (status != BluetoothGatt.GATT_SUCCESS) return@post couper(p)
                if (p.branchement == null && !p.ferme) p.branchement = moteur.brancher(p)
            }
        }

        override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            h.post {
                p.enVol = false
                if (status != BluetoothGatt.GATT_SUCCESS) couper(p) else pomper(p)
            }
        }

        @Deprecated("Android < 13")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            val v = characteristic.value ?: return
            h.post { recevoirMorceau(p, v) }
        }

        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            h.post { recevoirMorceau(p, value) }
        }
    }

    /* ── Morceaux ───────────────────────────────────────────────────────── */

    private fun recevoirMorceau(p: PairBt, v: ByteArray) {
        if (p.ferme || v.isEmpty()) return
        p.recu.write(v, 1, v.size - 1)
        if (p.recu.size() > MoteurReseau.TRAME_MAX) return couper(p)
        if ((v[0].toInt() and 0x80) != 0) {
            val trame = p.recu.toByteArray()
            p.recu = java.io.ByteArrayOutputStream()
            p.branchement?.recu(trame)
        }
    }

    /** Envoie le morceau suivant, si rien n'est en vol. */
    private fun pomper(p: PairBt) {
        if (p.ferme || p.enVol) return
        val m = p.sortie.firstOrNull() ?: return
        val ok = if (p.entrant) {
            val s = serveur ?: return
            val tx = s.getService(SERVICE)?.getCharacteristic(TX) ?: return
            val d = p.device ?: return
            if (Build.VERSION.SDK_INT >= 33) {
                s.notifyCharacteristicChanged(d, tx, false, m) == BluetoothGatt.GATT_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                tx.value = m
                @Suppress("DEPRECATION")
                s.notifyCharacteristicChanged(d, tx, false)
            }
        } else {
            val g = p.gatt ?: return
            val rx = g.getService(SERVICE)?.getCharacteristic(RX) ?: return
            if (Build.VERSION.SDK_INT >= 33) {
                g.writeCharacteristic(rx, m, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothGatt.GATT_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                rx.value = m
                rx.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                @Suppress("DEPRECATION")
                g.writeCharacteristic(rx)
            }
        }
        if (ok) {
            p.sortie.removeFirst()
            p.enVol = true
        } else {
            /* Pile occupée : on réessaie un peu plus tard. */
            h.postDelayed({ pomper(p) }, 30)
        }
    }

    private fun couper(p: PairBt) {
        if (p.ferme) return
        p.ferme = true
        p.sortie.clear()
        if (p.entrant) {
            entrants.remove(p.adresse)
            p.device?.let { d -> runCatching { serveur?.cancelConnection(d) } }
        } else {
            sortants.remove(p.adresse)
            runCatching { p.gatt?.disconnect() }
            runCatching { p.gatt?.close() }
        }
        /* Fermé par le nœud (doublon d'un lien Wi-Fi, mauvais projet) : on ne le rappelle pas tout de suite. */
        if (p.fermeParLeNoeud) repos[p.adresse] = System.currentTimeMillis() + 90_000
        p.branchement?.ferme()
    }

    companion object {
        /** Le service GATT de Cellule et ses deux caractéristiques (voir docs/v6/PROTOCOLE.md). */
        val SERVICE: UUID = UUID.fromString("c3e1a000-6b2d-4c4e-9f6a-5e11c0e11a01")
        val RX: UUID = UUID.fromString("c3e1a001-6b2d-4c4e-9f6a-5e11c0e11a01")
        val TX: UUID = UUID.fromString("c3e1a002-6b2d-4c4e-9f6a-5e11c0e11a01")
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        /** L'identifiant annoncé : tiré de celui du projet, pour ne trouver que les siens. */
        fun uuidDuProjet(projetId: String): UUID {
            val o = Empreintes.sha256("cellule-ble:$projetId")
            var hi = 0L
            var lo = 0L
            for (k in 0 until 8) hi = (hi shl 8) or (o[k].toLong() and 0xff)
            for (k in 8 until 16) lo = (lo shl 8) or (o[k].toLong() and 0xff)
            /* Version 4 et variante RFC 4122, pour une forme d'UUID valable partout. */
            hi = (hi and -0xf001L) or 0x4000L
            lo = (lo and 0x3fffffffffffffffL) or Long.MIN_VALUE
            return UUID(hi, lo)
        }
    }
}
