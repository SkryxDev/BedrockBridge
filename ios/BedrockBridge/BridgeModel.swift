import SwiftUI

/// How far the console's journey has got.
enum Stage: Int, Comparable {
    case idle, startFailed, contacting, serverDown, waitingConsole, consoleFound, joining, joinFailed, transferred

    static func < (left: Stage, right: Stage) -> Bool { left.rawValue < right.rawValue }

    var serverReached: Bool { self > .serverDown }
    var consoleReached: Bool { self > .waitingConsole }
}

struct BridgeState: Equatable {
    var running = false
    var address = ""
    var server: ServerInfo?
    var console: String?
    var joining = false
    var transferred = false
    var error: String?
    /// The permission for the local network is missing.
    var blocked = false

    var stage: Stage {
        if !running { return error == nil ? .idle : .startFailed }
        if joining { return .joining }
        if server == nil { return error == nil ? .contacting : .serverDown }
        if error != nil { return .joinFailed }
        if transferred { return .transferred }
        return console == nil ? .waitingConsole : .consoleFound
    }
}

/// Turns the Rust core on and off and keeps track of what it reports.
@MainActor
@Observable
final class BridgeModel {
    private(set) var state = BridgeState() {
        didSet { if state.stage != oldValue.stage { reached(state.stage) } }
    }
    private(set) var log: [String] = []

    @ObservationIgnored private let settings: AppSettings
    @ObservationIgnored private var bridge: Bridge?
    @ObservationIgnored private var listening: Task<Void, Never>?
    /// Starts and stops one at a time: the port must be freed before reopening it.
    @ObservationIgnored private var turn: Task<Void, Never>?
    @ObservationIgnored private var stopping: Task<Void, Never>?
    @ObservationIgnored private var paused = false
    @ObservationIgnored private var background = UIBackgroundTaskIdentifier.invalid

    init(settings: AppSettings) { self.settings = settings }

    func start(_ address: String) {
        close()
        paused = false
        log = []
        DeviceReport.lines.forEach(record)
        state = BridgeState(running: true, address: address)
        // The phone would go to sleep while the user looks at the console.
        UIApplication.shared.isIdleTimerDisabled = true
        open()
    }

    func stop() {
        if state.running {
            record("Stopped")
            close()
        }
        settle(BridgeState())
    }

    // MARK: Foreground and background

    /// iOS suspends apps in the background: hold on while it grants time, then start again on return.
    func moved(to phase: ScenePhase) {
        switch phase {
        case .background where state.running && background == .invalid:
            background = UIApplication.shared.beginBackgroundTask { [weak self] in
                MainActor.assumeIsolated { self?.pause() }
            }
        case .active:
            endBackground()
            if paused {
                paused = false
                record("App reopened, resuming")
                open()
            } else if state.blocked {
                // The permission may have just arrived: only trying again tells.
                state.blocked = false
                close()
                open()
            }
        default:
            break
        }
    }

    private func pause() {
        if state.running {
            paused = true
            record("App in the background, iOS is suspending it")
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

    // MARK: The core

    private func open() {
        let address = state.address
        let (relay, messages) = Relay.make()
        listening = Task { [weak self] in
            for await message in messages { self?.receive(message) }
        }
        queue { [weak self] in
            let result = await offMain { Result { try Bridge.start(servers: [address], sweep: true, listener: relay) } }
            guard let self else { return }
            switch result {
            case .success(let bridge):
                self.bridge = bridge
                if state.running { record("Listening for \(address)") }
            case .failure(let failure) where state.running && state.address == address:
                record("Error: \(failure.explanation)")
                settle(BridgeState(error: failure.explanation))
            case .failure:
                break
            }
        }
    }

    private func close() {
        listening?.cancel()
        listening = nil
        queue { [weak self] in
            guard let bridge = self?.bridge else { return }
            self?.bridge = nil
            await offMain { bridge.stop() }
        }
    }

    private func queue(_ work: @escaping @MainActor () async -> Void) {
        let previous = turn
        turn = Task {
            await previous?.value
            await work()
        }
    }

    /// The bridge is no longer up.
    private func settle(_ end: BridgeState) {
        paused = false
        state = end
        UIApplication.shared.isIdleTimerDisabled = false
    }

    private func receive(_ message: Relay.Message) {
        switch message {
        case .log(let line): record(line)
        case .event(let event): receive(event)
        }
    }

    private func receive(_ event: BridgeEvent) {
        // A single change per event: passing states would make the phone buzz for nothing.
        var next = state
        switch event {
        case .serverOnline(let address, let info):
            record("\(address): “\(info.name)” \(info.version), \(info.players)/\(info.maxPlayers), HTTPS \(info.secure ? "yes" : "no")")
            next.server = info
            next.error = nil
        case .serverOffline(let address, let message):
            record("\(address): \(message)")
            next.server = nil
            next.error = message
        case .consoleFound(let address):
            record("Console found: \(address)")
            next.console = address
        case .joining(_, let console):
            record("\(console) is joining")
            next.console = console
            next.joining = true
            next.transferred = false
            next.error = nil
        case .transferred(let address, let console):
            record("\(console) transferred to \(address)")
            next.joining = false
            next.transferred = true
        case .joinFailed(_, let console, let message):
            record("\(console) did not get in: \(message)")
            next.joining = false
            next.error = message
        case .localNetworkBlocked:
            record("The system is blocking the local network")
            next.blocked = true
        }
        state = next
    }

    /// Whoever is watching the television feels the steps in their hand.
    private func reached(_ stage: Stage) {
        stopping?.cancel()
        if settings.vibration {
            switch stage {
            case .waitingConsole, .consoleFound: UIImpactFeedbackGenerator(style: .medium).impactOccurred()
            case .transferred: UINotificationFeedbackGenerator().notificationOccurred(.success)
            default: break
            }
        }
        if stage == .transferred && settings.stopsByItself {
            stopping = Task { [weak self] in
                guard (try? await Task.sleep(for: .seconds(60))) != nil else { return }
                self?.record("Stopped by itself")
                self?.stop()
            }
        }
    }

    // MARK: Log

    private func record(_ line: String) {
        // The periodic checks repeat the same lines: one is enough.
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

/// Carries the core's messages, which arrive from its threads, to the model without changing their order.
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
