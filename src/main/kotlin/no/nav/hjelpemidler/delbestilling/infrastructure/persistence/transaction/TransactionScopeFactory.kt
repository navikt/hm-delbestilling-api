package no.nav.hjelpemidler.delbestilling.infrastructure.persistence.transaction

import no.nav.hjelpemidler.database.JdbcOperations
import no.nav.hjelpemidler.delbestilling.delbestilling.BestillerepostDao
import no.nav.hjelpemidler.delbestilling.delbestilling.DelbestillingRepository
import no.nav.hjelpemidler.delbestilling.delbestilling.anmodning.AnmodningDao
import no.nav.hjelpemidler.delbestilling.delbestilling.anmodning.DelUtenDekningDao
import no.nav.hjelpemidler.delbestilling.delbestilling.republisering.RepubliseringDao
import no.nav.hjelpemidler.delbestilling.infrastructure.epostoutbox.EpostOutboxDao
import no.nav.hjelpemidler.delbestilling.infrastructure.outbox.OutboxDao
import java.time.Clock


class TransactionScopeFactory(private val clock: Clock) {
    fun create(tx: JdbcOperations): TransactionScope {
        return TransactionScope(
            anmodningDao = AnmodningDao(tx, clock),
            bestillerepostDao = BestillerepostDao(tx),
            delUtenDekningDao = DelUtenDekningDao(tx),
            delbestillingRepository = DelbestillingRepository(tx),
            epostOutboxDao = EpostOutboxDao(tx),
            outboxDao = OutboxDao(tx),
            republiseringDao = RepubliseringDao(tx),
        )
    }
}