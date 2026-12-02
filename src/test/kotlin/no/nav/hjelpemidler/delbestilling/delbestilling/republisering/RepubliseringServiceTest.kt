package no.nav.hjelpemidler.delbestilling.delbestilling.republisering

import no.nav.hjelpemidler.delbestilling.infrastructure.jsonMapper
import no.nav.hjelpemidler.delbestilling.runWithTestContext
import no.nav.hjelpemidler.delbestilling.testdata.fixtures.dispatchOutbox
import no.nav.hjelpemidler.delbestilling.testdata.fixtures.hentPendingOutbox
import no.nav.hjelpemidler.delbestilling.testdata.fixtures.opprettDelbestilling
import org.junit.jupiter.api.Test
import tools.jackson.databind.node.ObjectNode
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class RepubliseringServiceTest {

    @Test
    fun `skal republisere markert delbestilling med samme payload og ny eventId, kun én gang`() = runWithTestContext {
        val saksnummer = opprettDelbestilling().saksnummer!!
        dispatchOutbox()
        val original = kafka.publiserte.single()

        transaction {
            delbestillingRepository.tx.update(
                sql = "INSERT INTO republiser_delbestilling (saksnummer) VALUES (:saksnummer)",
                queryParameters = mapOf("saksnummer" to saksnummer),
            )
        }
        val republiseringService = RepubliseringService(transaction, pdl, oebs)

        republiseringService.republiser()
        republiseringService.republiser()

        assertEquals(1, hentPendingOutbox().size)
        dispatchOutbox()

        val republisert = kafka.publiserte.drop(1).single()
        assertEquals(original.topic, republisert.topic)
        assertEquals(saksnummer.toString(), republisert.key)

        val originalPayload = jsonMapper.readTree(original.payload) as ObjectNode
        val republisertPayload = jsonMapper.readTree(republisert.payload) as ObjectNode
        assertNotEquals(originalPayload.remove("eventId"), republisertPayload.remove("eventId"))
        assertEquals(originalPayload, republisertPayload)

        assertTrue(transaction { republiseringDao.hentIkkeRepubliserte() }.isEmpty())
    }
}
