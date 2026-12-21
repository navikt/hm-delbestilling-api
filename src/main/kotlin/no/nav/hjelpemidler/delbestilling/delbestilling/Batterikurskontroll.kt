package no.nav.hjelpemidler.delbestilling.delbestilling

import no.nav.hjelpemidler.delbestilling.common.Delbestilling
import no.nav.hjelpemidler.delbestilling.common.Hmsnr
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

private val KURSPLIKT_FRA = LocalDate.of(2027, 1, 1)
private val NORSK_TIDSSONE = ZoneId.of("Europe/Oslo")

fun batterikursKreves(klokke: Clock): Boolean =
    !LocalDate.now(klokke.withZone(NORSK_TIDSSONE)).isBefore(KURSPLIKT_FRA)

class Batterikurskontroll(
    private val harBatterikurs: suspend (String) -> Boolean,
    private val kategoriFraOppslag: suspend (hmsnr: Hmsnr, hjelpemiddelHmsnr: Hmsnr) -> String?,
    private val klokke: Clock = Clock.systemUTC(),
) {
    suspend fun manglerBatterikurs(delbestilling: Delbestilling, token: String): Boolean =
        batterikursKreves(klokke) && harBatteri(delbestilling) && !harBatterikurs(token)

    // Kategorien i bestillingen kommer fra klienten, så kjente deler slås opp på nytt.
    private suspend fun harBatteri(delbestilling: Delbestilling): Boolean =
        delbestilling.harBatteri() || delbestilling.deler.any {
            kategoriFraOppslag(it.del.hmsnr, delbestilling.hmsnr) == "Batteri"
        }
}
