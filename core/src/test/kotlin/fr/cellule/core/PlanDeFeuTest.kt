package fr.cellule.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlanDeFeuTest {
    private fun projo(id: Long, numero: Int? = null, symbole: String = "FRESNEL", lampe: String = "TUNGSTENE", x: Double = 0.0, y: Double = 0.0) =
        ElementSol(id, TypeElement.PROJECTEUR, x, y, symbole = symbole, lampe = lampe, numero = numero)

    @Test
    fun numerotationDansLOrdreEtSansDoublon() {
        val plan = PlanSol(1, "p", elements = listOf(projo(1), projo(2, numero = 1), projo(3), ElementSol(4, TypeElement.MUR, 0.0, 0.0)))
        assertEquals(mapOf(1L to 2, 2L to 1, 3L to 3), PlanDeFeu.numeros(plan))
        assertEquals(4, PlanDeFeu.prochainNumero(plan))
        assertEquals(listOf(1, 2, 3), PlanDeFeu.renumeroter(plan).elements.mapNotNull { it.numero })
    }

    @Test
    fun ancienPlanSansNumeros() {
        val plan = PlanSol(1, "p", elements = listOf(projo(7), projo(8)))
        assertNull(plan.elements.first().numero)
        assertEquals(listOf(1, 2), PlanDeFeu.tableau(plan) { null }.map { it.numero })
    }

    @Test
    fun legendeSansDoublon() {
        val plan = PlanSol(1, "p", elements = (1L..5L).map { projo(it) } + projo(6, symbole = "PANNEAU", lampe = "LED"))
        val (formes, sources) = PlanDeFeu.legende(plan) { null }
        assertEquals(listOf(SymboleProjecteur.FRESNEL, SymboleProjecteur.PANNEAU), formes)
        assertEquals(listOf(SourceLampe.TUNGSTENE, SourceLampe.LED), sources)
    }

    @Test
    fun porteeDuFaisceau() {
        assertEquals(6.0, PlanDeFeu.portee(null), 1e-9)
        /* 10 000 cd : 100 lux à 10 m. */
        assertEquals(10.0, PlanDeFeu.portee(10_000.0), 1e-9)
        /* Deux diaphs de perte : quatre fois moins de lumière, moitié moins loin. */
        assertEquals(5.0, PlanDeFeu.portee(10_000.0, 2.0), 1e-9)
        assertEquals(PlanDeFeu.PORTEE_MAX, PlanDeFeu.portee(1e9), 1e-9)
    }

    @Test
    fun calquesEtVerrou() {
        val mur = ElementSol(1, TypeElement.MUR, 0.0, 0.0, largeur = 4.0)
        val plan = PlanSol(1, "p", elements = listOf(mur, projo(2), ElementSol(3, TypeElement.MACHINERIE, 1.0, 1.0, objet = "DOLLY")))
        assertEquals(3, PlanDeFeu.visibles(plan).size)
        val sansLumiere = PlanDeFeu.montrer(plan, Calque.LUMIERE, false)
        assertEquals(listOf(1L, 3L), PlanDeFeu.visibles(sansLumiere).map { it.identifiant })
        assertEquals(plan.calquesMasques, PlanDeFeu.montrer(sansLumiere, Calque.LUMIERE, true).calquesMasques)
        assertEquals(listOf(2L, 3L), PlanDeFeu.saisissables(plan.copy(decorVerrouille = true)).map { it.identifiant })
        assertEquals("Dolly", ListeTournage.complete(plan, { "" }, { null }, { null }).first { it.categorie == "Machinerie" && it.nom == "Dolly" }.nom)
    }

    @Test
    fun porteAccrocheeAuMur() {
        val mur = ElementSol(1, TypeElement.MUR, 2.0, 1.0, rotation = 0.0, largeur = 4.0)
        val a = PlanDeFeu.accrocher(3.0, 1.2, listOf(mur), 0.4)!!
        assertEquals(3.0, a.first, 1e-9)
        assertEquals(1.0, a.second, 1e-9)
        assertEquals(0.0, a.third, 1e-9)
        /* Au-delà du bout du mur : ramenée au bout. */
        assertEquals(4.0, PlanDeFeu.accrocher(4.2, 1.0, listOf(mur), 0.4)!!.first, 1e-9)
        assertNull(PlanDeFeu.accrocher(3.0, 2.0, listOf(mur), 0.4))
    }

    @Test
    fun tailleParForme() {
        assertEquals(1.2, PlanDeFeu.tailleApprox(SymboleProjecteur.TUBE), 1e-9)
        val neuf = projo(1)
        assertEquals(1.2, PlanDeFeu.tailleApres(neuf, SymboleProjecteur.FRESNEL, SymboleProjecteur.TUBE), 1e-9)
        val fresnel = neuf.copy(largeur = PlanDeFeu.tailleApprox(SymboleProjecteur.FRESNEL))
        assertEquals(0.7, PlanDeFeu.tailleApres(fresnel, SymboleProjecteur.FRESNEL, SymboleProjecteur.PANNEAU), 1e-9)
        /* Une taille saisie à la main ne bouge plus. */
        val saisi = neuf.copy(largeur = 0.77)
        assertEquals(0.77, PlanDeFeu.tailleApres(saisi, SymboleProjecteur.FRESNEL, SymboleProjecteur.TUBE), 1e-9)
    }

    @Test
    fun guidesDAlignement() {
        val voisins = listOf(projo(1, x = 2.0, y = 5.0), projo(2, x = 2.3, y = -1.0))
        val a = PlanDeFeu.aligner(2.1, 0.0, voisins, 0.15)
        assertEquals(2.0, a.x, 1e-9)
        assertEquals(2.0, a.guideX!!, 1e-9)
        assertEquals(0.0, a.y, 1e-9)
        assertNull(a.guideY)
        assertEquals(90.0, PlanDeFeu.calerRotation(92.0), 1e-9)
        assertEquals(97.0, PlanDeFeu.calerRotation(97.0), 1e-9)
    }

    @Test
    fun lassoLibre() {
        /* Un « L » tracé au doigt : le creux du L n'est pas pris. */
        val l = listOf(0.0 to 0.0, 2.0 to 0.0, 2.0 to 1.0, 1.0 to 1.0, 1.0 to 3.0, 0.0 to 3.0)
        kotlin.test.assertTrue(PlanDeFeu.dansContour(0.5, 2.5, l))
        kotlin.test.assertTrue(PlanDeFeu.dansContour(1.5, 0.5, l))
        kotlin.test.assertFalse(PlanDeFeu.dansContour(1.5, 2.0, l))
        kotlin.test.assertFalse(PlanDeFeu.dansContour(5.0, 0.5, l))
        kotlin.test.assertFalse(PlanDeFeu.dansContour(0.5, 0.5, l.take(2)))
    }

    @Test
    fun couleurs() {
        assertEquals(0xFFE53935.toInt(), PlanDeFeu.couleurRvb("#E53935"))
        assertEquals(0xFF00ACC1.toInt(), PlanDeFeu.couleurRvb("00acc1"))
        assertNull(PlanDeFeu.couleurRvb(""))
        assertNull(PlanDeFeu.couleurRvb("#12345"))
        assertNull(PlanDeFeu.couleurRvb("#GGGGGG"))
        PlanDeFeu.COULEURS.forEach { kotlin.test.assertNotNull(PlanDeFeu.couleurRvb(it)) }
    }
}
