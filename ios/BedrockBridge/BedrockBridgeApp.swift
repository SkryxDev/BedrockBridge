import SwiftUI

@main
struct BedrockBridgeApp: App {
    @State private var model = BridgeModel()
    @Environment(\.scenePhase) private var phase

    var body: some Scene {
        WindowGroup {
            BridgeScreen(model: model)
                .preferredColorScheme(.dark)
                .tint(Night.lantern)
        }
        .onChange(of: phase) { _, phase in
            model.moved(to: phase)
        }
    }
}
