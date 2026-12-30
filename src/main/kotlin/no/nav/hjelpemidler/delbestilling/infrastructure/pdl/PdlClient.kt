package no.nav.hjelpemidler.delbestilling.infrastructure.pdl

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.request.header
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import no.nav.hjelpemidler.delbestilling.config.AppConfig
import no.nav.hjelpemidler.delbestilling.infrastructure.defaultHttpClient
import no.nav.hjelpemidler.delbestilling.infrastructure.navCorrelationId
import no.nav.hjelpemidler.http.openid.IdentityProvider
import no.nav.hjelpemidler.http.openid.TexasClient


class PdlClient(
    private val texasClient: TexasClient,
    private val apiScope: String = AppConfig.PDL_API_SCOPE,
    private val client: HttpClient = defaultHttpClient(
        tokenSetProvider = { texasClient.token(IdentityProvider.ENTRA_ID, apiScope) },
        logLevel = LogLevel.INFO, // Requestene har fnr fra OeBS, som har ekte persondata også i dev
    ),
    private val baseUrl: String = AppConfig.PDL_GRAPHQL_URL,
) : PdlClientInterface {

    private suspend inline fun <reified T : Any> pdlRequest(pdlQuery: GraphqlQuery): T {
        return withContext(Dispatchers.IO) {
            client.post(baseUrl) {
                headers {
                    header("behandlingsnummer", "B653")
                    navCorrelationId()
                }
                setBody(pdlQuery)
            }.body()
        }
    }

    override suspend fun hentKommunenummer(fnummer: String): PdlPersonResponse = pdlRequest(hentKommunenummerQuery(fnummer))

    override suspend fun hentPersonNavn(fnr: String): PdlPersonResponse = pdlRequest(hentPersonNavnQuery(fnr))
}