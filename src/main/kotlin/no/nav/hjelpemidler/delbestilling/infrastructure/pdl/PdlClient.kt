package no.nav.hjelpemidler.delbestilling.infrastructure.pdl

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.header
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import no.nav.hjelpemidler.delbestilling.config.AppConfig
import no.nav.hjelpemidler.delbestilling.infrastructure.navCorrelationId


class PdlClient(
    private val client: HttpClient,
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