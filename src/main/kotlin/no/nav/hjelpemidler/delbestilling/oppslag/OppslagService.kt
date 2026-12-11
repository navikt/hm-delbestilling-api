package no.nav.hjelpemidler.delbestilling.oppslag

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import no.nav.hjelpemidler.delbestilling.delbestilling.DelbestillingTilgang
import no.nav.hjelpemidler.delbestilling.infrastructure.oebs.Oebs
import no.nav.hjelpemidler.delbestilling.infrastructure.oebs.Utlån
import no.nav.hjelpemidler.delbestilling.infrastructure.oebs.UtlånMedSerienr
import no.nav.hjelpemidler.delbestilling.infrastructure.roller.Delbestiller

private val log = KotlinLogging.logger {}

class OppslagService(
    private val tilgang: DelbestillingTilgang,
    private val oebs: Oebs,
    private val piloterService: PiloterService,
    private val finnHjelpemiddel: FinnHjelpemiddel,
    private val finnDel: FinnDel,
    private val finnDelerTilHjelpemiddel: FinnDelerTilHjelpemiddel,
    private val berikMedLagerstatus: BerikMedLagerstatus,
    private val berikMedDagerSidenForrigeBatteribestilling: BerikMedDagerSidenForrigeBatteribestilling,
) {

    suspend fun slåOppHjelpemiddel(hmsnr: String): OppslagResultUtenDeler {

        val hjelpemiddel = when (val result = finnHjelpemiddel(hmsnr)) {
            is FinnDelerResultat.Funnet -> result.hjelpemiddel
            is FinnDelerResultat.IkkeFunnet -> return OppslagResultUtenDeler.Feil(result.feil)
        }

        val hjelpemiddelUtenDeler = HjelpemiddelUtenDeler(
            navn = hjelpemiddel.navn,
            hmsnr = hjelpemiddel.hmsnr,
            isoKode = hjelpemiddel.isoKode,
        )

        return OppslagResultUtenDeler.Suksess(OppslagsResultatUtenDeler(hjelpemiddelUtenDeler))
    }

    suspend fun slåOppDel(request: DelOppslagRequest): FinnDelResultat = finnDel(request)

    suspend fun slåOppDeler(
        hmsnr: String,
        brukernr: String?,
        serienr: String?,
        bestillerFnr: String,
        rolle: Delbestiller,
    ): OppslagResult {
        if (!brukernr.isNullOrBlank()) return slåOppHjelpemiddelMedBrukernr(hmsnr, brukernr, bestillerFnr, rolle)
        if (!serienr.isNullOrBlank()) return slåOppHjelpemiddelMedSerienr(hmsnr, serienr, bestillerFnr, rolle)
        return OppslagResult.Feil(OppslagFeil.MANGLER_BRUKERNR_ELLER_SERIENR)
    }

    private suspend fun slåOppHjelpemiddelMedSerienr(
        hmsnr: String,
        serienr: String,
        bestillerFnr: String,
        rolle: Delbestiller,
    ): OppslagResult = coroutineScope {
        data class BrukerInfo(
            val utlånMedSerienr: UtlånMedSerienr,
            val kommunenummer: String
        )

        val brukerInfoDeferred = async {
            val utlån = oebs.hentUtlånPåArtNrOgSerienr(hmsnr, serienr) ?: run {
                log.info { "Ingen utlån funnet i OeBS ved oppslag med serienummer" }
                return@async null
            }
            tilgang.hentKommunenummerHvisTilgang(bestillerFnr, rolle, utlån.fnr)
                ?.let { BrukerInfo(utlån, it) }
        }

        val hjelpemiddelBase = when (val result = finnDelerTilHjelpemiddel(hmsnr, true)) {
            is FinnDelerResultat.Funnet -> result.hjelpemiddel
            is FinnDelerResultat.IkkeFunnet -> return@coroutineScope OppslagResult.Feil(result.feil)
        }

        val brukerInfo = brukerInfoDeferred.await()
            ?: return@coroutineScope OppslagResult.Feil(OppslagFeil.INGET_UTLÅN)

        val hjelpemiddel = hjelpemiddelBase
            .let { berikMedDagerSidenForrigeBatteribestilling(it, serienr) }
            .let { berikMedLagerstatus(it, brukerInfo.kommunenummer) }
            .let {
                berikMedGaranti(
                    hjelpemiddel = it,
                    opprettetDato = brukerInfo.utlånMedSerienr.opprettetDato,
                    isokode = brukerInfo.utlånMedSerienr.isokode,
                    artnr = brukerInfo.utlånMedSerienr.artnr,
                    identifikator = "serienr ${brukerInfo.utlånMedSerienr.serienr}",
                )
            }
            .sorterDeler()

        val piloter = piloterService.hentPiloter(brukerInfo.kommunenummer)

        OppslagResult.Suksess(OppslagResultat(hjelpemiddel, piloter))
    }

    private suspend fun slåOppHjelpemiddelMedBrukernr(
        hmsnr: String,
        brukernr: String,
        bestillerFnr: String,
        rolle: Delbestiller,
    ): OppslagResult = coroutineScope {
        data class BrukerInfo(
            val utlån: Utlån,
            val kommunenummer: String
        )

        val brukerInfoDeferred = async {
            val utlån = oebs.hentUtlånPåArtNrOgBrukernr(hmsnr, brukernr).firstOrNull() ?: run {
                log.info { "Ingen utlån funnet i OeBS ved oppslag med brukernummer" }
                return@async null
            }
            tilgang.hentKommunenummerHvisTilgang(bestillerFnr, rolle, utlån.fnr)
                ?.let { BrukerInfo(utlån, it) }
        }

        val hjelpemiddelBase = when (val result = finnDelerTilHjelpemiddel(hmsnr, true)) {
            is FinnDelerResultat.Funnet -> result.hjelpemiddel
            is FinnDelerResultat.IkkeFunnet -> return@coroutineScope OppslagResult.Feil(result.feil)
        }

        val brukerInfo = brukerInfoDeferred.await()
            ?: return@coroutineScope OppslagResult.Feil(OppslagFeil.INGET_UTLÅN)

        val hjelpemiddel = hjelpemiddelBase
            // .let { berikMedDagerSidenForrigeBatteribestilling(it, serienr) }
            .let { berikMedLagerstatus(it, brukerInfo.kommunenummer) }
            .let {
                berikMedGaranti(
                    hjelpemiddel = it,
                    opprettetDato = brukerInfo.utlån.opprettetDato,
                    isokode = brukerInfo.utlån.isokode,
                    artnr = brukerInfo.utlån.artnr,
                    identifikator = "brukernr $brukernr",
                )
            }
            .sorterDeler()

        val piloter = piloterService.hentPiloter(brukerInfo.kommunenummer)

        OppslagResult.Suksess(OppslagResultat(hjelpemiddel, piloter))
    }


}
