# Alimentazione "Elettrico" (colonnine di ricarica)

Stato (12/12/2026): **backend in produzione** (PR #20 su `corradoignoti/mypb`);
**app implementate** su iPhone, Watch e Android nel branch `feat/elettrico`, non ancora
in `main`. Esce con la versione **1.3**. Cosa manca per il rilascio: vedi in fondo.

Obiettivo: scegliendo "Elettrico" l'app mostra le stazioni di ricarica nel raggio
impostato, ordinate per distanza, su iPhone, Watch e Android.

## Decisioni (11/12/2026)

- Fonte: la PUN, importata ogni giorno dal backend. Le app non la chiamano mai.
- **Niente prezzi per ora.** Le tariffe PUN sono rare e incomplete (vedi lo spike).
- Il riquadro "Il più economico in zona" diventa **"Il più vicino"**; le altre stazioni
  seguono in ordine di distanza. Vale anche per la prima pagina del Watch.
- Niente stato in tempo reale (libero/occupato): con un import giornaliero sarebbe vecchio.
- Contratto API (approvato l'11/12/2026): https://claude.ai/artifact/B5vwxZkoux1gijQMWFg7Ge
- Versione: 1.3 (12/12/2026).
- Onboarding (12/12/2026): `Onboarding.version` resta 1. L'onboarding ha una riga
  "Colonnine di ricarica" per le nuove installazioni; chi aggiorna e ha già visto
  l'onboarding riceve una volta sola il box "Novità: colonnine di ricarica" con il solo
  pulsante "Ho capito" (`WhatsNew.version` 1, chiave `whatsNewSeenVersion`, su iOS e Android).

## Fonte dati: PUN (Piattaforma Unica Nazionale, GSE/MASE)

- **Accesso.** GSE ha disattivato a giugno 2026 il bottone "Esporta dati" e l'endpoint S3.
  I dati si ottengono solo dalla REST API del portale,
  `https://api.pun.piattaformaunicanazionale.it`. Le richieste vanno firmate SigV4
  (servizio `execute-api`) con credenziali AWS Cognito di tipo guest: l'IdentityPoolId è
  pubblicato in `https://www.piattaformaunicanazionale.it/config.json` (regione `eu-south-1`).
  - `POST v1/chargepoints/public/map/search` con `{"page", "size"}`: lista paginata
    degli EVSE (`evse_id`, coordinate, stato), fino a 1000 per pagina.
  - `POST v1/chargepoints/group` con un array di `evse_id` (al massimo 100): dettagli completi.
  - Riferimento: l'ETL di AgID per Cruscotto Italia, che usa questo flusso ogni giorno
    (https://github.com/AgID/cruscotto-italia, `etl/sources/pun.py`).
- **Licenza.** CC BY 4.0, in base all'art. 52 c.2 del CAD (open data by default),
  con attribuzione a GSE. Nelle app serve un credito in `InfoView` / `InfoScreens`.
  Non ho trovato termini d'uso espliciti del portale per l'accesso via API.
- Il layer ArcGIS pubblico `PdR_latest_new_public` risponde 403 (limitato al referer del portale).
- L'alternativa Open Charge Map è stata scartata: prezzi in testo libero, limiti
  all'uso commerciale vaghi.

### Esito dello spike (11/12/2026)

Una chiamata `map/search` (20 EVSE) e una `group` (5 EVSE), con uno script in Python
che usa solo la libreria standard (SigV4 scritto a mano):

- Le credenziali guest funzionano. `totalElements`: **83.155 EVSE**.
- Ogni record di `group` è **un EVSE**, non una stazione: la stazione è la `location`
  (`locationId`), che raggruppa più EVSE.
- **Non c'è il nome della stazione.** Ci sono l'operatore (`businessName`, es.
  "A2A E.MOBILITY S.R.L."), `location.address`, `city`, `state` (provincia per esteso,
  es. "Milano"), `postal_code`, `region`, `party_id`, `opening_times`, `parking_type`.
- Connettori: `standard` (OCPI, es. `IEC_62196_T3A`), `format`, `power_type`
  (`AC_1_PHASE` / `AC_3_PHASE` / `DC`), `max_voltage`, `max_amperage`,
  `max_electric_power` in W.
- Altri campi: `status` (`AVAILABLE`, `CHARGING`…, in tempo reale), `capabilities`,
  `publicationStatus` (`PUBLISHED`, oppure `WAITING_VALIDATION_DATA` per circa un terzo
  degli EVSE in un campione di 50), `realTime`.
- **Tariffe.** `punTariffsDetails` (`acTariff` / `dcTariff` / `hpcTariff`, ciascuna con
  `energy`, `time`, `parking`, `activation`) è presente in 1 record su 5, e lì c'è solo
  `parking: 0.08`, con `energy: null`. Copertura su un campione più grande non misurata:
  servirà quando si vorranno esporre i prezzi.

## Piano

### Backend (repo `mypb`, PR separata)

Dettagli nel contratto. In breve:

- `jobs.import_pun`, eseguito ogni giorno da `aggiorna-dati.sh` come passo non bloccante.
  Tabelle PostgreSQL nuove (migration 003): stazioni (`location`) e connettori.
  Si tengono anche gli EVSE in attesa di validazione GSE (`WAITING_VALIDATION_DATA`,
  circa un terzo: sono sulla mappa pubblica); si scartano solo quelli fuori dall'Italia.
- `/v1/aroundme?fuel=Elettrico&sort=distance`: stessa forma della risposta, id `ev-<locationId>`,
  `nomeImpianto` / `gestore` / `bandiera` = operatore, `bandieraLogo` null, niente `prezzo`.
  Nuovo valore `sort=distance`, l'unico ammesso con Elettrico. Filtro opzionale
  `potenza=ac|dc|hpc`; `potenzaMaxKw` in ogni risultato.
- `/v1/gestore/ev-…`: stessa forma, `prezzi: []`, nuovo campo `connettori`
  (presa, AC/DC, kW, quanti).
- `/v1/status`: campo opzionale `ricaricaAggiornataAl`.
- Il frontend web (`frontend/app.js`) va aggiornato per la parità, in una PR a parte.
- Le modifiche sono tutte retrocompatibili: le app pubblicate non mandano mai `fuel=Elettrico`.
  Il backend va in produzione prima delle app nuove.

### Client (iOS + Android): implementato il 12/12/2026

- MyPBKit / `core`: `Fuel.elettrico` / `Fuel.ELETTRICO` (i picker lo mostrano da soli),
  `SortMode.distance`, `ChargingPower` (`ac` / `dc` / `hpc`) in `SearchFilters.power`.
  Il cambio di alimentazione passa da `select(fuel:)` (iOS) / `withFuel()` (Android), che
  azzera Self/Servito e Potenza quando si passa tra carburanti ed Elettrico.
- Con Elettrico la ricerca manda sempre `fuel=Elettrico&sort=distance` (`effectiveSort`),
  più `potenza` se scelta, mai `self`. Per i carburanti la query non cambia (`fuel` solo
  con `sort=price`, come il sito web).
- Modelli: `potenzaMaxKw` (`maxPowerKw`), `connettori` (`Connector`, con `plugName`
  "Type 2", "CCS2"… e `powerClass`), `ricaricaAggiornataAl` (`chargingUpdatedAt`),
  `Station.isChargingStation` (id `ev-…`), `NearbySearchResult.nearest` / `highlighted`.
  Il nome dell'operatore resta com'è (niente conversione delle maiuscole) e il comune
  non ripete la provincia quando coincide ("Milano", non "Milano (Milano)").
- Riquadro "Il più vicino" al posto di "Il più economico in zona" (iPhone, Watch, Android),
  stesso colore verde.
- Niente prezzi in lista, pin, callout e Watch: al loro posto "fino a N kW".
- Filtri: con Elettrico niente "Ordina per", e Self/Servito diventa Potenza
  (Tutte / AC / DC / HPC; il Watch non ha filtri). Il selettore del carburante resta
  visibile con Elettrico anche se l'ordinamento salvato è alfabetico.
- Dettaglio: sezioni "Connettori" e "Stazione di ricarica"; niente prezzi né
  "Andamento prezzi" (lo storico di un id `ev-` risponde 404).
- Piè di pagina "Colonnine aggiornate al …" con la fonte; in Info entrambe le date.
- Credito "Dati colonnine: GSE, Piattaforma Unica Nazionale, CC BY 4.0" in `InfoView` /
  `InfoScreens`, con i link alla PUN e alla licenza.
- Icone: SF Symbol `ev.charger.fill` (`ios/Common/StationSymbols.swift`, condiviso con il
  Watch); su Android `ic_ev_station` (Material Symbols Rounded "ev_station", piena).
- Fixture reali di produzione: `aroundme_elettrico.json`, `gestore_elettrico.json`,
  `status_ricarica.json` (12/12/2026).
- Privacy: nessun cambiamento, perché è il backend a scaricare dalla PUN.

### Decisioni prese sul contratto (11/12/2026)

1. `potenzaMaxKw` in `/aroundme`, per mostrare "fino a 150 kW" nelle righe.
2. Filtro `potenza=ac|dc|hpc` al posto di Self/Servito (`ac` = corrente alternata,
   `dc` = continua sotto i 150 kW, `hpc` = continua da 150 kW). Nelle app sostituisce
   il filtro Self/Servito con Elettrico; va azzerato quando si cambia alimentazione.

## Da fare per il rilascio 1.3

1. ~~Merge di `feat/elettrico` in `main`.~~ Fatto il 13/12/2026, insieme alle impostazioni
   dell'Apple Watch (release candidate `1.3.0rc` provata su iOS).
2. ~~Versioni: `MARKETING_VERSION` 1.3 in `ios/project.yml` e `versionName` 1.3 su Android,
   con nuovo build number / `versionCode`.~~ Fatto: iOS 1.3 (6), Android 1.3 (versionCode 1).
3. Testi degli store (`docs/AppStore.md`, `docs/PlayStore.md`): descrizione, novità della
   versione, parole chiave che citino le colonnine di ricarica.
4. Screenshot nuovi con Elettrico (iPhone, Watch, Android).
5. Privacy: nessuna risposta cambia; da ricontrollare solo che i testi pubblici
   (`privacy-ios.html`, `privacy-android.html`) non dicano che l'app tratta solo carburanti.
6. Frontend web: Elettrico per la parità, in una PR a parte nel repo del backend.
