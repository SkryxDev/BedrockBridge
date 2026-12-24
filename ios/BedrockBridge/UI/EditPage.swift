import SwiftUI

/// Adds a server or edits one.
struct EditPage: View {
    @Environment(\.dynamicTypeSize) private var textSize
    let model: AppModel
    @Bindable var draft: Draft

    private enum Slot { case nickname, host, port }
    @FocusState private var focus: Slot?
    @State private var choosing = false
    @Environment(\.animations) private var animations
    @Environment(\.console) private var console

    private var adding: Bool { draft.original == nil }

    var body: some View {
        GeometryReader { screen in
            ScrollView {
                ZStack(alignment: .top) {
                    picture
                    VStack(alignment: .leading, spacing: 0) {
                        headline
                        fields
                        Text(adding
                            ? tr(.addNote)
                            : tr(.editNote(console.look.shortName)))
                            .type(.bodySmall, Night.textSoft)
                            .padding(.top, 18).padding(.bottom, 24)
                    }
                    .padding(.top, 206)
                    .pageMargins(20)
                    HStack {
                        IconTile(icon: .close, label: tr(.close), size: 46, color: Night.shade.opacity(0.72)) { model.back() }
                        Spacer()
                        backgroundButton
                    }
                    .padding(.horizontal, 16)
                    .padding(.top, screen.safeAreaInsets.top + 6)
                }
            }
            .scrollDismissesKeyboard(.interactively)
            .scrollBounceBehavior(.basedOnSize)
            .ignoresSafeArea(edges: .top)
            .safeAreaInset(edge: .bottom, spacing: 0) {
                MainButton(text: adding ? tr(.addConfirm) : tr(.editConfirm), action: save)
                    .padding(.vertical, 14)
                    .pageMargins(20)
                    .background(Night.bedrock)
            }
        }
        .pageChrome(shaded: false)
        .overlay {
            BottomPanel(visible: choosing, onDismiss: { choosing = false }) {
                BackgroundPicker(scenery: draft.scenery, photo: draft.photo) { scenery in
                    draft.choose(scenery)
                    choosing = false
                } onPhoto: {
                    model.pickPhoto { photo in
                        draft.choose(photo: photo)
                        choosing = false
                    }
                }
            }
        }
        .task(id: draft.typed) { await draft.look() }
        .onChange(of: draft.host) { before, now in
            // Several letters at once mean the address was pasted.
            if now.count - before.count > 1 { draft.splitHost() }
        }
        .onChange(of: focus) { before, _ in if before == .host { draft.splitHost() } }
        .onChange(of: draft.port) { _, now in if now.count > 5 { draft.port = String(now.prefix(5)) } }
        .onChange(of: draft.nickname) { _, now in if now.count > 40 { draft.nickname = String(now.prefix(40)) } }
    }

    private func save() {
        focus = nil
        model.saveDraft()
    }

    private var picture: some View {
        ZStack(alignment: .top) {
            Landscape(scenery: draft.scenery, photo: draft.photo)
                .frame(height: 217)
                .id("\(draft.scenery) \(draft.photo ?? "")")
                .transition(.opacity)
                .animation(animations ? .easeInOut : nil, value: "\(draft.scenery) \(draft.photo ?? "")")
            LinearGradient(
                stops: [
                    .init(color: Night.shade.opacity(0.45), location: 0), .init(color: Night.shade.opacity(0), location: 0.3),
                    .init(color: Night.bedrock.opacity(0), location: 0.4), .init(color: Night.bedrock.opacity(0.86), location: 0.72),
                    .init(color: Night.bedrock, location: 0.74),
                ],
                startPoint: .top, endPoint: .bottom
            )
            .frame(height: 294)
        }
    }

    private var backgroundButton: some View {
        Button {
            focus = nil
            choosing = true
        } label: {
            HStack(spacing: 8) {
                Icon.picture.view(20, Night.text)
                Text(.background).type(.labelMedium)
            }
            .padding(.horizontal, 14)
            .frame(minHeight: 46)
            .background(Night.shade.opacity(0.72), in: .rect(cornerRadius: 15))
        }
        .buttonStyle(PressStyle())
    }

    /// What the server answered, and what it is called.
    private var headline: some View {
        let (status, color): (String, Color) = switch draft.check {
        case nil: (tr(.foundNothingYet), Night.textOnPicture)
        case .running: (tr(.foundSearching), Night.textOnPicture)
        case .online(let info): (tr(.foundOnline(Int(info.players), Int(info.maxPlayers))), Night.grass)
        case .offline(let reason): (reason.asSentence, Night.alarm)
        }
        let nickname = draft.nickname.trimmingCharacters(in: .whitespaces)
        let name = [nickname, draft.name].first { !$0.isEmpty } ?? (adding ? tr(.addUntitled) : tr(.editUntitled))
        return VStack(alignment: .leading, spacing: 0) {
            Text(status).type(.bodySmall, color)
                .fixedSize(horizontal: false, vertical: true)
            Text(name).type(.headlineLarge)
                .lineLimit(textSize.isAccessibilitySize ? 4 : 2)
                .accessibilityAddTraits(.isHeader)
                .padding(.bottom, 20)
        }
        .onChange(of: draft.check) {
            if draft.check != .running { AccessibilityNotification.Announcement(status).post() }
        }
    }

    private var fields: some View {
        VStack(alignment: .leading, spacing: 0) {
            if !adding {
                Field(
                    label: tr(.nameLabel), hint: draft.name.isEmpty ? tr(.nameHint) : draft.name,
                    text: $draft.nickname, slot: Slot.nickname, focus: $focus
                )
                .submitLabel(.next)
                .onSubmit { focus = .host }
                .padding(.bottom, 14)
            }
            let stacked = textSize.isAccessibilitySize
            let layout = stacked ? AnyLayout(VStackLayout(spacing: 14)) : AnyLayout(HStackLayout(spacing: 12))
            layout {
                Field(label: tr(.addressLabel), hint: tr(.addressHint), text: $draft.host, slot: Slot.host, focus: $focus, wrong: draft.error != nil)
                    .keyboardType(.URL)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .submitLabel(.done)
                    .onSubmit(save)
                Field(label: tr(.portLabel), hint: "19132", text: $draft.port, slot: Slot.port, focus: $focus)
                    .keyboardType(.numberPad)
                    .frame(width: stacked ? nil : 104)
            }
            Text(draft.error?.asSentence ?? tr(.portNote))
                .type(.bodySmall, draft.error == nil ? Night.textSoft : Night.alarm)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.top, 10)
        }
    }
}
