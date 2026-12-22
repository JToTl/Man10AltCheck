package red.man10.man10altcheck

import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class MySqlConfigurationTest {
    private fun config(port: String): YamlConfiguration = YamlConfiguration().apply {
        loadFromString("mysql:\n  port: $port\n")
    }

    @Test fun `existing numeric and quoted ports are preserved`() {
        assertEquals(3307, readMysqlPort(config("3307")))
        assertEquals(3307, readMysqlPort(config("'3307'")))
        assertEquals(3306, readMysqlPort(YamlConfiguration()))
    }

    @Test fun `invalid ports fail rather than connect to a different server`() {
        for (value in listOf("'invalid'", "0", "65536", "3307.5")) {
            assertThrows(IllegalArgumentException::class.java) { readMysqlPort(config(value)) }
        }
    }
}
