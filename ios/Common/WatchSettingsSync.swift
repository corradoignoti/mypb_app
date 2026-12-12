import Foundation
import MyPBKit
import Observation
import WatchConnectivity

/// Keeps the Apple Watch search settings (`WatchSearchSettings`) in step
/// between the iPhone and the watch over WatchConnectivity. Shared by both
/// apps: each keeps its own copy, sends it as the application context when
/// it changes locally, and takes the other's copy when it is newer.
///
/// The watch still searches on its own (location and network); only these
/// two settings travel, and only between the user's own devices.
@Observable
final class WatchSettingsSync {
    static let shared = WatchSettingsSync()

    /// The current settings; the defaults until `start(seed:)`.
    var current: WatchSearchSettings { stored ?? WatchSearchSettings() }

    /// iPhone only: a paired watch has MyPB installed, so its settings matter.
    private(set) var isWatchAppInstalled = false

    private var stored = WatchSearchSettings.load()
    @ObservationIgnored private let session: WCSession? = WCSession.isSupported() ? .default : nil
    @ObservationIgnored private var relay: Relay?

    /// Uses `seed` when nothing is saved yet, then connects to the other device.
    /// iPhone: the saved search defaults; watch: the fuel it kept before.
    func start(seed: WatchSearchSettings) {
        if stored == nil {
            stored = seed
            seed.save()
        }
        guard let session, relay == nil else { return }
        let relay = Relay(
            onActivate: { [weak self] context, installed in
                Task { @MainActor in self?.activated(context: context, watchAppInstalled: installed) }
            },
            onContext: { [weak self] context in
                Task { @MainActor in self?.receive(context) }
            },
            onWatchState: { [weak self] installed in
                Task { @MainActor in self?.watchStateChanged(installed: installed) }
            })
        self.relay = relay
        session.delegate = relay
        session.activate()
    }

    /// A change made on this device: kept and sent to the other one.
    func update(_ settings: WatchSearchSettings) {
        guard settings != stored else { return }
        stored = settings
        settings.save()
        send()
    }

    // MARK: - Session events

    private func activated(context: Data?, watchAppInstalled: Bool) {
        isWatchAppInstalled = watchAppInstalled
        receive(context)
        // the other device may have missed the latest local change
        send()
    }

    private func watchStateChanged(installed: Bool) {
        let wasInstalled = isWatchAppInstalled
        isWatchAppInstalled = installed
        if installed && !wasInstalled { send() }
    }

    /// Settings from the other device: kept only if newer than ours.
    private func receive(_ data: Data?) {
        guard let incoming = WatchSearchSettings(encoded: data) else { return }
        let merged = current.merged(with: incoming)
        guard merged != stored else { return }
        stored = merged
        merged.save()
    }

    private func send() {
        guard let session, session.activationState == .activated,
              let data = stored?.encoded()
        else { return }
        #if os(iOS)
        guard session.isPaired, session.isWatchAppInstalled else { return }
        #endif
        // fails only without a counterpart app; the next change retries
        try? session.updateApplicationContext([WatchSearchSettings.contextKey: data])
    }
}

/// WCSession's delegate: called on a background queue, so it only pulls the
/// Sendable bits out of each event and hands them to the main actor.
private nonisolated final class Relay: NSObject, WCSessionDelegate, Sendable {
    let onActivate: @Sendable (Data?, Bool) -> Void
    let onContext: @Sendable (Data?) -> Void
    let onWatchState: @Sendable (Bool) -> Void

    init(
        onActivate: @escaping @Sendable (Data?, Bool) -> Void,
        onContext: @escaping @Sendable (Data?) -> Void,
        onWatchState: @escaping @Sendable (Bool) -> Void
    ) {
        self.onActivate = onActivate
        self.onContext = onContext
        self.onWatchState = onWatchState
    }

    func session(_ session: WCSession, activationDidCompleteWith state: WCSessionActivationState, error: (any Error)?) {
        guard state == .activated else { return }
        onActivate(Self.settingsData(session.receivedApplicationContext), Self.watchAppInstalled(session))
    }

    func session(_ session: WCSession, didReceiveApplicationContext context: [String: Any]) {
        onContext(Self.settingsData(context))
    }

    #if os(iOS)
    func sessionDidBecomeInactive(_ session: WCSession) {}

    /// The user switched to another watch: activate again for the new one.
    func sessionDidDeactivate(_ session: WCSession) { session.activate() }

    func sessionWatchStateDidChange(_ session: WCSession) {
        onWatchState(Self.watchAppInstalled(session))
    }
    #endif

    private static func settingsData(_ context: [String: Any]) -> Data? {
        context[WatchSearchSettings.contextKey] as? Data
    }

    private static func watchAppInstalled(_ session: WCSession) -> Bool {
        #if os(iOS)
        session.isPaired && session.isWatchAppInstalled
        #else
        false
        #endif
    }
}
