package no.nav.hjelpemidler.delbestilling.infrastructure.godkjenningskurs

interface GodkjenningskursClientInterface {
    suspend fun harBatterikurs(token: String): Boolean
}
