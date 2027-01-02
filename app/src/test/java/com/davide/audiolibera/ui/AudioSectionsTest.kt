package com.davide.audiolibera.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Sezioni v1.6.0 + UI ibrida v1.6.1 (B collassabile in Editor,
 * A compatta altrove): una sezione alla volta, Editor
 * prima schermata con le sue sotto-sezioni esistenti, Strumenti /
 * Allinea / Progetti / Export promosse in testa. Nessuna delle 10
 * schede esistenti rimossa o rinumerata.
 */
class AudioSectionsTest {
    @Test fun editorIsPrimary() {
        assertEquals(AudioSection.EDITOR, audioPrimarySection())
        assertEquals(AudioSection.EDITOR, AudioSection.entries.first())
    }

    @Test fun allExistingTabsReachable() {
        val tabs = (0..9).map { audioSectionForTab(it) }
        // Ogni scheda legacy cade in una sezione; Editor ne raccoglie 6.
        assertEquals(6, tabs.count { it == AudioSection.EDITOR })
        assertEquals(AudioSection.STRUMENTI, audioSectionForTab(9))
        assertEquals(AudioSection.ALLINEA, audioSectionForTab(8))
        assertEquals(AudioSection.PROGETTI, audioSectionForTab(7))
        assertEquals(AudioSection.EXPORT, audioSectionForTab(5))
        // Sotto-sezioni Editor = esattamente le schede Editor legacy.
        assertEquals(setOf(0, 1, 2, 3, 4, 6),
            audioEditorSubTabs.map { it.first }.toSet())
        assertEquals(
            listOf("Consigli", "Modifica", "Effetti", "Silenzi",
                "Analisi", "Cronologia"),
            audioEditorSubTabs.map { it.second })
    }

    @Test fun sectionRoundTripKeepsEditorSubTab() {
        // Tornando a Editor si riapre l'ultima sotto-sezione usata.
        assertEquals(2, audioTabForSection(AudioSection.EDITOR, 2))
        assertEquals(6, audioTabForSection(AudioSection.EDITOR, 6))
        // Valore non-Editor (stato vecchio/corrotto): Consigli.
        assertEquals(0, audioTabForSection(AudioSection.EDITOR, 9))
        assertEquals(9, audioTabForSection(AudioSection.STRUMENTI, 2))
        assertEquals(8, audioTabForSection(AudioSection.ALLINEA, 2))
        assertEquals(7, audioTabForSection(AudioSection.PROGETTI, 2))
        assertEquals(5, audioTabForSection(AudioSection.EXPORT, 2))
        AudioSection.entries.forEach { sec ->
            assertEquals(sec, audioSectionForTab(
                audioTabForSection(sec, 0)))
        }
    }

    @Test fun hybridBarOnlyInEditorWithAudio() {
        // v1.6.1 UI ibrida: B collassabile solo in Editor con
        // audio aperto (waveform massima subito); A compatta
        // nelle altre sezioni e senza audio.
        assertTrue(audioUsesCollapsibleBar(AudioSection.EDITOR, true))
        assertTrue(!audioUsesCollapsibleBar(AudioSection.EDITOR, false))
        AudioSection.entries.filter { it != AudioSection.EDITOR }
            .forEach { sec ->
                assertTrue(!audioUsesCollapsibleBar(sec, true))
                assertTrue(!audioUsesCollapsibleBar(sec, false))
            }
    }

    @Test fun labelsAndHintsWhole() {
        assertEquals(
            listOf("Editor", "Strumenti", "Allinea base e voce",
                "Progetti", "Export"),
            AudioSection.entries.map { it.label })
        AudioSection.entries.forEach { sec ->
            assertTrue(audioSectionHint(sec).startsWith(sec.label))
            assertTrue(audioSectionHint(sec).length > sec.label.length)
        }
    }
}
