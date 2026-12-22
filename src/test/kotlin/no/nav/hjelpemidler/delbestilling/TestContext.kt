package no.nav.hjelpemidler.delbestilling

import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import no.nav.hjelpemidler.delbestilling.delbestilling.Batterikurskontroll
import no.nav.hjelpemidler.delbestilling.delbestilling.DelbestillingRegler
import no.nav.hjelpemidler.delbestilling.delbestilling.DelbestillingService
import no.nav.hjelpemidler.delbestilling.delbestilling.DelbestillingTilgang
import no.nav.hjelpemidler.delbestilling.delbestilling.FinnBestilteDeler
import no.nav.hjelpemidler.delbestilling.delbestilling.anmodning.AnmodningService
import no.nav.hjelpemidler.delbestilling.rapportering.klargjorte.KlargjorteDelbestillingerService
import no.nav.hjelpemidler.delbestilling.fakes.ElectorFake
import no.nav.hjelpemidler.delbestilling.fakes.GodkjenningskursClientFake
import no.nav.hjelpemidler.delbestilling.fakes.GraphClientFake
import no.nav.hjelpemidler.delbestilling.fakes.GrunndataClientFake
import no.nav.hjelpemidler.delbestilling.fakes.LocalHostFake
import no.nav.hjelpemidler.delbestilling.fakes.NorgClientFake
import no.nav.hjelpemidler.delbestilling.fakes.OebsApiProxyFake
import no.nav.hjelpemidler.delbestilling.fakes.OppslagClientFake
import no.nav.hjelpemidler.delbestilling.fakes.PdlClientFake
import no.nav.hjelpemidler.delbestilling.fakes.KafkaFake
import no.nav.hjelpemidler.delbestilling.infrastructure.email.Email
import no.nav.hjelpemidler.delbestilling.infrastructure.epostoutbox.EpostOutboxDispatcher
import no.nav.hjelpemidler.delbestilling.infrastructure.outbox.OutboxDispatcher
import no.nav.hjelpemidler.delbestilling.infrastructure.geografi.Geografioppslag
import no.nav.hjelpemidler.delbestilling.infrastructure.grunndata.Grunndata
import no.nav.hjelpemidler.delbestilling.infrastructure.leaderElection.ErLeder
import no.nav.hjelpemidler.delbestilling.infrastructure.metrics.Metrics
import no.nav.hjelpemidler.delbestilling.infrastructure.norg.Norg
import no.nav.hjelpemidler.delbestilling.infrastructure.oebs.FinnLagerenhet
import no.nav.hjelpemidler.delbestilling.infrastructure.oebs.Oebs
import no.nav.hjelpemidler.delbestilling.infrastructure.pdl.Pdl
import no.nav.hjelpemidler.delbestilling.infrastructure.persistence.transaction.Transaction
import no.nav.hjelpemidler.delbestilling.infrastructure.persistence.transaction.TransactionScopeFactory
import no.nav.hjelpemidler.delbestilling.infrastructure.slack.Slack
import no.nav.hjelpemidler.delbestilling.oppslag.BerikMedDagerSidenForrigeBatteribestilling
import no.nav.hjelpemidler.delbestilling.oppslag.BerikMedLagerstatus
import no.nav.hjelpemidler.delbestilling.oppslag.FinnDelerTilHjelpemiddel
import no.nav.hjelpemidler.delbestilling.oppslag.FinnDel
import no.nav.hjelpemidler.delbestilling.oppslag.FinnHjelpemiddel
import no.nav.hjelpemidler.delbestilling.oppslag.OppslagService
import no.nav.hjelpemidler.delbestilling.oppslag.PiloterService
import no.nav.hjelpemidler.delbestilling.ordrestatus.DelbestillingStatusService
import no.nav.hjelpemidler.delbestilling.rapportering.JobbScheduler
import no.nav.hjelpemidler.delbestilling.rapportering.AggregertAnmodningsRapport
import no.nav.hjelpemidler.delbestilling.rapportering.Rapportering
import no.nav.hjelpemidler.delbestilling.testdata.FakeOebsLager
import no.nav.hjelpemidler.delbestilling.testdata.MutableClock
import no.nav.hjelpemidler.delbestilling.testdata.TestDatabase
import java.util.concurrent.ScheduledExecutorService


class TestContext {
    val clock = MutableClock()

    // Mocks
    val metrics = mockk<Metrics>(relaxed = true)
    val slack = mockk<Slack>(relaxed = true)
    val scheduler = mockk<ScheduledExecutorService>()

    // Database
    val transaction by lazy {
        Transaction(TestDatabase.cleanAndMigratedDataSource(), TransactionScopeFactory(clock))
    }

    // Email
    val emailClient = GraphClientFake()
    val email = Email(emailClient)

    // Leader election
    val elector = ElectorFake()
    val localHost = LocalHostFake()
    val erLeder = ErLeder(elector, localHost)

    // Geografi
    val oppslagClient = OppslagClientFake()
    val geografioppslag = Geografioppslag(oppslagClient)

    // Grunndata
    val grunndataClient = GrunndataClientFake()
    val grunndata = Grunndata(grunndataClient)
    val godkjenningskursClient = GodkjenningskursClientFake()

    // Norg
    val norgClient = NorgClientFake()
    val norg = Norg(norgClient)

    // OeBS
    val oebslager = FakeOebsLager()
    val oebsApiProxy = OebsApiProxyFake(oebslager)
    val finnLagerenhet = FinnLagerenhet(norg, slack)
    val oebs = Oebs(oebsApiProxy, finnLagerenhet)

    // Kafka
    val kafka = KafkaFake()
    val outboxDispatcher by lazy { OutboxDispatcher(transaction, kafka, slack, clock) }
    val epostOutboxDispatcher by lazy { EpostOutboxDispatcher(transaction, email, slack) }

    // PDL
    val pdlClient = PdlClientFake()
    val pdl = Pdl(pdlClient)
    private val delbestillingTilgang = DelbestillingTilgang(pdl, oebs, DelbestillingRegler.PROD)

    // Oppslag
    val piloterService = PiloterService()
    val finnHjelpemiddel = FinnHjelpemiddel(grunndata, metrics)
    val finnDel = FinnDel(grunndata)
    val finnDelerTilHjelpemiddel = FinnDelerTilHjelpemiddel(grunndata, slack, metrics)
    val berikMedLagerstatus = BerikMedLagerstatus(oebs, metrics)
    val berikMedDagerSidenForrigeBatteribestilling by lazy { BerikMedDagerSidenForrigeBatteribestilling(transaction) }
    val oppslagService by lazy {
        OppslagService(
            delbestillingTilgang,
            oebs,
            piloterService,
            finnHjelpemiddel,
            finnDel,
            finnDelerTilHjelpemiddel,
            berikMedLagerstatus,
            berikMedDagerSidenForrigeBatteribestilling,
        )
    }

    // Delbestilling
    val anmodningService = AnmodningService(transaction, oebs, slack, email, grunndata)
    val klargjorteDelbestillingerService = KlargjorteDelbestillingerService(transaction, email, slack)
    val finnBestilteDeler = FinnBestilteDeler(grunndata, slack)
    val batterikurskontroll = Batterikurskontroll(godkjenningskursClient, clock)
    val delbestillingService =
        DelbestillingService(transaction, pdl, oebs, geografioppslag, metrics, slack, anmodningService, DelbestillingRegler.PROD, delbestillingTilgang, finnBestilteDeler, batterikurskontroll)

    // Status
    val delbestillingStatusService = DelbestillingStatusService(transaction, oebs, metrics, slack)

    // Rapportering
    val jobbScheduler = JobbScheduler(scheduler, erLeder, clock)
    val aggregertAnmodningsRapport = AggregertAnmodningsRapport(transaction, clock, email)
    val rapportering = Rapportering(jobbScheduler, delbestillingService, klargjorteDelbestillingerService, aggregertAnmodningsRapport)
}

fun runWithTestContext(block: suspend TestContext.() -> Unit) {
    runTest {
        with(TestContext()) {
            block()
        }
    }
}