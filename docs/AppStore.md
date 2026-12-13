# App Store Connect: MyPB per iPhone

Testi e risposte da inserire in App Store Connect (lingua principale: italiano).
Tenere allineati con l'app (`ios/MyPB/Info/`) e con
https://mypb.fizban.net/privacy-ios.html.

## Informazioni sull'app

| Campo | Valore |
|---|---|
| Nome (max 30) | MyPB – Prezzi carburante |
| Sottotitolo (max 30) | Distributori e prezzi vicini |
| Bundle ID | it.corradoignoti.mypb |
| SKU | mypb-ios |
| Lingua principale | Italiano |
| Categoria principale | Navigazione |
| Categoria secondaria | Utility |
| Copyright | 2026 Corrado Ignoti |
| Prezzo | Gratis, tutti i paesi (o solo Italia: i dati coprono solo l'Italia) |

Se "MyPB" risultasse già preso come nome, il nome sopra lo evita comunque;
sulla schermata Home resta `MyPB` (`CFBundleDisplayName`).

## Testo promozionale (max 170, modificabile senza nuova versione)

Trova il distributore più conveniente vicino a te, anche da Apple Watch: prezzi
ufficiali aggiornati ogni giorno, mappa e indicazioni. Niente pubblicità.

## Descrizione

MyPB ti aiuta a trovare i distributori di carburante più vicini e a confrontarne
i prezzi, usando i dati ufficiali comunicati dagli impianti al Ministero delle
Imprese e del Made in Italy (MIMIT).

• Qui attorno: i distributori intorno a te, ordinati per prezzo o in ordine
alfabetico, con la distanza da dove ti trovi.
• Benzina, gasolio, GPL e metano: scegli il carburante e vedi subito chi costa
meno.
• Mappa: tutti i risultati sulla mappa, con il prezzo accanto a ogni impianto.
• Cerca un indirizzo: guarda i prezzi in un'altra zona, ad esempio prima di
partire.
• Filtri: raggio di ricerca, self o servito, ordine crescente o decrescente.
• Scheda impianto: tutti i prezzi, self e servito, con data e ora dell'ultima
comunicazione, gestore e indirizzo.
• Andamento prezzi: come sono cambiati i prezzi dell'impianto nell'ultima
settimana, mese, anno o in un periodo a scelta, con minimo, massimo e media.
• Elettrico: le colonnine di ricarica vicine, dalla più vicina, con potenza
massima e connettori, dai dati della Piattaforma Unica Nazionale (PUN) del GSE.
• Portami qui: apri le indicazioni in Apple Maps o Google Maps.

Su Apple Watch: i distributori più economici intorno a te direttamente al polso,
con tutti i prezzi dell'impianto e «Portami qui» in Mappe. Carburante e raggio
dell'orologio si scelgono anche dalle Impostazioni dell'iPhone. Funziona anche
senza iPhone vicino.

Privacy prima di tutto: niente account, niente pubblicità, niente tracciamento.
La posizione serve solo a cercare i distributori vicini e non viene salvata.

I prezzi sono quelli comunicati dai gestori al MIMIT e possono non essere
aggiornati in tempo reale: controlla sempre il prezzo esposto alla pompa.
Dati colonnine: GSE, Piattaforma Unica Nazionale, CC BY 4.0.
MyPB non è affiliata al MIMIT, al GSE né ad alcuna compagnia petrolifera.

## Novità di questa versione (max 4000)

Da compilare a ogni nuova versione; la 1.0 non lo richiede.

**1.3**

Nuovo: le colonnine di ricarica. Scegli «Elettrico» per vedere le stazioni di
ricarica intorno a te, dalla più vicina, con la potenza massima e i connettori di
ciascuna; puoi filtrarle per potenza (AC, DC, HPC). Dati della Piattaforma Unica
Nazionale (PUN) del GSE, aggiornati ogni giorno.

Apple Watch: in Impostazioni › Apple Watch scegli carburante e raggio di ricerca
per l'orologio, indipendenti da quelli dell'iPhone.

**1.2**

Nuovo: l'andamento dei prezzi. Nel dettaglio di ogni distributore puoi vedere
come sono cambiati i prezzi nell'ultima settimana, nell'ultimo mese, nell'ultimo
anno o in un periodo a tua scelta, con il minimo, il massimo e la media. I giorni
senza una nuova comunicazione riportano l'ultimo prezzo noto, tratteggiato.

**1.1**

Una nuova presentazione al primo avvio spiega cosa fa MyPB e come usarla:
prezzi ufficiali, il distributore più economico in zona, ricerca per indirizzo
e «Portami qui». Puoi rivederla in qualsiasi momento da Impostazioni › Come si
usa MyPB.

## Parole chiave (max 100, separate da virgola, senza spazi)

```
benzina,gasolio,diesel,gpl,metano,carburante,distributori,prezzi,self,elettrico,colonnine,ricarica
```

(Le parole già nel nome e nel sottotitolo non servono qui.)

## URL

| Campo | Valore |
|---|---|
| URL di supporto | https://github.com/corradoignoti/mypb/issues |
| URL marketing (facoltativo) | https://mypb.fizban.net |
| URL informativa privacy | https://mypb.fizban.net/privacy-ios.html |

## Privacy dell'app (etichette)

- "Raccogli dati da questa app?" → **No, non raccogliamo dati da questa app**
  → risultato: *Dati non raccolti*.
  Motivo: la posizione viene inviata al server solo per rispondere alla
  richiesta in corso e non viene conservata né collegata all'utente; i log
  tecnici temporanei per diagnostica rientrano nella raccolta "occasionale"
  esclusa dalla definizione di Apple. Nessun SDK di terze parti.
- Tracciamento: no (anche in `PrivacyInfo.xcprivacy`).

## Classificazione per età

Rispondere "No/Nessuno" a tutte le domande (nessun contenuto generato dagli
utenti, nessun browser web aperto, nessun acquisto) → **4+**.

## Conformità esportazione

`ITSAppUsesNonExemptEncryption = NO` è già nell'Info.plist: solo HTTPS di
sistema, nessuna domanda al caricamento della build.

## Informazioni per la revisione

- Accesso: non serve un account.
- Note per il revisore (in inglese):

  > MyPB shows nearby Italian fuel stations and their official prices (open data
  > from the Italian Ministry MIMIT). On first launch a welcome screen explains
  > the app; tap "Continua" to start. Results are limited to Italy. Location is
  > optional: if you deny it or test from outside Italy, use the search field
  > "Cerca un indirizzo" and type an Italian address, e.g. "Piazza Venezia, Roma".
  > New in 1.3: choose the fuel "Elettrico" for EV charging stations (nearest
  > first, power filter); Settings › Apple Watch sets the watch's search, shown
  > only when the watch app is installed.
  > No account, no in-app purchases, no ads, no tracking.

- Contatto: nome, telefono ed email del referente (compilati in App Store
  Connect, non qui).

## Screenshot

Generati con `ios/scripts/screenshots.sh [6.3|6.9]` (posizione simulata: Roma,
Piazza Venezia; prezzi reali al momento della cattura).

- **Obbligatori**: "iPhone with Dynamic Island (medium display)", 6,1"/6,3",
  1206×2622 → `docs/screenshots/6.3/` (iPhone 17). App Store Connect non accetta
  qui i 6,9".
- Facoltativi: 6,9" (1320×2868) → `docs/screenshots/6.9/` (iPhone 17 Pro Max).
- **Apple Watch** (obbligatori, l'app Watch è inclusa): `scripts/screenshots.sh watch`
  → `docs/screenshots/watch/` (Series 12 46mm, 416×496). L'ora non si può
  fissare sul simulatore Watch.
- iPad: non servono (app solo iPhone).

iPhone:

1. `01-elenco.png`: elenco per prezzo, con «Il più economico in zona»
2. `02-mappa.png`: mappa con prezzi e il più economico
3. `03-dettaglio.png`: scheda impianto
4. `04-andamento.png`: andamento prezzi dell'impianto (ultimo mese)
5. `05-filtri.png`: filtri
6. `06-elettrico.png`: mappa delle colonnine di ricarica, con «Il più vicino»

Apple Watch:

1. `01-economico.png`: il più economico in zona (prima schermata)
2. `02-elenco.png`: elenco per prezzo (con la Digital Crown)
3. `03-dettaglio.png`: prezzi dell'impianto
4. `04-mappa.png`: mappa e «Portami qui»

## Primo caricamento (TestFlight)

```bash
cd ios && xcodegen
xcodebuild -scheme MyPB -destination 'generic/platform=iOS' -configuration Release \
  -archivePath build/MyPB.xcarchive archive -allowProvisioningUpdates
```

Poi Xcode › Window › Organizer › MyPB › *Distribute App* › *App Store Connect*.
Prima di ogni nuova build incrementare `CURRENT_PROJECT_VERSION` in
`ios/project.yml` (e `MARKETING_VERSION` per una nuova versione).
