import CoreLocation

/// One-shot "where am I" on top of CLLocationManager, with async/await.
/// Lives on the main actor; CLLocationManager calls its delegate on the
/// thread that created it, i.e. main.
@Observable
final class LocationProvider: NSObject, CLLocationManagerDelegate {
    enum Failure: Error {
        /// The user (or parental controls) refused location access.
        case denied
        /// Authorized, but no fix could be obtained.
        case unavailable
    }

    private(set) var authorization: CLAuthorizationStatus = .notDetermined

    var isDenied: Bool { authorization == .denied || authorization == .restricted }

    @ObservationIgnored private let manager = CLLocationManager()
    @ObservationIgnored private var authorizationWaiters: [CheckedContinuation<Void, Never>] = []
    @ObservationIgnored private var locationWaiters: [CheckedContinuation<CLLocation, any Error>] = []

    override init() {
        super.init()
        manager.delegate = self
        // A fuel station search doesn't need GPS precision; this is faster.
        manager.desiredAccuracy = kCLLocationAccuracyHundredMeters
        authorization = manager.authorizationStatus
    }

    /// Asks for permission if needed, then returns a fresh position.
    func currentLocation() async throws(Failure) -> CLLocation {
        if authorization == .notDetermined {
            await withCheckedContinuation { continuation in
                authorizationWaiters.append(continuation)
                if authorizationWaiters.count == 1 { manager.requestWhenInUseAuthorization() }
            }
        }
        guard authorization == .authorizedWhenInUse || authorization == .authorizedAlways else {
            throw .denied
        }
        do {
            return try await withCheckedThrowingContinuation { continuation in
                locationWaiters.append(continuation)
                if locationWaiters.count == 1 { manager.requestLocation() }
            }
        } catch {
            throw .unavailable
        }
    }

    // MARK: - CLLocationManagerDelegate

    nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        let status = manager.authorizationStatus
        MainActor.assumeIsolated {
            authorization = status
            guard status != .notDetermined else { return }
            let waiters = authorizationWaiters
            authorizationWaiters = []
            waiters.forEach { $0.resume() }
        }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let location = locations.last else { return }
        MainActor.assumeIsolated { finish(.success(location)) }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didFailWithError error: any Error) {
        MainActor.assumeIsolated { finish(.failure(error)) }
    }

    private func finish(_ result: Result<CLLocation, any Error>) {
        let waiters = locationWaiters
        locationWaiters = []
        waiters.forEach { $0.resume(with: result) }
    }
}
