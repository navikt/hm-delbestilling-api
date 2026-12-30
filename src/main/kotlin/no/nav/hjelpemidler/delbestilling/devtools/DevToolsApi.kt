package no.nav.hjelpemidler.delbestilling.devtools

import io.ktor.server.auth.authenticate
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.http.HttpStatusCode
import no.nav.hjelpemidler.delbestilling.config.isDev
import no.nav.hjelpemidler.delbestilling.delbestilling.DelbestillingRequest
import no.nav.hjelpemidler.delbestilling.delbestilling.DelbestillingService
import no.nav.hjelpemidler.delbestilling.delbestilling.requireDelOppslagRequest
import no.nav.hjelpemidler.delbestilling.delbestilling.requireHmsnr
import no.nav.hjelpemidler.delbestilling.delbestilling.validateDelbestillingRequest
import no.nav.hjelpemidler.delbestilling.oppslag.OppslagFeilResponse
import no.nav.hjelpemidler.delbestilling.oppslag.OppslagResultUtenDeler
import no.nav.hjelpemidler.delbestilling.oppslag.respondDelOppslag
import no.nav.hjelpemidler.delbestilling.rapportering.klargjorte.KlargjorteDelbestillingerService
import no.nav.tms.token.support.azure.validation.AzureAuthenticator


fun Route.devtoolsApi(
    devTools: DevTools,
    delbestillingService: DelbestillingService,
    klargjorteDelbestillingerService: KlargjorteDelbestillingerService,
) {

    if (!isDev()) return

    post("/oppslag-ekstern-dev-deler") {
        // Endepunkt for å slå opp deler til hjm. i ekstern-dev. Ignorerer serienr
        val request = call.receive<OppslagRequestDev>()
        val hmsnr = requireHmsnr(request.hmsnr)
        val serienr = request.serienr
        val brukernr = request.brukernr
        call.respond(devTools.slåOppHjelpemiddelMedFakeLagerstatus(hmsnr, serienr, brukernr))
    }

    post("/oppslag-ekstern-dev-hjelpemiddel") {
        // Endepunkt for å slå opp hjelpemiddel i ekstern-dev.
        val request = call.receive<OppslagRequestHmsnr>()
        val hmsnr = requireHmsnr(request.hmsnr)
        when (val result = devTools.slåOppHjelpemiddel(hmsnr)) {
            is OppslagResultUtenDeler.Suksess -> call.respond(result.resultat)
            is OppslagResultUtenDeler.Feil ->
                call.respond(HttpStatusCode.NotFound, OppslagFeilResponse(result.feil))
        }
    }

    post("/oppslag-ekstern-dev-del") {
        // Endepunkt for å slå opp manuelt oppgitt del i ekstern-dev.
        val params = call.receive<DelOppslagParams>()
        val request = requireDelOppslagRequest(params.hjelpemiddelHmsnr, params.hmsnr, params.levArtNr)
        call.respondDelOppslag(devTools.slåOppDel(request))
    }

    authenticate(AzureAuthenticator.name) {
        post("/rapporter-deler-uten-dekning") {
            call.respond(delbestillingService.rapporterDelerTilAnmodning())
        }

        post("/rapporter-klargjorte-delbestillinger") {
            call.respond(klargjorteDelbestillingerService.rapporterKlargjorteDelbestillinger(30))
        }

        delete("/rapporter-deler-uten-dekning") {
            call.respond(devTools.markerDelerSomIkkeBehandlet())
        }

        post("/test-email") {
            devTools.sendTestMail()
            call.respond("OK")
        }
    }
}

private data class OppslagRequestHmsnr(
    val hmsnr: String,
)

private data class DelOppslagParams(
    val hjelpemiddelHmsnr: String?,
    val hmsnr: String?,
    val levArtNr: String?,
)

private data class OppslagRequestDev(
    val hmsnr: String,
    val serienr: String?,
    val brukernr: String?,
)