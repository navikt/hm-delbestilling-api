package no.nav.hjelpemidler.delbestilling.infrastructure.godkjenningskurs

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.ServerResponseException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import no.nav.hjelpemidler.http.createHttpClient
import no.nav.hjelpemidler.http.openid.IdentityProvider
import no.nav.hjelpemidler.http.openid.Texas
import no.nav.hjelpemidler.http.openid.TokenSet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class GodkjenningskursClientTest {
    @Test
    fun `sjekker registrert batterikurs med vekslet TokenX-token`() = runBlocking {
        assertEquals(true, sjekk("""[{"id":9,"title":"Batteri","kilde":"kunnskapsbanken"}]"""))
        assertEquals(false, sjekk("""[{"id":4,"title":"Bestilling","kilde":"kunnskapsbanken"}]"""))
        assertEquals(false, sjekk("[]"))
    }

    @Test
    fun `utilgjengelig kurstjeneste gir teknisk feil`() {
        assertFailsWith<ServerResponseException> {
            runBlocking { sjekk("[]", HttpStatusCode.ServiceUnavailable) }
        }
    }

    private suspend fun sjekk(body: String, status: HttpStatusCode = HttpStatusCode.OK): Boolean {
        val veksletToken = "vekslet"
        val texas = object : Texas {
            override suspend fun exchange(identityProvider: IdentityProvider, target: String, userToken: String): TokenSet {
                assertEquals(IdentityProvider.TOKEN_X, identityProvider)
                assertEquals("test:teamdigihot:hm-godkjenningskurs", target)
                assertEquals("brukertoken", userToken)
                return TokenSet(veksletToken, 300)
            }

            override suspend fun token(identityProvider: IdentityProvider, target: String) = error("Uventet systemtoken")
            override suspend fun introspection(identityProvider: IdentityProvider, token: String) = error("Uventet introspeksjon")
        }
        val engine = MockEngine { request ->
            assertEquals("/formidler", request.url.encodedPath)
            assertEquals("Bearer $veksletToken", request.headers[HttpHeaders.Authorization])
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        return createHttpClient(engine) { expectSuccess = true }.use { client ->
            GodkjenningskursClient(texas, client, "http://kurs.test", "test:teamdigihot:hm-godkjenningskurs")
                .harBatterikurs("brukertoken")
        }
    }
}
