package no.nav.hjelpemidler.delbestilling.delbestilling

import kotlinx.coroutines.runBlocking
import no.nav.hjelpemidler.delbestilling.testdata.delbestilling
import no.nav.hjelpemidler.delbestilling.testdata.delbestillingMedBatteri
import no.nav.hjelpemidler.delbestilling.testdata.delLinje
import no.nav.hjelpemidler.delbestilling.testdata.dellinjeUkjentDel
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BatterikurskontrollTest {
    private val fraNyttår = "2026-12-31T23:00:00Z"

    @Test
    fun `krever ikke registrert kurs før nyttår norsk tid`() = runBlocking {
        val kontroll = Batterikurskontroll(
            harBatterikurs = { error("Skal ikke slå opp kurset") },
            kategoriFraOppslag = { _, _ -> null },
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
                kategoriFraOppslag = { _, _ -> null },
                klokke = klokke(fraNyttår),
            )

            assertEquals(!harKurs, kontroll.manglerBatterikurs(delbestillingMedBatteri(), "teknikerens token"))
        }
    }

    @Test
    fun `slår ikke opp kurs når bestillingen ikke har kjente batterier`() = runBlocking {
        val kontroll = Batterikurskontroll(
            harBatterikurs = { error("Skal ikke slå opp kurset") },
            kategoriFraOppslag = { _, _ -> null },
            klokke = klokke(fraNyttår),
        )

        assertFalse(kontroll.manglerBatterikurs(delbestilling(ukjenteDeler = listOf(dellinjeUkjentDel())), "token"))
    }

    @Test
    fun `teknisk feil ved kursoppslag gir ikke svar om at kurset mangler`() {
        val kontroll = Batterikurskontroll(
            harBatterikurs = { error("Kurstjenesten er utilgjengelig") },
            kategoriFraOppslag = { _, _ -> null },
            klokke = klokke(fraNyttår),
        )

        assertFailsWith<IllegalStateException> {
            runBlocking { kontroll.manglerBatterikurs(delbestillingMedBatteri(), "token") }
        }
    }

    @Test
    fun `krever kurs når kjent batteri er sendt inn med annen kategori`() = runBlocking {
        val kontroll = Batterikurskontroll(
            harBatterikurs = { false },
            kategoriFraOppslag = { hmsnr, _ -> if (hmsnr == "211200") "Batteri" else "Dekk" },
            klokke = klokke(fraNyttår),
        )
        val bestilling = delbestilling(deler = listOf(delLinje(), delLinje(hmsnr = "211200", kategori = "Annet")))

        assertTrue(kontroll.manglerBatterikurs(bestilling, "token"))
    }

    @Test
    fun `bruker kategorien fra bestillingen når delen ikke finnes i oppslaget`() = runBlocking {
        val kontroll = Batterikurskontroll(
            harBatterikurs = { error("Skal ikke slå opp kurset") },
            kategoriFraOppslag = { _, _ -> null },
            klokke = klokke(fraNyttår),
        )

        assertFalse(kontroll.manglerBatterikurs(delbestilling(), "token"))
    }

    private fun klokke(tidspunkt: String): Clock = Clock.fixed(Instant.parse(tidspunkt), ZoneOffset.UTC)
}
