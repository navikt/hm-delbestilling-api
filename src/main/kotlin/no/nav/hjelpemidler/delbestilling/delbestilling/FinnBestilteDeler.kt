package no.nav.hjelpemidler.delbestilling.delbestilling

import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.hjelpemidler.delbestilling.common.Delbestilling
import no.nav.hjelpemidler.delbestilling.common.Hmsnr
import no.nav.hjelpemidler.delbestilling.infrastructure.grunndata.Grunndata
import no.nav.hjelpemidler.delbestilling.infrastructure.slack.Slack
import no.nav.hjelpemidler.delbestilling.oppslag.Del
import no.nav.hjelpemidler.delbestilling.oppslag.legacy.data.hmsnr2Hjm
import no.nav.hjelpemidler.delbestilling.oppslag.legacy.data.hmsnrTilDel
import no.nav.hjelpemidler.delbestilling.oppslag.tilDel

private val log = KotlinLogging.logger {}

// Delene i bestillingen kommer fra klienten, så de slås opp på nytt før bestillingen behandles.
// Samme rekkefølge som FinnDel: grunndata først, deretter manuell liste.
class FinnBestilteDeler(
    private val grunndata: Grunndata,
    private val slack: Slack,
) {
    internal suspend operator fun invoke(delbestilling: Delbestilling): Utfall<List<Del>> {
        val hmsnrs = delbestilling.deler.map { it.del.hmsnr }.toSet()
        val produkter = grunndata.hentProdukter(hmsnrs).groupBy { it.hmsArtNr }

        val deler = mutableListOf<Del>()
        val ugyldigeHmsnrs = mutableSetOf<Hmsnr>()
        for (hmsnr in hmsnrs) {
            val fraGrunndata = produkter[hmsnr].orEmpty()
            when {
                fraGrunndata.any { it.erHovedprodukt } -> ugyldigeHmsnrs += hmsnr
                fraGrunndata.isNotEmpty() -> deler += fraGrunndata.map { it.tilDel() }
                hmsnr in hmsnr2Hjm -> ugyldigeHmsnrs += hmsnr
                hmsnr in hmsnrTilDel -> deler += hmsnrTilDel.getValue(hmsnr)
                else -> ugyldigeHmsnrs += hmsnr
            }
        }

        if (ugyldigeHmsnrs.isNotEmpty()) {
            log.warn { "Delbestilling ${delbestilling.id} inneholder HMS-nr som ikke er kjente deler: $ugyldigeHmsnrs" }
            slack.varsleOmUgyldigeDeler(delbestilling.id, ugyldigeHmsnrs)
            return Utfall.Feil(DelbestillingFeil.UGYLDIG_DEL)
        }

        return Utfall.Ok(deler)
    }
}
