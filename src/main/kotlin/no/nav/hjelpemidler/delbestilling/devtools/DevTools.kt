package no.nav.hjelpemidler.delbestilling.devtools

import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.hjelpemidler.delbestilling.common.Hmsnr
import no.nav.hjelpemidler.delbestilling.common.Lagerstatus
import no.nav.hjelpemidler.delbestilling.config.isDev
import no.nav.hjelpemidler.delbestilling.delbestilling.anmodning.DelUtenDekningDao
import no.nav.hjelpemidler.delbestilling.infrastructure.email.ContentType
import no.nav.hjelpemidler.delbestilling.infrastructure.email.Email
import no.nav.hjelpemidler.delbestilling.infrastructure.persistence.transaction.Transactional
import no.nav.hjelpemidler.delbestilling.oppslag.DelOppslagRequest
import no.nav.hjelpemidler.delbestilling.oppslag.FinnDelResultat
import no.nav.hjelpemidler.delbestilling.oppslag.FinnDelerResultat
import no.nav.hjelpemidler.delbestilling.oppslag.FinnDelerTilHjelpemiddel
import no.nav.hjelpemidler.delbestilling.oppslag.Hjelpemiddel
import no.nav.hjelpemidler.delbestilling.oppslag.OppslagResultUtenDeler
import no.nav.hjelpemidler.delbestilling.oppslag.OppslagResultat
import no.nav.hjelpemidler.delbestilling.oppslag.OppslagService


private val log = KotlinLogging.logger { }

class DevTools(
    private val transaction: Transactional,
    private val finnDelerTilHjelpemiddel: FinnDelerTilHjelpemiddel,
    private val email: Email,
    private val oppslagService: OppslagService,
) {

    init {
        check(isDev()) { "DevTools skal kun brukes i dev-miljøet" }
    }

    suspend fun slåOppHjelpemiddel(hmsnr: Hmsnr): OppslagResultUtenDeler {
        log.info { "Slår opp hmsnr=$hmsnr for dev.ekstern" }

        return oppslagService.slåOppHjelpemiddel(hmsnr)
    }

    suspend fun slåOppDel(request: DelOppslagRequest): FinnDelResultat {
        log.info { "Slår opp del $request for dev.ekstern" }
        return oppslagService.slåOppDel(request)
    }

    suspend fun slåOppHjelpemiddelMedFakeLagerstatus(hmsnr: String, serienr: String?, brukernr: String?): OppslagResultat {
        log.info { "Slår opp hmsnr=$hmsnr for dev.ekstern, og beriker med fake lagerstatus" }
        val finnDelerResultat = finnDelerTilHjelpemiddel(hmsnr)
        var hjelpemiddel: Hjelpemiddel = when (finnDelerResultat) {
            is FinnDelerResultat.Funnet -> finnDelerResultat.hjelpemiddel.sorterDeler()
            is FinnDelerResultat.IkkeFunnet -> throw IllegalArgumentException("Hjelpemiddel $hmsnr ikke funnet: ${finnDelerResultat.feil}")
        }

        // legg på pseudo-random lagerstatus
        val delerMedLagerstatus = hjelpemiddel.deler.map { del ->
            val erMinmax = del.hmsnr.toInt() % 3 != 0                // Gjør ca 66% tilgjengelig
            val antallPåLager = del.hmsnr.takeLast(1).toInt()    // Antall tilgjengelig = siste siffer i hmsnr
            del.copy(
                lagerstatus = Lagerstatus(
                    organisasjons_id = 292,
                    organisasjons_navn = "*19 Troms",
                    artikkelnummer = del.hmsnr,
                    minmax = erMinmax,
                    tilgjengelig = antallPåLager,
                    antallDelerPåLager = antallPåLager
                )
            )
        }

        if (hjelpemiddel.harBatteri()) {
            hjelpemiddel = hjelpemiddel.copy(antallDagerSidenSistBatteribestilling = (serienr ?: brukernr ?: "000000").take(3).toInt())
        }

        hjelpemiddel = hjelpemiddel.copy(
            deler = delerMedLagerstatus,
            erInnenforGaranti = when (hjelpemiddel.hmsnr) {
                "238378" -> true // For testing: Comet Alpine Plus
                else -> false
            },
        )

        return OppslagResultat(hjelpemiddel)
    }

    suspend fun markerDelerSomIkkeBehandlet() = transaction {
        delUtenDekningDao.markerDelerSomIkkeBehandlet()
    }

    private fun DelUtenDekningDao.markerDelerSomIkkeBehandlet() {
        tx.update(
            sql = """
                UPDATE deler_uten_dekning
                SET behandlet_tidspunkt = NULL, 
                    status='AVVENTER'
            """.trimIndent()
        )
    }

    suspend fun sendTestMail() = email.sendTestMail()

    private suspend fun Email.sendTestMail(
        recipentEmail: String = "digitalisering.av.hjelpemidler.og.tilrettelegging@nav.no",
        subject: String = "[TEST] hm-delbestilling-api",
        bodyText: String = "Dette er bare en test av epostutsending fra hm-delbestilling-api. Vennligst ignorer meg.",
    ) {
        client.sendEmail(
            recipentEmail = recipentEmail,
            subject = subject,
            bodyText = bodyText,
            contentType = ContentType.TEXT
        )
        log.info { "post til $recipentEmail sendt." }
    }


}
