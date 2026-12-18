package no.nav.hjelpemidler.delbestilling.oppslag

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CancellationException
import no.nav.hjelpemidler.delbestilling.common.Hmsnr
import no.nav.hjelpemidler.delbestilling.infrastructure.grunndata.Grunndata
import no.nav.hjelpemidler.delbestilling.oppslag.legacy.data.hmsnr2Hjm
import no.nav.hjelpemidler.delbestilling.oppslag.legacy.data.hmsnrTilDel

private val log = KotlinLogging.logger {}

// Slår opp en del som tekniker har oppgitt manuelt med HMS-nr eller lev.art.nr.
class FinnDel(
    private val grunndata: Grunndata,
) {

    suspend operator fun invoke(request: DelOppslagRequest, krevGrunndata: Boolean = false): FinnDelResultat = when (request) {
        is DelOppslagRequest.MedHmsnr -> medHmsnr(request, krevGrunndata)
        is DelOppslagRequest.MedLevArtNr -> medLevArtNr(request, krevGrunndata)
    }

    private suspend fun medHmsnr(request: DelOppslagRequest.MedHmsnr, krevGrunndata: Boolean): FinnDelResultat {
        val hmsnr = request.hmsnr
        log.info { "Henter delinfo for hmsnr $hmsnr" }

        val produkt = medFallback(krevGrunndata, null, "Klarte ikke å sjekke $hmsnr i grunndata") {
            grunndata.hentProdukt(hmsnr)
        }

        if (produkt != null) {
            return if (produkt.erHovedprodukt) {
                FinnDelResultat.ErHjelpemiddel(produkt.artikkelnavn)
            } else {
                FinnDelResultat.Funnet(produkt.tilDel())
            }
        }

        hmsnr2Hjm[hmsnr]?.let { return FinnDelResultat.ErHjelpemiddel(it.navn) }
        hmsnrTilDel[hmsnr]?.let { return FinnDelResultat.Funnet(it) }

        log.info { "Fant ikke del for hmsnr=$hmsnr (hjelpemiddel hmsnr=${request.hjelpemiddelHmsnr})" }
        return FinnDelResultat.IkkeFunnet
    }

    private suspend fun medLevArtNr(request: DelOppslagRequest.MedLevArtNr, krevGrunndata: Boolean): FinnDelResultat {
        val levArtNr = request.levArtNr
        val hjelpemiddelHmsnr = request.hjelpemiddelHmsnr
        log.info { "Henter delinfo for levArtNr $levArtNr" }

        val leverandørId = medFallback(krevGrunndata, null, "Klarte ikke å hente leverandør for hjelpemiddel $hjelpemiddelHmsnr fra grunndata") {
            grunndata.hentProdukt(hjelpemiddelHmsnr)?.leverandørId
        }
        if (leverandørId == null) {
            log.info { "Fant ikke leverandør for hjelpemiddel hmsnr=$hjelpemiddelHmsnr, kan ikke slå opp levArtNr=$levArtNr" }
            return FinnDelResultat.IkkeFunnet
        }

        val treff = medFallback(krevGrunndata, emptyList(), "Klarte ikke å søke etter levArtNr $levArtNr i grunndata") {
            grunndata.hentProdukterMedLevArtNr(levArtNr, leverandørId)
        }

        val produkt = treff.singleOrNull()
        if (produkt == null) {
            log.info { "Fant ikke entydig del for levArtNr=$levArtNr hos leverandør $leverandørId (hjelpemiddel hmsnr=$hjelpemiddelHmsnr). Antall treff i grunndata: ${treff.size}" }
            return FinnDelResultat.IkkeFunnet
        }

        // TODO: Blokker når lev.art.nr er et hovedprodukt, slik som for HMS-nr.
        if (produkt.erHovedprodukt) {
            log.info { "levArtNr=$levArtNr er hovedproduktet ${produkt.hmsArtNr} (hjelpemiddel hmsnr=$hjelpemiddelHmsnr)" }
            return FinnDelResultat.IkkeFunnet
        }

        return FinnDelResultat.Funnet(produkt.tilDel())
    }

    private inline fun <T> medFallback(krevGrunndata: Boolean, fallback: T, melding: String, oppslag: () -> T): T = try {
        oppslag()
    } catch (e: Exception) {
        if (krevGrunndata || e is CancellationException) throw e
        log.info(e) { melding }
        fallback
    }
}

sealed class DelOppslagRequest {
    abstract val hjelpemiddelHmsnr: Hmsnr

    data class MedHmsnr(val hmsnr: Hmsnr, override val hjelpemiddelHmsnr: Hmsnr) : DelOppslagRequest()
    data class MedLevArtNr(val levArtNr: String, override val hjelpemiddelHmsnr: Hmsnr) : DelOppslagRequest()
}

sealed class FinnDelResultat {
    data class Funnet(val del: Del) : FinnDelResultat()
    data class ErHjelpemiddel(val hjelpemiddelnavn: String) : FinnDelResultat()
    object IkkeFunnet : FinnDelResultat()
}
