// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.domain.alerts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertLanguageTest {

    private val english = AlertLanguage.readerLanguages("en", "en")

    @Test fun `reader languages are English, the app's, the edition's and the topics'`() {
        assertEquals(setOf("en"), english)
        assertEquals(setOf("en", "ar", "fr"), AlertLanguage.readerLanguages("ar", "ar", listOf("fr-FR", null)))
    }

    @Test fun `foreign headlines are recognised`() {
        assertEquals("es", AlertLanguage.guess("Jensen Huang reconoce que se produjo contrabando de chips de Nvidia a China"))
        assertEquals("fr", AlertLanguage.guess("Le président annonce une réforme des retraites pour les fonctionnaires"))
        assertEquals("nl", AlertLanguage.guess("Kabinet wil het aantal asielzoekers voor de zomer van een nieuwe wet beperken"))
        assertEquals("de", AlertLanguage.guess("Die Regierung will das Gesetz nach der Wahl mit den Ländern ändern"))
        assertEquals("ar", AlertLanguage.guess("عاجل: انفجار في وسط العاصمة"))
    }

    @Test fun `only readable alerts pass`() {
        assertFalse(AlertLanguage.readable("Jensen Huang reconoce que se produjo contrabando de chips de Nvidia a China", english))
        assertFalse(AlertLanguage.readable("Kabinet wil het aantal asielzoekers voor de zomer van een nieuwe wet beperken", english))
        assertTrue(AlertLanguage.readable("Lutnick, deputies impeded probes into Nvidia chip smuggling, insiders say", english))
        assertTrue(AlertLanguage.readable("California’s Attorney General Won’t Defend the State’s Death Penalty Law", english))
        assertTrue(AlertLanguage.readable("عاجل: انفجار في وسط العاصمة", AlertLanguage.readerLanguages("en", "en", listOf("ar"))))
    }

    @Test fun `short or mixed headlines get the benefit of the doubt`() {
        assertNull(AlertLanguage.guess("Le Pen says she will run"))
        assertTrue(AlertLanguage.readable("Nvidia CEO Says Alice Huang Affair Lasted Till Around Early 2026", english))
    }
}
