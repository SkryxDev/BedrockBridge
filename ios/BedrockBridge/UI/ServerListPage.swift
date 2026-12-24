import SwiftUI

struct ServerListPage: View {
    let model: AppModel
    @Environment(\.scenePhase) private var phase
    @Environment(\.console) private var console
    @Environment(\.animations) private var animations
    @State private var reorder = Reorder()
    @State private var scroll = ScrollPosition(edge: .top)
    @State private var scrolled: CGFloat = 0
    @State private var limit: CGFloat = 0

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
                            card(server)
                                .opacity(reorder.lifted == server.address ? 0 : 1)
                                .onGeometryChange(for: CGRect.self) { $0.frame(in: .named(Self.list)) } action: {
                                    reorder.places[server.address] = $0
                                }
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
            .overlay(alignment: .topLeading) { lifted }
            .coordinateSpace(.named(Self.list))
            .onGeometryChange(for: CGPoint.self) { $0.frame(in: .global).origin } action: { reorder.start = $0 }
        }
        .scrollPosition($scroll)
        .onScrollGeometryChange(for: [CGFloat].self) {
            // At the top the offset is not zero: it also counts the space under the clock.
            let insets = $0.contentInsets
            return [
                $0.contentOffset.y + insets.top,
                max(0, $0.contentSize.height + insets.top + insets.bottom - $0.containerSize.height),
            ]
        } action: { _, now in
            (scrolled, limit) = (now[0], now[1])
        }
        .onGeometryChange(for: CGRect.self) { $0.frame(in: .global) } action: { reorder.window = $0 }
        .pageChrome()
        .onChange(of: servers.map(\.address), initial: true) { _, now in
            reorder.places = reorder.places.filter { now.contains($0.key) }
            reorder.onMove = model.list.move
        }
        .task(id: reorder.pull == 0) {
            while reorder.pull != 0, (try? await Task.sleep(for: .milliseconds(16))) != nil {
                scroll.scrollTo(y: min(limit, max(0, scrolled + reorder.pull)))
            }
        }
        .task(id: Watched(addresses: Set(servers.map(\.address)), awake: phase == .active)) {
            if phase == .active { await model.watch(Set(servers.map(\.address))) }
        }
    }

    private nonisolated static let list = "list"

    private struct Watched: Equatable { let addresses: Set<String>; let awake: Bool }

    private func card(_ server: SavedServer) -> some View {
        let servers = model.list.servers
        let index = servers.firstIndex(of: server) ?? 0
        return ServerCard(
            server: server, check: model.checks[server.address], active: isActive(server),
            onPlay: { model.play(server) }, onMenu: { model.held = server }
        )
        .gesture(HoldAndDrag { point in
            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
            reorder.lift(server.address, at: point)
        } onDrag: { point in
            reorder.drag(to: point)
        } onDrop: {
            if !reorder.drop(animations ? .snappy(duration: 0.2) : nil) { model.held = server }
        })
        // Whoever does not see the screen moves the cards with these.
        .accessibilityActions {
            if index > 0 { Button(tr(.cardUp)) { model.list.move(server.address, to: servers[index - 1].address) } }
            if index + 1 < servers.count {
                Button(tr(.cardDown)) { model.list.move(server.address, to: servers[index + 1].address) }
            }
        }
    }

    /// The card under the finger, drawn above the others.
    @ViewBuilder
    private var lifted: some View {
        if let server = reorder.lifted.flatMap(model.list.find) {
            ServerCard(server: server, check: model.checks[server.address], active: isActive(server), onPlay: {}, onMenu: {})
                .frame(width: reorder.size.width, height: reorder.size.height)
                .scaleEffect(1.03)
                .shadow(color: Night.shade.opacity(0.7), radius: 16, y: 6)
                .offset(x: reorder.origin.x, y: reorder.origin.y)
                .allowsHitTesting(false)
                .accessibilityHidden(true)
        }
    }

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

    @Environment(\.console) private var console
    @Environment(\.dynamicTypeSize) private var textSize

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
                .lineLimit(textSize.isAccessibilitySize ? 2 : 1)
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
                    .init(color: Night.shade.opacity(0), location: textSize.isAccessibilitySize ? 0.15 : 0.48),
                    .init(color: Night.shade.opacity(0.55), location: textSize.isAccessibilitySize ? 0.5 : 0.72),
                    .init(color: Night.shade.opacity(0.9), location: 1),
                ],
                startPoint: .top, endPoint: .bottom
            )
        }
        .background { Landscape(scenery: server.scenery, photo: server.photo, asleep: offline) }
        .clipShape(shape)
        .overlay { if active { shape.strokeBorder(Night.lantern, lineWidth: 2) } }
        .contentShape(shape)
        .onTapGesture(perform: onPlay)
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
