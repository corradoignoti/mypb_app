import MyPBKit
import SwiftUI

/// The web app's "Ricerca avanzata" fields. Changes apply immediately and
/// last until the app quits; the saved defaults live in Impostazioni.
struct FiltersView: View {
    @Binding var filters: SearchFilters
    /// What "Ripristina predefiniti" goes back to: the saved preferences.
    let defaults: SearchFilters
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Picker("Ordina per", selection: $filters.sort) {
                        Text("Prezzo").tag(SortMode.price)
                        Text("Alfabetico").tag(SortMode.alphabetical)
                    }
                    Picker("Ordine", selection: $filters.order) {
                        Text("Crescente").tag(SortOrder.ascending)
                        Text("Decrescente").tag(SortOrder.descending)
                    }
                    if filters.sort == .price {
                        Picker("Carburante", selection: $filters.fuel) {
                            ForEach(Fuel.allCases) { Text($0.displayName).tag($0) }
                        }
                    }
                }
                Section {
                    Picker("Raggio", selection: $filters.radiusKm) {
                        ForEach(SearchFilters.radiusChoices, id: \.self) {
                            Text("\(MyPBFormat.number($0)) km").tag($0)
                        }
                    }
                    Picker("Tipo", selection: $filters.service) {
                        Text("Tutti").tag(ServiceType?.none)
                        Text("Self").tag(ServiceType?.some(.selfService))
                        Text("Servito").tag(ServiceType?.some(.attended))
                    }
                }
                Section {
                    Button("Ripristina predefiniti") { filters = defaults }
                        .disabled(filters == defaults)
                }
            }
            .navigationTitle("Filtri")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Fine", role: .confirm) { dismiss() }
                }
            }
        }
        .presentationDetents([.medium, .large])
    }
}
