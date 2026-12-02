/*
 * Sak 9618 ble lagret, men fikk aldri oebs_ordrenummer, og outbox-raden er slettet. Publiserer den på nytt.
 * INSERT ... SELECT slik at migreringen er en no-op i miljøer der saken ikke finnes.
 */
INSERT INTO republiser_delbestilling (saksnummer)
SELECT saksnummer
FROM delbestilling
WHERE saksnummer = 9618
  AND saksbehandlingstype = 'AUTOMATISK'
  AND oebs_ordrenummer IS NULL;
