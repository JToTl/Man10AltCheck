package red.man10.man10altcheck

import java.sql.Connection
import java.sql.SQLException
import java.util.UUID

/** Each operation owns its connection, statement and result set. No schema or data writes. */
internal class JdbcAltCheckRepository(private val connect: () -> Connection) {
    fun getSubAccount(uuid: UUID): List<UUID> = connect().use { connection ->
        connection.prepareStatement(
            """SELECT DISTINCT uuid FROM connection_log
               WHERE ip IN (SELECT ip FROM connection_log WHERE uuid = ?)
               ORDER BY uuid"""
        ).use { statement ->
            statement.queryTimeout = 15
            statement.setString(1, uuid.toString())
            statement.executeQuery().use { rows ->
                buildList {
                    while (rows.next()) add(readUuid(rows.getString("uuid")))
                }
            }
        }
    }

    fun findUuid(name: String): UUID? = connect().use { connection ->
        connection.prepareStatement("SELECT uuid FROM player_data WHERE mcid = ?").use { statement ->
            statement.queryTimeout = 15
            statement.setString(1, name)
            statement.executeQuery().use { rows ->
                if (rows.next()) readUuid(rows.getString("uuid")) else null
            }
        }
    }

    private fun readUuid(value: String?): UUID = try {
        UUID.fromString(value ?: throw IllegalArgumentException("null UUID"))
    } catch (error: IllegalArgumentException) {
        throw SQLException("Invalid UUID in existing player history", error)
    }
}
