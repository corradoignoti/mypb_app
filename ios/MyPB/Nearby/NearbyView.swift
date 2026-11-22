import MapKit
import MyPBKit
import SwiftUI

/// "Qui attorno": stations around the user (or a searched address), as a
/// list or a map. Mirrors the web app's "Distributori" tab.
struct NearbyView: View {
    enum Display { case list, map }

    @Environment(\.mypbClient) private var client
    @Environment(\.openURL) private var openURL

    @State private var model = NearbyModel()
    @State private var completer = AddressCompleter()
    @State private var display = Display.list
    @State private var isSearchingAddress = false
    @State private var showingFilters = false
    @State private var showingInfo = false
    @State private var addressError: String?

    var body: some View {
        NavigationStack {
            content
                .safeAreaInset(edge: .top, spacing: 0) { header }
                .navigationTitle("Qui attorno")
                .navigationBarTitleDisplayMode(.inline)
                .searchable(
                    text: $completer.query, isPresented: $isSearchingAddress,
                    placement: .navigationBarDrawer(displayMode: .always),
                    prompt: "Cerca un indirizzo")
                .searchSuggestions { suggestions }
                .onSubmit(of: .search) { submitAddress() }
                .toolbar { toolbar }
                .sheet(isPresented: $showingFilters) {
                    FiltersView(filters: $model.filters)
                }
                .sheet(isPresented: $showingInfo) { InfoView() }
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
                    Label("Nessun impianto", systemImage: "fuelpump.slash")
                } description: {
                    Text("Nessun impianto trovato entro \(MyPBFormat.number(result.radiusKm)) km.")
                } actions: {
                    if let wider = SearchFilters.radiusChoices.first(where: { $0 > result.radiusKm }) {
                        Button("Cerca entro \(MyPBFormat.number(wider)) km") { model.filters.radiusKm = wider }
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
                .buttonStyle(.borderedProminent)
                Button("Cerca un indirizzo") { isSearchingAddress = true }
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
            .buttonStyle(.borderedProminent)
    }

    // MARK: - Header: origin + fuel

    private var header: some View {
        VStack(spacing: 10) {
            HStack(spacing: 8) {
                switch model.origin {
                case .currentLocation:
                    Label("La tua posizione", systemImage: "location.fill")
                case .place(let place):
                    Label(place.title, systemImage: "mappin.and.ellipse")
                        .lineLimit(1)
                }
                Spacer(minLength: 4)
                if model.isLoading && model.result != nil {
                    ProgressView()
                }
                if model.origin != .currentLocation {
                    Button("Usa posizione", systemImage: "location") {
                        model.origin = .currentLocation
                    }
                    .buttonStyle(.bordered)
                    .controlSize(.small)
                }
            }
            .font(.subheadline)
            .labelStyle(OriginLabelStyle())

            if model.filters.sort == .price {
                Picker("Carburante", selection: $model.filters.fuel) {
                    ForEach(Fuel.allCases) { Text($0.displayName).tag($0) }
                }
                .pickerStyle(.segmented)
            }
        }
        .padding(.horizontal)
        .padding(.vertical, 10)
        .background(.bar)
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
            Button("Filtri", systemImage: "line.3.horizontal.decrease.circle") {
                showingFilters = true
            }
        }
        ToolbarItem(placement: .topBarLeading) {
            Button("Informazioni", systemImage: "info.circle") {
                showingInfo = true
            }
        }
        ToolbarItem(placement: .topBarTrailing) {
            switch display {
            case .list:
                Button("Mappa", systemImage: "map") { display = .map }
            case .map:
                Button("Elenco", systemImage: "list.bullet") { display = .list }
            }
        }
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
