package fr.cellule.core.reseau

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/*
 * Empreintes et clés, en Kotlin pur : SHA-256 (FIPS 180-4), HMAC (RFC 2104)
 * et HKDF (RFC 5869). Les mêmes fonctions existent sur iPhone (CryptoKit) :
 * un iPhone et un Android calculent les mêmes octets.
 */
object Empreintes {

    private val K: IntArray = (
        "428a2f98 71374491 b5c0fbcf e9b5dba5 3956c25b 59f111f1 923f82a4 ab1c5ed5 " +
        "d807aa98 12835b01 243185be 550c7dc3 72be5d74 80deb1fe 9bdc06a7 c19bf174 " +
        "e49b69c1 efbe4786 0fc19dc6 240ca1cc 2de92c6f 4a7484aa 5cb0a9dc 76f988da " +
        "983e5152 a831c66d b00327c8 bf597fc7 c6e00bf3 d5a79147 06ca6351 14292967 " +
        "27b70a85 2e1b2138 4d2c6dfc 53380d13 650a7354 766a0abb 81c2c92e 92722c85 " +
        "a2bfe8a1 a81a664b c24b8b70 c76c51a3 d192e819 d6990624 f40e3585 106aa070 " +
        "19a4c116 1e376c08 2748774c 34b0bcb5 391c0cb3 4ed8aa4a 5b9cca4f 682e6ff3 " +
        "748f82ee 78a5636f 84c87814 8cc70208 90befffa a4506ceb bef9a3f7 c67178f2"
        ).split(' ').map { it.toLong(16).toInt() }.toIntArray()

    private val H0: IntArray = "6a09e667 bb67ae85 3c6ef372 a54ff53a 510e527f 9b05688c 1f83d9ab 5be0cd19"
        .split(' ').map { it.toLong(16).toInt() }.toIntArray()

    fun sha256(donnees: ByteArray): ByteArray {
        val h = H0.copyOf()
        val longueurBits = donnees.size.toLong() * 8
        val total = ((donnees.size + 9 + 63) / 64) * 64
        val m = ByteArray(total)
        donnees.copyInto(m)
        m[donnees.size] = 0x80.toByte()
        for (k in 0 until 8) m[total - 1 - k] = (longueurBits ushr (8 * k)).toByte()
        val w = IntArray(64)
        var bloc = 0
        while (bloc < total) {
            for (t in 0 until 16) {
                val j = bloc + t * 4
                w[t] = ((m[j].toInt() and 0xff) shl 24) or ((m[j + 1].toInt() and 0xff) shl 16) or
                    ((m[j + 2].toInt() and 0xff) shl 8) or (m[j + 3].toInt() and 0xff)
            }
            for (t in 16 until 64) {
                val s0 = w[t - 15].rotateRight(7) xor w[t - 15].rotateRight(18) xor (w[t - 15] ushr 3)
                val s1 = w[t - 2].rotateRight(17) xor w[t - 2].rotateRight(19) xor (w[t - 2] ushr 10)
                w[t] = w[t - 16] + s0 + w[t - 7] + s1
            }
            var a = h[0]; var b = h[1]; var c = h[2]; var d = h[3]
            var e = h[4]; var f = h[5]; var g = h[6]; var hh = h[7]
            for (t in 0 until 64) {
                val s1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
                val ch = (e and f) xor (e.inv() and g)
                val t1 = hh + s1 + ch + K[t] + w[t]
                val s0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
                val maj = (a and b) xor (a and c) xor (b and c)
                val t2 = s0 + maj
                hh = g; g = f; f = e; e = d + t1
                d = c; c = b; b = a; a = t1 + t2
            }
            h[0] += a; h[1] += b; h[2] += c; h[3] += d
            h[4] += e; h[5] += f; h[6] += g; h[7] += hh
            bloc += 64
        }
        val sortie = ByteArray(32)
        for (k in 0 until 8) {
            sortie[k * 4] = (h[k] ushr 24).toByte()
            sortie[k * 4 + 1] = (h[k] ushr 16).toByte()
            sortie[k * 4 + 2] = (h[k] ushr 8).toByte()
            sortie[k * 4 + 3] = h[k].toByte()
        }
        return sortie
    }

    fun sha256(texte: String): ByteArray = sha256(texte.encodeToByteArray())

    fun hmac(cle: ByteArray, message: ByteArray): ByteArray {
        val k = if (cle.size > 64) sha256(cle) else cle
        val bloc = ByteArray(64).also { k.copyInto(it) }
        val interne = ByteArray(64) { (bloc[it].toInt() xor 0x36).toByte() }
        val externe = ByteArray(64) { (bloc[it].toInt() xor 0x5c).toByte() }
        return sha256(externe + sha256(interne + message))
    }

    /** HKDF-SHA256 : [longueur] octets de clé tirés de [secret]. */
    fun hkdf(secret: ByteArray, sel: ByteArray, info: ByteArray, longueur: Int): ByteArray {
        val prk = hmac(if (sel.isEmpty()) ByteArray(32) else sel, secret)
        val sortie = ByteArray(longueur)
        var precedent = ByteArray(0)
        var rempli = 0
        var compteur = 1
        while (rempli < longueur) {
            precedent = hmac(prk, precedent + info + byteArrayOf(compteur.toByte()))
            val n = minOf(precedent.size, longueur - rempli)
            precedent.copyInto(sortie, rempli, 0, n)
            rempli += n
            compteur++
        }
        return sortie
    }

    /** Comparaison en temps constant : on ne trahit pas où deux preuves diffèrent. */
    fun egales(a: ByteArray, b: ByteArray): Boolean {
        if (a.size != b.size) return false
        var d = 0
        for (k in a.indices) d = d or (a[k].toInt() xor b[k].toInt())
        return d == 0
    }

    private const val HEX = "0123456789abcdef"

    fun hex(octets: ByteArray): String {
        val s = StringBuilder(octets.size * 2)
        for (b in octets) {
            s.append(HEX[(b.toInt() ushr 4) and 0xf])
            s.append(HEX[b.toInt() and 0xf])
        }
        return s.toString()
    }

    fun depuisHex(t: String): ByteArray? {
        if (t.length % 2 != 0) return null
        return ByteArray(t.length / 2) { k ->
            val h = HEX.indexOf(t[2 * k].lowercaseChar())
            val l = HEX.indexOf(t[2 * k + 1].lowercaseChar())
            if (h < 0 || l < 0) return null
            ((h shl 4) or l).toByte()
        }
    }

    @OptIn(ExperimentalEncodingApi::class)
    fun base64(octets: ByteArray): String = Base64.UrlSafe.encode(octets).trimEnd('=')

    @OptIn(ExperimentalEncodingApi::class)
    fun depuisBase64(t: String): ByteArray? {
        val complet = t.trim() + "=".repeat((4 - t.trim().length % 4) % 4)
        return runCatching { Base64.UrlSafe.decode(complet) }.getOrNull()
    }

    /** L'empreinte courte d'un contenu : 128 bits en hexadécimal, assez pour nommer une photo. */
    fun nom(contenu: ByteArray): String = hex(sha256(contenu).copyOf(16))
}
