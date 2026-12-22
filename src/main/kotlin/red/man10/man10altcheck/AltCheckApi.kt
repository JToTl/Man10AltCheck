package red.man10.man10altcheck

import org.bukkit.entity.Player
import java.sql.SQLException
import java.util.UUID
import java.util.concurrent.CompletableFuture

/**
 * Obtain through Bukkit's ServicesManager after Man10AltCheck has enabled.
 * Results include the queried UUID when it has matching IP history, without duplicates.
 * Shared IPs indicate candidates, not proof of common ownership.
 */
interface AltCheckApi {
    /** Blocking database call. Call off the server thread. Database errors are not empty results. */
    @Throws(SQLException::class)
    fun getSubAccount(uuid: UUID): List<UUID>

    @Throws(SQLException::class)
    fun getSubAccount(player: Player): List<UUID> = getSubAccount(player.uniqueId)

    /** Completes exceptionally on DB failure, overload or plugin shutdown. Callbacks may run off-thread. */
    fun getSubAccountAsync(uuid: UUID): CompletableFuture<List<UUID>>

    /** Captures the UUID on the calling thread; workers never access the Player. */
    fun getSubAccountAsync(player: Player): CompletableFuture<List<UUID>> = getSubAccountAsync(player.uniqueId)
}
