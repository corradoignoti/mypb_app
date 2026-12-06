import Foundation

public enum MyPBError: Error, Sendable, Equatable {
    /// Station id not found (404 on /gestore).
    case notFound
    /// The API rejected the request; message comes from `{"error": ...}`.
    case badRequest(String)
    /// Any other non-2xx status.
    case server(status: Int)
    /// Response body didn't match the expected shape.
    case decoding(String)
    /// Network failure (offline, timeout, TLS, ...).
    case transport(String)
}

extension MyPBError: LocalizedError {
    public var errorDescription: String? {
        switch self {
        case .notFound: "Impianto non trovato."
        case .badRequest(let message): message
        case .server(let status): "Il server ha risposto con un errore (\(status))."
        case .decoding: "Risposta del server non valida."
        case .transport: "Impossibile contattare il server. Controlla la connessione."
        }
    }
}

/// Thin async client for the MyPB API.
public struct MyPBClient: Sendable {
    public static let productionBaseURL = URL(string: "https://mypb-api.fizban.net/v1")!

    /// Performs one HTTP request. Injected so tests can stub the network.
    public typealias Transport = @Sendable (URLRequest) async throws -> (Data, URLResponse)

    public let baseURL: URL
    private let transport: Transport

    public init(baseURL: URL = productionBaseURL, session: URLSession = .shared) {
        self.init(baseURL: baseURL, transport: { try await session.data(for: $0) })
    }

    public init(baseURL: URL, transport: @escaping Transport) {
        self.baseURL = baseURL
        self.transport = transport
    }

    /// `GET /aroundme`
    public func nearbyStations(_ search: NearbySearch) async throws(MyPBError) -> NearbySearchResult {
        try await get("aroundme", query: search.queryItems)
    }

    /// `GET /gestore/<id>`
    public func stationDetail(id: String) async throws(MyPBError) -> StationDetail {
        try await get("gestore/\(id)")
    }

    /// `GET /gestore/<id>/storico`: daily prices and statistics over `period`.
    public func priceHistory(id: String, period: HistoryPeriod) async throws(MyPBError) -> PriceHistory {
        try await get("gestore/\(id)/storico", query: period.queryItems)
    }

    /// `GET /status`
    public func priceStatus() async throws(MyPBError) -> PriceStatus {
        try await get("status")
    }

    // MARK: - Plumbing

    func makeRequest(_ path: String, query: [URLQueryItem] = []) -> URLRequest {
        var components = URLComponents(
            url: baseURL.appending(path: path), resolvingAgainstBaseURL: false)!
        if !query.isEmpty { components.queryItems = query }
        var request = URLRequest(url: components.url!)
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        request.timeoutInterval = 15
        return request
    }

    private func get<T: Decodable>(_ path: String, query: [URLQueryItem] = []) async throws(MyPBError) -> T {
        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await transport(makeRequest(path, query: query))
        } catch {
            throw .transport(error.localizedDescription)
        }

        let status = (response as? HTTPURLResponse)?.statusCode ?? 0
        guard (200..<300).contains(status) else {
            if status == 404 { throw .notFound }
            if (400..<500).contains(status),
               let body = try? JSONDecoder().decode(APIErrorBody.self, from: data) {
                throw .badRequest(body.error)
            }
            throw .server(status: status)
        }

        do {
            return try JSONDecoder().decode(T.self, from: data)
        } catch {
            throw .decoding(String(describing: error))
        }
    }
}
