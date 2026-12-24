import SwiftUI

/// Half a screen that rises after play: the bridge being built and how far we are.
struct PlayPanel: View {
    @Environment(\.dynamicTypeSize) private var textSize
    let open: Bool
    let state: BridgeState
    /// What the user calls the server.
    let title: String
    let notice: NetworkNotice?
    let onHide: () -> Void
    let onStop: () -> Void

    @Environment(\.animations) private var animations
    @Environment(\.openURL) private var openURL
    @Environment(\.console) private var chosenConsole
    private var console: String { chosenConsole.look.shortName }

    var body: some View {
        BottomPanel(visible: open, onDismiss: onHide) {
            VStack(alignment: .leading, spacing: 0) {
                BridgeScene(stage: state.blocked ? .idle : state.stage, frame: .panel)
                    .overlay(alignment: .top) { PanelHandle() }
                VStack(alignment: .leading, spacing: 0) {
                    words
                    if let notice, !state.blocked {
                        Text(notice == .noWifi
                            ? tr(.networkNone(console))
                            : tr(.networkVpn(console)))
                            .type(.bodySmall, Night.lanternLight)
                            .padding(14)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(Night.onLantern, in: .rect(cornerRadius: 16))
                            .padding(.bottom, 14)
                    }
                    Steps(stage: state.blocked ? .idle : state.stage)
                }
                .padding(.horizontal, 16)
                .padding(.top, 12)
            }
            .animation(animations ? .snappy : nil, value: state)
        }
        .onChange(of: state.stage) {
            if open { AccessibilityNotification.Announcement("\(told.head). \(told.body)").post() }
        }
    }

    private var words: some View {
        let told = told
        let done = state.stage == .transferred || state.stage == .startFailed
        let waiting = [.waitingConsole, .consoleFound, .joinFailed].contains(state.stage)
        return VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 12) {
                Text(told.head).type(.titleLarge)
                    .lineLimit(textSize.isAccessibilitySize ? 4 : 2)
                    .contentTransition(.opacity)
                    .accessibilityAddTraits(.isHeader)
                    .frame(maxWidth: .infinity, alignment: .leading)
                if state.blocked {
                    SoftButton(text: tr(.settingsTitle)) {
                        if let page = URL(string: UIApplication.openSettingsURLString) { openURL(page) }
                    }
                } else {
                    SoftButton(text: done ? tr(.close) : tr(.stop), action: onStop)
                }
            }
            Text(told.body).type(.bodyMedium, Night.textSoft)
                .lineLimit(2...)
                .contentTransition(.opacity)
                .frame(maxWidth: .infinity, alignment: .leading)
            if waiting && !state.blocked && state.server?.secure == false {
                Text(.serverInsecure(console))
                    .type(.bodySmall, Night.lantern)
            }
        }
        .fixedSize(horizontal: false, vertical: true)
        .padding(.bottom, 14)
    }

    private var told: (head: String, body: String) {
        if state.blocked {
            return (tr(.permissionTitle), tr(.permissionDenied(console)))
        }
        let detail = state.error?.asSentence ?? ""
        // Among the LAN games the server appears under the name it gave itself, not the one chosen in the app.
        let inGame = state.server?.name ?? title
        return switch state.stage {
        case .idle: ("", "")
        case .startFailed: (tr(.startFailedTitle), detail)
        case .contacting: (tr(.contactingTitle), tr(.contactingBody))
        case .serverDown: (tr(.downTitle), tr(.downBody(detail)))
        case .waitingConsole: (tr(.waitingTitle(console)), tr(.waitingBody(inGame)))
        case .consoleFound: (tr(.foundTitle(console)), tr(.foundBody(inGame)))
        case .joining: (tr(.joiningTitle(console)), tr(.joiningBody))
        case .joinFailed: (tr(.failedTitle(console)), tr(.failedBody(detail, console)))
        case .transferred: (tr(.transferredTitle(title, console)), tr(.transferredBody))
        }
    }
}

private struct Steps: View {
    let stage: Stage
    @Environment(\.console) private var chosenConsole
    @Environment(\.dynamicTypeSize) private var textSize

    private enum Step {
        case later, now, done, wrong

        var color: Color {
            switch self {
            case .later: Night.hint
            case .now: Night.lantern
            case .done: Night.grass
            case .wrong: Night.alarm
            }
        }
    }

    var body: some View {
        // With the text this large, three boxes side by side no longer fit.
        let layout = textSize.isAccessibilitySize ? AnyLayout(VStackLayout(spacing: 8)) : AnyLayout(HStackLayout(spacing: 8))
        layout {
            box(Glyphs.server, tr(.stepServer), server)
            box(chosenConsole.look.icon, chosenConsole.look.shortName, console)
            box(Glyphs.pad, tr(.stepGame), game)
        }
        .fixedSize(horizontal: false, vertical: true)
    }

    private var server: (Step, String) {
        switch stage {
        case .idle, .startFailed: (.later, tr(.stepLater))
        case .contacting: (.now, tr(.stepServerCalling))
        case .serverDown: (.wrong, tr(.stepServerDown))
        default: (.done, tr(.stepServerOn))
        }
    }

    private var console: (Step, String) {
        if stage < .waitingConsole { return (.later, tr(.stepLater)) }
        return stage == .waitingConsole ? (.now, tr(.stepConsoleSearching)) : (.done, tr(.stepConsoleFound))
    }

    private var game: (Step, String) {
        switch stage {
        case .consoleFound: (.now, tr(.stepGameChoose))
        case .joining: (.now, tr(.stepGameJoining))
        case .joinFailed: (.wrong, tr(.stepGameFailed))
        case .transferred: (.done, tr(.stepGameDone))
        default: (.later, tr(.stepGameLater))
        }
    }

    private func box(_ icon: [String], _ name: String, _ progress: (step: Step, detail: String)) -> some View {
        let (step, detail) = progress
        let marked = step == .now || step == .wrong
        let stacked = textSize.isAccessibilitySize
        let words = Group {
            Text(name).type(.labelSmall, step == .later ? Night.hint : Night.text)
            Text(detail).type(.step, step.color)
        }
        return Group {
            if stacked {
                HStack(spacing: 14) {
                    PixelIcon(rows: icon, color: step.color).frame(width: 32, height: 20)
                    VStack(alignment: .leading, spacing: 0) { words }
                }
                .padding(.horizontal, 12)
            } else {
                VStack(spacing: 0) {
                    PixelIcon(rows: icon, color: step.color).frame(height: 20).padding(.bottom, 3)
                    words
                }
                .multilineTextAlignment(.center)
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 11)
        .frame(maxWidth: .infinity, minHeight: stacked ? nil : 80, maxHeight: .infinity, alignment: stacked ? .leading : .top)
        .background(Night.panel, in: .rect(cornerRadius: 18))
        .overlay {
            RoundedRectangle(cornerRadius: 18).strokeBorder(marked ? step.color : Night.line, lineWidth: marked ? 2 : 1)
        }
        .accessibilityElement(children: .combine)
    }
}
