/*
 * Delbestillinger som skal publiseres på nytt til OeBS (via outbox/Kafka).
 * Legg inn en rad med saksnummer via en ny migrering, så plukker jobben "republiser-delbestillinger" den opp.
 */
CREATE TABLE republiser_delbestilling
(
    id          BIGSERIAL PRIMARY KEY,
    saksnummer  BIGINT    NOT NULL REFERENCES delbestilling (saksnummer),
    opprettet   TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    republisert TIMESTAMP
);
