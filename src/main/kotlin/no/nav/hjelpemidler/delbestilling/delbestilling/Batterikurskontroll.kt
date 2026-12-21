package no.nav.hjelpemidler.delbestilling.delbestilling

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import no.nav.hjelpemidler.delbestilling.common.Delbestilling
import no.nav.hjelpemidler.delbestilling.common.Hmsnr
import no.nav.hjelpemidler.delbestilling.oppslag.legacy.data.hmsnrTilDel
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

private val log = KotlinLogging.logger {}

private val KURSPLIKT_FRA = LocalDate.of(2027, 1, 1)
private val NORSK_TIDSSONE = ZoneId.of("Europe/Oslo")
private const val MAKS_SAMTIDIGE_OPPSLAG = 4

fun batterikursKreves(klokke: Clock): Boolean =
    !LocalDate.now(klokke.withZone(NORSK_TIDSSONE)).isBefore(KURSPLIKT_FRA)

class Batterikurskontroll(
    private val harBatterikurs: suspend (String) -> Boolean,
    private val kategoriFraGrunndata: suspend (Hmsnr) -> String?,
    private val klokke: Clock = Clock.systemUTC(),
) {
    suspend fun manglerBatterikurs(delbestilling: Delbestilling, token: String): Boolean =
        batterikursKreves(klokke) && harBatteri(delbestilling) && !harBatterikurs(token)

    // Kategorien i bestillingen kommer fra klienten, så kjente deler slås opp på nytt.
    private suspend fun harBatteri(delbestilling: Delbestilling): Boolean {
        if (delbestilling.harBatteri()) return true

        val hmsnrs = delbestilling.deler.map { it.del.hmsnr }.toSet()
        if (hmsnrs.any { hmsnrTilDel[it]?.erBatteri() == true }) return true

        val begrensning = Semaphore(MAKS_SAMTIDIGE_OPPSLAG)
        return coroutineScope {
            hmsnrs.filter { it !in hmsnrTilDel }
                .map { hmsnr -> async { begrensning.withPermit { kategoriEllerNull(hmsnr) } } }
                .awaitAll()
                .any { it == "Batteri" }
        }
    }

    // Er grunndata nede, gjelder kategorien fra klienten.
    private suspend fun kategoriEllerNull(hmsnr: Hmsnr): String? = try {
        kategoriFraGrunndata(hmsnr)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.warn(e) { "Klarte ikke å slå opp kategori for $hmsnr i grunndata" }
        null
    }
}
