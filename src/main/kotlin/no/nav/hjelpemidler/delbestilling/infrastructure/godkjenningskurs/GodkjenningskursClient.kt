package no.nav.hjelpemidler.delbestilling.infrastructure.godkjenningskurs

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import no.nav.hjelpemidler.delbestilling.config.AppConfig
import no.nav.hjelpemidler.delbestilling.infrastructure.navCorrelationId
import no.nav.hjelpemidler.http.createHttpClient
import no.nav.hjelpemidler.http.openid.IdentityProvider
import no.nav.hjelpemidler.http.openid.Texas

class GodkjenningskursClient(
    private val texas: Texas,
    private val client: HttpClient = createHttpClient(CIO) { expectSuccess = true },
    private val url: String = AppConfig.GODKJENNINGSKURS_API_URL,
    private val scope: String = AppConfig.GODKJENNINGSKURS_API_SCOPE,
) {
    suspend fun harBatterikurs(token: String): Boolean {
        val exchangedToken = texas.exchange(IdentityProvider.TOKEN_X, scope, token)
        val kurs = client.get("$url/formidler") {
            bearerAuth(exchangedToken.accessToken)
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
