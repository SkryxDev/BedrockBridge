import SwiftUI

struct BridgeScreen: View {
    let model: BridgeModel
    @AppStorage("address") private var address = ""
    /// L'ultimo indirizzo rifiutato e il perché: vale finché il testo non cambia.
    @State private var rejected: (input: String, reason: String)?
    @State private var scrolled = false
    @FocusState private var editing: Bool

    var body: some View {
        GeometryReader { screen in
            let size = screen.size, inset = screen.safeAreaInsets
            if size.width > size.height && size.width >= 600 {
                HStack(alignment: .top, spacing: 0) {
                    let half = (size.width + inset.leading + inset.trailing) / 2
                    BridgeScene(stage: model.stage, width: half, inset: inset.top)
                        .frame(maxHeight: .infinity, alignment: .top)
                        .ignoresSafeArea()
                    ScrollView { content.padding(.top, 16) }
                        .scrollDismissesKeyboard(.interactively)
                }
                .padding(.leading, -inset.leading)
            } else {
                ScrollViewReader { reader in
                    ScrollView {
                        VStack(spacing: 0) {
                            BridgeScene(stage: model.stage, width: size.width + inset.leading + inset.trailing, inset: inset.top)
                            content
                        }
                    }
                    .ignoresSafeArea(edges: .top)
                    .scrollDismissesKeyboard(.interactively)
                    .onScrollGeometryChange(for: Bool.self) { $0.contentOffset.y > 1 } action: { _, now in scrolled = now }
                    // Con la tastiera aperta deve restare visibile anche il pulsante, non solo il campo.
                    .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardDidShowNotification)) { _ in
                        withAnimation(.snappy) { reader.scrollTo("avvia", anchor: .bottom) }
                    }
                }
                .overlay(alignment: .top) {
                    // Quando la scena scorre via, il testo non deve finire sotto l'orologio.
                    Night.sky.frame(height: inset.top).ignoresSafeArea(edges: .top).opacity(scrolled ? 1 : 0)
                }
            }
        }
        .background(Night.bedrock)
        .sensoryFeedback(trigger: model.stage) { _, stage in
            switch stage {
            case .waitingConsole, .consoleFound: .impact(weight: .light)
            case .transferred: .success
            case .joinFailed, .serverDown: .error
            default: nil
            }
        }
    }

    private var content: some View {
        VStack(alignment: .leading, spacing: 24) {
            Headline(stage: model.stage, detail: model.error, serverName: model.server?.name)
            if !model.running, let error = model.error {
                Panel(color: Night.onLantern) { Text(error.asSentence).font(.subheadline).foregroundStyle(Night.alarm) }
            }
            Notices(model: model)
            if model.running {
                VStack(spacing: 20) {
                    ServerPanel(address: model.announced, server: model.server)
                    Button("Ferma") { withAnimation(.snappy) { model.stop() } }.buttonStyle(.block(.stone))
                }
                .transition(.opacity)
            } else {
                VStack(alignment: .leading, spacing: 20) {
                    AddressSlot(text: $address, error: rejection, focus: $editing) { start(address) }
                    Button("Avvia") { start(address) }.buttonStyle(.block(.lantern)).id("avvia")
                    if !model.history.servers.isEmpty { Recent(history: model.history, onStart: start) }
                }
                .transition(.opacity)
            }
            if !model.log.isEmpty { LogView(lines: model.log) }
        }
        .frame(maxWidth: 560)
        .padding(.horizontal, 20)
        .padding(.top, 8)
        .padding(.bottom, 24)
        .frame(maxWidth: .infinity)
    }

    private var rejection: String? {
        guard let rejected, rejected.input == address else { return nil }
        return rejected.reason.asSentence
    }

    private func start(_ input: String) {
        editing = false
        do {
            let server = try normalizeAddress(input: input)
            address = server
            withAnimation(.snappy) { model.start(server) }
        } catch {
            address = input
            rejected = (input, error.explanation)
        }
    }
}

private struct Headline: View {
    let stage: Stage
    let detail: String?
    let serverName: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title)
                .font(.title.bold())
                .foregroundStyle(Night.text)
                .accessibilityAddTraits(.isHeader)
            Text(message)
                .font(.body)
                .foregroundStyle(Night.textSoft)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .id(stage)
        .transition(.opacity)
        .animation(.snappy, value: stage)
        .onChange(of: stage) { AccessibilityNotification.Announcement("\(title). \(message)").post() }
    }

    private var title: String {
        switch stage {
        case .idle: "Scegli un server"
        case .contacting: "Contatto il server"
        case .serverDown: "Il server non risponde"
        case .waitingConsole: "Ora tocca alla console"
        case .consoleFound: "Console trovata"
        case .joining: "La console sta entrando"
        case .joinFailed: "La console non è entrata"
        case .transferred: "Console mandata al server"
        }
    }

    private var message: String {
        let detail = detail?.asSentence ?? ""
        return switch stage {
        case .idle: "Comparirà tra le partite LAN della console finché non premi Ferma."
        case .contacting: "Controllo che sia acceso e raggiungibile."
        case .serverDown: "\(detail) Continuo a riprovare da solo."
        case .waitingConsole: "Apri Minecraft e vai alla lista delle partite LAN. Tieni quest'app aperta finché non sei entrato."
        case .consoleFound: "Scegli «\(serverName ?? "")» tra le partite LAN."
        case .joining: "Ancora un attimo."
        case .joinFailed: "\(detail) Riprova dalla console. Se succede ancora, manda il registro a chi ti ha dato l'app."
        case .transferred: "Se stai già giocando puoi chiudere l'app. Se la console mostra un errore, manda il registro a chi ti ha dato l'app."
        }
    }
}

private struct Notices: View {
    let model: BridgeModel
    @Environment(\.openURL) private var openURL

    var body: some View {
        if model.networkBlocked {
            Panel(color: Night.onLantern) {
                Text("Senza il permesso per la rete locale la console non può trovare il telefono.")
                    .font(.subheadline)
                    .foregroundStyle(Night.lanternLight)
                Button("Apri le impostazioni") {
                    if let url = URL(string: UIApplication.openSettingsURLString) { openURL(url) }
                }
                .buttonStyle(QuietButtonStyle())
                .padding(.leading, -10)
            }
        } else if model.running && !DeviceReport.isOnHomeNetwork {
            Panel(color: Night.onLantern) {
                Text("Il telefono non è collegato a un Wi‑Fi. Collegalo alla stessa rete della console.")
                    .font(.subheadline)
                    .foregroundStyle(Night.lanternLight)
            }
        }
    }
}

private struct ServerPanel: View {
    let address: String
    let server: ServerInfo?

    var body: some View {
        Panel {
            Text(server?.name ?? address)
                .font(.headline)
                .foregroundStyle(Night.text)
                .lineLimit(2)
            if let server {
                Text(address).font(.subheadline.monospaced()).foregroundStyle(Night.textSoft)
                HStack(spacing: 16) {
                    Text("\(server.players)/\(server.maxPlayers) in gioco").foregroundStyle(Night.grass)
                    Text("Versione \(server.version)").foregroundStyle(Night.textSoft)
                }
                .font(.subheadline)
                if !server.secure {
                    Text("Non usa HTTPS: dalla 26.70 la Xbox può rifiutarlo.")
                        .font(.subheadline)
                        .foregroundStyle(Night.lantern)
                        .padding(.top, 4)
                }
            }
        }
    }
}

private struct Recent: View {
    let history: ServerHistory
    let onStart: (String) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("Usati di recente")
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(Night.textSoft)
                .accessibilityAddTraits(.isHeader)
            ForEach(history.servers) { server in
                HStack(spacing: 0) {
                    Button { onStart(server.address) } label: {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(server.name).font(.headline).foregroundStyle(Night.text)
                            Text(server.address).font(.subheadline.monospaced()).foregroundStyle(Night.textSoft)
                        }
                        .lineLimit(1)
                        .padding(.leading, 16)
                        .padding(.vertical, 12)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .contentShape(.rect)
                    }
                    .accessibilityHint("Avvia questo server")
                    Button { withAnimation(.snappy) { history.forget(server) } } label: {
                        PixelCross().fill(Night.textSoft).frame(width: 14, height: 14)
                            .frame(width: 56, height: 56)
                            .contentShape(.rect)
                    }
                    .accessibilityLabel("Togli \(server.name) dall'elenco")
                }
                .buttonStyle(.plain)
                .background(Night.panel, in: BlockShape())
            }
        }
        .padding(.top, 8)
    }
}

private struct PixelCross: Shape {
    func path(in rect: CGRect) -> Path {
        let dot = rect.width / 7
        var path = Path()
        for step in 0..<7 {
            let y = CGFloat(step) * dot
            path.addRect(CGRect(x: y, y: y, width: dot, height: dot))
            if step != 3 { path.addRect(CGRect(x: CGFloat(6 - step) * dot, y: y, width: dot, height: dot)) }
        }
        return path
    }
}

private struct LogView: View {
    let lines: [String]
    @State private var open = false
    @State private var copied = false

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack(spacing: 0) {
                Text("Registro").font(.headline).foregroundStyle(Night.text).accessibilityAddTraits(.isHeader)
                Spacer(minLength: 8)
                Button(open ? "Nascondi" : "Mostra") { withAnimation(.snappy) { open.toggle() } }
                Button(copied ? "Copiato" : "Copia") {
                    UIPasteboard.general.string = lines.joined(separator: "\n")
                    copied = true
                }
                ShareLink("Condividi", item: lines.joined(separator: "\n")).labelStyle(.titleOnly)
            }
            .buttonStyle(QuietButtonStyle())
            // Il testo si allinea al bordo, l'area di tocco sporge.
            .padding(.trailing, -10)
            Text("Contiene l'indirizzo del server e quelli della tua rete di casa. Nessuna password.")
                .font(.subheadline)
                .foregroundStyle(Night.textSoft)
            if open {
                Panel(color: Night.slot) {
                    Text(lines.suffix(80).joined(separator: "\n"))
                        .font(.caption.monospaced())
                        .foregroundStyle(Night.textSoft)
                        .textSelection(.enabled)
                }
                .padding(.top, 8)
            }
        }
        .task(id: copied) {
            guard copied, (try? await Task.sleep(for: .seconds(2))) != nil else { return }
            copied = false
        }
    }
}

extension String {
    /// I messaggi del core sono frammenti: qui diventano frasi compiute.
    var asSentence: String {
        let start = prefix(1).uppercased() + dropFirst()
        return start.last.map(".?!".contains) == true ? start : start + "."
    }
}
