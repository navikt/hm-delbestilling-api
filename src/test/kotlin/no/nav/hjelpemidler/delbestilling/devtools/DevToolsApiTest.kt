package no.nav.hjelpemidler.delbestilling.devtools

import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.jackson3.jackson
import io.ktor.server.application.install
import io.ktor.server.auth.authentication
import io.ktor.server.auth.bearer
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.IgnoreTrailingSlash
import io.ktor.server.routing.routing
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import no.nav.hjelpemidler.delbestilling.config.isDev
import no.nav.hjelpemidler.delbestilling.oppslag.FinnDelResultat
import no.nav.tms.token.support.azure.validation.AzureAuthenticator
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class DevToolsApiTest {
    private val devTools = mockk<DevTools>()

    @BeforeTest
    fun setup() {
        mockkStatic(::isDev)
        every { isDev() } returns true
    }

    @AfterTest
    fun teardown() {
        unmockkStatic(::isDev)
    }

    @Test
    fun `devtools krever Entra ID-token`() = testDevtools {
        listOf(
            HttpMethod.Post to "/rapporter-deler-uten-dekning",
            HttpMethod.Delete to "/rapporter-deler-uten-dekning",
            HttpMethod.Post to "/rapporter-klargjorte-delbestillinger",
            HttpMethod.Post to "/test-email",
        ).forEach { (metode, sti) ->
            val response = client.request(sti) { method = metode }
            assertEquals(HttpStatusCode.Unauthorized, response.status, "$metode $sti")
        }
    }

    @Test
    fun `oppslag fra dev-ekstern er åpne, også med avsluttende skråstrek i stien fra BFF-en`() = testDevtools {
        coEvery { devTools.slåOppDel(any()) } returns FinnDelResultat.IkkeFunnet

        listOf("/oppslag-ekstern-dev-del", "/oppslag-ekstern-dev-del/").forEach { sti ->
            val response = client.request(sti) {
                method = HttpMethod.Post
                contentType(ContentType.Application.Json)
                setBody("""{"hjelpemiddelHmsnr": "301996", "hmsnr": "123456"}""")
            }
            assertEquals(HttpStatusCode.OK, response.status, sti)
        }
    }

    private fun testDevtools(block: suspend ApplicationTestBuilder.() -> Unit) = testApplication {
        application {
            install(ContentNegotiation) { jackson() }
            install(IgnoreTrailingSlash)
            authentication { bearer(AzureAuthenticator.name) { authenticate { null } } }
            routing { devtoolsApi(devTools, mockk(), mockk()) }
        }
        block()
    }
}
