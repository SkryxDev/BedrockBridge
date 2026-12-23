import Foundation

struct SavedServer: Codable, Hashable, Identifiable {
    let address: String
    let name: String
    var id: String { address }
}

/// Gli ultimi server che hanno risposto, dal più recente.
@MainActor
@Observable
final class ServerHistory {
    private static let key = "servers"
    private static let limit = 5

    private(set) var servers: [SavedServer]

    init() {
        let data = UserDefaults.standard.data(forKey: Self.key) ?? Data()
        servers = (try? JSONDecoder().decode([SavedServer].self, from: data)) ?? []
    }

    func remember(_ server: SavedServer) {
        save(Array(([server] + servers.filter { $0.address != server.address }).prefix(Self.limit)))
    }

    func forget(_ server: SavedServer) {
        save(servers.filter { $0 != server })
    }

    private func save(_ updated: [SavedServer]) {
        guard updated != servers else { return }
        servers = updated
        UserDefaults.standard.set(try? JSONEncoder().encode(updated), forKey: Self.key)
    }
}
