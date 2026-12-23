package no.nav.hjelpemidler.delbestilling.infrastructure.grunndata.queries

import no.nav.hjelpemidler.delbestilling.common.Hmsnr
import no.nav.hjelpemidler.delbestilling.infrastructure.jsonMapper
import tools.jackson.databind.JsonNode

// Samme hmsnr kan finnes på flere produkter i grunndata.
private const val MAKS_TREFF_PER_HMSNR = 10

// Bygges som objekt og ikke som tekst, slik at hmsnr fra klienten ikke kan endre spørringen.
fun hmsArtNrTermsQuery(hmsnrs: Set<Hmsnr>): JsonNode = jsonMapper.valueToTree(
    mapOf(
        "query" to mapOf("terms" to mapOf("hmsArtNr" to hmsnrs)),
        "size" to hmsnrs.size * MAKS_TREFF_PER_HMSNR,
    )
)
