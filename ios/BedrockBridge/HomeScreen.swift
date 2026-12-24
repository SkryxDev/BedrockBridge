import SwiftUI

/// The servers in the menu that opens by holding down the app's icon.
@MainActor
@Observable
final class HomeScreen {
    static let shared = HomeScreen()

    /// The address of the server chosen from there, until the app starts it.
    var chosen: String?

    /// iOS shows four of them.
    func offer(_ servers: [SavedServer]) {
        UIApplication.shared.shortcutItems = servers.prefix(4).map {
            UIApplicationShortcutItem(
                type: "play", localizedTitle: $0.title, localizedSubtitle: nil,
                icon: UIApplicationShortcutIcon(systemImageName: "play.fill"), userInfo: ["address": $0.address as NSString]
            )
        }
    }
}

final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _ application: UIApplication, configurationForConnecting session: UISceneSession, options: UIScene.ConnectionOptions
    ) -> UISceneConfiguration {
        let configuration = UISceneConfiguration(name: nil, sessionRole: session.role)
        configuration.delegateClass = SceneDelegate.self
        return configuration
    }
}

/// Only iOS's way of telling which item was chosen: at launch, or with the app already open.
final class SceneDelegate: NSObject, UIWindowSceneDelegate {
    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options: UIScene.ConnectionOptions) {
        if let item = options.shortcutItem { HomeScreen.shared.chosen = item.userInfo?["address"] as? String }
    }

    func windowScene(_ windowScene: UIWindowScene, performActionFor item: UIApplicationShortcutItem) async -> Bool {
        HomeScreen.shared.chosen = item.userInfo?["address"] as? String
        return HomeScreen.shared.chosen != nil
    }
}
