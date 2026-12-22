package no.nav.hjelpemidler.delbestilling.fakes

import no.nav.hjelpemidler.delbestilling.infrastructure.godkjenningskurs.GodkjenningskursClientInterface

class GodkjenningskursClientFake : GodkjenningskursClientInterface {
    var harBatterikurs = true
    var nede = false
    val oppslag = mutableListOf<String>()

    override suspend fun harBatterikurs(token: String): Boolean {
        oppslag += token
        check(!nede) { "Godkjenningskurs er nede" }
        return harBatterikurs
    }
}
