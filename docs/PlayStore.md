# Google Play Console: MyPB per Android

Testi e risposte da inserire in Play Console (lingua predefinita: italiano).
Tenere allineati con l'app (`android/app/src/main/kotlin/it/corradoignoti/mypb/info/`)
e con https://mypb.fizban.net/privacy-android.html (`frontend/privacy-android.html`
nel repo del backend).

## Creazione dell'app

| Campo | Valore |
|---|---|
| Nome app (max 30) | MyPB – Prezzi carburante |
| Lingua predefinita | Italiano – it-IT |
| App o gioco | App |
| Senza costi o a pagamento | Senza costi (definitivo: un'app gratuita non può diventare a pagamento) |
| Package | it.corradoignoti.mypb |
| Prima versione | 1.1 (`versionName`), `versionCode` 1 |

Sulla schermata Home resta `MyPB` (`app_name`).

## Scheda dello Store principale

**Descrizione breve (max 80)**

```
Distributori, prezzi ufficiali del carburante e colonnine di ricarica vicine.
```

**Descrizione completa (max 4000)**

```
MyPB ti aiuta a trovare i distributori di carburante più vicini e a confrontarne i prezzi, usando i dati ufficiali comunicati dagli impianti al Ministero delle Imprese e del Made in Italy (MIMIT).

• Qui attorno: i distributori intorno a te sulla mappa, con il più economico in evidenza e il prezzo accanto a ogni impianto.
• Elenco: gli stessi risultati in ordine di prezzo o alfabetico, con la distanza da dove ti trovi.
• Benzina, gasolio, GPL e metano: scegli il carburante e vedi subito chi costa meno.
• Cerca un indirizzo: guarda i prezzi in un'altra zona, ad esempio prima di partire.
• Filtri: raggio di ricerca, self o servito, ordine crescente o decrescente.
• Scheda impianto: tutti i prezzi, self e servito, con data e ora dell'ultima comunicazione, gestore e indirizzo.
• Andamento prezzi: come sono cambiati i prezzi dell'impianto nell'ultima settimana, mese, anno o in un periodo a scelta, con minimo, massimo e media.
• Elettrico: le colonnine di ricarica vicine, dalla più vicina, con potenza massima e connettori, dai dati della Piattaforma Unica Nazionale (PUN) del GSE.
• Portami qui: apri le indicazioni nella tua app di navigazione preferita.

Niente account, niente pubblicità, niente tracciamento. La posizione serve solo a cercare i distributori vicini e non viene salvata in alcun database.

Mappe © OpenStreetMap, servite da OpenFreeMap. Ricerca degli indirizzi con Photon di komoot.

I prezzi sono quelli comunicati dai gestori al MIMIT e possono non essere aggiornati in tempo reale: controlla sempre il prezzo esposto alla pompa. Dati colonnine: GSE, Piattaforma Unica Nazionale, CC BY 4.0. MyPB non è affiliata al MIMIT, al GSE né ad alcuna compagnia petrolifera.
```

**Grafica** (generata da `android/scripts/play-graphics.sh` in `docs/play/`)

| Elemento | File |
|---|---|
| Icona dell'app, 512×512 | `docs/play/Icon512.png` (da `docs/AppIcon.svg`) |
| Grafica in primo piano, 1024×500 | `docs/play/FeatureGraphic.png` (da `docs/play/FeatureGraphic.svg`) |
| Screenshot telefono (2–8) | `docs/screenshots/android/phone/*.png`, vedi sotto |

Tablet, Chromebook, Wear OS, TV, Auto: nessuno (app solo telefono; Wear OS in
una versione successiva).

## Impostazioni dello Store

| Campo | Valore |
|---|---|
| Categoria | Mappe e navigazione |
| Tag | Carburante; Navigazione (scegliere i più vicini tra quelli proposti) |
| Email di contatto | obbligatoria e **pubblica**: decidere quale (non scriverla qui) |
| Sito web | https://mypb.fizban.net |
| Telefono | nessuno |

## Contenuti dell'app (Norme relative alle app)

| Dichiarazione | Risposta |
|---|---|
| Norme sulla privacy | https://mypb.fizban.net/privacy-android.html |
| Annunci | No, l'app non contiene annunci |
| Accesso all'app | Tutte le funzionalità sono disponibili senza accesso o restrizioni |
| Classificazione dei contenuti | Questionario IARC, categoria "Tutte le altre app" (non giochi, non social): tutte le risposte "No" (nessuna violenza, contenuti generati dagli utenti, acquisti, condivisione della posizione con altri utenti) → PEGI 3 / Tutti |
| Pubblico di destinazione | 18 anni e oltre (l'app non è pensata per bambini; evita i requisiti del programma Famiglie) |
| App di notizie | No |
| App di tracciamento dei contatti / stato COVID-19 | No |
| Sicurezza dei dati | vedi sotto |
| App governative | No (usa dati pubblici del MIMIT ma non è affiliata) |
| Funzionalità finanziarie | Nessuna |
| Salute | No |
| Autorizzazione di accesso alla posizione in background | Non richiesta: solo posizione in primo piano |

## Sicurezza dei dati (Data safety)

Google considera "raccolto" tutto ciò che lascia il dispositivo; l'eccezione
per l'elaborazione solo in memoria ("ephemeral") non si applica perché i log
tecnici del server conservano le richieste. Scelta del 5 dicembre 2026:
dichiarazione **equilibrata** (sotto). Per questo l'app Android non dice
"Nessun dato raccolto" (la presentazione usa "Niente account né tracciamento").

**Panoramica**

- L'app raccoglie o condivide uno dei tipi di dati utente richiesti? **Sì**
- Tutti i dati raccolti sono criptati in transito? **Sì** (solo HTTPS)
- Gli utenti possono chiedere l'eliminazione dei dati? **No**: nessun account
  né dato associato a una persona; i log tecnici del server scadono da soli.
  (Il badge "eliminazione automatica entro 90 giorni" solo se la rotazione dei
  log del server è davvero ≤ 90 giorni: verificarla prima di spuntarlo.)

**Tipi di dati**

| Tipo | Raccolto | Condiviso | Elaborato temporaneamente | Obbligatorio | Scopo |
|---|---|---|---|---|---|
| Posizione › Posizione precisa | Sì (server MyPB, per calcolare le distanze) | No | No (resta nei log tecnici) | No, facoltativo: si può cercare un indirizzo | Funzionalità dell'app |
| Attività nelle app › Cronologia delle ricerche in-app | Sì (testo digitato nella ricerca indirizzi) | Sì, con komoot (Photon) | Sì per MyPB (non lo riceve); komoot secondo la sua informativa | No, facoltativo | Funzionalità dell'app |

Non dichiarati:

- OpenFreeMap (tile della mappa): riceve solo richieste HTTP con l'IP;
  Google chiede di dichiarare l'IP solo se usato per altro (p. es. ricavarne
  la posizione), e l'app non lo fa.
- La zona arrotondata a ~10 km inviata a Photon per ordinare i risultati:
  compresa nella ricerca condivisa sopra (scelta "equilibrata"; la variante
  prudente l'avrebbe dichiarata come posizione approssimativa condivisa).
- Preferenze e versione della presentazione: restano sul dispositivo
  (`allowBackup="false"`).

Se cambia il trattamento dei dati (nuovi servizi, analytics, log diversi),
aggiornare insieme: questa sezione, `PrivacyScreen` nell'app e
`privacy-android.html` (backend, via PR).

## Note di rilascio (max 500 per lingua)

**1.3 (prima versione Android)**

```
Prima versione per Android: i distributori più vicini e i loro prezzi ufficiali, sulla mappa o in elenco, con il più economico in evidenza, l'andamento dei prezzi nel tempo, ricerca per indirizzo, filtri e «Portami qui». Con «Elettrico» trovi anche le colonnine di ricarica vicine, con potenza e connettori.
```

## Screenshot

Generati con `android/scripts/screenshots.sh` sull'emulatore (posizione
simulata: Roma, vicino a Termini; prezzi reali al momento della cattura).
Il Play Store vuole il lato lungo al massimo doppio del corto, quindi lo script
porta lo schermo a 1080×1920 (9:16) e poi lo ripristina; barra di stato in
modalità demo (9:41).

1. `01-mappa.png`: mappa con prezzi e il più economico
2. `02-selezionato.png`: distributore selezionato, «Dettagli e prezzi» e «Portami qui»
3. `03-elenco.png`: elenco per prezzo
4. `04-dettaglio.png`: scheda impianto
5. `05-andamento.png`: andamento prezzi dell'impianto (ultimo mese)
6. `06-filtri.png`: filtri
7. `07-elettrico.png`: mappa delle colonnine di ricarica, con «Il più vicino»
8. `08-benvenuto.png`: presentazione iniziale

## Firma e caricamento

- **Play App Signing** (predefinito): Google conserva la chiave di firma
  dell'app; noi firmiamo con una *chiave di caricamento* (upload key).
- Creare la upload key una sola volta, **fuori dal repo** (i `.jks` sono già
  in `.gitignore`), e conservarne una copia di sicurezza con le password:

  ```bash
  keytool -genkeypair -v -keystore ~/keys/mypb-upload.jks -alias upload \
    -keyalg RSA -keysize 4096 -validity 10000
  ```

- Aggiungere in `~/.gradle/gradle.properties` (fuori dal repo):

  ```properties
  mypbUploadStoreFile=/Users/<utente>/keys/mypb-upload.jks
  mypbUploadStorePassword=…
  mypbUploadKeyAlias=upload
  mypbUploadKeyPassword=…
  ```

- Build del bundle firmato: `cd android && ./gradlew :app:bundleRelease` →
  `android/app/build/outputs/bundle/release/app-release.aab` (senza quelle
  proprietà il bundle esce non firmato e Play Console lo rifiuta).
- Incrementare `versionCode` in `android/app/build.gradle.kts` a **ogni**
  caricamento (anche nei test); `versionName` segue iOS.

## Test chiuso obbligatorio (account personale)

L'account sviluppatore è personale e recente: prima di poter chiedere
l'accesso alla produzione serve un **test chiuso con almeno 12 tester che
restino iscritti per almeno 14 giorni consecutivi**.

1. Play Console › Test › Test chiuso › crea un canale (es. "Alpha").
2. Aggiungi i tester (lista di email o Google Group) e carica il primo `.aab`.
3. Condividi il link di adesione: ogni tester deve accettare e installare
   l'app dal Play Store (non basta l'APK).
4. Dopo 14 giorni con ≥ 12 tester: Dashboard › "Richiedi l'accesso alla
   produzione" (questionario sul test: come sono stati trovati i tester,
   feedback ricevuto, modifiche fatte).
5. Poi rilascio in produzione (revisione di Google, di solito qualche giorno).
