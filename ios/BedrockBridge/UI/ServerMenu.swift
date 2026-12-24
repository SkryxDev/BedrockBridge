import SwiftUI

/// The panel that opens when a server is held down.
struct ServerMenu: View {
    let model: AppModel

    private enum Part { case choices, background, share, remove }
    @State private var part = Part.choices
    @Environment(\.animations) private var animations

    var body: some View {
        BottomPanel(visible: model.held != nil, onDismiss: close) {
            if let server = model.held {
                switch part {
                case .choices: choices(server)
                case .background: background(server)
                case .share: SharePage(server: server)
                case .remove: remove(server)
                }
            }
        }
        .onChange(of: model.held?.address) { _, address in if address != nil { part = .choices } }
    }

    private func close() { model.held = nil }

    private func show(_ next: Part) { withAnimation(animations ? .snappy : nil) { part = next } }

    private func choices(_ server: SavedServer) -> some View {
        PanelPage(title: server.title, detail: server.shownAddress == server.title ? nil : server.shownAddress) {
            RowGroup {
                choice(tr(.menuEdit), tr(.menuEditDetail), .pencil, first: true) {
                    close()
                    model.edit(server)
                }
                choice(tr(.menuBackground), tr(.menuBackgroundDetail), .picture) { show(.background) }
                choice(tr(.menuShare), tr(.menuShareDetail), .share) { show(.share) }
                choice(tr(.menuRemove), nil, .trash, tint: Night.alarm) { show(.remove) }
            }
        }
    }

    private func choice(
        _ title: String, _ detail: String?, _ icon: Icon, first: Bool = false, tint: Color? = nil, action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            Row(title: title, detail: detail, first: first, tint: tint ?? Night.text) { icon.view(22, tint ?? Night.lantern) }
        }
        .buttonStyle(PressStyle())
    }

    private func background(_ server: SavedServer) -> some View {
        BackgroundPicker(scenery: server.scenery, photo: server.photo) { scenery in
            var changed = server
            changed.scenery = scenery
            changed.photo = nil
            model.list.replace(server.address, with: changed)
            close()
        } onPhoto: {
            model.pickPhoto { photo in
                var changed = server
                changed.photo = photo
                model.list.replace(server.address, with: changed)
                close()
            }
        }
    }

    private func remove(_ server: SavedServer) -> some View {
        PanelPage(title: tr(.removeTitle(server.title)), detail: tr(.removeDetail)) {
            HStack(spacing: 10) {
                SoftButton(text: tr(.removeKeep), wide: true) { show(.choices) }
                SoftButton(text: tr(.removeConfirm), tint: Night.alarm, wide: true) {
                    close()
                    model.remove(server)
                }
            }
            .padding(.bottom, 6)
        }
    }
}

/// What a panel holds: a title, a line below it and the rest.
struct PanelPage<Content: View>: View {
    @Environment(\.dynamicTypeSize) private var textSize
    let title: String
    let detail: String?
    @ViewBuilder let content: Content

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            PanelHandle().frame(maxWidth: .infinity)
            Text(title).type(.titleLarge)
                .lineLimit(textSize.isAccessibilitySize ? 4 : 2)
                .accessibilityAddTraits(.isHeader)
                .padding(.horizontal, 6).padding(.top, 6)
            if let detail {
                Text(detail).type(.bodySmall, Night.textSoft).padding(.horizontal, 6).padding(.top, 2)
            }
            content.padding(.top, 16)
        }
        .padding(.horizontal, 16)
        .transition(.opacity)
    }
}

/// The app's landscapes and, first of all, a photo of the user's own.
struct BackgroundPicker: View {
    let scenery: Scenery
    let photo: String?
    let onScenery: (Scenery) -> Void
    let onPhoto: () -> Void

    var body: some View {
        PanelPage(title: tr(.backgroundTitle), detail: tr(.backgroundDetail)) {
            Grid(horizontalSpacing: 10, verticalSpacing: 12) {
                let choices = [Scenery?.none] + allScenery().map(Optional.some)
                ForEach(Array(stride(from: 0, to: choices.count, by: 3)), id: \.self) { start in
                    GridRow {
                        ForEach(start..<min(start + 3, choices.count), id: \.self) { tile(choices[$0]) }
                    }
                }
            }
            .padding(.bottom, 4)
        }
    }

    private func tile(_ choice: Scenery?) -> some View {
        let picked = choice == nil ? photo != nil : photo == nil && choice == scenery
        let shape = RoundedRectangle(cornerRadius: 16)
        return Button {
            if let choice { onScenery(choice) } else { onPhoto() }
        } label: {
            VStack(alignment: .leading, spacing: 5) {
                Group {
                    if let choice {
                        Landscape(scenery: choice, photo: nil, pixel: 2)
                    } else if let photo {
                        Landscape(scenery: scenery, photo: photo)
                    } else {
                        Night.tile.overlay { Icon.picture.view(26, Night.lantern) }
                    }
                }
                .frame(height: 66)
                .clipShape(shape)
                .overlay { if picked { shape.strokeBorder(Night.lantern, lineWidth: 3) } }
                .overlay(alignment: .topTrailing) {
                    if picked {
                        Icon.check.view(13, Night.onLantern)
                            .frame(width: 20, height: 20)
                            .background(Night.lantern, in: .circle)
                            .padding(7)
                    }
                }
                Text(choice.map { sceneryLabel(scenery: $0) } ?? tr(.backgroundPhoto))
                    .type(.labelSmall, picked ? Night.lantern : Night.textSoft)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
                    .padding(.leading, 4)
            }
        }
        .buttonStyle(PressStyle())
        .accessibilityAddTraits(picked ? .isSelected : [])
    }
}
