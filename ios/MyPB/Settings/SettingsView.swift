import MyPBKit
import SwiftUI

/// "Impostazioni": the saved search defaults, and the way to Informazioni.
struct SettingsView: View {
    @Binding var preferences: SearchPreferences
    @Environment(\.dismiss) private var dismiss
    @State private var showingOnboarding = false

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Picker("Carburante", selection: $preferences.fuel) {
                        ForEach(Fuel.allCases) { Text($0.displayName).tag($0) }
                    }
                    Picker("Raggio", selection: $preferences.radiusKm) {
                        ForEach(SearchFilters.radiusChoices, id: \.self) {
                            Text("\(MyPBFormat.number($0)) km").tag($0)
                        }
                    }
                } header: {
                    Text("Ricerca predefinita")
                } footer: {
                    Text("Ogni ricerca parte da questi valori all'apertura dell'app e quando tocchi «Ripristina predefiniti» nei Filtri. Le modifiche fatte in «Qui attorno» valgono fino alla chiusura dell'app.")
                }

                Section {
                    Button {
                        showingOnboarding = true
                    } label: {
                        Label("Come si usa MyPB", systemImage: "questionmark.circle")
                    }
                    NavigationLink {
                        InfoView()
                    } label: {
                        Label("Informazioni", systemImage: "info.circle")
                    }
                }
            }
            .navigationTitle("Impostazioni")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(role: .close) { dismiss() }
                }
            }
            .fullScreenCover(isPresented: $showingOnboarding) {
                OnboardingView { showingOnboarding = false }
            }
        }
    }
}

#Preview {
    @Previewable @State var preferences = SearchPreferences()
    SettingsView(preferences: $preferences)
}
