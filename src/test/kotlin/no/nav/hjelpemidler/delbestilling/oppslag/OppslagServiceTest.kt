package no.nav.hjelpemidler.delbestilling.oppslag

import no.nav.hjelpemidler.delbestilling.infrastructure.oebs.OebsPersoninfo
import no.nav.hjelpemidler.delbestilling.infrastructure.pdl.PdlHentPerson
import no.nav.hjelpemidler.delbestilling.infrastructure.pdl.PdlPerson
import no.nav.hjelpemidler.delbestilling.infrastructure.pdl.PdlPersonResponse
import no.nav.hjelpemidler.delbestilling.infrastructure.roller.Organisasjon
import no.nav.hjelpemidler.delbestilling.runWithTestContext
import no.nav.hjelpemidler.delbestilling.testdata.DEFAULT_HJM_HMSNR
import no.nav.hjelpemidler.delbestilling.testdata.DEFAULT_HJM_SERIENR
import no.nav.hjelpemidler.delbestilling.testdata.FNR_BESTILLER
import no.nav.hjelpemidler.delbestilling.testdata.FNR_INNBYGGER
import no.nav.hjelpemidler.delbestilling.testdata.KOMMUNENUMMER_BERGEN
import no.nav.hjelpemidler.delbestilling.testdata.delbestillerRolle
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OppslagServiceTest {

    private val rolle = delbestillerRolle()
    private val utenTilgang = rolle.copy(representasjoner = listOf(Organisasjon("456", "Bergen", kommunenummer = KOMMUNENUMMER_BERGEN)))
    private val ikkeFunnet = OppslagResult.Feil(OppslagFeil.INGET_UTLÅN)

    @Test
    fun `(happy path) skal slå opp hjelpemiddel og berike med lagerstatus`() = runWithTestContext {
        val result = oppslagService.slåOppDeler(DEFAULT_HJM_HMSNR, null, DEFAULT_HJM_SERIENR, FNR_BESTILLER, rolle)
        assertTrue(result is OppslagResult.Suksess)
        assertTrue(result.resultat.hjelpemiddel.deler.isNotEmpty())
        assertTrue(result.resultat.hjelpemiddel.deler.all { it.lagerstatus != null })
    }

    @Test
    fun `serienummeroppslag uten kommunerepresentasjon gir samme svar som ukjent utlån`() = runWithTestContext {
        val avvist = oppslagService.slåOppDeler(DEFAULT_HJM_HMSNR, null, DEFAULT_HJM_SERIENR, FNR_BESTILLER, utenTilgang)
        oebsApiProxy.utlånMedSerienr = null
        val ukjent = oppslagService.slåOppDeler(DEFAULT_HJM_HMSNR, null, DEFAULT_HJM_SERIENR, FNR_BESTILLER, utenTilgang)

        assertEquals(ikkeFunnet, avvist)
        assertEquals(ukjent, avvist)
    }

    @Test
    fun `brukernummeroppslag krever kommunerepresentasjon men ikke kommunal ansettelse`() = runWithTestContext {
        val eksternRolle = rolle.copy(kommunaleAnsettelsesforhold = emptyList())
        oebsApiProxy.utlånMedBrukernr = listOf(oebsApiProxy.utlånMedBrukernr.single().copy(artnr = DEFAULT_HJM_HMSNR))
        val avvist = oppslagService.slåOppDeler(DEFAULT_HJM_HMSNR, "999999", null, FNR_BESTILLER, utenTilgang)
        val tillatt = oppslagService.slåOppDeler(DEFAULT_HJM_HMSNR, "999999", null, FNR_BESTILLER, eksternRolle)

        assertEquals(ikkeFunnet, avvist)
        assertTrue(tillatt is OppslagResult.Suksess)
    }

    @Test
    fun `deleoppslag gir samme svar som ukjent utlån ved beskyttet eller ukjent person i PDL`() = runWithTestContext {
        for (pdlSvar in listOf(pdlClient::kode6, pdlClient::kode7, pdlClient::ikkeFunnet)) {
            pdlSvar(FNR_INNBYGGER)

            val resultat = oppslagService.slåOppDeler(DEFAULT_HJM_HMSNR, null, DEFAULT_HJM_SERIENR, FNR_BESTILLER, rolle)

            assertEquals(ikkeFunnet, resultat, pdlSvar.name)
        }
    }

    @Test
    fun `utlån uten kommunenummer i PDL skal ikke bekreftes`() = runWithTestContext {
        pdlClient.person(FNR_INNBYGGER, kommunenummer = null)

        assertEquals(ikkeFunnet, oppslagService.slåOppDeler(DEFAULT_HJM_HMSNR, null, DEFAULT_HJM_SERIENR, FNR_BESTILLER, rolle))
    }

    @Test
    fun `utlån uten bostedsadresse i PDL skal ikke bekreftes`() = runWithTestContext {
        pdlClient.svar(FNR_INNBYGGER, PdlPersonResponse(data = PdlHentPerson(PdlPerson(bostedsadresse = emptyList()))))

        assertEquals(ikkeFunnet, oppslagService.slåOppDeler(DEFAULT_HJM_HMSNR, null, DEFAULT_HJM_SERIENR, FNR_BESTILLER, rolle))
    }

    @Test
    fun `utlån til bestilleren selv eller med ulik kommune i PDL og OeBS skal ikke bekreftes`() = runWithTestContext {
        assertEquals(ikkeFunnet, oppslagService.slåOppDeler(DEFAULT_HJM_HMSNR, null, DEFAULT_HJM_SERIENR, FNR_INNBYGGER, rolle))

        oebsApiProxy.personinfo = listOf(OebsPersoninfo(KOMMUNENUMMER_BERGEN))
        assertEquals(ikkeFunnet, oppslagService.slåOppDeler(DEFAULT_HJM_HMSNR, null, DEFAULT_HJM_SERIENR, FNR_BESTILLER, rolle))
    }

}