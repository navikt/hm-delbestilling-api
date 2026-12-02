package no.nav.hjelpemidler.delbestilling.infrastructure.oebs

import tools.jackson.databind.node.ObjectNode
import no.nav.hjelpemidler.delbestilling.infrastructure.jsonMapper
import no.nav.hjelpemidler.delbestilling.infrastructure.kafka.SOKNADSBEHANDLING_TOPIC
import no.nav.hjelpemidler.delbestilling.infrastructure.outbox.OutboxDao
import java.util.UUID

const val OPPRETT_DELBESTILLING_EVENT_NAME = "hm-OpprettDelbestilling"

fun byggOebsKafkaPayload(eventId: UUID, ordre: Ordre): String {
    val event = jsonMapper.valueToTree<ObjectNode>(ordre as Any)
        .put("eventName", OPPRETT_DELBESTILLING_EVENT_NAME)
        .put("eventId", eventId.toString())
    return jsonMapper.writeValueAsString(event)
}

fun OutboxDao.leggTilOpprettDelbestilling(ordre: Ordre) {
    val eventId = UUID.randomUUID()
    leggTil(
        topic = SOKNADSBEHANDLING_TOPIC,
        key = ordre.saksnummer,
        eventName = OPPRETT_DELBESTILLING_EVENT_NAME,
        eventId = eventId,
        payload = byggOebsKafkaPayload(eventId, ordre),
    )
}
