import Foundation
import Testing
@testable import BedrockBridge

/// Whatever version wrote the list, updating the app must not lose any of it.
@MainActor
struct ServerListTests {
    private let phone = UserDefaults(suiteName: "test-\(UUID().uuidString)")!

    private func reopen(_ saved: String) -> [SavedServer] {
        phone.set(Data(saved.utf8), forKey: "servers")
        return ServerList(phone).servers
    }

    @Test func readsTheListOfVersion021() {
        let list = reopen("""
        [{"address":"coral.net:19132","name":"Coral","scenery":"reef","nickname":"Friends","photo":"a.jpg"},
        {"address":"home.net:19140","name":"Home","scenery":"cottage","nickname":""}]
        """)
        #expect(list == [
            SavedServer(address: "coral.net:19132", name: "Coral", scenery: .reef, nickname: "Friends", photo: "a.jpg"),
            SavedServer(address: "home.net:19140", name: "Home", scenery: .cottage),
        ])
    }

    @Test func missingFieldsDoNotLoseTheServer() {
        let list = reopen(#"[{"address":"coral.net:19132"},{"address":"b.net:19132","name":"Coral","scenery":"fromTheFuture"}]"#)
        #expect(list.map(\.address) == ["coral.net:19132", "b.net:19132"])
        #expect(list.map(\.scenery) == [.reef, .reef])
    }

    @Test func oneUnreadableServerDoesNotLoseTheOthers() {
        let list = reopen(#"[null,{"name":"No address"},{"address":"a.net:19132"},7,{"address":"a.net:19132","name":"Twice"}]"#)
        #expect(list.map(\.address) == ["a.net:19132"])
        #expect(reopen("not a list").isEmpty)
    }

    @Test func aServerTakesThePlaceOfAnother() {
        let list = ServerList(phone)
        for name in ["d", "c", "b", "a"] { list.add(SavedServer(address: name, name: "", scenery: .reef)) }
        list.move("a", to: "c")
        #expect(list.servers.map(\.address) == ["b", "c", "a", "d"])
        list.move("d", to: "b")
        list.move("d", to: "missing")
        #expect(ServerList(phone).servers.map(\.address) == ["d", "b", "c", "a"])
    }

    @Test func whatIsSavedComesBackTheSame() {
        let list = ServerList(phone)
        for (index, scenery) in allScenery().enumerated() {
            list.add(SavedServer(address: "\(index).net:19132", name: "Name", scenery: scenery, nickname: "Mine «è»", photo: "photo.jpg"))
        }
        list.remove("0.net:19132")
        list.heard("1.net:19132", name: "New name")
        #expect(list.servers.count == allScenery().count - 1)
        #expect(ServerList(phone).servers == list.servers)
    }
}
