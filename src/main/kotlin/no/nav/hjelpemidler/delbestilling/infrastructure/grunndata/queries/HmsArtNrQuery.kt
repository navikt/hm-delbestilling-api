package no.nav.hjelpemidler.delbestilling.infrastructure.grunndata.queries

import no.nav.hjelpemidler.delbestilling.common.Hmsnr
import no.nav.hjelpemidler.delbestilling.infrastructure.jsonMapper
import tools.jackson.databind.JsonNode

// Bygges som objekt og ikke som tekst, slik at hmsnr fra klienten ikke kan endre spørringen.
fun hmsArtNrQuery(hmsnr: Hmsnr): JsonNode = jsonMapper.valueToTree(
    mapOf(
        "query" to mapOf(
            "bool" to mapOf(
                "must" to listOf(
                    mapOf("match" to mapOf("hmsArtNr" to hmsnr)),
                )
            )
        ),
        "size" to 1,
    )
)
