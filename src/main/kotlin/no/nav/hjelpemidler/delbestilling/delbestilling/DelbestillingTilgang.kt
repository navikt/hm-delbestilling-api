package no.nav.hjelpemidler.delbestilling.delbestilling

import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.hjelpemidler.delbestilling.infrastructure.oebs.Oebs
import no.nav.hjelpemidler.delbestilling.infrastructure.pdl.Pdl
import no.nav.hjelpemidler.delbestilling.infrastructure.pdl.PdlResponseMissingData
import no.nav.hjelpemidler.delbestilling.infrastructure.pdl.PersonNotAccessibleInPdl
import no.nav.hjelpemidler.delbestilling.infrastructure.pdl.PersonNotFoundInPdl
import no.nav.hjelpemidler.delbestilling.infrastructure.roller.Delbestiller
import no.nav.hjelpemidler.delbestilling.infrastructure.roller.Organisasjon

private val log = KotlinLogging.logger {}

class DelbestillingTilgang(
    private val pdl: Pdl,
    private val oebs: Oebs,
    private val regler: DelbestillingRegler,
) {
    internal suspend fun finnRepresentasjon(
        bestillerFnr: String,
        rolle: Delbestiller,
        innbyggersFnr: String,
        kommunenummer: String,
    ): Utfall<Organisasjon> {
        if (regler.sjekkBestillingTilSegSelv && bestillerFnr == innbyggersFnr) {
            return Utfall.Feil(DelbestillingFeil.BESTILLE_TIL_SEG_SELV)
        }

        val representasjon = rolle.representasjoner.find { it.kommunenummer == kommunenummer }
            ?: return Utfall.Feil(DelbestillingFeil.ULIK_GEOGRAFISK_TILKNYTNING)

        if (regler.sjekkKommunenrPdlOebs && oebs.hentPersoninfo(innbyggersFnr).none { it.leveringKommune == kommunenummer }) {
            return Utfall.Feil(DelbestillingFeil.ULIK_ADRESSE_PDL_OEBS)
        }

        return Utfall.Ok(representasjon)
    }

    suspend fun hentKommunenummerHvisTilgang(bestillerFnr: String, rolle: Delbestiller, innbyggersFnr: String): String? {
        val kommunenummer = try {
            pdl.hentKommunenummer(innbyggersFnr)
        } catch (_: PersonNotAccessibleInPdl) {
            log.info { "Utlån funnet i OeBS, men personen er ikke tilgjengelig i PDL" }
            return null
        } catch (_: PersonNotFoundInPdl) {
            log.info { "Utlån funnet i OeBS, men personen ble ikke funnet i PDL" }
            return null
        } catch (_: PdlResponseMissingData) {
            log.info { "Utlån funnet i OeBS, men kommunenummer mangler i PDL" }
            return null
        }

        return when (val utfall = finnRepresentasjon(bestillerFnr, rolle, innbyggersFnr, kommunenummer)) {
            is Utfall.Ok -> {
                log.info { "Utlån funnet i OeBS og bestillerens tilgang bekreftet" }
                kommunenummer
            }
            is Utfall.Feil -> {
                log.info { "Utlån funnet i OeBS, men tilgangen ble avvist: ${utfall.feil}" }
                null
            }
        }
    }
}
