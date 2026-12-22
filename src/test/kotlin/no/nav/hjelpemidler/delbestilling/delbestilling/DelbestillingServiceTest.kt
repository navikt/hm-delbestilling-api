package no.nav.hjelpemidler.delbestilling.delbestilling

import no.nav.hjelpemidler.delbestilling.infrastructure.oebs.OebsPersoninfo
import no.nav.hjelpemidler.delbestilling.infrastructure.roller.Organisasjon
import no.nav.hjelpemidler.delbestilling.common.DelUkjent
import no.nav.hjelpemidler.delbestilling.common.DellinjeUkjentDel
import no.nav.hjelpemidler.delbestilling.common.Lager
import no.nav.hjelpemidler.delbestilling.common.Saksbehandlingstype
import no.nav.hjelpemidler.delbestilling.runWithTestContext
import no.nav.hjelpemidler.delbestilling.testdata.Kommunenummer.ASKER
import no.nav.hjelpemidler.delbestilling.testdata.DEFAULT_BRUKERNRSTYRT_HJM_FNR
import no.nav.hjelpemidler.delbestilling.testdata.DEFAULT_BRUKERNRSTYRT_HJM_HMSNR
import no.nav.hjelpemidler.delbestilling.testdata.DEFAULT_HJM_HMSNR
import no.nav.hjelpemidler.delbestilling.testdata.DEFAULT_HJM_SERIENR
import no.nav.hjelpemidler.delbestilling.testdata.FNR_BESTILLER
import no.nav.hjelpemidler.delbestilling.testdata.FNR_INNBYGGER
import no.nav.hjelpemidler.delbestilling.testdata.KOMMUNENUMMER_BERGEN
import no.nav.hjelpemidler.delbestilling.testdata.KOMMUNENUMMER_OSLO
import no.nav.hjelpemidler.delbestilling.testdata.delLinje
import no.nav.hjelpemidler.delbestilling.testdata.delbestillerRolle
import no.nav.hjelpemidler.delbestilling.testdata.delbestillingRequest
import no.nav.hjelpemidler.delbestilling.testdata.delbestillingRequestMedUkjentDel
import no.nav.hjelpemidler.delbestilling.testdata.fixtures.hentDelUtenDekning
import no.nav.hjelpemidler.delbestilling.testdata.fixtures.hentDelbestillinger
import no.nav.hjelpemidler.delbestilling.testdata.fixtures.hentDelerUtenDekning
import no.nav.hjelpemidler.delbestilling.testdata.fixtures.hentAntallOutboxRader
import no.nav.hjelpemidler.delbestilling.testdata.fixtures.opprettDelbestilling
import no.nav.hjelpemidler.delbestilling.testdata.fixtures.opprettDelbestillingMedDel
import no.nav.hjelpemidler.delbestilling.fakes.GrunndataTestHmsnr
import org.junit.jupiter.api.Test
import no.nav.hjelpemidler.delbestilling.testdata.fixtures.TOKEN_BESTILLER
import kotlin.test.assertNull
import kotlin.test.assertFailsWith
import java.time.LocalDate
import io.mockk.verify
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

internal class DelbestillingServiceTest {

    @Test
    fun `opprettDelbestilling happy path`() = runWithTestContext {
        assertEquals(0, hentDelbestillinger().size)

        opprettDelbestilling()
        with(hentDelbestillinger()) {
            assertEquals(1, size)
            assertEquals(1, first().saksnummer)
        }

        opprettDelbestilling()
        with(hentDelbestillinger()) {
            assertEquals(2, size)
            assertEquals(2, last().saksnummer)
        }
    }

    @Test
    fun `5 17 viser fornavn og etternavnsinitial for bestiller`() = runWithTestContext {
        opprettDelbestilling()

        assertTrue(kafka.publiserte.single().payload.contains("XK-Lager Del bestilt av: Bente B"))
    }

    @Test
    fun `tekniker kan max sende inn 5 delbestillinger for samme artnr & serienr per døgn`() = runWithTestContext {
        repeat(5) { opprettDelbestilling() }

        with(opprettDelbestilling()) {
            assertEquals(DelbestillingFeil.FOR_MANGE_BESTILLINGER_SISTE_24_TIMER, feil)
        }

        with(hentDelbestillinger()) {
            assertEquals(5, size)
        }
    }

    @Test
    fun `tekniker kan max sende inn 5 delbestillinger for samme artnr & brukernr per døgn`() = runWithTestContext {
        repeat(5) { opprettDelbestilling(delbestillingRequest(serieNr = null, brukerNr = "999999")) }

        with(opprettDelbestilling(delbestillingRequest(serieNr = null, brukerNr = "999999"))) {
            assertEquals(DelbestillingFeil.FOR_MANGE_BESTILLINGER_SISTE_24_TIMER, feil)
        }

        with(hentDelbestillinger()) {
            assertEquals(5, size)
        }
    }

    @Test
    fun `skal lagre manuell delbestilling og opprette epostoutbox uten Kafka-event`() = runWithTestContext {
        val request = delbestillingRequest(deler = emptyList()).copy(
            delbestilling = delbestillingRequest(deler = emptyList()).delbestilling.copy(
                ukjenteDeler = listOf(
                    DellinjeUkjentDel(
                        delUkjent = DelUkjent(
                            hmsnr = null,
                            levArtNr = "12345",
                            beskrivelse = "Sleggefett",
                        ),
                        antall = 1,
                    )
                ),
                epostTekniker = "tekniker@nav.no",
            )
        )

        val resultat = opprettDelbestilling(request)

        assertEquals(null, resultat.feil)
        assertEquals(Saksbehandlingstype.MANUELL, hentDelbestillinger().single().saksbehandlingstype)
        assertEquals(0, hentAntallOutboxRader())

        val epost = transaction { epostOutboxDao.hentPending(100).single() }
        assertEquals(Lager.OSLO.epost(), epost.mottaker)
        assertEquals(MANUELL_DELBESTILLING_EPOST_EMNE, epost.emne)
        assertTrue(epost.html.contains("12345"))
        assertTrue(epost.html.contains("Sleggefett"))
        assertTrue(epost.html.contains("<strong>Navn:</strong> Bente Bestiller"))
        assertFalse(epost.html.contains("Inge Innbygger"))

        assertEquals("tekniker@nav.no", transaction { bestillerepostDao.hent(FNR_BESTILLER) })
    }

    @Test
    fun `skal sende epost for manuell delbestilling uten navn dersom navneoppslag i PDL feiler`() = runWithTestContext {
        pdlClient.kode6(FNR_BESTILLER)

        val resultat = opprettDelbestilling(delbestillingRequestMedUkjentDel(epostTekniker = "tekniker@nav.no"))

        assertEquals(null, resultat.feil)
        val epost = transaction { epostOutboxDao.hentPending(100).single() }
        assertFalse(epost.html.contains("Navn:"))
        assertTrue(epost.html.contains("E-post:</strong> tekniker@nav.no"))
    }

    @Test
    fun `skal bruke unntaksadresse for epost ved manuell delbestilling til kommune knyttet til lager med unntaksadresse`() = runWithTestContext {
        val kommune = ASKER
        pdlClient.person(FNR_INNBYGGER, kommunenummer = kommune)
        oebsApiProxy.personinfo = listOf(OebsPersoninfo(kommune))

        val request = delbestillingRequest(deler = emptyList()).copy(
            delbestilling = delbestillingRequest(deler = emptyList()).delbestilling.copy(
                ukjenteDeler = listOf(
                    DellinjeUkjentDel(
                        delUkjent = DelUkjent(hmsnr = null, levArtNr = "12345", beskrivelse = "Sleggefett",),
                        antall = 1,
                    )
                ),
            )
        )

        val delbestillingsResultat = opprettDelbestilling(
            request = request,
            rolle = delbestillerRolle(
                kommunaleAnsettelsesforhold = listOf(
                    Organisasjon("123", "Asker", kommunenummer = kommune)
                )
            )
        )

        assertEquals(null, delbestillingsResultat.feil)
        val epost = transaction { epostOutboxDao.hentPending(100).single() }
        assertEquals(Lager.VEST_VIKEN.epostForManuellDelbestilling(), epost.mottaker)
        assertNotEquals(Lager.VEST_VIKEN.epost(), epost.mottaker)
    }

    @Test
    fun `skal lagre og hente siste bestillerepost for bestiller`() = runWithTestContext {
        assertEquals(null, delbestillingService.hentSisteBestillerepost(FNR_BESTILLER))

        opprettDelbestilling(delbestillingRequestMedUkjentDel(epostTekniker = "forste@nav.no"))

        assertEquals("forste@nav.no", delbestillingService.hentSisteBestillerepost(FNR_BESTILLER))

        // Skal overskrive med siste innsendte epost for samme bestiller
        opprettDelbestilling(delbestillingRequestMedUkjentDel(epostTekniker = "siste@nav.no"))

        assertEquals("siste@nav.no", delbestillingService.hentSisteBestillerepost(FNR_BESTILLER))
    }

    @Test
    fun `hentInnbyggersFnr skal ikke behandle blank serienr som satt, og skal bruke brukernr istedenfor`() = runWithTestContext {
        oebsApiProxy.utlånMedSerienr = null

        val fnr = delbestillingService.hentInnbyggersFnr(
            hmsnr = DEFAULT_BRUKERNRSTYRT_HJM_HMSNR,
            serienr = "",
            brukernr = "999999",
        )

        assertEquals(DEFAULT_BRUKERNRSTYRT_HJM_FNR, fnr)
    }

    @Test
    fun `XK-lager returneres bare når bestilleren har tilgang til utlånet`() = runWithTestContext {
        val rolle = delbestillerRolle()
        val utenTilgang = rolle.copy(representasjoner = emptyList())

        assertEquals(harXKLager(KOMMUNENUMMER_OSLO), delbestillingService.sjekkXKLager(
            DEFAULT_HJM_HMSNR, DEFAULT_HJM_SERIENR, null, FNR_BESTILLER, rolle,
        ))
        assertEquals(null, delbestillingService.sjekkXKLager(
            DEFAULT_HJM_HMSNR, DEFAULT_HJM_SERIENR, null, FNR_BESTILLER, utenTilgang,
        ))

        oebsApiProxy.utlånMedSerienr = null
        assertEquals(null, delbestillingService.sjekkXKLager(
            DEFAULT_HJM_HMSNR, DEFAULT_HJM_SERIENR, null, FNR_BESTILLER, rolle,
        ))
    }

    @Test
    fun `XK-lageroppslag gir samme svar som ukjent utlån ved beskyttet eller ukjent person i PDL`() = runWithTestContext {
        val rolle = delbestillerRolle()
        for (pdlSvar in listOf(pdlClient::kode6, pdlClient::kode7, pdlClient::ikkeFunnet)) {
            pdlSvar(FNR_INNBYGGER)

            val resultat = delbestillingService.sjekkXKLager(
                DEFAULT_HJM_HMSNR, DEFAULT_HJM_SERIENR, null, FNR_BESTILLER, rolle,
            )

            assertEquals(null, resultat, pdlSvar.name)
        }
    }

    @Test
    fun `skal feile dersom PDL og OEBS sine kommunenr er ulike for bruker`() = runWithTestContext {
        oebsApiProxy.personinfo = listOf(OebsPersoninfo(KOMMUNENUMMER_BERGEN))
        pdlClient.person(FNR_INNBYGGER, kommunenummer = KOMMUNENUMMER_OSLO)

        with(opprettDelbestilling()) {
            assertEquals(DelbestillingFeil.ULIK_ADRESSE_PDL_OEBS, feil)
        }
    }

    @Test
    fun `skal feile dersom bestiller bestiller til seg selv`() = runWithTestContext {
        with(opprettDelbestilling(fnrBestiller = FNR_INNBYGGER)) {
            assertEquals(DelbestillingFeil.BESTILLE_TIL_SEG_SELV, feil)
        }
        assertEquals(0, hentDelbestillinger(FNR_INNBYGGER).size)
    }

    @Test
    fun `skal feile dersom innsender ikke representerer en organisasjon i brukers kommune`() = runWithTestContext {
        val rolleIAnnenKommune = delbestillerRolle(
            kommunaleAnsettelsesforhold = listOf(
                Organisasjon("123", "Bergen kommune", kommunenummer = KOMMUNENUMMER_BERGEN)
            )
        )

        with(opprettDelbestilling(rolle = rolleIAnnenKommune)) {
            assertEquals(DelbestillingFeil.ULIK_GEOGRAFISK_TILKNYTNING, feil)
        }
        assertEquals(0, hentDelbestillinger().size)
    }

    @Test
    fun `skal lagre anmodningsbehov ved ny delbestilling`() = runWithTestContext {
        val hmsnr = "111111"
        grunndataClient.leggTilDel(hmsnr)
        oebslager.set(hmsnr, antall = 2, minmax = false)

        opprettDelbestillingMedDel(hmsnr = hmsnr, antall = 3)

        with(hentDelUtenDekning(hmsnr)) {
            assertEquals(1, antall, "Skal eksistere anmodningsbehov for 2-3=1stk.")
        }

        delbestillingService.rapporterDelerTilAnmodning()
        with(hentDelerUtenDekning()) {
            assertEquals(0, size, "Det skal ikke lenger eksistere anmodningsbehov")
        }
    }

    @Test
    fun `skal ikke lagre anmodningsbehov dersom del er på minmax`() = runWithTestContext {
        val hmsnr = "111111"
        grunndataClient.leggTilDel(hmsnr)
        oebslager.set(hmsnr, antall = 2, minmax = true)

        opprettDelbestillingMedDel(hmsnr = hmsnr, antall = 7)

        with(hentDelerUtenDekning()) {
            assertEquals(0, size)
        }
    }

    @Test
    fun `skal ikke lage anmodningsbehov ved når det er dekning på lager`() = runWithTestContext {
        val hmsnr = "111111"
        grunndataClient.leggTilDel(hmsnr)
        oebslager.set(hmsnr, antall = 20, minmax = false)

        opprettDelbestillingMedDel(hmsnr = hmsnr, antall = 3)

        with(hentDelerUtenDekning()) {
            assertEquals(0, size)
        }

        with(delbestillingService.rapporterDelerTilAnmodning()) {
            assertEquals(0, size, "Skal ikke lage anmodninger når alle ordre hadde lagerdekning.")
        }
    }

    @Test
    fun `skal ikke lage anmodningsbehov ved etterfylling`() = runWithTestContext {
        val hmsnr = "111111"
        grunndataClient.leggTilDel(hmsnr)
        oebslager.set(hmsnr, antall = 2, minmax = false)

        opprettDelbestillingMedDel(hmsnr = hmsnr, antall = 3)

        with(hentDelUtenDekning(hmsnr)) {
            assertEquals(1, antall)
        }

        oebslager.set(hmsnr, antall = 5)

        val rapporter = delbestillingService.rapporterDelerTilAnmodning()
        assertEquals(1, rapporter.size)
        with(rapporter.first()) {
            assertEquals(0, anmodningsbehov.size, "Ingen anmodningsbehov for etterfylte deler.")
            assertEquals(1, delerSomIkkeLengerMåAnmodes.size)
            assertTrue(emailClient.outbox.isEmpty(), "Det skal ikke ha blitt sendt mail")
        }
    }

    @Test
    fun `skal summere anmodningsbehov`() = runWithTestContext {
        val hmsnr1 = "111111"
        val hmsnr2 = "222222"
        grunndataClient.leggTilDel(hmsnr1)
        grunndataClient.leggTilDel(hmsnr2)
        oebslager.set(hmsnr1, antall = 2, minmax = false)
        oebslager.set(hmsnr2, antall = 2, minmax = false)

        opprettDelbestilling(
            delbestillingRequest(
                deler = listOf(
                    delLinje(hmsnr = hmsnr1, antall = 3),
                    delLinje(hmsnr = hmsnr2, antall = 2)
                )
            )
        )

        opprettDelbestilling(
            delbestillingRequest(
                deler = listOf(
                    delLinje(hmsnr = hmsnr1, antall = 2),
                    delLinje(hmsnr = hmsnr2, antall = 2)
                )
            )
        )

        with(hentDelerUtenDekning()) {
            assertEquals(2, size)
            assertEquals(-(2 - 3 - 2), find { it.hmsnr == hmsnr1 }!!.antall)
            assertEquals(-(2 - 2 - 2), find { it.hmsnr == hmsnr2 }!!.antall)
        }
    }

    @Test
    fun `avviser bestilling med del som ikke finnes i grunndata eller manuell liste`() = runWithTestContext {
        val resultat = opprettDelbestillingMedDel(hmsnr = "999999")

        assertEquals(DelbestillingFeil.UGYLDIG_DEL, resultat.feil)
        assertEquals(0, hentDelbestillinger().size)
        verify { slack.varsleOmUgyldigeDeler(resultat.id, setOf("999999")) }
    }

    @Test
    fun `avviser bestilling med hjelpemiddel fra grunndata som del`() = runWithTestContext {
        val resultat = opprettDelbestillingMedDel(hmsnr = GrunndataTestHmsnr.KUN_GRUNNDATA_DELER)

        assertEquals(DelbestillingFeil.UGYLDIG_DEL, resultat.feil)
        assertEquals(0, hentDelbestillinger().size)
    }

    @Test
    fun `avviser bestilling med hjelpemiddel fra manuell liste som del`() = runWithTestContext {
        val resultat = opprettDelbestillingMedDel(hmsnr = "003051")

        assertEquals(DelbestillingFeil.UGYLDIG_DEL, resultat.feil)
        assertEquals(0, hentDelbestillinger().size)
    }

    @Test
    fun `godtar del som kun finnes i manuell liste`() = runWithTestContext {
        val resultat = opprettDelbestillingMedDel(hmsnr = HMSNR_BATTERI_MANUELL_LISTE)

        assertNull(resultat.feil)
    }

    @Test
    fun `feiler når grunndata er nede`() = runWithTestContext {
        grunndataClient.nede = true

        assertFailsWith<IllegalStateException> { opprettDelbestilling() }
        assertEquals(0, hentDelbestillinger().size)
    }

    @Test
    fun `krever batterikurs fra nyttår når grunndata sier batteri selv om klienten oppgir annen kategori`() = runWithTestContext {
        clock.set(KURSPLIKT_FRA)
        grunndataClient.leggTilDel("111111", artikkelnavn = "Batteri 12V")
        godkjenningskursClient.harBatterikurs = false

        val resultat = opprettDelbestilling(
            delbestillingRequest(deler = listOf(delLinje(hmsnr = "111111", kategori = "Dekk")))
        )

        assertEquals(DelbestillingFeil.MANGLER_BATTERIKURS, resultat.feil)
        assertEquals(listOf(TOKEN_BESTILLER), godkjenningskursClient.oppslag)
        assertEquals(0, hentDelbestillinger().size)
    }

    @Test
    fun `krever batterikurs fra nyttår for batteri fra manuell liste`() = runWithTestContext {
        clock.set(KURSPLIKT_FRA)
        godkjenningskursClient.harBatterikurs = false

        val resultat = opprettDelbestilling(
            delbestillingRequest(deler = listOf(delLinje(hmsnr = HMSNR_BATTERI_MANUELL_LISTE, kategori = "Dekk")))
        )

        assertEquals(DelbestillingFeil.MANGLER_BATTERIKURS, resultat.feil)
    }

    @Test
    fun `godtar batteribestilling fra nyttår når tekniker har batterikurs`() = runWithTestContext {
        clock.set(KURSPLIKT_FRA)

        val resultat = opprettDelbestillingMedDel(hmsnr = HMSNR_BATTERI_MANUELL_LISTE)

        assertNull(resultat.feil)
        assertEquals(listOf(TOKEN_BESTILLER), godkjenningskursClient.oppslag)
    }

    @Test
    fun `sjekker ikke batterikurs før nyttår`() = runWithTestContext {
        clock.set(KURSPLIKT_FRA.minusDays(1))
        godkjenningskursClient.harBatterikurs = false

        val resultat = opprettDelbestillingMedDel(hmsnr = HMSNR_BATTERI_MANUELL_LISTE)

        assertNull(resultat.feil)
        assertTrue(godkjenningskursClient.oppslag.isEmpty())
    }
}

private const val HMSNR_BATTERI_MANUELL_LISTE = "022005"
private val KURSPLIKT_FRA = LocalDate.of(2027, 1, 1)
