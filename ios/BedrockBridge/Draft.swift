import Foundation

/// A server while it is being added or edited.
@MainActor
@Observable
final class Draft {
    let original: SavedServer?
    var host: String
    var port: String
    var nickname: String
    private(set) var scenery: Scenery
    private(set) var photo: String?

    /// The result of checking the address typed so far; nil if it is not an address yet.
    private(set) var check: ServerCheck?

    /// Why the address is not valid, and the text it refers to: it holds until that changes.
    private var rejected: (typed: String, reason: String)?

    @ObservationIgnored private let others: [SavedServer]
    @ObservationIgnored private var sceneryChosen: Bool
    private var taken: [Scenery] { others.map(\.scenery) }

    init(_ original: SavedServer?, others: [SavedServer]) {
        self.original = original
        self.others = others
        let parts = original.map { splitAddress(address: $0.address) }
        host = parts?.host ?? ""
        port = parts?.port ?? ""
        nickname = original?.nickname ?? ""
        scenery = original?.scenery ?? chooseScenery(name: "", address: "", used: others.map(\.scenery))
        photo = original?.photo
        sceneryChosen = original != nil
    }

    var typed: String { "\(host)|\(port)" }

    var error: String? { rejected?.typed == typed ? rejected?.reason : nil }

    var name: String {
        if case .online(let info) = check { return info.name }
        return original.flatMap { $0.address == address ? $0.name : nil } ?? ""
    }

    func choose(_ scenery: Scenery) {
        sceneryChosen = true
        self.scenery = scenery
        photo = nil
    }

    func choose(photo: String) { self.photo = photo }

    /// Asks the server just typed for its name. To be called again at every change.
    func look() async {
        check = nil
        guard let address, (try? await Task.sleep(for: .milliseconds(600))) != nil, address.contains(".") else { return }
        check = .running
        let answer = await askServer(address)
        if Task.isCancelled { return }
        check = answer
        if case .online(let info) = answer, !sceneryChosen {
            scenery = chooseScenery(name: info.name, address: address, used: taken)
        }
    }

    /// “home.net:19140” typed entirely in the first field must be split into the two.
    func splitHost() {
        let text = host.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let colon = text.firstIndex(of: ":"), UInt16(text[text.index(after: colon)...]) != nil,
              let whole = try? joinAddress(host: text, port: "")
        else { return }
        let parts = splitAddress(address: whole)
        host = parts.host
        port = parts.port
    }

    /// The server to save, or nil if the address is not valid: then `error` says why.
    func finish() -> SavedServer? {
        splitHost()
        let address: String
        do {
            address = try joinAddress(host: host, port: port)
        } catch {
            rejected = (typed, error.explanation)
            return nil
        }
        if others.contains(where: { $0.address == address }) {
            rejected = (typed, tr(.addAlreadyThere))
            return nil
        }
        return SavedServer(
            address: address,
            name: name,
            scenery: sceneryChosen ? scenery : chooseScenery(name: name, address: address, used: taken),
            nickname: nickname.trimmingCharacters(in: .whitespacesAndNewlines),
            photo: photo
        )
    }

    private var address: String? { try? joinAddress(host: host, port: port) }
}
