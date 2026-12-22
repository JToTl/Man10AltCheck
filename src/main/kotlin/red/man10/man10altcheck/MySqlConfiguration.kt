package red.man10.man10altcheck

import org.bukkit.configuration.ConfigurationSection

internal fun readMysqlPort(config: ConfigurationSection): Int {
    val port = config.getString("mysql.port", "3306")?.toIntOrNull()
    require(port != null && port in 1..65535) { "mysql.port must be an integer between 1 and 65535" }
    return port
}
