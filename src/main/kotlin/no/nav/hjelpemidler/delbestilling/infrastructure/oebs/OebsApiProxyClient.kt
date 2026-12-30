package no.nav.hjelpemidler.delbestilling.infrastructure.oebs

import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.http.HttpMethod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import no.nav.hjelpemidler.delbestilling.config.AppConfig
import no.nav.hjelpemidler.delbestilling.infrastructure.defaultHttpClient
import no.nav.hjelpemidler.delbestilling.infrastructure.navCorrelationId
import no.nav.hjelpemidler.domain.person.Fødselsnummer
import no.nav.hjelpemidler.http.openid.IdentityProvider
import no.nav.hjelpemidler.http.openid.TexasClient

private val log = KotlinLogging.logger {}

class OebsApiProxyClient(
    private val texasClient: TexasClient,
    private val apiScope: String = AppConfig.OEBS_API_SCOPE,
    private val client: HttpClient = defaultHttpClient(
        tokenSetProvider = { texasClient.token(IdentityProvider.ENTRA_ID, apiScope) },
        logLevel = LogLevel.INFO, // OeBS har ekte persondata også i dev, så body skal ikke logges
    ),
    private val baseUrl: String = AppConfig.OEBS_API_URL,
) : OebsApiProxy {

    private suspend inline fun <reified T> executeRequest(url: String, method: HttpMethod, body: Any? = null): T {
        try {
            return withContext(Dispatchers.IO) {
                val httpResponse = client.request(url) {
                    this.method = method
                    navCorrelationId()
                    if (body != null) {
                        setBody(body)
                    }
                }
                httpResponse.body()
            }
        } catch (t: Throwable) {
            log.error(t) { "OeBS request feilet: [$method] $url" }
            throw t
        }
    }

    private suspend inline fun <reified T> post(url: String, body: Any? = null): T =
        executeRequest(url, HttpMethod.Post, body)

    private suspend inline fun <reified T> get(url: String, body: Any? = null): T =
        executeRequest(url, HttpMethod.Get, body)

    override suspend fun hentUtlånPåArtnrOgSerienr(artnr: String, serienr: String): UtlånMedSerienrResponse =
        post("$baseUrl/utlanSerienrArtnr", UtlånPåArtnrOgSerienrRequest(artnr, serienr))

    override suspend fun hentUtlånPåArtnrOgBrukernr(artnr: String, brukernr: String): UtlånResponse =
        post("$baseUrl/utlanBrukernrArtnr", UtlånPåArtnrOgBrukernrRequest(artnr, brukernr))

    override suspend fun hentPersoninfo(fnr: String): List<OebsPersoninfo> =
        post("$baseUrl/getLeveringsaddresse", fnr)

    override suspend fun hentBrukerpassinfo(fnr: String): Brukerpass =
        post("$baseUrl/hent-brukerpass", FnrDto(fnr))

    override suspend fun hentLagerstatusForEnhetnr(enhetnr: String, hmsnrs: List<String>): List<LagerstatusResponse> =
        post("$baseUrl/lager/sentral/enhet/$enhetnr", LagerstatusRequest(hmsnrs))

    override suspend fun hentFnr(brukernr: String): Fødselsnummer =
        get("$baseUrl/getFodselsnummer/$brukernr", )

}

