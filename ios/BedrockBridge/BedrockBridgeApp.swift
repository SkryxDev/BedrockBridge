import SwiftUI

@main
struct BedrockBridgeApp: App {
    @UIApplicationDelegateAdaptor private var delegate: AppDelegate
    @State private var model = AppModel()
    @Environment(\.scenePhase) private var phase

    init() {
        // The core explains its errors in the same language as the rest of the app.
        setLanguage(tag: Bundle.main.preferredLocalizations.first ?? "en")
    }

    var body: some Scene {
        WindowGroup {
            RootView(model: model)
                .preferredColorScheme(.dark)
                .tint(Night.lantern)
        }
        .onChange(of: phase) { _, phase in
            model.moved(to: phase)
        }
    }
}
