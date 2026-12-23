import SwiftUI

/// A che punto è il viaggio della console.
enum Stage: Int, Comparable {
    case idle, contacting, serverDown, waitingConsole, consoleFound, joining, joinFailed, transferred

    static func < (left: Stage, right: Stage) -> Bool { left.rawValue < right.rawValue }

    var serverReached: Bool { self > .serverDown }
    var consoleReached: Bool { self > .waitingConsole }
}

/// Tiene insieme il core Rust e ciò che la schermata mostra.
@MainActor
@Observable
final class BridgeModel {
    private(set) var running = false
    private(set) var announced = ""
    private(set) var server: ServerInfo?
    private(set) var error: String?
    private(set) var networkBlocked = false
    private(set) var log: [String] = []
    let history = ServerHistory()

    private var consoleFound = false
    private var joining = false
    private var transferred = false

    @ObservationIgnored private var bridge: Bridge?
    @ObservationIgnored private var listening: Task<Void, Never>?
    /// Avvii e arresti uno alla volta: la porta va liberata prima di riaprirla.
    @ObservationIgnored private var turn: Task<Void, Never>?
    @ObservationIgnored private var paused = false
    @ObservationIgnored private var background = UIBackgroundTaskIdentifier.invalid

    var stage: Stage {
        if !running { return .idle }
        if joining { return .joining }
        if server == nil { return error == nil ? .contacting : .serverDown }
        if error != nil { return .joinFailed }
        if transferred { return .transferred }
        return consoleFound ? .consoleFound : .waitingConsole
    }

    func start(_ address: String) {
        reset()
        log = []
        announced = address
        running = true
        // Il telefono si spegnerebbe mentre si guarda la console.
        UIApplication.shared.isIdleTimerDisabled = true
        DeviceReport.lines.forEach(record)
        open()
    }

    func stop() {
        guard running else { return }
        record("Fermato")
        reset()
        close()
    }

    /// iOS sospende le app in secondo piano: si resiste finché concede tempo, poi si riparte al ritorno.
    func moved(to phase: ScenePhase) {
        switch phase {
        case .background where running && background == .invalid:
            background = UIApplication.shared.beginBackgroundTask { [weak self] in
                MainActor.assumeIsolated { self?.pause() }
            }
        case .active:
            endBackground()
            if paused {
                paused = false
                record("App riaperta, riprendo")
                open()
            }
        default:
            break
        }
    }

    private func pause() {
        if running {
            paused = true
            record("App in secondo piano, iOS la sospende")
            bridge?.stop()
            bridge = nil
        }
        endBackground()
    }

    private func endBackground() {
        guard background != .invalid else { return }
        UIApplication.shared.endBackgroundTask(background)
        background = .invalid
    }

    private func reset() {
        running = false
        paused = false
        server = nil
        error = nil
        networkBlocked = false
        consoleFound = false
        joining = false
        transferred = false
        UIApplication.shared.isIdleTimerDisabled = false
    }

    private func open() {
        let address = announced
        let (relay, messages) = Relay.make()
        listening?.cancel()
        listening = Task { [weak self] in
            for await message in messages { self?.receive(message) }
        }
        queue { [weak self] in
            let result = await Task.detached { Result { try Bridge.start(servers: [address], sweep: true, listener: relay) } }.value
            guard let self else { return }
            switch result {
            case .success(let bridge):
                self.bridge = bridge
                record("In ascolto per \(address)")
            case .failure(let failure):
                let message = failure.explanation
                record("Errore: \(message)")
                reset()
                error = message
            }
        }
    }

    private func close() {
        listening?.cancel()
        listening = nil
        queue { [weak self] in
            guard let bridge = self?.bridge else { return }
            self?.bridge = nil
            await Task.detached { bridge.stop() }.value
        }
    }

    private func queue(_ work: @escaping @MainActor () async -> Void) {
        let previous = turn
        turn = Task {
            await previous?.value
            await work()
        }
    }

    private func receive(_ message: Relay.Message) {
        switch message {
        case .log(let line): record(line)
        case .event(let event): receive(event)
        }
    }

    private func receive(_ event: BridgeEvent) {
        switch event {
        case .serverOnline(let address, let info):
            record("\(address): «\(info.name)» \(info.version), \(info.players)/\(info.maxPlayers), HTTPS \(info.secure ? "sì" : "no")")
            server = info
            error = nil
            history.remember(SavedServer(address: address, name: info.name))
        case .serverOffline(let address, let message):
            record("\(address): \(message)")
            server = nil
            error = message
        case .consoleFound(let address):
            record("Console trovata: \(address)")
            consoleFound = true
        case .joining(_, let console):
            record("\(console) sta entrando")
            consoleFound = true
            joining = true
            transferred = false
            error = nil
        case .transferred(let address, let console):
            record("\(console) trasferita a \(address)")
            joining = false
            transferred = true
        case .joinFailed(_, let console, let message):
            record("\(console) non è entrata: \(message)")
            joining = false
            error = message
        case .localNetworkBlocked:
            record("Il sistema blocca la rete locale")
            networkBlocked = true
        }
    }

    private func record(_ line: String) {
        // I controlli periodici ripetono le stesse righe: ne basta una.
        if log.last?.hasSuffix("  \(line)") == true { return }
        log.append("\(Date.now.formatted(Self.clock))  \(line)")
        if log.count > 600 { log.removeFirst(log.count - 600) }
    }

    private static let clock = Date.VerbatimFormatStyle(
        format: "\(hour: .twoDigits(clock: .twentyFourHour, hourCycle: .zeroBased)):\(minute: .twoDigits):\(second: .twoDigits).\(secondFraction: .fractional(3))",
        timeZone: .current,
        calendar: .current
    )
}

/// Porta i messaggi del core, che arrivano dai suoi thread, al modello senza cambiarne l'ordine.
private final class Relay: BridgeListener {
    enum Message: Sendable {
        case event(BridgeEvent)
        case log(String)
    }

    private let output: AsyncStream<Message>.Continuation

    private init(_ output: AsyncStream<Message>.Continuation) {
        self.output = output
    }

    static func make() -> (Relay, AsyncStream<Message>) {
        let (stream, output) = AsyncStream.makeStream(of: Message.self)
        return (Relay(output), stream)
    }

    func onEvent(event: BridgeEvent) { output.yield(.event(event)) }
    func onLog(line: String) { output.yield(.log(line)) }
}

extension Error {
    /// I messaggi del core sono già scritti per le persone.
    var explanation: String {
        if case BridgeError.Failed(let message) = self { return message }
        return localizedDescription
    }
}
