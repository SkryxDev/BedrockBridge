package dev.skryx.bedrockbridge

import org.junit.Assert.assertEquals
import org.junit.Test
import uniffi.bridge_ffi.Scenery

/** Whatever version wrote the list, updating the app must not lose any of it. */
class ServerListTest {
    private fun reopen(saved: String) =
        ServerList(FakePreferences(mutableMapOf("servers" to saved))) { _, _, _ -> Scenery.SNOW }.servers

    @Test
    fun `reads the list of version 0_1_0`() {
        val list = reopen("""[{"address":"coral.net:19132","name":"Coral"},{"address":"home.net:19140","name":""}]""")
        assertEquals(
            listOf(SavedServer("coral.net:19132", "Coral", Scenery.SNOW), SavedServer("home.net:19140", "", Scenery.SNOW)),
            list,
        )
    }

    @Test
    fun `reads the list of version 0_2_1`() {
        val list = reopen(
            """[{"address":"coral.net:19132","name":"Coral","scenery":"REEF","nickname":"Friends","photo":"a.jpg"},
            {"address":"home.net:19140","name":"Home","scenery":"COTTAGE","nickname":""}]""",
        )
        assertEquals(
            listOf(
                SavedServer("coral.net:19132", "Coral", Scenery.REEF, "Friends", "a.jpg"),
                SavedServer("home.net:19140", "Home", Scenery.COTTAGE),
            ),
            list,
        )
    }

    @Test
    fun `one unreadable server does not lose the others`() {
        val list = reopen(
            """[null,{"name":"No address"},{"address":"a.net:19132"},7,{"address":"a.net:19132","name":"Twice"},
            {"address":"b.net:19132","scenery":"FROM_THE_FUTURE","colour":{"r":1}}]""",
        )
        assertEquals(listOf("a.net:19132", "b.net:19132"), list.map(SavedServer::address))
        assertEquals(Scenery.SNOW, list.last().scenery)
        assertEquals(emptyList<SavedServer>(), reopen("not a list"))
    }

    @Test
    fun `a server takes the place of another`() {
        val phone = FakePreferences()
        val list = ServerList(phone) { _, _, _ -> Scenery.SNOW }
        for (name in listOf("d", "c", "b", "a")) list.add(SavedServer(name, "", Scenery.REEF))
        list.move("a", "c")
        assertEquals(listOf("b", "c", "a", "d"), list.servers.map(SavedServer::address))
        list.move("d", "b")
        list.move("d", "missing")
        assertEquals(listOf("d", "b", "c", "a"), reopen(phone.saved.getValue("servers").toString()).map(SavedServer::address))
    }

    @Test
    fun `what is saved comes back the same`() {
        val phone = FakePreferences()
        val list = ServerList(phone) { _, _, _ -> error("every landscape is saved") }
        for (scenery in Scenery.entries) {
            list.add(SavedServer("${scenery.name}.net:19132", "Name", scenery, "Mine «è»", "photo.jpg"))
        }
        list.remove("REEF.net:19132")
        list.heard("SNOW.net:19132", "New name")
        assertEquals(Scenery.entries.size - 1, list.servers.size)
        assertEquals(list.servers, ServerList(FakePreferences(phone.saved)).servers)
    }
}
