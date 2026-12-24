import Network
import PhotosUI
import SwiftUI

enum Page: Hashable { case console, edit, settings, guide, log, credits, license, libraries }

enum NetworkNotice { case noWifi, vpn }

/// Everything the pages have in common.
@MainActor
@Observable
final class AppModel {
    let settings: AppSettings
    let bridge: BridgeModel
    let list = ServerList()

    /// The pages open above the list, the last one is the one on screen.
    var pages: [Page] = []

    /// The status of every server in the list, by address.
    private(set) var checks: [String: ServerCheck] = [:]
    private(set) var draft: Draft?

    /// The server held down, whose menu is open.
    var held: SavedServer?

    /// The play panel can be closed even while the bridge stays up.
    private(set) var panelOpen = false
    private(set) var notice: NetworkNotice?

    /// The newer version found on GitHub, if there is one.
    private(set) var update: Update?
    var updateOpen = false
    private var lastLook: ContinuousClock.Instant?

    /// Whoever is waiting for a photo from the gallery, while it is open.
    private var onPhoto: ((String) -> Void)?
    var pickingPhoto = false
    var photoFailed = false

    init() {
        settings = AppSettings()
        bridge = BridgeModel(settings: settings)
        if settings.console == nil { pages = [.console] }
        let used = Set(list.servers.compactMap(\.photo))
        Task { await Photos.keepOnly(used) }
        Task { [weak self] in
            // The Wi-Fi drops or a VPN turns on while the app is open.
            for await _ in NWPathMonitor() { self?.notice = Self.checkNetwork() }
        }
    }

    // MARK: Pages

    func open(_ page: Page) { turnPage { if pages.last != page { pages.append(page) } } }

    func back() { turnPage { _ = pages.popLast() } }

    private func turnPage(_ change: () -> Void) {
        var transaction = Transaction()
        transaction.disablesAnimations = !settings.animations
        withTransaction(transaction, change)
    }

    // MARK: Servers

    /// Opens the page to edit a server or, without one, to add it. The address may come from a link.
    func edit(_ server: SavedServer?, linked: String? = nil) {
        draft = Draft(server, others: list.servers.filter { $0.address != server?.address }, linked: linked)
        open(.edit)
    }

    /// A link only fills in the page: the user decides.
    func arrived(_ link: URL) {
        guard let address = readLink(text: link.absoluteString) else { return }
        held = nil
        panelOpen = false
        edit(nil, linked: address)
    }

    func saveDraft() {
        guard let draft, let server = draft.finish() else { return }
        if let original = draft.original {
            list.replace(original.address, with: server)
            if original.address != server.address { checks[original.address] = nil }
        } else {
            list.add(server)
        }
        if let check = draft.check, check != .running { checks[server.address] = check }
        back()
    }

    func remove(_ server: SavedServer) {
        list.remove(server.address)
        checks[server.address] = nil
    }

    /// While the list is on screen, keeps the servers' status up to date.
    func watch(_ addresses: Set<String>) async {
        while !Task.isCancelled {
            await withTaskGroup(of: (String, ServerCheck).self) { group in
                for address in addresses { group.addTask { (address, await askServer(address)) } }
                for await (address, answer) in group where !Task.isCancelled {
                    checks[address] = answer
                    if case .online(let info) = answer { list.heard(address, name: info.name) }
                }
            }
            try? await Task.sleep(for: .seconds(20))
        }
    }

    // MARK: Play

    func play(_ server: SavedServer) {
        if !(bridge.state.running && bridge.state.address == server.address) {
            notice = Self.checkNetwork()
            bridge.start(server.address)
        }
        panelOpen = true
    }

    func stop() {
        panelOpen = false
        bridge.stop()
    }

    /// With the panel down the bridge stays up: the server's card says so and opens it again.
    func hidePanel() {
        let state = bridge.state
        if state.running && !state.blocked { panelOpen = false } else { stop() }
    }

    func moved(to phase: ScenePhase) {
        if phase == .active {
            notice = Self.checkNetwork()
            lookForUpdate()
        }
        bridge.moved(to: phase)
    }

    private static func checkNetwork() -> NetworkNotice? {
        if !DeviceReport.isOnHomeNetwork { return .noWifi }
        return DeviceReport.hasVpn ? .vpn : nil
    }

    // MARK: Updates

    /// It must not cover what the user is doing: it waits for the list or the settings.
    var showsUpdate: Bool {
        updateOpen && !panelOpen && held == nil && (pages.isEmpty || pages.last == .settings)
    }

    private func lookForUpdate() {
        guard settings.looksForUpdates, lastLook.map({ $0.duration(to: .now) > .seconds(6 * 60 * 60) }) ?? true else { return }
        lastLook = .now
        Task {
            let current = DeviceReport.version
            guard let found = await offMain({ findUpdate(current: current) }) else { return }
            update = found
            if found.version != settings.postponedUpdate { updateOpen = true }
        }
    }

    func postponeUpdate() {
        settings.postponedUpdate = update?.version
        updateOpen = false
    }

    // MARK: Photos

    func pickPhoto(_ onPhoto: @escaping (String) -> Void) {
        self.onPhoto = onPhoto
        pickingPhoto = true
    }

    func picked(_ item: PhotosPickerItem) async {
        let waiting = onPhoto
        onPhoto = nil
        if let data = try? await item.loadTransferable(type: Data.self), let name = await Photos.add(data) {
            waiting?(name)
        } else {
            photoFailed = true
        }
    }
}
