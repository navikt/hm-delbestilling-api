# hm-delbestilling-api

## Validering av delbestillinger

- HMS-nr for delene i bestillingen slås opp i grunndata og den manuelle listen. HMS-nr som er ukjente eller er et hjelpemiddel, avvises med `UGYLDIG_DEL` og varsles på Slack.
- Fra 1. januar 2027 kreves batterikurs (kurs-ID 9 i `hm-godkjenningskurs`) hvis klienten, grunndata eller den manuelle listen sier at en del er et batteri.
- Inneholder bestillingen ukjente deler (oppgitt manuelt med HMS-nr eller lev.art.nr.), går hele bestillingen til manuell saksbehandling. De kjente delene valideres som over, mens de ukjente delene ikke slås opp. Saksbehandler må sjekke om de er batterier og om kurset er registrert.
- Er grunndata eller `hm-godkjenningskurs` nede, feiler innsendingen.

## Testing i dev

### Kalle endepunkt manuelt
F.eks. endepunktene i `DevToolsApi.kt` og `OrdrestatusApi.kt` (simulere statusoppdatering fra OeBS) 
kan være nyttig å kalle manuelt i dev for å teste/verifisere i dev. Her er hvordan man kan koble seg på disse:
- Koble til naisdevice.
- Kjør `nais login` i terminalen.
- Hent token hos [token generator](https://azure-token-generator.intern.dev.nav.no/api/obo?aud=dev-gcp:teamdigihot:hm-delbestilling-api). (Se [Nais-docs](https://docs.nais.io/auth/entra-id/how-to/generate/) for detaljer.)
- Sett opp port-forwarding: `kubectl port-forward deploy/hm-delbestilling-api 8080`
- (Valgfritt) Koble til db dersom du ønsker å sjekke at ting har endret seg: `nais postgres proxy hm-delbestilling-api` ([docs](https://docs.nais.io/operate/cli/reference/postgres/))
- Send request. Eksempel:
```text
curl --request PUT \
  --url http://127.0.0.1:8080/api/delbestilling/status/v2/218 \
  --header 'Authorization: Bearer ey...mQ' \
  --header 'Content-Type: application/json' \
  --data '{
	"status": "ANNULLERT",
	"oebsOrdrenummer": "9707250"
}'
```

### Testverdier for utlån
```
artnr: 250042
serienr: 730303
fnr: 26848497710
```

Dersom verdiene over er utdatert, så kan du:
- port-forward til podden i dev
- gjør GET mot `/api/finnGyldigTestbruker`
- vente et par minutt, så vil du få ut fnr og artnr som kan brukes

## Legge inn nye deler
- Last ned "Deler som skal legges inn"-excelfilen. 
- Legg den i `resources/` med navn "deler.xlsx".
- Kjør `ManglendeProdukt.main()`
- Kopier fra konsoll-output til relevante filer i `hjelpemidler/data/`
- Legg inn manglende verdier på deler (default-/maksantall, kategori, ...)
- Kjør `Datavalidering.main()` for å kontrollere at deler, hjelpemiddel og koblinger som er i bruk også er definert. 