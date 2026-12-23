package no.nav.hjelpemidler.delbestilling.delbestilling

import no.nav.hjelpemidler.delbestilling.common.Delbestilling
import no.nav.hjelpemidler.delbestilling.infrastructure.godkjenningskurs.GodkjenningskursClientInterface
import no.nav.hjelpemidler.delbestilling.oppslag.Del
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

// TODO: Fjernes etter 2027-01-01 sammen med validateOpplæringBatteri, kursKreves() og batterikursKreves i
//  ManuellDelbestillingEpost, da kreves kurset alltid.
private val KURSPLIKT_FRA = LocalDate.of(2027, 1, 1)
private val NORSK_TIDSSONE = ZoneId.of("Europe/Oslo")

fun batterikursKreves(klokke: Clock): Boolean =
    !LocalDate.now(klokke.withZone(NORSK_TIDSSONE)).isBefore(KURSPLIKT_FRA)

class Batterikurskontroll(
    private val godkjenningskurs: GodkjenningskursClientInterface,
    private val klokke: Clock,
) {
    fun kursKreves(): Boolean = batterikursKreves(klokke)

    // Bestillingen krever kurs hvis enten klienten, grunndata eller den manuelle listen sier at en del er et batteri.
    suspend fun manglerBatterikurs(delbestilling: Delbestilling, bestilteDeler: List<Del>, token: String): Boolean {
        if (!kursKreves()) return false
        val harBatteri = delbestilling.harBatteri() || bestilteDeler.any { it.erBatteri() }
        return harBatteri && !godkjenningskurs.harBatterikurs(token)
    }
}
