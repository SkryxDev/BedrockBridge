import Foundation

/// A server in the list. The address, always with its port, identifies it.
struct SavedServer: Codable, Hashable, Identifiable {
    var address: String
    /// What the server calls itself; empty if it has never answered.
    var name: String
    var scenery: Scenery
    /// The name chosen by the user, if there is one.
    var nickname = ""
    /// A photo instead of the landscape: the name of its file in `Photos`.
    var photo: String?

    var id: String { address }

    /// The port is only shown when it is not the standard one.
    var shownAddress: String { address.hasSuffix(":19132") ? String(address.dropLast(6)) : address }
    var title: String { [nickname, name, shownAddress].first { !$0.isEmpty } ?? "" }
}

extension Scenery: Codable {
    public init(from decoder: any Decoder) throws {
        let name = try decoder.singleValueContainer().decode(String.self)
        self = allScenery().first { String(describing: $0) == name } ?? .reef
    }

    public func encode(to encoder: any Encoder) throws {
        var container = encoder.singleValueContainer()
        try container.encode(String(describing: self))
    }
}

/// The servers saved on the phone, in the order they are shown.
@MainActor
@Observable
final class ServerList {
    private static let key = "servers"

    private(set) var servers: [SavedServer]

    init() {
        let data = UserDefaults.standard.data(forKey: Self.key) ?? Data()
        servers = (try? JSONDecoder().decode([SavedServer].self, from: data)) ?? []
    }

    func find(_ address: String) -> SavedServer? { servers.first { $0.address == address } }

    func add(_ server: SavedServer) { save([server] + servers.filter { $0.address != server.address }) }

    func replace(_ address: String, with server: SavedServer) {
        save(servers.map { $0.address == address ? server : $0 })
    }

    func remove(_ address: String) { save(servers.filter { $0.address != address }) }

    /// Keeps up to date the name the server gives itself.
    func heard(_ address: String, name: String) {
        guard var server = find(address), !name.isEmpty else { return }
        server.name = name
        replace(address, with: server)
    }

    private func save(_ updated: [SavedServer]) {
        guard updated != servers else { return }
        servers = updated
        UserDefaults.standard.set(try? JSONEncoder().encode(updated), forKey: Self.key)
    }
}
