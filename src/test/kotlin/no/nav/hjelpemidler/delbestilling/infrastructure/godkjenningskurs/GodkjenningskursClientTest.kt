package no.nav.hjelpemidler.delbestilling.infrastructure.godkjenningskurs

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.ClientRequestException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import no.nav.hjelpemidler.delbestilling.infrastructure.defaultHttpClient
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
    fun `prøver på nytt når kurstjenesten svarer med serverfeil`() = runBlocking {
        assertEquals(true, sjekk("""[{"id":9}]""", HttpStatusCode.ServiceUnavailable, HttpStatusCode.OK))
    }

    @Test
    fun `feilsvar fra kurstjenesten gir teknisk feil`() {
        assertFailsWith<ClientRequestException> {
            runBlocking { sjekk("[]", HttpStatusCode.Forbidden) }
        }
    }

    private suspend fun sjekk(body: String, vararg statuser: HttpStatusCode = arrayOf(HttpStatusCode.OK)): Boolean {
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
        val svar = statuser.iterator()
        val engine = MockEngine { request ->
            assertEquals("/formidler", request.url.encodedPath)
            assertEquals("Bearer $veksletToken", request.headers[HttpHeaders.Authorization])
            respond(body, svar.next(), headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val scope = "test:teamdigihot:hm-godkjenningskurs"
        return defaultHttpClient(engine, texas.tokenX(scope)).use { client ->
            GodkjenningskursClient(texas, scope, client, "http://kurs.test").harBatterikurs("brukertoken")
        }
    }
}
