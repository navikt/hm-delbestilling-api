package no.nav.hjelpemidler.delbestilling.oppslag

import no.nav.hjelpemidler.delbestilling.fakes.GrunndataTestHmsnr
import no.nav.hjelpemidler.delbestilling.testdata.DEFAULT_HJM_SERIENR
import no.nav.hjelpemidler.delbestilling.testdata.FNR_BESTILLER
import no.nav.hjelpemidler.delbestilling.testdata.delbestillerRolle
import no.nav.hjelpemidler.delbestilling.testdata.delbestillingMedBatteri
import no.nav.hjelpemidler.delbestilling.testdata.fixtures.gittDelbestilling
import no.nav.hjelpemidler.delbestilling.runWithTestContext
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import kotlin.test.Test
import kotlin.test.assertTrue


class BerikMedDagerSidenForrigeBatteribestillingTest {

    @Test
    fun `skal returnere uendret hjelpemiddel dersom det ikke har batteri`() = runWithTestContext {
        val hjelpemiddel = hjelpemiddel(deler = listOf(del(kategori = "Svinghjul")))

        val beriketHjelpemiddel = berikMedDagerSidenForrigeBatteribestilling(hjelpemiddel, DEFAULT_HJM_SERIENR)

        assertEquals(hjelpemiddel, beriketHjelpemiddel)
    }

    @Test
    fun `skal returnere hjelpemiddel med null dager dersom hjelpemiddel har batteri, men ingen tidligere batteribestilling`() =
        runWithTestContext {
            val hjelpemiddel = hjelpemiddel(deler = listOf(del(kategori = "Batteri")))

            val beriketHjelpemiddel =
                berikMedDagerSidenForrigeBatteribestilling(hjelpemiddel, DEFAULT_HJM_SERIENR)

            assertTrue(beriketHjelpemiddel.harBatteri())
            assertNull(beriketHjelpemiddel.antallDagerSidenSistBatteribestilling)
        }

    @Test
    fun `skal returnere hjelpemiddel med korrekt antall dager siden forrige batteribestilling`() = runWithTestContext {
        gittDelbestilling(delbestillingMedBatteri(), dagerSidenOpprettelse = 10)
        gittDelbestilling(delbestillingMedBatteri(), dagerSidenOpprettelse = 25)

        val resultat = oppslagService.slåOppDeler(
            GrunndataTestHmsnr.HAR_BATTERI, null, DEFAULT_HJM_SERIENR, FNR_BESTILLER, delbestillerRolle(),
        )
        assertTrue(resultat is OppslagResult.Suksess)

        assertTrue(resultat.resultat.hjelpemiddel.harBatteri())
        assertEquals(10, resultat.resultat.hjelpemiddel.antallDagerSidenSistBatteribestilling)
    }
}


