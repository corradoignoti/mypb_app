import MapKit
import MyPBKit
import SwiftUI

/// "Qui attorno": stations around the user (or a searched address), on a
/// full-screen map or as a list. Mirrors the web app's "Distributori" tab.
/// Controls float over the content in Liquid Glass: origin and fuel on top,
/// map/list switch and address search in the bottom toolbar.
struct NearbyView: View {
    enum Display { case list, map }

    @Environment(\.mypbClient) private var client
    @Environment(\.openURL) private var openURL

    @State private var model = NearbyModel()
    @State private var completer = AddressCompleter()
    @State private var display = Display.map
    @State private var isSearchingAddress = false
    @State private var showingFilters = false
    @State private var showingSettings = false
    @State private var addressError: String?
    @Namespace private var glass

    var body: some View {
        NavigationStack {
            content
                .safeAreaBar(edge: .top) { header }
                .navigationTitle("Qui attorno")
                .navigationBarTitleDisplayMode(.inline)
                .searchable(
                    text: $completer.query, isPresented: $isSearchingAddress,
                    prompt: "Cerca un indirizzo")
                .searchSuggestions { suggestions }
                .onSubmit(of: .search) { submitAddress() }
                .toolbar { toolbar }
                .sheet(isPresented: $showingFilters) {
                    FiltersView(filters: $model.filters, defaults: model.preferences.filters)
                }
                .sheet(isPresented: $showingSettings) {
                    SettingsView(preferences: $model.preferences)
                }
                .alert("Indirizzo non trovato", isPresented: .constant(addressError != nil)) {
                    Button("OK") { addressError = nil }
                } message: {
                    Text(addressError ?? "")
                }
                .navigationDestination(for: Station.self) { StationDetailView(station: $0) }
                .task(id: model.key) { await model.search(using: client) }
        }
    }

    // MARK: - Content

    @ViewBuilder private var content: some View {
        if let problem = model.problem, !model.isLoading {
            problemView(problem)
        } else if let result = model.result {
            if result.results.isEmpty {
                ContentUnavailableView {
                    Label("Nessun impianto",
                          systemImage: model.filters.fuel.isElectric ? "bolt.slash.fill" : "fuelpump.slash")
                } description: {
                    Text("Nessun impianto trovato entro \(MyPBFormat.number(result.radiusKm)) km.")
                } actions: {
                    if let wider = SearchFilters.radiusChoices.first(where: { $0 > result.radiusKm }) {
                        Button("Cerca entro \(MyPBFormat.number(wider)) km") { model.filters.radiusKm = wider }
                            .buttonStyle(.glassProminent)
                    }
                }
            } else {
                switch display {
                case .list:
                    StationListView(result: result) { await model.search(using: client) }
                case .map:
                    StationMapView(result: result, centeredOnUser: model.origin == .currentLocation)
                }
            }
        } else {
            ProgressView(model.origin == .currentLocation ? "Ricerca della posizione…" : "Ricerca in corso…")
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
    }

    @ViewBuilder private func problemView(_ problem: NearbyModel.Problem) -> some View {
        switch problem {
        case .locationDenied:
            ContentUnavailableView {
                Label("Posizione non disponibile", systemImage: "location.slash")
            } description: {
                Text("Consenti a MyPB di usare la tua posizione per vedere subito i distributori più vicini, oppure cerca un indirizzo.")
            } actions: {
                Button("Apri Impostazioni") {
                    if let url = URL(string: UIApplication.openSettingsURLString) { openURL(url) }
                }
                .buttonStyle(.glassProminent)
                Button("Cerca un indirizzo") { isSearchingAddress = true }
                    .buttonStyle(.glass)
            }
        case .locationUnavailable:
            ContentUnavailableView {
                Label("Posizione non disponibile", systemImage: "location.slash")
            } description: {
                Text("Non siamo riusciti a determinare la tua posizione. Riprova o cerca un indirizzo.")
            } actions: {
                retryButton
            }
        case .message(let message):
            ContentUnavailableView {
                Label("Ricerca non riuscita", systemImage: "wifi.exclamationmark")
            } description: {
                Text(message)
            } actions: {
                retryButton
            }
        }
    }

    private var retryButton: some View {
        Button("Riprova") { Task { await model.search(using: client) } }
            .buttonStyle(.glassProminent)
    }

    // MARK: - Header: origin + fuel

    /// Floating glass controls: where the search starts from (tap to search
    /// an address), a way back to the current position, and the fuel.
    private var header: some View {
        GlassEffectContainer(spacing: 8) {
            HStack(spacing: 8) {
                Button {
                    isSearchingAddress = true
                } label: {
                    HStack(spacing: 6) {
                        switch model.origin {
                        case .currentLocation:
                            Label("La tua posizione", systemImage: "location.fill")
                        case .place(let place):
                            Label(place.title, systemImage: "mappin.and.ellipse")
                        }
                        if model.isLoading && model.result != nil {
                            ProgressView()
                                .controlSize(.small)
                        }
                    }
                    .lineLimit(1)
                    .labelStyle(OriginLabelStyle())
                }
                .accessibilityHint("Cerca un indirizzo")
                .glassEffectID("origin", in: glass)

                if model.origin != .currentLocation {
                    Button("Usa posizione", systemImage: "location") {
                        withAnimation { model.origin = .currentLocation }
                    }
                    .labelStyle(.iconOnly)
                    .buttonBorderShape(.circle)
                    .glassEffectID("current", in: glass)
                }

                Spacer(minLength: 0)

                if model.filters.showsFuelPicker {
                    Menu {
                        Picker("Carburante", selection: $model.filters.chosenFuel) {
                            ForEach(Fuel.allCases) { Text($0.displayName).tag($0) }
                        }
                    } label: {
                        Label(model.filters.fuel.displayName, systemImage: model.filters.fuel.symbol)
                    }
                    .accessibilityLabel("Carburante: \(model.filters.fuel.displayName)")
                    .glassEffectID("fuel", in: glass)
                }
            }
            .font(.subheadline.weight(.medium))
            .buttonStyle(.glass)
            .controlSize(.large)
        }
        .padding(.horizontal)
        .padding(.bottom, 8)
        .animation(.smooth, value: model.origin)
        .animation(.smooth, value: model.filters.sort)
    }

    // MARK: - Address search

    @ViewBuilder private var suggestions: some View {
        ForEach(completer.suggestions, id: \.self) { suggestion in
            Button {
                choose { try await completer.resolve(suggestion) }
            } label: {
                VStack(alignment: .leading) {
                    Text(suggestion.title)
                        .foregroundStyle(.primary)
                    if !suggestion.subtitle.isEmpty {
                        Text(suggestion.subtitle)
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                    }
                }
            }
        }
    }

    private func submitAddress() {
        let text = completer.query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { return }
        if let first = completer.suggestions.first {
            choose { try await completer.resolve(first) }
        } else {
            choose { try await completer.resolve(text: text) }
        }
    }

    private func choose(_ resolve: @escaping () async throws -> Place) {
        Task {
            do {
                model.origin = .place(try await resolve())
                completer.query = ""
                isSearchingAddress = false
            } catch {
                addressError = "Prova con un indirizzo più preciso, ad esempio \"Via Roma 1, Palermo\"."
            }
        }
    }

    // MARK: - Toolbar

    @ToolbarContentBuilder private var toolbar: some ToolbarContent {
        ToolbarItem(placement: .topBarLeading) {
            Button("Impostazioni", systemImage: "gearshape") {
                showingSettings = true
            }
        }
        ToolbarItem(placement: .topBarTrailing) {
            Button("Filtri", systemImage: "line.3.horizontal.decrease") {
                showingFilters = true
            }
        }
        ToolbarItem(placement: .bottomBar) {
            switch display {
            case .list:
                Button("Mappa", systemImage: "map") { display = .map }
            case .map:
                Button("Elenco", systemImage: "list.bullet") { display = .list }
            }
        }
        ToolbarSpacer(.fixed, placement: .bottomBar)
        DefaultToolbarItem(kind: .search, placement: .bottomBar)
    }
}

/// Icon + text, icon tinted, tight spacing.
private struct OriginLabelStyle: LabelStyle {
    func makeBody(configuration: Configuration) -> some View {
        HStack(spacing: 6) {
            configuration.icon.foregroundStyle(.tint)
            configuration.title
        }
    }
}

#Preview {
    NearbyView()
}
