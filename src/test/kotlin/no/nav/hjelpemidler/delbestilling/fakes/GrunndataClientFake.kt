package no.nav.hjelpemidler.delbestilling.fakes

import no.nav.hjelpemidler.delbestilling.common.Hmsnr
import no.nav.hjelpemidler.delbestilling.infrastructure.grunndata.Attributes
import no.nav.hjelpemidler.delbestilling.infrastructure.grunndata.GrunndataClientInterface
import no.nav.hjelpemidler.delbestilling.infrastructure.grunndata.GrunndataProdukt
import no.nav.hjelpemidler.delbestilling.infrastructure.grunndata.Hits
import no.nav.hjelpemidler.delbestilling.infrastructure.grunndata.ProduktResponse
import no.nav.hjelpemidler.delbestilling.infrastructure.grunndata.ProduktSource
import no.nav.hjelpemidler.delbestilling.infrastructure.grunndata.Supplier
import no.nav.hjelpemidler.delbestilling.infrastructure.jsonMapper
import java.util.UUID

object GrunndataTestHmsnr {
    const val KUN_GRUNNDATA_DELER = "167624"
    const val HAR_BATTERI = "023626"

    const val IKKE_I_GRUNNDATA = "097765"
}

class GrunndataClientFake() : GrunndataClientInterface {

    private val ekstraProdukter = mutableListOf<GrunndataProdukt>()
    var nede = false

    fun leggTilDel(hmsnr: Hmsnr, artikkelnavn: String = "Dekk $hmsnr") {
        ekstraProdukter += GrunndataProdukt(
            id = UUID.randomUUID(),
            title = artikkelnavn,
            articleName = artikkelnavn,
            seriesId = UUID.randomUUID(),
            hmsArtNr = hmsnr,
            supplierRef = "lev-$hmsnr",
            attributes = Attributes(),
            isoCategory = "12230301",
            supplier = Supplier("Leverandør", UUID.randomUUID()),
            media = emptyList(),
            accessory = false,
            sparePart = true,
            main = false,
        )
    }

    private fun loadResponse(fileName: String): ProduktResponse {
        val text = this::class.java.classLoader.getResource("testdata/grunndata/$fileName")?.readText()
            ?: return ProduktResponse(hits = Hits(emptyList()))
        return jsonMapper.readValue(text, ProduktResponse::class.java)
    }

    override suspend fun hentProdukt(hmsnr: String): ProduktResponse {
        return loadResponse("produkt_$hmsnr.json")
    }

    override suspend fun hentProdukter(hmsnrs: Set<Hmsnr>): ProduktResponse {
        check(!nede) { "Grunndata er nede" }
        val fraFiler = hmsnrs.flatMap { loadResponse("produkt_$it.json").hits.hits }
        val ekstra = ekstraProdukter.filter { it.hmsArtNr in hmsnrs }.map { ProduktSource(it) }
        return ProduktResponse(Hits(fraFiler + ekstra))
    }

    override suspend fun hentProdukterMedLevArtNr(levArtNr: String, leverandørId: UUID): ProduktResponse {
        val response = loadResponse("levartnr_$levArtNr.json")
        return ProduktResponse(Hits(response.hits.hits.filter { it._source.supplier.id == leverandørId }))
    }

    override suspend fun hentDeler(seriesId: UUID, produktId: UUID): ProduktResponse {
        return loadResponse("deler_${seriesId}_$produktId.json")
    }

    override suspend fun hentAlleDelerSomKanBestilles(): ProduktResponse {
        error("hentAlleDelerSomKanBestilles er ikke implementert i fake")
    }

    override suspend fun hentAlleHjmMedIdEllerSeriesId(seriesIds: Set<UUID>, produktIds: Set<UUID>): ProduktResponse {
        error("hentAlleHjmMedIdEllerSeriesId er ikke implementert i fake")
    }
}

