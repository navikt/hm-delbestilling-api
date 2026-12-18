package no.nav.hjelpemidler.delbestilling.delbestilling

import kotlinx.coroutines.runBlocking
import no.nav.hjelpemidler.delbestilling.oppslag.Del
import no.nav.hjelpemidler.delbestilling.oppslag.DelOppslagRequest
import no.nav.hjelpemidler.delbestilling.oppslag.FinnDelResultat
import no.nav.hjelpemidler.delbestilling.testdata.delLinje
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
import kotlin.test.assertTrue

class BatterikurskontrollTest {
    private val fraNyttår = "2026-12-31T23:00:00Z"

    @Test
    fun `krever ikke registrert kurs før nyttår norsk tid`() = runBlocking {
        val kontroll = Batterikurskontroll(
            slåOppDel = { error("Skal ikke slå opp delen") },
            harBatterikurs = { error("Skal ikke slå opp kurset") },
            klokke = klokke("2026-12-31T22:59:59Z"),
        )

        assertFalse(kontroll.manglerBatterikurs(delbestillingMedBatteri(), "token"))
    }

    @Test
    fun `krever registrert kurs fra midnatt norsk tid`() = runBlocking {
        for (harKurs in listOf(false, true)) {
            val kontroll = Batterikurskontroll({ error("Skal ikke slå opp delen") }, { token ->
                assertEquals("teknikerens token", token)
                harKurs
            }, klokke(fraNyttår))

            assertEquals(!harKurs, kontroll.manglerBatterikurs(delbestillingMedBatteri(), "teknikerens token"))
        }
    }

    @Test
    fun `sjekker kurs når oppslag viser at en del er batteri selv om klienten ikke oppgir det`() = runBlocking {
        val bestilling = delbestilling(deler = listOf(delLinje(hmsnr = "000001")))
        val kontroll = Batterikurskontroll(
            slåOppDel = {
                assertEquals(DelOppslagRequest.MedHmsnr("000001", bestilling.hmsnr), it)
                funnetDel("Batteri")
            },
            harBatterikurs = { false },
            klokke = klokke(fraNyttår),
        )

        assertTrue(kontroll.manglerBatterikurs(bestilling, "token"))
    }

    @Test
    fun `sjekker begge numrene for en manuelt oppgitt del`() = runBlocking {
        val bestilling = delbestilling(deler = emptyList(), ukjenteDeler = listOf(dellinjeUkjentDel(hmsnr = "000001")))
        val kontroll = Batterikurskontroll(
            slåOppDel = {
                when (it) {
                    DelOppslagRequest.MedHmsnr("000001", bestilling.hmsnr) -> FinnDelResultat.IkkeFunnet
                    DelOppslagRequest.MedLevArtNr("12345", bestilling.hmsnr) -> funnetDel("Batteri")
                    else -> error("Uventet oppslag")
                }
            },
            harBatterikurs = { false },
            klokke = klokke(fraNyttår),
        )

        assertTrue(kontroll.manglerBatterikurs(bestilling, "token"))
    }

    @Test
    fun `slår ikke opp kurs for andre deler eller deler som ikke kan identifiseres`() = runBlocking {
        val bestilling = delbestilling(ukjenteDeler = listOf(dellinjeUkjentDel()))
        val kontroll = Batterikurskontroll(
            slåOppDel = {
                if (it is DelOppslagRequest.MedLevArtNr) FinnDelResultat.IkkeFunnet
                else funnetDel("Dekk")
            },
            harBatterikurs = { error("Skal ikke slå opp kurset") },
            klokke = klokke(fraNyttår),
        )

        assertFalse(kontroll.manglerBatterikurs(bestilling, "token"))
    }

    @Test
    fun `teknisk feil ved kursoppslag gir ikke svar om at kurset mangler`() {
        val kontroll = Batterikurskontroll(
            slåOppDel = { error("Skal ikke slå opp delen") },
            harBatterikurs = { error("Kurstjenesten er utilgjengelig") },
            klokke = klokke(fraNyttår),
        )

        assertFailsWith<IllegalStateException> {
            runBlocking { kontroll.manglerBatterikurs(delbestillingMedBatteri(), "token") }
        }
    }

    private fun klokke(tidspunkt: String): Clock = Clock.fixed(Instant.parse(tidspunkt), ZoneOffset.UTC)

    private fun funnetDel(kategori: String) =
        FinnDelResultat.Funnet(Del(hmsnr = "000001", navn = kategori, kategori = kategori, maksAntall = 2))
}
