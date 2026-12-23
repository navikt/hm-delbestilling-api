package no.nav.hjelpemidler.delbestilling.infrastructure.roller

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import no.nav.hjelpemidler.delbestilling.config.AppConfig
import no.nav.hjelpemidler.delbestilling.infrastructure.navCorrelationId
import no.nav.hjelpemidler.http.openid.onBehalfOf


class RollerClient(
    private val client: HttpClient,
    private val url: String = AppConfig.ROLLER_API_URL,
) {

    suspend fun hentDelbestillerRolle(token: String): DelbestillerResponse {
        return withContext(Dispatchers.IO) {
            client.get("$url/api/delbestiller") {
                onBehalfOf(token)
                navCorrelationId()
            }.body()
        }
    }
}
