package com.wakeagenda.app.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GmailEventsTest {
    // Tal como llega un vuelo creado desde Gmail al calendario del móvil.
    private val flight = """
        Para ver información detallada sobre los eventos creados automáticamente, como este, utiliza la aplicación oficial Calendario de Google. https://g.co/calendar

        Este evento se creó a partir de un correo electrónico que recibiste en Gmail. https://mail.google.com/mail?extsrc=cal&plid=ACUX6DNMdqMWl78fVmNS-k5M_Ct_oFxGqqthxM8
    """.trimIndent()

    @Test fun recognisesEventsCreatedFromGmail() {
        assertTrue(GmailEvents.isFromGmail(flight))
        assertFalse(GmailEvents.isFromGmail("Cena con Ana. Reserva en https://www.thefork.es"))
        assertFalse(GmailEvents.isFromGmail(""))
    }

    @Test fun extractsTheLinkToTheOriginalEmail() {
        assertEquals(
            "https://mail.google.com/mail?extsrc=cal&plid=ACUX6DNMdqMWl78fVmNS-k5M_Ct_oFxGqqthxM8",
            GmailEvents.gmailUrl(flight),
        )
    }

    @Test fun hidesGoogleBoilerplateButKeepsTheUsersNotes() {
        assertEquals("", GmailEvents.userNotes(flight))
        assertEquals("Llevar el DNI", GmailEvents.userNotes("Llevar el DNI\n\n$flight"))
    }
}
