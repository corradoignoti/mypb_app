import MyPBKit
import SwiftUI

extension SearchFilters {
    /// The fuel for pickers: setting it goes through `select(fuel:)`, which
    /// clears the filters that don't apply to the new fuel.
    var chosenFuel: Fuel {
        get { fuel }
        set { select(fuel: newValue) }
    }

    /// The fuel picker shows with price sorting, and always with Elettrico
    /// (which has no sort choice), so there is a way back to the fuels.
    var showsFuelPicker: Bool { sort == .price || fuel.isElectric }
}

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
                    // Elettrico is always sorted by distance
                    if !filters.fuel.isElectric {
                        Picker("Ordina per", selection: $filters.sort) {
                            Text("Prezzo").tag(SortMode.price)
                            Text("Alfabetico").tag(SortMode.alphabetical)
                        }
                    }
                    Picker("Ordine", selection: $filters.order) {
                        Text("Crescente").tag(SortOrder.ascending)
                        Text("Decrescente").tag(SortOrder.descending)
                    }
                    if filters.showsFuelPicker {
                        Picker("Carburante", selection: $filters.chosenFuel) {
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
                    if filters.fuel.isElectric {
                        Picker("Potenza", selection: $filters.power) {
                            Text("Tutte").tag(ChargingPower?.none)
                            ForEach(ChargingPower.allCases, id: \.self) {
                                Text($0.displayName).tag(ChargingPower?.some($0))
                            }
                        }
                    } else {
                        Picker("Tipo", selection: $filters.service) {
                            Text("Tutti").tag(ServiceType?.none)
                            Text("Self").tag(ServiceType?.some(.selfService))
                            Text("Servito").tag(ServiceType?.some(.attended))
                        }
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
