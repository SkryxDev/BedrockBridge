import SwiftUI

struct ServerListPage: View {
    let model: AppModel
    @Environment(\.scenePhase) private var phase
    @Environment(\.console) private var console
    @Environment(\.animations) private var animations

    var body: some View {
        let servers = model.list.servers
        ScrollView {
            VStack(spacing: 12) {
                header
                if servers.isEmpty {
                    empty
                } else {
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: 300), spacing: 12)], spacing: 12) {
                        ForEach(servers) { server in
                            ServerCard(
                                server: server, check: model.checks[server.address], active: isActive(server),
                                onPlay: { model.play(server) }, onMenu: { model.held = server }
                            )
                        }
                    }
                    Text(.listHint).type(.bodySmall, Night.hint)
                        .multilineTextAlignment(.center)
                        .padding(.top, 6)
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 12)
            .padding(.bottom, 20)
            .animation(animations ? .snappy : nil, value: servers.map(\.address))
        }
        .pageChrome()
        .task(id: Watched(addresses: servers.map(\.address), awake: phase == .active)) {
            if phase == .active { await model.watch(servers.map(\.address)) }
        }
    }

    private struct Watched: Equatable { let addresses: [String]; let awake: Bool }

    private func isActive(_ server: SavedServer) -> Bool {
        model.bridge.state.running && model.bridge.state.address == server.address
    }

    private var header: some View {
        HStack(spacing: 8) {
            Text(.listTitle).type(.headlineMedium)
                .accessibilityAddTraits(.isHeader)
                .frame(maxWidth: .infinity, alignment: .leading)
            IconTile(icon: .gear, label: tr(.settingsTitle), tint: Night.textOnPicture) { model.open(.settings) }
            IconTile(icon: .plus, label: tr(.addTitle), tint: Night.lantern) { model.edit(nil) }
        }
        .padding(.leading, 4)
        .padding(.bottom, 4)
    }

    private var empty: some View {
        VStack(alignment: .leading, spacing: 0) {
            BridgeScene(stage: .idle, frame: .card).clipShape(.rect(cornerRadius: 22)).padding(.top, 8)
            Text(.emptyTitle).type(.titleLarge)
                .accessibilityAddTraits(.isHeader)
                .padding(.horizontal, 4).padding(.top, 20)
            Text(.emptyBody(console.look.shortName))
                .type(.bodyMedium, Night.textSoft)
                .padding(.horizontal, 4).padding(.top, 6).padding(.bottom, 20)
            MainButton(text: tr(.addTitle)) { model.edit(nil) }
        }
        .frame(maxWidth: 600)
    }
}

private struct ServerCard: View {
    let server: SavedServer
    let check: ServerCheck?
    let active: Bool
    let onPlay: () -> Void
    let onMenu: () -> Void

    @State private var pressed = false
    @Environment(\.console) private var console

    private var offline: Bool {
        if case .offline = check { return !active }
        return false
    }

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 22)
        VStack(alignment: .leading, spacing: 12) {
            chip
            Spacer(minLength: 0)
            HStack(alignment: .bottom, spacing: 12) {
                VStack(alignment: .leading, spacing: 0) {
                    Text(server.title).type(.titleMedium)
                    if server.title != server.shownAddress {
                        Text(server.shownAddress).type(.bodySmall, Night.textOnPicture)
                    }
                }
                .lineLimit(1)
                .frame(maxWidth: .infinity, alignment: .leading)
                Icon.play.view(26, offline ? Night.textOnPicture : Night.onLantern)
                    .frame(width: 56, height: 56)
                    .background(offline ? Color.white.opacity(0.16) : Night.lantern, in: .rect(cornerRadius: 18))
            }
            .padding(.leading, 4)
        }
        .padding(12)
        .frame(minHeight: 158)
        .background {
            LinearGradient(
                stops: [
                    .init(color: Night.shade.opacity(0), location: 0.48), .init(color: Night.shade.opacity(0.55), location: 0.72),
                    .init(color: Night.shade.opacity(0.9), location: 1),
                ],
                startPoint: .top, endPoint: .bottom
            )
        }
        .background { Landscape(scenery: server.scenery, photo: server.photo, asleep: offline) }
        .clipShape(shape)
        .overlay { if active { shape.strokeBorder(Night.lantern, lineWidth: 2) } }
        .contentShape(shape)
        .scaleEffect(pressed ? 0.98 : 1)
        .animation(.snappy(duration: 0.2), value: pressed)
        .onTapGesture(perform: onPlay)
        .onLongPressGesture(minimumDuration: 0.4) {
            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
            onMenu()
        } onPressingChanged: { pressed = $0 }
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isButton)
        .accessibilityHint(active ? tr(.cardReopen) : tr(.cardPlay(console.look.shortName)))
        .accessibilityAction(.default, onPlay)
        .accessibilityAction(named: tr(.menuEdit), onMenu)
    }

    private var chip: some View {
        let (text, color): (String, Color) = switch check {
        case _ where active: (tr(.statusActive), Night.lantern)
        case .online(let info): (tr(.statusPlayers(Int(info.players), Int(info.maxPlayers))), Night.grass)
        case .offline: (tr(.statusOffline), Night.alarm)
        default: (tr(.statusChecking), Night.textOnPicture)
        }
        return Text(text).type(.labelSmall, color)
            .padding(.horizontal, 10).padding(.vertical, 4)
            .background(Night.shade.opacity(0.78), in: .rect(cornerRadius: 10))
    }
}
