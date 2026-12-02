package no.nav.hjelpemidler.delbestilling.delbestilling.republisering

import no.nav.hjelpemidler.database.JdbcOperations

data class Republisering(
    val id: Long,
    val saksnummer: Long,
    val brukersFnr: String,
    val bestillerFnr: String,
)

class RepubliseringDao(private val tx: JdbcOperations) {

    fun hentIkkeRepubliserte(): List<Republisering> = tx.list(
        sql = """
            SELECT r.id, r.saksnummer, d.fnr_bruker, d.fnr_bestiller
            FROM republiser_delbestilling r
            JOIN delbestilling d ON d.saksnummer = r.saksnummer
            WHERE r.republisert IS NULL
            ORDER BY r.id
        """.trimIndent(),
    ) { row ->
        Republisering(
            id = row.long("id"),
            saksnummer = row.long("saksnummer"),
            brukersFnr = row.string("fnr_bruker"),
            bestillerFnr = row.string("fnr_bestiller"),
        )
    }

    fun markerRepublisert(id: Long) = tx.update(
        sql = """
            UPDATE republiser_delbestilling
            SET republisert = CURRENT_TIMESTAMP
            WHERE id = :id
        """.trimIndent(),
        queryParameters = mapOf("id" to id),
    )
}
