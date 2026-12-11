package fr.cellule.core

import kotlin.test.Test
import kotlin.test.assertEquals

class ModulesCameraTest {

    @Test
    fun `une camera logique et ses objectifs`() {
        val liste = ModulesCamera.ranger(
            listOf(
                ModuleCamera("0", null, 5.4, 24.0, logique = true),
                ModuleCamera("0", "2", 5.4, 24.0),
                ModuleCamera("0", "3", 1.7, 15.0, miseAuPointFixe = true),
                ModuleCamera("0", "4", 9.0, 50.0)
            )
        )
        assertEquals(listOf("Auto", "15 mm · MAP fixe", "24 mm", "50 mm"), liste.map { it.libelle })
        assertEquals(listOf("0", "0/3", "0/2", "0/4"), liste.map { it.cle })
    }

    @Test
    fun `un objectif deja public n'est pas propose deux fois`() {
        val liste = ModulesCamera.ranger(
            listOf(
                ModuleCamera("0", null, 5.4, 24.0, logique = true),
                ModuleCamera("2", null, 1.7, 15.0),
                ModuleCamera("0", "5", 1.7, 15.0),
                ModuleCamera("0", "6", 9.0, 50.0),
                /* Le même objectif vu dans une seconde caméra logique. */
                ModuleCamera("61", "6", 9.0, 50.0)
            )
        )
        assertEquals(listOf("0", "2", "0/6"), liste.map { it.cle })
    }

    @Test
    fun `sans camera logique rien ne change`() {
        val liste = ModulesCamera.ranger(
            listOf(ModuleCamera("0", null, 5.4, 26.0), ModuleCamera("2", null, 2.2, 13.0, monochrome = true))
        )
        assertEquals(listOf("13 mm · N&B", "26 mm"), liste.map { it.libelle })
    }
}
