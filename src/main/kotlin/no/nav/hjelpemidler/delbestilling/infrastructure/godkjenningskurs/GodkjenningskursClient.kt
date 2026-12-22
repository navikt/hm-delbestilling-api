package no.nav.hjelpemidler.delbestilling.infrastructure.godkjenningskurs

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import no.nav.hjelpemidler.delbestilling.config.AppConfig
import no.nav.hjelpemidler.delbestilling.infrastructure.defaultHttpClient
import no.nav.hjelpemidler.delbestilling.infrastructure.navCorrelationId
import no.nav.hjelpemidler.http.openid.Texas
import no.nav.hjelpemidler.http.openid.onBehalfOf

class GodkjenningskursClient(
    texas: Texas,
    apiScope: String = AppConfig.GODKJENNINGSKURS_API_SCOPE,
    private val client: HttpClient = defaultHttpClient(tokenSetProvider = texas.tokenX(apiScope)),
    private val baseUrl: String = AppConfig.GODKJENNINGSKURS_API_URL,
) : GodkjenningskursClientInterface {
    override suspend fun harBatterikurs(token: String): Boolean {
        val kurs = client.get("$baseUrl/formidler") {
            onBehalfOf(token)
            navCorrelationId()
        }.body<List<Kurs>>()
        return kurs.any { it.id == BATTERIKURS_ID }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private data class Kurs(val id: Int)

    private companion object {
        const val BATTERIKURS_ID = 9
    }
}
