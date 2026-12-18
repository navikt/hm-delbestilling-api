package no.nav.hjelpemidler.delbestilling.delbestilling

import no.nav.hjelpemidler.delbestilling.common.Delbestilling
import no.nav.hjelpemidler.delbestilling.oppslag.DelOppslagRequest
import no.nav.hjelpemidler.delbestilling.oppslag.FinnDelResultat
import no.nav.hjelpemidler.delbestilling.oppslag.legacy.data.hmsnrTilDel
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

class Batterikurskontroll(
    private val slåOppDel: suspend (DelOppslagRequest) -> FinnDelResultat,
    private val harBatterikurs: suspend (String) -> Boolean,
    private val klokke: Clock = Clock.systemUTC(),
) {
    suspend fun manglerBatterikurs(delbestilling: Delbestilling, token: String): Boolean {
        if (LocalDate.now(klokke.withZone(NORSK_TIDSSONE)).isBefore(KURSPLIKT_FRA)) return false
        return inneholderBatteri(delbestilling) && !harBatterikurs(token)
    }

    private suspend fun inneholderBatteri(bestilling: Delbestilling): Boolean {
        if (bestilling.harBatteri()) return true

        val oppslag = bestilling.deler.map { DelOppslagRequest.MedHmsnr(it.del.hmsnr, bestilling.hmsnr) } +
            bestilling.ukjenteDeler.flatMap { linje ->
                val del = linje.delUkjent
                listOfNotNull(
                    del.hmsnr?.let { DelOppslagRequest.MedHmsnr(it, bestilling.hmsnr) },
                    del.levArtNr?.trim()?.let { DelOppslagRequest.MedLevArtNr(it, bestilling.hmsnr) },
                )
            }

        return oppslag.distinct().any { request ->
            (request is DelOppslagRequest.MedHmsnr && hmsnrTilDel[request.hmsnr]?.erBatteri() == true) ||
                (slåOppDel(request) as? FinnDelResultat.Funnet)?.del?.erBatteri() == true
        }
    }

    private companion object {
        val KURSPLIKT_FRA = LocalDate.of(2027, 1, 1)
        val NORSK_TIDSSONE = ZoneId.of("Europe/Oslo")
    }
}
