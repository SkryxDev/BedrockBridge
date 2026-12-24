import PhotosUI
import SwiftUI

struct RootView: View {
    @Bindable var model: AppModel
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var chosenPhoto: PhotosPickerItem?

    var body: some View {
        ZStack {
            NavigationStack(path: $model.pages) {
                ServerListPage(model: model)
                    .navigationDestination(for: Page.self, destination: page)
            }
            // With a panel open, VoiceOver users must not end up on the page behind it.
            .accessibilityHidden(model.held != nil || playing || model.showsUpdate)
            ServerMenu(model: model)
            PlayPanel(
                open: playing,
                state: model.bridge.state,
                title: model.list.find(model.bridge.state.address)?.title ?? model.bridge.state.address,
                notice: model.notice,
                onHide: model.hidePanel,
                onStop: model.stop
            )
            UpdatePanel(model: model)
        }
        .background(Night.bedrock)
        .environment(\.animations, model.settings.animations && !reduceMotion)
        .environment(\.console, model.settings.console ?? .xbox)
        .dynamicTypeSize(...DynamicTypeSize.accessibility2)
        .photosPicker(isPresented: $model.pickingPhoto, selection: $chosenPhoto, matching: .images)
        .onChange(of: chosenPhoto) { _, item in
            guard let item else { return }
            chosenPhoto = nil
            Task { await model.picked(item) }
        }
        .onOpenURL(perform: model.arrived)
        .onChange(of: model.list.servers, initial: true) { _, servers in HomeScreen.shared.offer(servers) }
        .onChange(of: HomeScreen.shared.chosen, initial: true) { _, address in
            guard let address else { return }
            HomeScreen.shared.chosen = nil
            if let server = model.list.find(address) { model.play(server) }
        }
        .alert(tr(.backgroundFailed), isPresented: $model.photoFailed) {
            Button(tr(.ok)) {}
        }
    }

    private var playing: Bool { model.panelOpen && model.bridge.state.stage != .idle }

    @ViewBuilder
    private func page(_ page: Page) -> some View {
        switch page {
        case .edit: if let draft = model.draft { EditPage(model: model, draft: draft) }
        case .console: ConsolePage(model: model)
        case .settings: SettingsPage(model: model)
        case .guide: GuidePage()
        case .log: LogPage(lines: model.bridge.log)
        case .credits: CreditsPage(model: model)
        case .license: LicensePage()
        case .libraries: LibrariesPage()
        }
    }
}
