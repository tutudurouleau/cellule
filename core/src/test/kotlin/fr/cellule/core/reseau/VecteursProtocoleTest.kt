package fr.cellule.core.reseau

import fr.cellule.core.reseau.jvm.ChiffrementJvm
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Les valeurs de référence de docs/v6/PROTOCOLE.md : une autre implémentation
 * (l'iPhone) doit retrouver exactement les mêmes. Vérifiées aussi avec
 * hashlib/hmac de Python, indépendamment de ce code.
 */
class VecteursProtocoleTest {
    private val cle = ByteArray(16) { it.toByte() }
    private val na = ByteArray(16) { (0xA0 + it).toByte() }
    private val nb = ByteArray(16) { (0xB0 + it).toByte() }

    @Test
    fun identifiantEtInvitation() {
        assertEquals("b1f35d00b5883cdd", Projet.idDepuisCle(cle))
        assertEquals("CELLULE-PROJET:1:Q291cnQ:AAECAwQFBgcICQoLDA0ODw", Invitation("Court", cle).texte())
        assertEquals("051721f9-cc93-4c28-9cc3-3a3a69553c17", Projet.uuidBluetooth(Projet.idDepuisCle(cle)))
    }

    @Test
    fun poigneeDeMain() {
        val id = Projet.idDepuisCle(cle)
        val t = Empreintes.sha256("cellule1|$id|aaaaaaaaaaaa:${Empreintes.base64(na)}|bbbbbbbbbbbb:${Empreintes.base64(nb)}")
        assertEquals("fa945393f56b6983fa2f3afa9f7902a4b7ebbd6c22a5b1a2b5b8fb8fa9abc024", Empreintes.hex(t))
        assertEquals("I3Pt2AU6F0tFaG6GeXDoCaB2H_0m0cMHzZu-DHogYg4", Empreintes.base64(Empreintes.hmac(cle, "preuve|aaaaaaaaaaaa|".encodeToByteArray() + t)))
        val k = Empreintes.hkdf(cle, t, "cellule1 session".encodeToByteArray(), 64)
        assertEquals("593a001381b9114ea7e8fa6e42a98bcdf5bc000293513d43b51fe5a4421b8352", Empreintes.hex(k.copyOfRange(0, 32)))
        assertEquals("3f5d1ef7acfa5696548e667fb7d340378138dcdd675d2b8cd215ab069dfe4124", Empreintes.hex(k.copyOfRange(32, 64)))
    }

    @Test
    fun trameScellee() {
        val k1 = Empreintes.depuisHex("593a001381b9114ea7e8fa6e42a98bcdf5bc000293513d43b51fe5a4421b8352")!!
        val nonce = ByteArray(12).also { it[11] = 1 }
        val scelle = ChiffrementJvm().sceller(k1, nonce, """{"t":"au-revoir"}""".encodeToByteArray())
        assertEquals(VECTEUR_SCELLE, Empreintes.hex(scelle))
    }

    @Test
    fun empreintes() {
        val e = Entree(mapOf("x" to Champ(Json.nombre(1.5), Horloge(7, "aaaaaaaaaaaa")), "nom" to Champ(Json.texte("A"), Horloge(3, "bbbbbbbbbbbb"))))
        assertEquals("""{"c":{"nom":["A",3,"bbbbbbbbbbbb"],"x":[1.5,7,"aaaaaaaaaaaa"]}}""", e.json().ecrire())
        assertEquals("1ac910a1911f26c1", e.empreinte)
        val d = Document("plan:1")
        d.fusionner("e:1", e)
        assertEquals("fc33aa835c5291ac", d.empreinte)
        assertEquals("3d760cf9d8f70675e53ce6bdd2ac4305", Empreintes.nom("cellule".encodeToByteArray()))
    }

    companion object {
        const val VECTEUR_SCELLE = "5d1bb475902a8bea67cc7c32f89a9eb72892104f5c363f8939fddbf5db4c3f0d3e"
    }
}
