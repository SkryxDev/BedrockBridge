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

extension SavedServer {
    /// Must understand what every earlier version wrote: only the address is essential.
    init(from decoder: any Decoder) throws {
        let fields = try decoder.container(keyedBy: CodingKeys.self)
        address = try fields.decode(String.self, forKey: .address)
        name = (try? fields.decode(String.self, forKey: .name)) ?? ""
        scenery = (try? fields.decode(Scenery.self, forKey: .scenery)) ?? chooseScenery(name: name, address: address, used: [])
        nickname = (try? fields.decode(String.self, forKey: .nickname)) ?? ""
        photo = try? fields.decode(String.self, forKey: .photo)
    }
}

/// A server that cannot be read does not take the others with it.
private struct Readable: Decodable {
    let server: SavedServer?

    init(from decoder: any Decoder) { server = try? SavedServer(from: decoder) }
}

extension Scenery: Codable {
    public init(from decoder: any Decoder) throws {
        let container = try decoder.singleValueContainer()
        let name = try container.decode(String.self)
        guard let known = allScenery().first(where: { String(describing: $0) == name }) else {
            throw DecodingError.dataCorruptedError(in: container, debugDescription: "No landscape is called \(name)")
        }
        self = known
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
    @ObservationIgnored private let phone: UserDefaults

    init(_ phone: UserDefaults = .standard) {
        self.phone = phone
        let read = phone.data(forKey: Self.key).flatMap { try? JSONDecoder().decode([Readable].self, from: $0) } ?? []
        var seen = Set<String>()
        servers = read.compactMap(\.server).filter { seen.insert($0.address).inserted }
    }

    func find(_ address: String) -> SavedServer? { servers.first { $0.address == address } }

    func add(_ server: SavedServer) { save([server] + servers.filter { $0.address != server.address }) }

    func replace(_ address: String, with server: SavedServer) {
        save(servers.map { $0.address == address ? server : $0 })
    }

    func remove(_ address: String) { save(servers.filter { $0.address != address }) }

    /// Puts a server in the place of another one, which makes room.
    func move(_ address: String, to place: String) {
        guard let from = servers.firstIndex(where: { $0.address == address }),
              let to = servers.firstIndex(where: { $0.address == place })
        else { return }
        var moved = servers
        moved.insert(moved.remove(at: from), at: to)
        save(moved)
    }

    /// Keeps up to date the name the server gives itself.
    func heard(_ address: String, name: String) {
        guard var server = find(address), !name.isEmpty else { return }
        server.name = name
        replace(address, with: server)
    }

    private func save(_ updated: [SavedServer]) {
        guard updated != servers else { return }
        servers = updated
        phone.set(try? JSONEncoder().encode(updated), forKey: Self.key)
    }
}
