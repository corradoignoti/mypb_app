import MyPBKit
import SwiftUI

/// "Impostazioni": the saved search defaults, and the way to Informazioni.
struct SettingsView: View {
    @Binding var preferences: SearchPreferences
    @Environment(\.dismiss) private var dismiss
    @State private var showingOnboarding = false
    private var watch = WatchSettingsSync.shared

    init(preferences: Binding<SearchPreferences>) {
        _preferences = preferences
    }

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

                if watch.isWatchAppInstalled {
                    Section {
                        Picker("Carburante", selection: watchBinding(\.fuel)) {
                            ForEach(Fuel.allCases) { Text($0.displayName).tag($0) }
                        }
                        Picker("Raggio", selection: watchBinding(\.radiusKm)) {
                            ForEach(SearchFilters.radiusChoices, id: \.self) {
                                Text("\(MyPBFormat.number($0)) km").tag($0)
                            }
                        }
                    } header: {
                        Text("Apple Watch")
                    } footer: {
                        Text("La ricerca sul Watch parte da questi valori. Cambiando la ricerca predefinita qui sopra cambiano anche questi; cambiandoli qui, l'iPhone non cambia.")
                    }
                }

                if watch.canInstallWatchApp {
                    Section {
                        Link(destination: Self.watchAppURL) {
                            Label("Installa MyPB sul Watch", systemImage: "applewatch")
                        }
                    } header: {
                        Text("Apple Watch")
                    } footer: {
                        Text("MyPB c'è anche per Apple Watch: mostra i distributori più convenienti vicino a te, direttamente al polso. Per installarlo apri l'app Watch sull'iPhone, vai in «Il mio orologio» e tocca «Installa» accanto a MyPB nelle app disponibili.")
                    }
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

extension SettingsView {
    /// Opens the iPhone's Watch app, where the user installs the watch app.
    private static let watchAppURL = URL(string: "itms-watchs://")!

    /// A watch setting: changing it here changes only the watch.
    private func watchBinding<Value>(_ keyPath: WritableKeyPath<WatchSearchSettings, Value>) -> Binding<Value> {
        Binding(
            get: { watch.current[keyPath: keyPath] },
            set: {
                var settings = watch.current
                settings[keyPath: keyPath] = $0
                settings.changedAt = .now
                watch.update(settings)
            })
    }
}

#Preview {
    @Previewable @State var preferences = SearchPreferences()
    SettingsView(preferences: $preferences)
}
