package no.nav.hjelpemidler.delbestilling.delbestilling.republisering

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CancellationException
import no.nav.hjelpemidler.delbestilling.common.Saksbehandlingstype
import no.nav.hjelpemidler.delbestilling.infrastructure.oebs.Oebs
import no.nav.hjelpemidler.delbestilling.infrastructure.oebs.leggTilOpprettDelbestilling
import no.nav.hjelpemidler.delbestilling.infrastructure.pdl.Pdl
import no.nav.hjelpemidler.delbestilling.infrastructure.persistence.transaction.Transactional
import no.nav.hjelpemidler.domain.person.Fødselsnummer

private val log = KotlinLogging.logger {}

/**
 * Publiserer delbestillinger markert i tabellen republiser_delbestilling på nytt til OeBS,
 * ved å legge en ny melding (med ny eventId) i outbox.
 */
class RepubliseringService(
    private val transaction: Transactional,
    private val pdl: Pdl,
    private val oebs: Oebs,
) {
    suspend fun republiser() {
        val republiseringer = transaction { republiseringDao.hentIkkeRepubliserte() }
        if (republiseringer.isEmpty()) return

        log.info { "Fant ${republiseringer.size} delbestilling(er) som skal republiseres" }

        for (republisering in republiseringer) {
            try {
                val bestillersNavn = pdl.hentFornavnOgEtternavnsinitial(republisering.bestillerFnr)
                transaction(returnGeneratedKeys = true) {
                    val sak = checkNotNull(delbestillingRepository.hentDelbestilling(republisering.saksnummer))
                    check(sak.saksbehandlingstype == Saksbehandlingstype.AUTOMATISK) {
                        "Kan ikke republisere sak ${sak.saksnummer} med saksbehandlingstype ${sak.saksbehandlingstype}"
                    }
                    val ordre = oebs.byggOrdre(sak, Fødselsnummer(republisering.brukersFnr), bestillersNavn)
                    outboxDao.leggTilOpprettDelbestilling(ordre)
                    republiseringDao.markerRepublisert(republisering.id)
                }
                log.info { "Delbestilling med saksnummer ${republisering.saksnummer} lagt i outbox for republisering" }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.error(e) { "Republisering av delbestilling med saksnummer ${republisering.saksnummer} feilet" }
            }
        }
    }
}
