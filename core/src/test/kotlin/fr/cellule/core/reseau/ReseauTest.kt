package fr.cellule.core.reseau

import fr.cellule.core.ElementSol
import fr.cellule.core.PlanSol
import fr.cellule.core.TypeElement
import fr.cellule.core.reseau.jvm.ChiffrementJvm
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Un plateau simulé : des nœuds, des tuyaux, une file d'événements et une horloge à la main. */
class Simu {
    var t = 1_000_000L
    val file = ArrayDeque<() -> Unit>()
    val noeuds = ArrayList<Noeud>()
    val journal = ArrayList<String>()
    val changes = HashMap<String, MutableList<Map<String, Set<String>>>>()

    fun noeud(nom: String, cle: ByteArray, blobs: MagasinBlobs = MagasinMemoire()): Noeud {
        val p = Projet(cle, "Projet test", nom)
        val n = Noeud(p, Identite(nom, nom.uppercase(), 0xFF0000FF), ChiffrementJvm(), blobs, object : EcouteurNoeud {
            override fun journal(message: String) {
                journal.add("$nom : $message")
            }
            override fun documentsChanges(changes: Map<String, Set<String>>, distant: Boolean) {
                if (distant) this@Simu.changes.getOrPut(nom) { ArrayList() }.add(changes)
            }
        }) { t }
        noeuds.add(n)
        return n
    }

    inner class CanalSimu(override val entrant: Boolean, override val rapide: Boolean) : Canal {
        lateinit var autre: CanalSimu
        lateinit var noeud: Noeud
        lateinit var lien: Noeud.Lien
        var ferme = false
        var octets = 0L
        override val nature = if (rapide) "Wi-Fi" else "Bluetooth"
        override fun envoyer(trame: ByteArray) {
            if (ferme) return
            octets += trame.size
            file.add { if (!autre.ferme) autre.noeud.trameRecue(autre.lien, trame) }
        }
        override fun fermer() {
            if (ferme) return
            ferme = true
            file.add {
                if (!autre.ferme) {
                    autre.ferme = true
                    autre.noeud.canalFerme(autre.lien)
                }
            }
        }
    }

    fun relier(a: Noeud, b: Noeud, rapide: Boolean = true): Pair<CanalSimu, CanalSimu> {
        val ca = CanalSimu(false, rapide)
        val cb = CanalSimu(true, rapide)
        ca.autre = cb; cb.autre = ca
        ca.noeud = a; cb.noeud = b
        ca.lien = a.canalOuvert(ca)
        cb.lien = b.canalOuvert(cb)
        pomper()
        return ca to cb
    }

    fun couper(c: CanalSimu) {
        c.fermer()
        c.noeud.canalFerme(c.lien)
        pomper()
    }

    fun pomper(max: Int = 200_000) {
        var n = 0
        while (file.isNotEmpty() && n++ < max) file.removeFirst()()
    }

    fun avancer(ms: Long, pas: Long = 100) {
        var reste = ms
        while (reste > 0) {
            t += pas
            reste -= pas
            noeuds.forEach { it.tic() }
            pomper()
        }
    }
}

class ReseauTest {
    private val cle = ByteArray(16) { it.toByte() }

    /* ── Briques ────────────────────────────────────────────────────────── */

    @Test
    fun jsonCanonique() {
        val j = Json.lire("""{ "b": [1, 2.5, -3e2, true, null], "a": "é\"\n\u00e9" , "c": {} }""")
        assertEquals("""{"a":"é\"\né","b":[1,2.5,-300,true,null],"c":{}}""", j.ecrire())
        assertEquals(j, Json.lire(j.ecrire()))
        assertEquals("0.1", Json.Nombre(0.1).ecrire())
        assertEquals("1234567890123", Json.nombre(1234567890123L).ecrire())
    }

    @Test
    fun empreintesStandard() {
        /* FIPS 180-4, exemple « abc ». */
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Empreintes.hex(Empreintes.sha256("abc")))
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", Empreintes.hex(Empreintes.sha256("")))
        val long = "a".repeat(1000)
        assertEquals(Empreintes.hex(java.security.MessageDigest.getInstance("SHA-256").digest(long.toByteArray())), Empreintes.hex(Empreintes.sha256(long)))
        /* RFC 4231, cas 2. */
        assertEquals(
            "5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843",
            Empreintes.hex(Empreintes.hmac("Jefe".toByteArray(), "what do ya want for nothing?".toByteArray()))
        )
        /* RFC 5869, cas 1. */
        val okm = Empreintes.hkdf(
            Empreintes.depuisHex("0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b")!!,
            Empreintes.depuisHex("000102030405060708090a0b0c")!!,
            Empreintes.depuisHex("f0f1f2f3f4f5f6f7f8f9")!!, 42
        )
        assertEquals("3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865", Empreintes.hex(okm))
        val b = byteArrayOf(0, -1, 7, 42, -128)
        assertTrue(b.contentEquals(Empreintes.depuisBase64(Empreintes.base64(b))))
    }

    @Test
    fun fusionCommutative() {
        val a = Entree(mapOf("x" to Champ(Json.nombre(1), Horloge(1, "a")), "y" to Champ(Json.nombre(5), Horloge(3, "a"))))
        val b = Entree(mapOf("x" to Champ(Json.nombre(2), Horloge(2, "b"))), Horloge(2, "b"))
        val c = Entree(mapOf("g" to Champ(Json.texte("216"), Horloge(4, "c"))))
        assertEquals(a.fusion(b).fusion(c), c.fusion(b).fusion(a))
        assertEquals(a.fusion(a), a)
        val f = a.fusion(b)
        assertEquals(Json.nombre(2), f.valeur("x"))
        assertTrue(f.existe, "y écrit après la suppression : l'entrée revit")
        assertFalse(Entree(mapOf("x" to Champ(Json.nombre(1), Horloge(1, "a"))), Horloge(2, "b")).existe)
    }

    @Test
    fun invitation() {
        val i = Invitation("Court « Nuit »", cle, listOf("192.168.1.20:41234"))
        val lue = Invitation.lire("Rejoins-moi : " + i.texte() + " !")
        assertEquals(i, lue)
        assertEquals(Projet.idDepuisCle(cle), lue!!.idProjet)
        assertNull(Invitation.lire("CELLULE-PROJET:1:abc:court"))
    }

    @Test
    fun projetEnregistre() {
        val p = Projet(cle, "Court", "a")
        p.modifier("plan:1", "e:1", mapOf("x" to Json.nombre(1.5)))
        p.supprimer("plan:1", "e:1")
        val relu = Projet.depuis(Json.lire(p.json().ecrire()), "a")!!
        assertEquals(p.empreintes(), relu.empreintes())
        assertTrue(relu.tic().compteur > p.horloge - 1)
    }

    /* ── Le maillage ────────────────────────────────────────────────────── */

    @Test
    fun relaisParLeTelephoneDuMilieu() {
        val s = Simu()
        val a = s.noeud("a", cle)
        val b = s.noeud("b", cle)
        val c = s.noeud("c", cle)
        s.relier(a, b)
        s.relier(b, c)
        assertTrue(a.estRelie("b") && c.estRelie("b") && !a.estRelie("c"))
        a.ecrire("plan:1", mapOf("e:7" to mapOf("x" to Json.nombre(2.0), "gelatine" to Json.texte("216"))))
        s.pomper()
        assertEquals(Json.texte("216"), c.projet.document("plan:1")?.entree("e:7")?.valeur("gelatine"))
        /* La présence de A arrive à C par un relais. */
        a.presence("plan:1", listOf("e:7"), listOf(0.0, 0.0, 50.0))
        s.avancer(300)
        val vueParC = c.presences().first { it.appareil == "a" }
        assertEquals(2, vueParC.sauts)
        assertEquals(listOf("e:7"), vueParC.selection)
        assertEquals(1, c.presences().first { it.appareil == "b" }.sauts)
    }

    @Test
    fun rattrapageApresUneAbsence() {
        val s = Simu()
        val a = s.noeud("a", cle)
        val b = s.noeud("b", cle)
        val (ca, _) = s.relier(a, b)
        a.ecrire("plan:1", mapOf("e:1" to mapOf("x" to Json.nombre(1))))
        s.pomper()
        s.couper(ca)
        /* Chacun travaille de son côté, y compris sur le même projecteur. */
        a.ecrire("plan:1", mapOf("e:1" to mapOf("x" to Json.nombre(3)), "e:2" to mapOf("x" to Json.nombre(9))))
        b.ecrire("plan:1", mapOf("e:1" to mapOf("gelatine" to Json.texte("1/2 CTO"))))
        b.ecrire("dossier:r", mapOf("i:1" to mapOf("titre" to Json.texte("Cuisine"))))
        s.t += 60_000
        b.ecrire("plan:1", mapOf("e:1" to null))
        s.t += 60_000
        a.ecrire("plan:1", mapOf("e:1" to mapOf("y" to Json.nombre(4))))
        s.relier(a, b)
        s.avancer(500)
        assertEquals(a.projet.empreintes(), b.projet.empreintes())
        val e1 = b.projet.document("plan:1")!!.entree("e:1")!!
        assertTrue(e1.existe, "le déplacement fait après la suppression la fait revivre")
        assertEquals(Json.texte("1/2 CTO"), e1.valeur("gelatine"))
        assertEquals(Json.nombre(4), e1.valeur("y"))
        assertEquals(Json.texte("Cuisine"), a.projet.document("dossier:r")?.entree("i:1")?.valeur("titre"))
    }

    @Test
    fun convergenceAQuatreEnDesordre() {
        val s = Simu()
        val n = (1..4).map { s.noeud("n$it", cle) }
        /* Un carré : chacun relié à deux autres. */
        s.relier(n[0], n[1]); s.relier(n[1], n[2]); s.relier(n[2], n[3]); s.relier(n[3], n[0])
        repeat(30) { k ->
            val qui = n[k % 4]
            qui.ecrire("plan:x", mapOf("e:${k % 5}" to mapOf("x" to Json.nombre(k), "par" to Json.texte(qui.identite.appareil))))
            if (k % 7 == 0) qui.ecrire("plan:x", mapOf("e:${(k + 2) % 5}" to null))
        }
        s.avancer(1000)
        val ref = n[0].projet.empreintes()
        n.forEach { assertEquals(ref, it.projet.empreintes()) }
    }

    @Test
    fun mauvaiseCleRefusee() {
        val s = Simu()
        val a = s.noeud("a", cle)
        val intrus = s.noeud("x", ByteArray(16) { 9 })
        s.relier(a, intrus)
        assertFalse(a.estRelie("x"))
        assertTrue(a.liens().isEmpty())
    }

    @Test
    fun memeIdentifiantDeProjetMaisAutreCle() {
        /* Un faux qui annoncerait l'identifiant public sans la clé : sa preuve ne tient pas. */
        val s = Simu()
        val a = s.noeud("a", cle)
        val faux = Noeud(object : Any() {}.let { Projet(ByteArray(16) { 3 }, "Faux", "f") }, Identite("f", "F", 0), ChiffrementJvm(), MagasinMemoire(), object : EcouteurNoeud {}) { s.t }
        s.noeuds.add(faux)
        s.relier(a, faux)
        assertFalse(a.estRelie("f"))
    }

    @Test
    fun unSeulLienParAppareil() {
        val s = Simu()
        val a = s.noeud("a", cle)
        val b = s.noeud("b", cle)
        s.relier(a, b, rapide = false)
        s.relier(a, b, rapide = true)
        s.avancer(200)
        assertEquals(1, a.liens().size)
        assertEquals("Wi-Fi", a.liens().single().nature)
        assertEquals(1, b.liens().size)
    }

    @Test
    fun photoParDeuxSauts() {
        val s = Simu()
        val a = s.noeud("a", cle)
        val b = s.noeud("b", cle)
        val c = s.noeud("c", cle)
        s.relier(a, b)
        s.relier(b, c, rapide = false)
        val photo = ByteArray(100_000) { (it * 31 % 251).toByte() }
        val nom = a.ajouterBlob(photo)
        a.ecrire("dossier:r", mapOf("i:1" to mapOf("genre" to Json.texte("PHOTO"), "blob" to Json.texte(nom))))
        s.avancer(8000)
        assertTrue(b.aLeBlob(nom))
        assertTrue(c.aLeBlob(nom))
        assertTrue(c.blobsManquants().isEmpty())
    }

    @Test
    fun silencePuisFermeture() {
        val s = Simu()
        val a = s.noeud("a", cle)
        val b = s.noeud("b", cle)
        val (ca, cb) = s.relier(a, b)
        /* Le tuyau ne transmet plus rien, sans prévenir (Wi-Fi perdu). */
        ca.ferme = true; cb.ferme = true
        s.avancer(Noeud.DELAI_SILENCE + 1000, pas = 1000)
        assertTrue(a.liens().isEmpty())
        assertTrue(a.presences().isEmpty())
    }

    /* ── Le plan de feu partagé ─────────────────────────────────────────── */

    private fun planTest() = PlanSol(
        identifiant = 42, nom = "Cuisine", jourId = 3,
        elements = listOf(
            ElementSol(1, TypeElement.PROJECTEUR, 1.0, 2.0, rotation = 45.0, gelatine = "216", numero = 1, hauteur = 2.4),
            ElementSol(2, TypeElement.COMEDIEN, 0.0, 0.0, nom = "Marie", couleur = "#FF8800")
        ),
        grille = false, nordDeg = 30.0, lieu = "Studio"
    )

    @Test
    fun planAllerRetour() {
        val p = Projet(cle, "Court", "a")
        val plan = planTest()
        PlanPartage.changements(plan, null).forEach { (k, v) -> p.modifier("plan:c", k, v!!) }
        val doc = p.document("plan:c")!!
        assertEquals(PlanPartage.GENRE, doc.genre)
        val base = PlanSol(identifiant = 7, nom = "", jourId = 9, grille = true)
        val relu = PlanPartage.plan(doc, base)
        assertEquals(plan.elements, relu.elements)
        assertEquals("Studio", relu.lieu)
        assertEquals(30.0, relu.nordDeg)
        assertEquals(7, relu.identifiant)
        assertEquals(9, relu.jourId)
        assertTrue(relu.grille, "la grille est une préférence d'affichage : elle reste locale")
        assertTrue(PlanPartage.changements(plan, doc).isEmpty(), "rien à réécrire")
        /* Un élément déplacé, un supprimé : deux écritures seulement. */
        val bouge = plan.copy(elements = listOf(plan.elements[0].copy(x = 3.0)))
        val ch = PlanPartage.changements(bouge, doc)
        assertEquals(setOf("e:1", "e:2"), ch.keys)
        assertNull(ch["e:2"])
    }

    @Test
    fun planAppliqueSansToucherAuReste() {
        val p = Projet(cle, "Court", "a")
        val plan = planTest()
        PlanPartage.changements(plan, null).forEach { (k, v) -> p.modifier("plan:c", k, v!!) }
        val doc = p.document("plan:c")!!
        p.modifier("plan:c", "e:1", mapOf("x" to Json.nombre(5)))
        p.supprimer("plan:c", "e:2")
        p.modifier("plan:c", "e:3", PlanPartage.champsElement(ElementSol(3, TypeElement.CAMERA, 1.0, 1.0, nom = "A")))
        /* Le plan affiché a un changement local pas encore envoyé, sur un autre élément. */
        val affiche = plan.copy(elements = plan.elements + ElementSol(4, TypeElement.REPERE, 9.0, 9.0))
        val r = PlanPartage.appliquer(affiche, doc, setOf("e:1", "e:2", "e:3"))
        assertEquals(listOf(1L, 4L, 3L), r.elements.map { it.identifiant })
        assertEquals(5.0, r.element(1)!!.x)
        assertNotNull(r.element(4))
    }

    @Test
    fun planAPlusieursEnDirect() {
        val s = Simu()
        val a = s.noeud("a", cle)
        val b = s.noeud("b", cle)
        s.relier(a, b)
        val plan = planTest()
        a.ecrire("plan:c", PlanPartage.changements(plan, a.projet.document("plan:c")))
        s.pomper()
        val chezB = PlanPartage.plan(b.projet.document("plan:c")!!, PlanSol(100, ""))
        assertEquals(plan.elements, chezB.elements)
        /* B change la gélatine pendant que A déplace le même projecteur. */
        val bModifie = chezB.copy(elements = chezB.elements.map { if (it.identifiant == 1L) it.copy(gelatine = "1/2 CTB") else it })
        val aModifie = plan.copy(elements = plan.elements.map { if (it.identifiant == 1L) it.copy(x = 4.0) else it })
        b.ecrire("plan:c", PlanPartage.changements(bModifie, b.projet.document("plan:c")))
        a.ecrire("plan:c", PlanPartage.changements(aModifie, a.projet.document("plan:c")))
        s.pomper()
        listOf(a, b).forEach { n ->
            val e = PlanPartage.plan(n.projet.document("plan:c")!!, PlanSol(0, "")).element(1)!!
            assertEquals(4.0, e.x)
            assertEquals("1/2 CTB", e.gelatine)
        }
        assertTrue(s.changes["b"]!!.isNotEmpty())
    }

    @Test
    fun jeNEcraseRienQueJeNAiPasRecu() {
        val s = Simu()
        val a = s.noeud("a", cle)
        val b = s.noeud("b", cle)
        s.relier(a, b)
        val plan = planTest()
        a.ecrire("plan:c", PlanPartage.changementsDepuis(null, plan))
        s.pomper()
        /* B change la gélatine ; A, qui ne l'a pas encore reçue, déplace le projecteur et renomme le plan. */
        val chezB = PlanPartage.plan(b.projet.document("plan:c")!!, PlanSol(100, ""))
        b.ecrire("plan:c", PlanPartage.changementsDepuis(chezB, chezB.copy(elements = chezB.elements.map { if (it.identifiant == 1L) it.copy(gelatine = "CTO") else it })))
        val aModifie = plan.copy(nom = "Salon, nuit", elements = plan.elements.map { if (it.identifiant == 1L) it.copy(x = 7.0) else it })
        val ecritures = PlanPartage.changementsDepuis(plan, aModifie)
        assertEquals(setOf("x"), ecritures[PlanPartage.cleElement(1)]!!.keys)
        a.ecrire("plan:c", ecritures)
        s.pomper()
        listOf(a, b).forEach { n ->
            val doc = n.projet.document("plan:c")!!
            val e = PlanPartage.plan(doc, PlanSol(0, "")).element(1)!!
            assertEquals(7.0, e.x)
            assertEquals("CTO", e.gelatine)
            assertEquals("Salon, nuit", PlanPartage.appliquer(PlanSol(0, "x"), doc, setOf(Document.META)).nom)
        }
        /* Rien n'a changé : rien ne part. */
        assertTrue(PlanPartage.changementsDepuis(aModifie, aModifie).isEmpty())
        /* Un projecteur retiré : sa suppression part. */
        val sans = aModifie.copy(elements = aModifie.elements.filter { it.identifiant != 1L })
        assertEquals(null, PlanPartage.changementsDepuis(aModifie, sans)[PlanPartage.cleElement(1)])
        assertTrue(PlanPartage.cleElement(1) in PlanPartage.changementsDepuis(aModifie, sans).keys)
    }
}
