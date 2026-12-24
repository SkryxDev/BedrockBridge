import Foundation

/// The choices on the Settings page.
@MainActor
@Observable
final class AppSettings {
    /// What the user plays on; nil until they have said it. It only changes words and drawings.
    var console = allConsoles().first(where: { String(describing: $0) == UserDefaults.standard.string(forKey: "console") }) {
        didSet { UserDefaults.standard.set(console.map(String.init(describing:)), forKey: "console") }
    }

    /// Stops by itself one minute after the console has moved to the server.
    var stopsByItself = saved("stopsByItself", or: false) { didSet { save(stopsByItself, "stopsByItself") } }
    var animations = saved("animations", or: true) { didSet { save(animations, "animations") } }
    var vibration = saved("vibration", or: true) { didSet { save(vibration, "vibration") } }

    /// Asks GitHub for newer versions when the app opens.
    var looksForUpdates = saved("looksForUpdates", or: true) { didSet { save(looksForUpdates, "looksForUpdates") } }

    /// The version the user has put off: it is not announced a second time.
    var postponedUpdate: String? {
        get { UserDefaults.standard.string(forKey: "postponedUpdate") }
        set { UserDefaults.standard.set(newValue, forKey: "postponedUpdate") }
    }

    private static func saved(_ key: String, or standard: Bool) -> Bool {
        UserDefaults.standard.object(forKey: key) as? Bool ?? standard
    }

    private func save(_ value: Bool, _ key: String) {
        UserDefaults.standard.set(value, forKey: key)
    }
}
