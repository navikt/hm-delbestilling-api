package no.nav.hjelpemidler.delbestilling

import io.ktor.client.engine.cio.CIO
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import no.nav.hjelpemidler.delbestilling.config.AppConfig
import no.nav.hjelpemidler.delbestilling.config.DatabaseConfig
import no.nav.hjelpemidler.delbestilling.delbestilling.Batterikurskontroll
import no.nav.hjelpemidler.delbestilling.delbestilling.DelbestillingRegler
import no.nav.hjelpemidler.delbestilling.delbestilling.DelbestillingService
import no.nav.hjelpemidler.delbestilling.delbestilling.DelbestillingTilgang
import no.nav.hjelpemidler.delbestilling.delbestilling.EngangsjobbService
import no.nav.hjelpemidler.delbestilling.delbestilling.FinnBestilteDeler
import no.nav.hjelpemidler.delbestilling.delbestilling.republisering.RepubliseringService
import no.nav.hjelpemidler.delbestilling.rapportering.klargjorte.KlargjorteDelbestillingerService
import no.nav.hjelpemidler.delbestilling.delbestilling.anmodning.AnmodningService
import no.nav.hjelpemidler.delbestilling.devtools.DevTools
import no.nav.hjelpemidler.delbestilling.infrastructure.defaultHttpClient
import no.nav.hjelpemidler.delbestilling.infrastructure.email.Email
import no.nav.hjelpemidler.delbestilling.infrastructure.email.GraphClient
import no.nav.hjelpemidler.delbestilling.infrastructure.epostoutbox.EpostOutboxDispatcher
import no.nav.hjelpemidler.delbestilling.infrastructure.geografi.Geografioppslag
import no.nav.hjelpemidler.delbestilling.infrastructure.geografi.OppslagClient
import no.nav.hjelpemidler.delbestilling.infrastructure.godkjenningskurs.GodkjenningskursClient
import no.nav.hjelpemidler.delbestilling.infrastructure.grunndata.Grunndata
import no.nav.hjelpemidler.delbestilling.infrastructure.grunndata.GrunndataClient
import no.nav.hjelpemidler.delbestilling.infrastructure.kafka.Kafka
import no.nav.hjelpemidler.delbestilling.infrastructure.leaderElection.ElectorClient
import no.nav.hjelpemidler.delbestilling.infrastructure.leaderElection.ErLeder
import no.nav.hjelpemidler.delbestilling.infrastructure.leaderElection.LocalHost
import no.nav.hjelpemidler.delbestilling.infrastructure.metrics.Metrics
import no.nav.hjelpemidler.delbestilling.infrastructure.norg.Norg
import no.nav.hjelpemidler.delbestilling.infrastructure.norg.NorgClient
import no.nav.hjelpemidler.delbestilling.infrastructure.oebs.FinnLagerenhet
import no.nav.hjelpemidler.delbestilling.infrastructure.oebs.Oebs
import no.nav.hjelpemidler.delbestilling.infrastructure.oebs.OebsApiProxyClient
import no.nav.hjelpemidler.delbestilling.infrastructure.outbox.OutboxDispatcher
import no.nav.hjelpemidler.delbestilling.infrastructure.pdl.Pdl
import no.nav.hjelpemidler.delbestilling.infrastructure.pdl.PdlClient
import no.nav.hjelpemidler.delbestilling.infrastructure.persistence.transaction.Transaction
import no.nav.hjelpemidler.delbestilling.infrastructure.persistence.transaction.TransactionScopeFactory
import no.nav.hjelpemidler.delbestilling.infrastructure.roller.Roller
import no.nav.hjelpemidler.delbestilling.infrastructure.roller.RollerClient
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
import no.nav.hjelpemidler.http.openid.IdentityProvider
import no.nav.hjelpemidler.http.openid.TexasClient
import no.nav.hjelpemidler.http.openid.TokenSetProvider
import no.nav.tms.token.support.tokendings.exchange.TokendingsServiceBuilder
import java.time.Clock
import java.time.LocalDateTime
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit


class AppContext {


    // Coroutine og scheduling
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scheduler = Executors.newSingleThreadScheduledExecutor()
    private val erLeder = ErLeder(ElectorClient(defaultHttpClient()), LocalHost())
    private val clock = Clock.systemDefaultZone()
    private val jobbScheduler = JobbScheduler(scheduler, erLeder, clock)

    // Database
    private val ds = DatabaseConfig.migratedDataSource
    private val transactionScopeFactory = TransactionScopeFactory(clock)
    private val transactional = Transaction(ds, transactionScopeFactory)

    // Infrastructure
    private val texasClient = TexasClient(CIO.create())
    private fun entraIdAppToken(scope: String): TokenSetProvider = { texasClient.token(IdentityProvider.ENTRA_ID, scope) }
    val email = Email(GraphClient(defaultHttpClient(tokenSetProvider = entraIdAppToken("https://graph.microsoft.com/.default"))))
    val slack = Slack(transactional, backgroundScope)
    private val grunndata = Grunndata(GrunndataClient(defaultHttpClient()))
    private val kafka = Kafka()
    private val geografioppslag = Geografioppslag(OppslagClient(defaultHttpClient()))
    private val metrics = Metrics(kafka)
    private val norg = Norg(NorgClient(defaultHttpClient()))
    private val finnLagerenhet = FinnLagerenhet(norg, slack)
    private val oebs = Oebs(OebsApiProxyClient(defaultHttpClient(tokenSetProvider = entraIdAppToken(AppConfig.OEBS_API_SCOPE))), finnLagerenhet)
    private val outboxDispatcher = OutboxDispatcher(transactional, kafka, slack, clock)
    private val epostOutboxDispatcher = EpostOutboxDispatcher(transactional, email, slack)
    private val pdl = Pdl(PdlClient(defaultHttpClient(tokenSetProvider = entraIdAppToken(AppConfig.PDL_API_SCOPE))))
    private val rollerClient = RollerClient(TokendingsServiceBuilder.buildTokendingsService(), defaultHttpClient())
    private val godkjenningskursClient = GodkjenningskursClient(defaultHttpClient(tokenSetProvider = texasClient.tokenX(AppConfig.GODKJENNINGSKURS_API_SCOPE)))


    // Eksponert for custom plugin
    val roller = Roller(rollerClient)

    // Services
    private val piloterService = PiloterService()
    private val finnHjelpemiddel = FinnHjelpemiddel(grunndata, metrics)
    private val finnDel = FinnDel(grunndata)
    private val finnBestilteDeler = FinnBestilteDeler(grunndata, slack)
    private val batterikurskontroll = Batterikurskontroll(godkjenningskursClient, clock)
    private val finnDelerTilHjelpemiddel = FinnDelerTilHjelpemiddel(grunndata, slack, metrics)
    private val berikMedLagerstatus = BerikMedLagerstatus(oebs, metrics)
    private val berikMedDagerSidenForrigeBatteribestilling =
        BerikMedDagerSidenForrigeBatteribestilling(transactional)

    val anmodningService = AnmodningService(transactional, oebs, slack, email, grunndata)
    val klargjorteDelbestillingerService = KlargjorteDelbestillingerService(transactional, email, slack)
    private val delbestillingRegler = DelbestillingRegler.forMiljø()
    private val delbestillingTilgang = DelbestillingTilgang(pdl, oebs, delbestillingRegler)
    val delbestillingService =
        DelbestillingService(transactional, pdl, oebs, geografioppslag, metrics, slack, anmodningService, delbestillingRegler, delbestillingTilgang, finnBestilteDeler, batterikurskontroll)
    val oppslagService = OppslagService(
        delbestillingTilgang,
        oebs,
        piloterService,
        finnHjelpemiddel,
        finnDel,
        finnDelerTilHjelpemiddel,
        berikMedLagerstatus,
        berikMedDagerSidenForrigeBatteribestilling,
    )
    val delbestillingStatusService = DelbestillingStatusService(transactional, oebs, metrics, slack)
    val engangsjobbService = EngangsjobbService(transactional, oebs)
    private val republiseringService = RepubliseringService(transactional, pdl, oebs)

    // Rapportering
    val aggregertAnmodningsRapport = AggregertAnmodningsRapport(transactional, clock, email)
    val rapportering = Rapportering(jobbScheduler, delbestillingService, klargjorteDelbestillingerService, aggregertAnmodningsRapport)

    fun applicationStarted() {
        rapportering.schedulerRapporteringsjobber()
        jobbScheduler.schedulerGjentagendeJobb(
            navn = "outbox-dispatch",
            jobb = { outboxDispatcher.dispatchPending() },
            beregnNesteKjøring = { clock -> LocalDateTime.now(clock).plusSeconds(30) },
        )
        jobbScheduler.schedulerGjentagendeJobb(
            navn = "epost-outbox-dispatch",
            jobb = { epostOutboxDispatcher.dispatchPending() },
            beregnNesteKjøring = { clock -> LocalDateTime.now(clock).plusSeconds(30) },
        )
        jobbScheduler.schedulerGjentagendeJobb(
            navn = "outbox-retention",
            jobb = { outboxDispatcher.slettGamlePubliserte() },
            beregnNesteKjøring = { clock -> LocalDateTime.now(clock).plusDays(1) },
        )
        jobbScheduler.schedulerGjentagendeJobb(
            navn = "epost-outbox-retention",
            jobb = { epostOutboxDispatcher.slettGamleSendteEposter() },
            beregnNesteKjøring = { clock -> LocalDateTime.now(clock).plusDays(1) },
        )
        jobbScheduler.schedulerGjentagendeJobb(
            navn = "republiser-delbestillinger",
            jobb = { republiseringService.republiser() },
            beregnNesteKjøring = { clock -> LocalDateTime.now(clock).plusMinutes(5) },
        )
    }

    fun shutdown() {
        backgroundScope.cancel("Shutting down application")
        scheduler.awaitTermination(10, TimeUnit.SECONDS)
    }

    fun devtools() = DevTools(transactional, oebs, pdl, finnDelerTilHjelpemiddel, email, oppslagService)

}
