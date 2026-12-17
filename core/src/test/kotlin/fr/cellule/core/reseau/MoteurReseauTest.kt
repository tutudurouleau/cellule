package fr.cellule.core.reseau

import fr.cellule.core.reseau.jvm.EcouteurMoteur
import fr.cellule.core.reseau.jvm.MoteurReseau
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** De vraies connexions TCP sur la machine : trois téléphones en ligne, celui du milieu relaie. */
class MoteurReseauTest {

    private fun attendre(ms: Long = 8000, condition: () -> Boolean): Boolean {
        val fin = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < fin) {
            if (condition()) return true
            Thread.sleep(50)
        }
        return condition()
    }

    @Test
    fun troisTelephonesEnTcp() {
        val cle = ByteArray(16) { (it * 7).toByte() }
        val journal = java.util.Collections.synchronizedList(ArrayList<String>())
        val dossiers = HashMap<String, java.io.File>()
        fun moteur(nom: String): MoteurReseau {
            val dossier = Files.createTempDirectory("cellule-$nom").toFile().also { dossiers[nom] = it }
            return MoteurReseau(Projet(cle, "Test", nom), Identite(nom, nom, 0), dossier, object : EcouteurMoteur {
                override fun journal(message: String) {
                    journal.add("$nom : $message")
                }
            })
        }
        val a = moteur("a")
        val b = moteur("b")
        val c = moteur("c")
        try {
            val portB = b.ecouter()
            val portC = c.ecouter()
            a.connecter("127.0.0.1", portB)
            b.connecter("127.0.0.1", portC)
            assertTrue(attendre { a.sur { it.estRelie("b") }.get() && b.sur { it.estRelie("c") }.get() }, journal.joinToString("\n"))
            val photo = ByteArray(200_000) { (it % 253).toByte() }
            a.sur { n ->
                val nom = n.ajouterBlob(photo)
                n.ecrire("dossier:r", mapOf("i:1" to mapOf("titre" to Json.texte("Escalier"), "blob" to Json.texte(nom))))
            }.get(2, TimeUnit.SECONDS)
            assertTrue(attendre {
                c.sur { n -> n.projet.document("dossier:r")?.entree("i:1")?.valeur("titre") }.get() == Json.texte("Escalier")
            }, journal.joinToString("\n"))
            val nom = Empreintes.nom(photo)
            assertTrue(attendre { c.sur { it.aLeBlob(nom) }.get() }, "la photo arrive par le relais")
            assertTrue(attendre { c.sur { n -> n.presences().any { it.appareil == "a" && it.sauts == 2 } }.get() })
        } finally {
            listOf(a, b, c).forEach { it.arreter() }
        }
        /* Le projet a été enregistré et se relit. */
        val relu = MoteurReseau.charger(dossiers.getValue("c"), "c")!!
        assertEquals(Json.texte("Escalier"), relu.document("dossier:r")?.entree("i:1")?.valeur("titre"))
    }
}
