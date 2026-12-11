package fr.cellule.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChampTelephoneTest {

    /* Module principal type : matrice 4080 × 3072 px, zone active 4000 × 3000,
       capteur de 8,16 × 6,144 mm, focale déclarée 6,0 mm. */
    private val actifL = ChampTelephone.zoneActiveMm(8.16, 4080, 4000)
    private val actifH = ChampTelephone.zoneActiveMm(6.144, 3072, 3000)

    @Test
    fun `la zone active est plus petite que la matrice`() {
        assertEquals(8.0, actifL, 1e-9)
        assertEquals(6.0, actifH, 1e-9)
        /* Données absentes ou incohérentes : on garde la taille publiée. */
        assertEquals(8.16, ChampTelephone.zoneActiveMm(8.16, 0, 4000), 1e-9)
        assertEquals(8.16, ChampTelephone.zoneActiveMm(8.16, 4000, 4080), 1e-9)
    }

    @Test
    fun `le rapport de zoom compte meme quand le recadrage reste plein`() {
        /* Android 11 et plus : CameraX zoome par CONTROL_ZOOM_RATIO, le recadrage reste plein. */
        assertEquals(0.5, ChampTelephone.fractionVue(1.0, 1.0, 2.0), 1e-9)
        /* Avant Android 11 : seul le recadrage existe. */
        assertEquals(0.5, ChampTelephone.fractionVue(0.5, 0.5, null), 1e-9)
        /* Un téléphone qui recopie son zoom dans le recadrage n'est pas compté deux fois. */
        assertEquals(0.5, ChampTelephone.fractionVue(0.5, 0.5, 2.0), 1e-9)
        /* Zoom inférieur à 1 (ultra grand-angle d'une caméra logique) : le champ s'élargit. */
        assertEquals(1.0 / 0.6, ChampTelephone.fractionVue(1.0, 1.0, 0.6), 1e-9)
        /* Un recadrage aux proportions d'un flux 16:9 n'est pas un zoom. */
        assertEquals(1.0, ChampTelephone.fractionVue(1.0, 0.75, 1.0), 1e-9)
    }

    @Test
    fun `l'equivalence suit le zoom a la lettre`() {
        val z1 = ChampTelephone.equivalence(6.0, actifL, actifH, ChampTelephone.fractionVue(1.0, 1.0, 1.0), 4.0 / 3.0)
        val z14 = ChampTelephone.equivalence(6.0, actifL, actifH, ChampTelephone.fractionVue(1.0, 1.0, 1.4), 4.0 / 3.0)
        /* 36 × 6 / 8 = 27 mm en largeur au zoom 1. */
        assertEquals(27.0, z1.equivalentGrandCote, 1e-9)
        assertEquals(27.0 * 1.4, z14.equivalentGrandCote, 1e-9)
        /* La focale réelle ne change pas avec le zoom. */
        assertEquals(6.0, z14.focaleReelleMm, 1e-9)
    }

    @Test
    fun `un 35 mm plein format se trace a la bonne taille sur le telephone zoome`() {
        /* Le téléphone zoomé à ×1,4 : son image vaut 37,8 mm en largeur ; un
           35 mm voit un peu plus large, il ne doit donc pas tenir dans l'image. */
        val e = ChampTelephone.equivalence(6.0, actifL, actifH, 1 / 1.4, 4.0 / 3.0)
        val photo = ChampPhoto(e.angleHorizontal, e.angleVertical)
        val cadre35 = CadrePlan(capteurLargeurMm = 36.0, capteurHauteurMm = 24.0, focaleMm = 35.0)
        val (fl, _) = Cadreur.fractions(photo, cadre35)!!
        assertEquals(37.8 / 35.0, fl, 1e-6)
        /* Au zoom 1 (27 mm), le même 35 mm occupe 27/35 de la largeur. */
        val e1 = ChampTelephone.equivalence(6.0, actifL, actifH, 1.0, 4.0 / 3.0)
        val (fl1, _) = Cadreur.fractions(ChampPhoto(e1.angleHorizontal, e1.angleVertical), cadre35)!!
        assertEquals(27.0 / 35.0, fl1, 1e-6)
    }

    @Test
    fun `le zoom qui donne un 35 mm`() {
        val e1 = ChampTelephone.equivalence(6.0, actifL, actifH, 1.0, 4.0 / 3.0)
        val zoom = 35.0 / e1.equivalentGrandCote
        val e = ChampTelephone.equivalence(6.0, actifL, actifH, ChampTelephone.fractionVue(1.0, 1.0, zoom), 4.0 / 3.0)
        assertEquals(35.0, e.equivalentGrandCote, 1e-9)
    }

    @Test
    fun `un ratio choisi telephone debout se prend dans la hauteur du capteur`() {
        /* Téléphone debout : l'écran montre l'image tournée, un 3:2 couché à
           l'écran se découpe dans le petit côté du capteur. */
        val rapport = ChampTelephone.rapportDansLeSensDuCapteur(1.5, imageTournee = true)
        val e = ChampTelephone.equivalence(6.0, actifL, actifH, 1.0, rapport)
        /* Le grand côté du 3:2 est le petit côté du capteur, 6 mm : 36 mm d'équivalent. */
        assertEquals(6.0, maxOf(e.cadre.largeurMm, e.cadre.hauteurMm), 1e-9)
        assertEquals(36.0, e.equivalentGrandCote, 1e-9)
        /* Couché, le même 3:2 garde toute la largeur du capteur : 27 mm. */
        val couche = ChampTelephone.equivalence(6.0, actifL, actifH, 1.0, ChampTelephone.rapportDansLeSensDuCapteur(1.5, false))
        assertEquals(27.0, couche.equivalentGrandCote, 1e-9)
    }

    @Test
    fun `l'etalonnage allonge ou raccourcit la focale`() {
        val e = ChampTelephone.equivalence(6.0, actifL, actifH, 1.0, 4.0 / 3.0, etalonnage = 0.02)
        assertEquals(6.12, e.focaleReelleMm, 1e-9)
        assertEquals(27.0 * 1.02, e.equivalentGrandCote, 1e-9)
    }

    @Test
    fun `la focale mesuree en usine`() {
        /* 3000 px de focale sur une matrice de 4080 px pour 8,16 mm : 6 mm. */
        assertEquals(6.0, ChampTelephone.focaleEtalonneeMm(3000.0, 8.16, 4080)!!, 1e-9)
        assertNull(ChampTelephone.focaleEtalonneeMm(0.0, 8.16, 4080))
    }

    @Test
    fun `le grand cote ne depend pas du sens de l'image`() {
        val couche = Focales.equivalence(Cadre(36.0, 24.0), 35.0)
        val debout = Focales.equivalence(Cadre(24.0, 36.0), 35.0)
        assertEquals(35.0, couche.equivalentGrandCote, 1e-9)
        assertEquals(35.0, debout.equivalentGrandCote, 1e-9)
        assertTrue(debout.equivalentHorizontal > 35.0)
    }
}
