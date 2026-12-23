package no.nav.hjelpemidler.delbestilling.testdata.fixtures

import no.nav.hjelpemidler.delbestilling.common.Delbestilling
import no.nav.hjelpemidler.delbestilling.common.Hmsnr
import no.nav.hjelpemidler.delbestilling.delbestilling.DelbestillingRequest
import no.nav.hjelpemidler.delbestilling.delbestilling.DelbestillingResultat
import no.nav.hjelpemidler.delbestilling.infrastructure.roller.Delbestiller
import no.nav.hjelpemidler.delbestilling.TestContext
import no.nav.hjelpemidler.delbestilling.common.Lager
import no.nav.hjelpemidler.delbestilling.common.Status
import no.nav.hjelpemidler.delbestilling.testdata.DEFAULT_ENHET
import no.nav.hjelpemidler.delbestilling.testdata.FNR_BESTILLER
import no.nav.hjelpemidler.delbestilling.testdata.delLinje
import no.nav.hjelpemidler.delbestilling.testdata.delbestillerRolle
import no.nav.hjelpemidler.delbestilling.testdata.delbestilling
import no.nav.hjelpemidler.delbestilling.testdata.delbestillingRequest
import no.nav.hjelpemidler.delbestilling.testdata.innsending
import java.time.LocalDateTime

// TODO: Kan vi skrive om dette slik at det oppretter delbestillingen på den vanlige måten (via delbestillingservice)
// Bedre å benytte den ekte koden i tester. Kan kanskje bruke java.time.Clock for å opprette delbestillinger i fortid.
suspend fun TestContext.gittDelbestilling(
    delbestilling: Delbestilling = delbestilling(),
    dagerSidenOpprettelse: Long? = null,
    lagerEnhet: Lager = DEFAULT_ENHET,
    status: Status = Status.INNSENDT,
) {
    transaction(returnGeneratedKeys = true) {
        val saksnummer = delbestillingRepository.lagreDelbestilling(
            delbestilling = delbestilling,
            innsending = innsending(lagerEnhet = lagerEnhet),
        )

        if (status != Status.INNSENDT) {
            val sak = checkNotNull(delbestillingRepository.hentDelbestilling(saksnummer))
            delbestillingRepository.oppdaterDelbestillingSak(sak.copy(status = status))
        }

        if (dagerSidenOpprettelse != null) {
            val opprettet = LocalDateTime.now().minusDays(dagerSidenOpprettelse)
            delbestillingRepository.tx.update(
                sql = """
            UPDATE delbestilling
            SET opprettet = :opprettet
            WHERE saksnummer = :saksnummer
        """.trimIndent(),
                queryParameters = mapOf(
                    "opprettet" to opprettet,
                    "saksnummer" to saksnummer,
                )
            )
        }
    }
}

const val TOKEN_BESTILLER = "token-bestiller"

suspend fun TestContext.opprettDelbestilling(
    request: DelbestillingRequest = delbestillingRequest(),
    fnrBestiller: String = FNR_BESTILLER,
    rolle: Delbestiller = delbestillerRolle(),
    token: String = TOKEN_BESTILLER,
): DelbestillingResultat {
    return delbestillingService.opprettDelbestilling(request, fnrBestiller, rolle, token)
        .also { flushOutbox() }
}

suspend fun TestContext.opprettDelbestillingMedDel(
    hmsnr: Hmsnr,
    antall: Int = 2,
): DelbestillingResultat {
    return opprettDelbestilling(
        request = delbestillingRequest(
            deler = listOf(
                delLinje(
                    hmsnr = hmsnr,
                    antall = antall
                )
            )
        )
    )
}

suspend fun TestContext.opprettDelbestillingMedDeler(
    vararg hmsnrs: Hmsnr,
): DelbestillingResultat {
    return opprettDelbestilling(
        request = delbestillingRequest(
            deler = hmsnrs.map { hmsnr -> delLinje(hmsnr = hmsnr) }
        )
    )
}