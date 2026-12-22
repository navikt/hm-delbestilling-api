package no.nav.hjelpemidler.delbestilling.delbestilling

import kotlinx.coroutines.test.runTest
import no.nav.hjelpemidler.delbestilling.fakes.GodkjenningskursClientFake
import no.nav.hjelpemidler.delbestilling.oppslag.Del
import no.nav.hjelpemidler.delbestilling.testdata.delbestilling
import no.nav.hjelpemidler.delbestilling.testdata.delbestillingMedBatteri
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BatterikurskontrollTest {
    private val godkjenningskurs = GodkjenningskursClientFake().apply { harBatterikurs = false }
    private val fraNyttår = "2026-12-31T23:00:00Z"

    @Test
    fun `krever ikke kurs før nyttår norsk tid`() = runTest {
        val kontroll = kontroll("2026-12-31T22:59:59Z")

        assertFalse(kontroll.manglerBatterikurs(delbestillingMedBatteri(), emptyList(), "token"))
        assertTrue(godkjenningskurs.oppslag.isEmpty())
    }

    @Test
    fun `mangler kurs fra midnatt norsk tid`() = runTest {
        assertTrue(kontroll(fraNyttår).manglerBatterikurs(delbestillingMedBatteri(), emptyList(), "teknikerens token"))
        assertEquals(listOf("teknikerens token"), godkjenningskurs.oppslag)
    }

    @Test
    fun `mangler ikke kurs når tekniker har kurset`() = runTest {
        godkjenningskurs.harBatterikurs = true

        assertFalse(kontroll(fraNyttår).manglerBatterikurs(delbestillingMedBatteri(), emptyList(), "token"))
    }

    @Test
    fun `krever kurs når oppslaget sier batteri selv om klienten oppgir annen kategori`() = runTest {
        val bestilteDeler = listOf(del(kategori = "Batteri"))

        assertTrue(kontroll(fraNyttår).manglerBatterikurs(delbestilling(), bestilteDeler, "token"))
    }

    @Test
    fun `slår ikke opp kurs når bestillingen ikke har batterier`() = runTest {
        val bestilteDeler = listOf(del(kategori = "Dekk"))

        assertFalse(kontroll(fraNyttår).manglerBatterikurs(delbestilling(), bestilteDeler, "token"))
        assertTrue(godkjenningskurs.oppslag.isEmpty())
    }

    @Test
    fun `feil ved kursoppslag kastes videre`() = runTest {
        godkjenningskurs.nede = true

        assertFailsWith<IllegalStateException> {
            kontroll(fraNyttår).manglerBatterikurs(delbestillingMedBatteri(), emptyList(), "token")
        }
    }

    private fun kontroll(tidspunkt: String) =
        Batterikurskontroll(godkjenningskurs, Clock.fixed(Instant.parse(tidspunkt), ZoneOffset.UTC))

    private fun del(kategori: String) = Del(hmsnr = "123456", navn = "$kategori 123456", kategori = kategori, maksAntall = 1)
}
