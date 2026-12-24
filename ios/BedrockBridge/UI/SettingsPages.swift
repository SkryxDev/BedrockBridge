import SwiftUI

enum Code {
    static let place = "SkryxDev/BedrockBridge"
    static let url = URL(string: "https://github.com/\(place)")!
}

struct SettingsPage: View {
    let model: AppModel
    @Environment(\.console) private var console
    @Environment(\.openURL) private var openURL

    var body: some View {
        @Bindable var settings = model.settings
        SubPage(title: tr(.settingsTitle)) {
            SectionLabel(text: tr(.settingsGeneral))
            RowGroup {
                Button { model.open(.console) } label: {
                    Row(title: tr(.consoleTitle), detail: console.look.name, first: true) {
                        PixelIcon(rows: console.look.icon, color: Night.lantern)
                        Icon.forward.view(18, Night.hint)
                    }
                }
                .buttonStyle(PressStyle())
                SwitchRow(title: tr(.settingStops), detail: tr(.settingStopsDetail(console.look.shortName)), isOn: $settings.stopsByItself)
                SwitchRow(title: tr(.settingAnimations), detail: tr(.settingAnimationsDetail), isOn: $settings.animations)
                SwitchRow(title: tr(.settingVibration), detail: tr(.settingVibrationDetail), isOn: $settings.vibration)
                SwitchRow(title: tr(.settingUpdates), detail: tr(.settingUpdatesDetail), isOn: $settings.looksForUpdates)
            }
            SectionLabel(text: tr(.settingsHelp))
            RowGroup {
                LinkRow(title: tr(.guideTitle), detail: tr(.guideDetail), first: true) { model.open(.guide) }
                LinkRow(title: tr(.logTitle), detail: tr(.logDetail)) { model.open(.log) }
            }
            SectionLabel(text: tr(.settingsAbout))
            RowGroup {
                if let update = model.update {
                    LinkRow(title: tr(.updateTitle(update.version)), detail: tr(.updateNow), first: true) { model.updateOpen = true }
                }
                LinkRow(title: "GitHub", detail: Code.place, first: model.update == nil, external: true) { openURL(Code.url) }
                LinkRow(title: tr(.creditsTitle), detail: "GPL 3.0") { model.open(.credits) }
            }
            Text(.settingsFooter(DeviceReport.version)).type(.bodySmall, Night.hint)
                .multilineTextAlignment(.center)
                .frame(maxWidth: .infinity)
        }
    }
}

struct GuidePage: View {
    @Environment(\.console) private var chosenConsole

    var body: some View {
        let look = chosenConsole.look
        let console = look.shortName
        SubPage(title: tr(.guideTitle)) {
            step(tr(.guide1Title), tr(.guide1Body), .idle)
            step(tr(.guide2Title), tr(.guide2Body(console)), .waitingConsole)
            step(tr(.guide3Title(console)), tr(.guide3Body(console)), .transferred)
            SectionLabel(text: tr(.guideOnline))
            RowGroup { hint(.check, tr(.guideSubscription(look.subscription)), first: true) }
            SectionLabel(text: tr(.guideTrouble(console)))
            RowGroup {
                hint(.check, tr(.guideTroubleOpen), first: true)
                hint(.check, tr(.guideTroubleWifi(console)))
                hint(.check, tr(.guideTroublePermission))
                hint(.check, tr(.guideTroubleVpn))
                hint(.check, tr(.guideTroubleWait))
                hint(.check, tr(.guideTroubleVersion(console, look.minecraft)))
            }
            SectionLabel(text: tr(.listTitle))
            RowGroup { hint(.pencil, tr(.guideMoreEdit), first: true) }
        }
    }

    private func step(_ title: String, _ text: String, _ stage: Stage) -> some View {
        RowGroup {
            BridgeScene(stage: stage, frame: .card)
            VStack(alignment: .leading, spacing: 4) {
                Text(title).type(.titleMedium).accessibilityAddTraits(.isHeader)
                Text(text).type(.bodyMedium, Night.textSoft)
            }
            .padding(16)
        }
    }

    private func hint(_ icon: Icon, _ text: String, first: Bool = false) -> some View {
        Row(title: text, first: first) { icon.view(18, Night.grass) }
    }
}

struct LogPage: View {
    let lines: [String]
    @State private var copied = false

    var body: some View {
        let text = lines.joined(separator: "\n")
        SubPage(title: tr(.logTitle)) {
            Text(.logPrivacy)
                .type(.bodyMedium, Night.textSoft)
                .padding(.horizontal, 6)
            if !lines.isEmpty {
                HStack(spacing: 10) {
                    SoftButton(text: copied ? tr(.logCopied) : tr(.logCopy), wide: true) {
                        UIPasteboard.general.string = text
                        copied = true
                    }
                    ShareLink(item: text) { SoftLabel(text: tr(.logShare), tint: Night.lantern, wide: true) }.buttonStyle(PressStyle())
                }
                .padding(.top, 16)
            }
            Text(lines.isEmpty ? tr(.logEmpty) : text)
                .type(.log, Night.textSoft)
                .textSelection(.enabled)
                .padding(16)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(Night.slot, in: .rect(cornerRadius: 22))
                .padding(.top, 16)
        }
        .task(id: copied) {
            guard copied, (try? await Task.sleep(for: .seconds(2))) != nil else { return }
            copied = false
        }
    }
}
