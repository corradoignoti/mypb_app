# Alimentazione "Elettrico" (colonnine di ricarica): piano e spike

Stato: **in esplorazione** (spike sulla fonte dati, dicembre 2026). Nessun codice scritto.

Obiettivo: scegliendo "Elettrico" l'app mostra le colonnine di ricarica nel raggio
impostato, con lo stesso comportamento degli altri carburanti, compresa la
selezione della stazione più economica.

## Fonte dati: PUN (Piattaforma Unica Nazionale, GSE/MASE)

Esito dello spike dell'11/12/2026:

- **Accesso.** GSE ha disattivato a giugno 2026 il bottone "Esporta dati" e l'endpoint S3.
  I dati si ottengono solo dalla REST API del portale,
  `https://api.pun.piattaformaunicanazionale.it`. Le richieste vanno firmate SigV4
  con credenziali AWS Cognito di tipo guest: l'IdentityPoolId è pubblicato in
  `https://www.piattaformaunicanazionale.it/config.json` (regione `eu-south-1`).
  - `POST v1/chargepoints/public/map/search`: lista paginata degli `evse_id`
    (circa 70.000, 1000 per pagina).
  - `POST v1/chargepoints/group`: dettagli completi a blocchi di 100 (operatore/CPO,
    indirizzo, coordinate, connettori, potenza, capabilities, stato, orari).
  - Riferimento: l'ETL di AgID per Cruscotto Italia, che usa questo flusso ogni giorno
    (https://github.com/AgID/cruscotto-italia, `etl/sources/pun.py`).
- **Licenza.** CC BY 4.0, in base all'art. 52 c.2 del CAD (open data by default),
  con attribuzione a GSE. Nelle app serve un credito in `InfoView` / `InfoScreens`.
  Non ho trovato termini d'uso espliciti del portale per l'accesso via API.
- **Prezzi: è il rischio principale.** Il frontend PUN sa mostrare le tariffe
  (`punTariffsDetails`: `acTariff` / `dcTariff` / `hpcTariff`, ciascuna con
  energia €/kWh, tempo €/min e attivazione €), ma in produzione ha
  `SHOW_TARIFFS = false` e lo schema di AgID non contiene prezzi. Probabilmente
  le API pubbliche non restituiscono tariffe.
- Il layer ArcGIS pubblico `PdR_latest_new_public` risponde 403 (limitato al referer del portale).
- L'alternativa Open Charge Map non va bene per l'ordinamento: i prezzi sono
  testo libero e i limiti all'uso commerciale sono vaghi.

### Da verificare prima di scrivere codice

1. Fare una chiamata di prova (credenziali guest, una ricerca su raggio piccolo,
   una sola chiamata `group`) e controllare se la risposta contiene `punTariffsDetails`.
   L'esecuzione richiede l'approvazione del proprietario.
2. In alternativa o in parallelo, chiedere a GSE (supporto PUN) se esiste un
   accesso open data con le tariffe.
3. Se le tariffe non sono disponibili, decidere se rilasciare Elettrico come sola
   anagrafica (senza "più economico") oppure rimandare.

## Piano (se la fonte regge)

### Backend (repo `mypb`, PR separata)

- Un nuovo script di download/import della PUN (eseguito ogni giorno) e due nuove tabelle:
  le stazioni e i prezzi per tipo (AC/DC/HPC, kW, €/kWh, data).
  Una riga dedicata in `import_info`.
- `/v1/aroundme?fuel=Elettrico`: stesso endpoint e stessa forma della risposta.
  `prezzo` è il €/kWh minimo; restano invariati raggio, ordinamento prezzo+distanza,
  stazioni senza prezzo in fondo e `limit`/`total`. Gli `idImpianto` hanno un
  prefisso (per esempio `ev-…`) per non collidere con gli id MIMIT.
- Un nuovo parametro `power=ac|dc|hpc`, l'equivalente di `self` per l'elettrico.
- `/v1/gestore/ev-…`: stessa forma; in `prezzi[]`, `carburante` vale per esempio
  "Ricarica DC 150 kW". Così la schermata di dettaglio si riusa.
- `/v1/status`: campi opzionali per le date dei dati di ricarica.
- `bandieraLogo` vale `null` per gli operatori EV (iniziale colorata); i loghi si possono aggiungere dopo.
- Il frontend web (`frontend/app.js`) va aggiornato per la parità.
- Le modifiche sono tutte retrocompatibili: le app pubblicate non mandano mai `fuel=Elettrico`.

### Client (iOS + Android)

- **Bug latente:** `NearbySearch.queryItems` (e l'equivalente Android) manda `fuel`
  solo con `sort=price`. Con ordinamento alfabetico ed Elettrico l'app riceverebbe
  i distributori di carburante. Va mandato sempre: il backend attuale lo ignora con `sort=alpha`.
- `Fuel.elettrico` / `Fuel.ELETTRICO`. I picker lo mostrano da soli (`CaseIterable` / `entries`).
- Prezzo con unità: "0,69 €/kWh" con 2 decimali, in lista, pin, callout, Watch e dettaglio.
- Il filtro Self/Servito va nascosto con l'elettrico oppure sostituito da "Potenza".
  `service` va azzerato quando si passa all'elettrico.
- Righe del dettaglio ("DC 150 kW · comunicato il …") e `PriceStatusFooter` con le date dei dati di ricarica.
- Nuove fixture `aroundme`/`gestore` per l'elettrico, prese dal live dopo il deploy.
- Privacy: nessun cambiamento se è il backend a scaricare dalla PUN. Servono solo
  il credito alla fonte, i testi degli store e gli screenshot.

### Decisioni aperte

1. La fonte: la PUN, se le tariffe ci sono.
2. Filtro potenza AC/DC/HPC oppure nessun filtro.
3. Cosa fare se i prezzi sono rari o assenti.
4. Mostrare l'unità ("€/l") anche sui carburanti?
