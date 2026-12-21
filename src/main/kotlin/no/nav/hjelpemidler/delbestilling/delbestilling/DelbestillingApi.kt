package no.nav.hjelpemidler.delbestilling.delbestilling

import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.http.ContentType.Application.Pdf
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import no.nav.hjelpemidler.database.transaction
import no.nav.hjelpemidler.delbestilling.infrastructure.CORRELATION_ID_HEADER
import no.nav.hjelpemidler.delbestilling.infrastructure.security.delbestillerRolleKey
import no.nav.hjelpemidler.delbestilling.infrastructure.security.tokenXUser
import no.nav.hjelpemidler.delbestilling.infrastructure.slack.Slack
import no.nav.hjelpemidler.delbestilling.oppslag.XkLagerRequest

private val log = KotlinLogging.logger {}

fun Route.delbestillingApiAuthenticated(
    delbestillingService: DelbestillingService,
    slack: Slack,
    batterikurskontroll: Batterikurskontroll,
) {
    post("/delbestilling") {
        try {
            val request = call.receive<DelbestillingRequest>()
            val delbestiller = call.tokenXUser()
            val delbestillerRolle = call.attributes[delbestillerRolleKey]

            val resultat = if (batterikurskontroll.manglerBatterikurs(request.delbestilling, delbestiller.tokenString)) {
                DelbestillingResultat(request.delbestilling.id, feil = DelbestillingFeil.MANGLER_BATTERIKURS)
            } else {
                delbestillingService.opprettDelbestilling(request, delbestiller.ident, delbestillerRolle)
            }

            log.info { "opprettDelbestilling resultat: saksnummer=${resultat.saksnummer}, feil=${resultat.feil}" }

            val statusKode = when (resultat.feil) {
                DelbestillingFeil.INGET_UTLÅN -> HttpStatusCode.NotFound
                DelbestillingFeil.KAN_IKKE_BESTILLE -> HttpStatusCode.NotFound
                DelbestillingFeil.BRUKER_IKKE_FUNNET -> HttpStatusCode.NotFound
                DelbestillingFeil.BESTILLE_TIL_SEG_SELV -> HttpStatusCode.Forbidden
                DelbestillingFeil.ULIK_GEOGRAFISK_TILKNYTNING -> HttpStatusCode.Forbidden
                DelbestillingFeil.ULIK_ADRESSE_PDL_OEBS -> HttpStatusCode.Forbidden
                DelbestillingFeil.FOR_MANGE_BESTILLINGER_SISTE_24_TIMER,
                DelbestillingFeil.MANGLER_BATTERIKURS -> HttpStatusCode.Forbidden
                DelbestillingFeil.LAGERENHET_IKKE_FUNNET -> HttpStatusCode.NotFound
                null -> HttpStatusCode.Created
            }

            call.respond(statusKode, resultat)
        } catch (e: Exception) {
            log.error(e) { "Innsending av bestilling feilet" }
            slack.varsleOmInnsendingFeilet(call.request.headers[CORRELATION_ID_HEADER] ?: "UKJENT")
            call.respond(HttpStatusCode.InternalServerError)
        }
    }

    post("/xk-lager") {
        val request = call.receive<XkLagerRequest>()
        val xklager = delbestillingService.sjekkXKLager(
            hmsnr = request.hmsnr,
            serienr = request.serienr,
            brukernr = request.brukernr,
            bestillerFnr = call.tokenXUser().ident,
            rolle = call.attributes[delbestillerRolleKey],
        )
        if (xklager == null) call.respond(HttpStatusCode.NotFound)
        else call.respond(XKLagerResponse(xklager))
    }

    get("/delbestilling") {
        val bestillerFnr = call.tokenXUser().ident
        val delbestillinger = delbestillingService.hentDelbestillinger(bestillerFnr)
        call.respond(delbestillinger)
    }

    get("/delbestilling/bestillerepost") {
        val bestillerFnr = call.tokenXUser().ident
        val epost = delbestillingService.hentSisteBestillerepost(bestillerFnr)
        call.respond(BestillerepostResponse(epost))
    }

}
