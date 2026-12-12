import SwiftUI

/// Links shown in the Info screens (the web app's footer and about page).
enum InfoLinks {
    static let mimitDataset = URL(string: "https://www.mimit.gov.it/it/open-data/elenco-dataset/carburanti-prezzi-praticati-e-anagrafica-degli-impianti")!
    static let pun = URL(string: "https://www.piattaformaunicanazionale.it")!
    static let ccBy4 = URL(string: "https://creativecommons.org/licenses/by/4.0/deed.it")!
    static let sourceCode = URL(string: "https://github.com/corradoignoti/mypb")!
    static let issues = URL(string: "https://github.com/corradoignoti/mypb/issues")!
    static let author = URL(string: "https://github.com/corradoignoti")!
    static let applePrivacy = URL(string: "https://www.apple.com/it/legal/privacy/")!
    static let googlePrivacy = URL(string: "https://policies.google.com/privacy")!
}

/// "Informazioni": the web app's about page, plus privacy and version.
/// Pushed from Impostazioni.
struct InfoView: View {
    var body: some View {
        List {
            Section {
                VStack(alignment: .leading, spacing: 6) {
                    Text("MyPB")
                        .font(.title2.bold())
                    Text("Trova i distributori di carburante e le colonnine di ricarica più vicini a te o a un indirizzo, confronta i prezzi dei carburanti e consulta i dettagli di ogni impianto.")
                        .foregroundStyle(.secondary)
                }
                .padding(.vertical, 4)
            }

            Section {
                Text("La ricerca «Qui attorno» mostra gli impianti entro il raggio scelto dalla tua posizione o dall'indirizzo cercato, ordinati dal prezzo più basso per il carburante selezionato oppure in ordine alfabetico. Con «Elettrico» mostra le stazioni di ricarica, dalla più vicina, con la potenza massima e i connettori di ciascuna.")
            } header: {
                Text("Come funziona")
            }

            Section {
                Text("Anagrafica degli impianti e prezzi provengono dal dataset pubblico «Carburanti – prezzi praticati e anagrafica degli impianti» del Ministero delle Imprese e del Made in Italy (MIMIT), aggiornato una volta al giorno.")
                Link(destination: InfoLinks.mimitDataset) {
                    Label("Dataset MIMIT", systemImage: "building.columns")
                }
                Text("I loghi delle compagnie (Eni, IP, Q8, Esso, Tamoil, Lukoil e Repsol) provengono da Wikimedia Commons e sono usati senza modifiche. Sono marchi dei rispettivi proprietari, mostrati solo per identificare la bandiera di ogni impianto; MyPB non è affiliata a nessuna di esse. Per le altre bandiere viene mostrata l'iniziale del marchio.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                Text("Le stazioni di ricarica provengono dalla Piattaforma Unica Nazionale (PUN) del GSE, aggiornata una volta al giorno. Dati colonnine: GSE, Piattaforma Unica Nazionale, CC BY 4.0.")
                Link(destination: InfoLinks.pun) {
                    Label("Piattaforma Unica Nazionale", systemImage: "ev.charger")
                }
                Link(destination: InfoLinks.ccBy4) {
                    Label("Licenza CC BY 4.0", systemImage: "doc.text")
                }
                PriceStatusFooter(source: .all)
            } header: {
                Text("Dati")
            } footer: {
                Text("I prezzi sono quelli comunicati dai gestori al Ministero e possono differire da quelli esposti alla pompa.")
            }

            Section {
                NavigationLink {
                    PrivacyView()
                } label: {
                    Label("Informativa sulla privacy", systemImage: "hand.raised")
                }
            }

            Section {
                Link(destination: InfoLinks.sourceCode) {
                    Label("Codice sorgente su GitHub", systemImage: "chevron.left.forwardslash.chevron.right")
                }
                Link(destination: InfoLinks.issues) {
                    Label("Segnala un problema", systemImage: "exclamationmark.bubble")
                }
                Link(destination: InfoLinks.author) {
                    Label("Corrado Ignoti", systemImage: "person")
                }
            } header: {
                Text("Progetto")
            } footer: {
                Text("MyPB \(Self.version) · Gratuita, senza pubblicità e senza tracciamento.")
            }
        }
        .navigationTitle("Informazioni")
        .navigationBarTitleDisplayMode(.inline)
    }

    /// "1.0 (3)" from the bundle.
    static var version: String {
        let info = Bundle.main.infoDictionary
        let marketing = info?["CFBundleShortVersionString"] as? String ?? "?"
        let build = info?["CFBundleVersion"] as? String ?? "?"
        return "\(marketing) (\(build))"
    }
}

#Preview {
    NavigationStack { InfoView() }
}
