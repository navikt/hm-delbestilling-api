package no.nav.hjelpemidler.delbestilling.delbestilling

import kotlinx.coroutines.runBlocking
import no.nav.hjelpemidler.delbestilling.testdata.delbestilling
import no.nav.hjelpemidler.delbestilling.testdata.delbestillingMedBatteri
import no.nav.hjelpemidler.delbestilling.testdata.dellinjeUkjentDel
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class BatterikurskontrollTest {
    private val fraNyttår = "2026-12-31T23:00:00Z"

    @Test
    fun `krever ikke registrert kurs før nyttår norsk tid`() = runBlocking {
        val kontroll = Batterikurskontroll(
            harBatterikurs = { error("Skal ikke slå opp kurset") },
            klokke = klokke("2026-12-31T22:59:59Z"),
        )

        assertFalse(kontroll.manglerBatterikurs(delbestillingMedBatteri(), "token"))
    }

    @Test
    fun `krever registrert kurs fra midnatt norsk tid`() = runBlocking {
        for (harKurs in listOf(false, true)) {
            val kontroll = Batterikurskontroll(
                harBatterikurs = { token ->
                    assertEquals("teknikerens token", token)
                    harKurs
                },
                klokke = klokke(fraNyttår),
            )

            assertEquals(!harKurs, kontroll.manglerBatterikurs(delbestillingMedBatteri(), "teknikerens token"))
        }
    }

    @Test
    fun `slår ikke opp kurs når bestillingen ikke har kjente batterier`() = runBlocking {
        val kontroll = Batterikurskontroll(
            harBatterikurs = { error("Skal ikke slå opp kurset") },
            klokke = klokke(fraNyttår),
        )

        assertFalse(kontroll.manglerBatterikurs(delbestilling(ukjenteDeler = listOf(dellinjeUkjentDel())), "token"))
    }

    @Test
    fun `teknisk feil ved kursoppslag gir ikke svar om at kurset mangler`() {
        val kontroll = Batterikurskontroll(
            harBatterikurs = { error("Kurstjenesten er utilgjengelig") },
            klokke = klokke(fraNyttår),
        )

        assertFailsWith<IllegalStateException> {
            runBlocking { kontroll.manglerBatterikurs(delbestillingMedBatteri(), "token") }
        }
    }

    private fun klokke(tidspunkt: String): Clock = Clock.fixed(Instant.parse(tidspunkt), ZoneOffset.UTC)
}
