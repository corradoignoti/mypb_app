import SwiftUI

/// Privacy policy of the iOS app. Adapted from the web app's privacy.html
/// to what the app actually does: Apple services for maps and address
/// search, preferences in UserDefaults. Keep it in sync with the App Store
/// privacy labels ("Data Not Collected") and with the public copy at
/// https://mypb.fizban.net/privacy-ios.html (frontend/privacy-ios.html in
/// the backend repo), which is the App Store privacy policy URL.
struct PrivacyView: View {
    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                Text("Ultimo aggiornamento: 13 dicembre 2026")
                    .font(.footnote)
                    .foregroundStyle(.secondary)

                Text("MyPB aiuta a trovare i distributori di carburante e le colonnine di ricarica più vicini e a confrontare i prezzi dei carburanti. Questa pagina spiega quali dati vengono trattati durante l'uso dell'app e con chi vengono condivisi.")

                section("Nessuna registrazione, nessun tracciamento") {
                    Text("MyPB non richiede account e non raccoglie nomi, email o password. Non contiene pubblicità, strumenti di analisi o di tracciamento e non condivide dati con terze parti a fini pubblicitari.")
                }

                section("Posizione") {
                    Text("Se lo consenti, l'app usa la posizione del dispositivo, solo mentre è in uso, per cercare i distributori vicini. Le coordinate vengono inviate al server MyPB solo per calcolare le distanze della ricerca richiesta e non vengono salvate in alcun database (vedi «Conservazione dei dati»). Puoi revocare il permesso in qualsiasi momento da Impostazioni › MyPB › Posizione, e cercare invece un indirizzo.")
                }

                section("Ricerca per indirizzo e mappe") {
                    Text("Il testo che digiti nella ricerca degli indirizzi e le mappe sono gestiti dai servizi di Apple (MapKit), secondo l'informativa privacy di Apple. Con «Portami qui» la destinazione viene aperta in Apple Maps o Google Maps, a tua scelta, che la trattano secondo le rispettive informative.")
                    Link("Informativa privacy di Apple", destination: InfoLinks.applePrivacy)
                    Link("Informativa privacy di Google", destination: InfoLinks.googlePrivacy)
                }

                section("Dati salvati sul dispositivo") {
                    Text("L'app ricorda sul dispositivo solo la ricerca predefinita scelta nelle Impostazioni (carburante e raggio) e se hai già visto la presentazione iniziale. Questi dati non vengono mai inviati al server.")
                }

                section("Apple Watch") {
                    Text("L'app per Apple Watch funziona allo stesso modo: se lo consenti, usa la posizione dell'orologio, solo mentre è in uso, e la invia al server MyPB solo per la ricerca richiesta. Sull'orologio ricorda solo il carburante e il raggio di ricerca, che si scambia con l'iPhone abbinato tramite il collegamento diretto tra i due dispositivi, senza passare dal server MyPB. «Portami qui» apre la destinazione in Mappe di Apple. Puoi revocare il permesso dalle impostazioni di localizzazione dell'orologio.")
                }

                section("Dati sui distributori e sui prezzi") {
                    Text("I dati su impianti e prezzi provengono dal dataset pubblico del Ministero delle Imprese e del Made in Italy (MIMIT), quelli sulle colonnine di ricarica dalla Piattaforma Unica Nazionale (PUN) del GSE; nessuno dei due contiene dati personali.")
                }

                section("Conservazione dei dati") {
                    Text("Il server MyPB elabora i parametri di ricerca (coordinate, raggio, filtri) solo per rispondere alla richiesta in corso: non li salva in un database né li condivide con terze parti. Come per ogni servizio web, le richieste (compresi l'indirizzo IP e i parametri di ricerca) possono comparire nei log tecnici del server, conservati per un periodo limitato e usati solo per diagnosticare malfunzionamenti.")
                }

                section("Contatti") {
                    Text("Per domande su questa informativa puoi contattare l'autore tramite GitHub.")
                    Link("Apri una segnalazione su GitHub", destination: InfoLinks.issues)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding()
        }
        .navigationTitle("Privacy")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func section(_ title: String, @ViewBuilder content: () -> some View) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(title)
                .font(.headline)
            content()
        }
    }
}

#Preview {
    NavigationStack { PrivacyView() }
}
