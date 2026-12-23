package no.nav.hjelpemidler.delbestilling.infrastructure.grunndata.queries

import kotlin.test.Test
import kotlin.test.assertEquals

class HmsArtNrQueryTest {
    @Test
    fun `hmsnr med spesialtegn endrer ikke spørringen`() {
        val hmsnr = """123456"}}],"must_not":[{"match_all":{}"""

        val query = hmsArtNrQuery(hmsnr)

        assertEquals(hmsnr, query["query"]["bool"]["must"][0]["match"]["hmsArtNr"].asString())
        assertEquals(setOf("must"), query["query"]["bool"].propertyNames().toSet())
    }
}
