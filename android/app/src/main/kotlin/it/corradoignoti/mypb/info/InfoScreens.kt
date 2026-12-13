package it.corradoignoti.mypb.info

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import it.corradoignoti.mypb.R
import it.corradoignoti.mypb.settings.LinkItem
import it.corradoignoti.mypb.shared.PriceStatusFooter
import it.corradoignoti.mypb.shared.StatusSource

/** Links shown in the Info screens (the web app's footer and about page). */
private object InfoLinks {
    const val MIMIT_DATASET = "https://www.mimit.gov.it/it/open-data/elenco-dataset/carburanti-prezzi-praticati-e-anagrafica-degli-impianti"
    const val PUN = "https://www.piattaformaunicanazionale.it"
    const val CC_BY_4 = "https://creativecommons.org/licenses/by/4.0/deed.it"
    const val SOURCE_CODE = "https://github.com/corradoignoti/mypb"
    const val ISSUES = "https://github.com/corradoignoti/mypb/issues"
    const val AUTHOR = "https://github.com/corradoignoti"
    const val KOMOOT_PRIVACY = "https://www.komoot.com/privacy"
    const val OPENFREEMAP_PRIVACY = "https://openfreemap.org/privacy/"
    const val GOOGLE_PRIVACY = "https://policies.google.com/privacy"
    const val OSM_COPYRIGHT = "https://www.openstreetmap.org/copyright"
}

private fun Context.openUrl(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (_: ActivityNotFoundException) {
        // no browser
    }
}

/** "1.1 (1)" from the package. */
private fun Context.appVersion(): String {
    val info = packageManager.getPackageInfo(packageName, 0)
    val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    return "${info.versionName} ($code)"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InfoScaffold(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_arrow_back), "Indietro") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).verticalScroll(rememberScrollState())
                .navigationBarsPadding().padding(bottom = 24.dp),
            content = content,
        )
    }
}

@Composable
private fun Header(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun Body(text: String, secondary: Boolean = false) {
    Text(
        text,
        style = if (secondary) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
        color = if (secondary) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

@Composable
private fun ExternalLink(@DrawableRes icon: Int, title: String, url: String) {
    val context = LocalContext.current
    ListItem(
        leadingContent = { Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.primary) },
        modifier = Modifier.clickable { context.openUrl(url) },
    ) { Text(title, color = MaterialTheme.colorScheme.primary) }
}

/** "Informazioni": the web app's about page, plus privacy and version (iOS `InfoView`). */
@Composable
fun InfoScreen(onShowPrivacy: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    InfoScaffold("Informazioni", onBack) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("MyPB", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "Trova i distributori di carburante e le colonnine di ricarica più vicini a te o a un indirizzo, confronta i prezzi dei carburanti e consulta i dettagli di ogni impianto.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Header("Come funziona")
        Body("La ricerca «Qui attorno» mostra gli impianti entro il raggio scelto dalla tua posizione o dall'indirizzo cercato, ordinati dal prezzo più basso per il carburante selezionato oppure in ordine alfabetico. Con «Elettrico» mostra le stazioni di ricarica, dalla più vicina, con la potenza massima e i connettori di ciascuna.")

        Header("Dati")
        Body("Anagrafica degli impianti e prezzi provengono dal dataset pubblico «Carburanti – prezzi praticati e anagrafica degli impianti» del Ministero delle Imprese e del Made in Italy (MIMIT), aggiornato una volta al giorno.")
        ExternalLink(R.drawable.ic_account_balance, "Dataset MIMIT", InfoLinks.MIMIT_DATASET)
        Body("Le stazioni di ricarica provengono dalla Piattaforma Unica Nazionale (PUN) del GSE, aggiornata una volta al giorno. Dati colonnine: GSE, Piattaforma Unica Nazionale, CC BY 4.0.")
        ExternalLink(R.drawable.ic_ev_station, "Piattaforma Unica Nazionale", InfoLinks.PUN)
        ExternalLink(R.drawable.ic_info, "Licenza CC BY 4.0", InfoLinks.CC_BY_4)
        Body(
            "I loghi delle compagnie (Eni, IP, Q8, Esso, Tamoil, Lukoil e Repsol) provengono da Wikimedia Commons e sono usati senza modifiche. Sono marchi dei rispettivi proprietari, mostrati solo per identificare la bandiera di ogni impianto; MyPB non è affiliata a nessuna di esse. Per le altre bandiere viene mostrata l'iniziale del marchio.",
            secondary = true,
        )
        Body(
            "Mappe: OpenFreeMap, dati © OpenStreetMap e OpenMapTiles. Ricerca degli indirizzi: Photon di komoot, dati © OpenStreetMap.",
            secondary = true,
        )
        TextButton(onClick = { context.openUrl(InfoLinks.OSM_COPYRIGHT) }, modifier = Modifier.padding(horizontal = 4.dp)) {
            Text("© OpenStreetMap contributors")
        }
        PriceStatusFooter(Modifier.padding(16.dp), source = StatusSource.ALL)
        Body(
            "I prezzi sono quelli comunicati dai gestori al Ministero e possono differire da quelli esposti alla pompa.",
            secondary = true,
        )

        HorizontalDivider(Modifier.padding(top = 16.dp))
        LinkItem(R.drawable.ic_front_hand, "Informativa sulla privacy", onShowPrivacy)
        HorizontalDivider()

        Header("Progetto")
        ExternalLink(R.drawable.ic_code, "Codice sorgente su GitHub", InfoLinks.SOURCE_CODE)
        ExternalLink(R.drawable.ic_feedback, "Segnala un problema", InfoLinks.ISSUES)
        ExternalLink(R.drawable.ic_person, "Corrado Ignoti", InfoLinks.AUTHOR)
        Body("MyPB ${context.appVersion()} · Gratuita, senza pubblicità e senza tracciamento.", secondary = true)
    }
}

/**
 * Privacy policy of the Android app, adapted from the iOS one to what this
 * app does: Photon for address search, OpenFreeMap for map tiles,
 * preferences on the device. Keep it in sync with the Play Data safety
 * answers ("no data collected") and with the public copy for the Play
 * Store listing (frontend/privacy-android.html in the backend repo).
 */
@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    InfoScaffold("Privacy", onBack) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Text(
                "Ultimo aggiornamento: 13 dicembre 2026",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text("MyPB aiuta a trovare i distributori di carburante e le colonnine di ricarica più vicini e a confrontare i prezzi dei carburanti. Questa pagina spiega quali dati vengono trattati durante l'uso dell'app e con chi vengono condivisi.")

            PolicySection("Nessuna registrazione, nessun tracciamento") {
                Text("MyPB non richiede account e non raccoglie nomi, email o password. Non contiene pubblicità, strumenti di analisi o di tracciamento e non condivide dati con terze parti a fini pubblicitari.")
            }
            PolicySection("Posizione") {
                Text("Se lo consenti, l'app usa la posizione del dispositivo, solo mentre è in uso, per cercare i distributori vicini; puoi concedere anche solo la posizione approssimativa. Le coordinate vengono inviate al server MyPB solo per calcolare le distanze della ricerca richiesta e non vengono salvate in alcun database (vedi «Conservazione dei dati»). Puoi revocare il permesso in qualsiasi momento dalle impostazioni di Android (App › MyPB › Autorizzazioni) e cercare invece un indirizzo.")
            }
            PolicySection("Ricerca per indirizzo") {
                Text("Il testo che digiti nella ricerca degli indirizzi viene inviato a Photon, il servizio di ricerca di komoot basato su OpenStreetMap, insieme alla zona dell'ultima ricerca arrotondata a circa 10 km, per mostrare prima i risultati vicini. komoot tratta questi dati secondo la propria informativa.")
                PolicyLink("Informativa privacy di komoot", InfoLinks.KOMOOT_PRIVACY)
            }
            PolicySection("Mappe") {
                Text("Le mappe sono fornite da OpenFreeMap, con dati di OpenStreetMap. Per mostrarle, l'app scarica dai server di OpenFreeMap le porzioni della zona visualizzata, che li ricevono insieme all'indirizzo IP del dispositivo, come per ogni sito web.")
                PolicyLink("Informativa privacy di OpenFreeMap", InfoLinks.OPENFREEMAP_PRIVACY)
            }
            PolicySection("Portami qui") {
                Text("«Portami qui» apre la destinazione nell'app di mappe o di navigazione che scegli sul telefono (per esempio Google Maps), che la tratta secondo la propria informativa.")
                PolicyLink("Informativa privacy di Google", InfoLinks.GOOGLE_PRIVACY)
            }
            PolicySection("Dati salvati sul dispositivo") {
                Text("L'app ricorda sul dispositivo solo la ricerca predefinita scelta nelle Impostazioni (carburante e raggio) e se hai già visto la presentazione iniziale. Questi dati non vengono mai inviati al server né inclusi nei backup.")
            }
            PolicySection("Dati sui distributori e sui prezzi") {
                Text("I dati su impianti e prezzi provengono dal dataset pubblico del Ministero delle Imprese e del Made in Italy (MIMIT), quelli sulle colonnine di ricarica dalla Piattaforma Unica Nazionale (PUN) del GSE; nessuno dei due contiene dati personali.")
            }
            PolicySection("Conservazione dei dati") {
                Text("Il server MyPB elabora i parametri di ricerca (coordinate, raggio, filtri) solo per rispondere alla richiesta in corso: non li salva in un database né li condivide con terze parti. Come per ogni servizio web, le richieste (compresi l'indirizzo IP e i parametri di ricerca) possono comparire nei log tecnici del server, conservati per un periodo limitato e usati solo per diagnosticare malfunzionamenti.")
            }
            PolicySection("Contatti") {
                Text("Per domande su questa informativa puoi contattare l'autore tramite GitHub.")
                PolicyLink("Apri una segnalazione su GitHub", InfoLinks.ISSUES)
            }
        }
    }
}

@Composable
private fun PolicySection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

@Composable
private fun PolicyLink(title: String, url: String) {
    val context = LocalContext.current
    Text(
        title,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.clickable { context.openUrl(url) }.padding(vertical = 4.dp),
    )
}
