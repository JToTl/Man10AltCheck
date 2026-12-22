package red.man10.man10altcheck

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.sql.DriverManager
import java.sql.SQLException
import java.util.UUID
import java.util.concurrent.*

class AltCheckTest {
    private val a = UUID.fromString("00000000-0000-0000-0000-000000000001")
    private val b = UUID.fromString("00000000-0000-0000-0000-000000000002")
    private val c = UUID.fromString("00000000-0000-0000-0000-000000000003")

    private fun fixture(): JdbcAltCheckRepository {
        val url = "jdbc:h2:mem:${UUID.randomUUID()};MODE=MySQL;DB_CLOSE_DELAY=-1"
        DriverManager.getConnection(url).use { connection ->
            connection.createStatement().use { statement ->
                statement.execute("CREATE TABLE connection_log (uuid VARCHAR(36), mcid VARCHAR(16), ip VARCHAR(45))")
                statement.execute("CREATE TABLE player_data (uuid VARCHAR(36), mcid VARCHAR(16))")
                statement.execute("INSERT INTO connection_log VALUES ('$a','Alice','192.0.2.1'),('$a','Alice','192.0.2.1'),('$b','Bob','192.0.2.1'),('$b','Bob','192.0.2.2'),('$c','Carol','192.0.2.2')")
                statement.execute("INSERT INTO player_data VALUES ('$a','Alice'),('$b','Bob')")
            }
        }
        return JdbcAltCheckRepository { DriverManager.getConnection(url) }
    }

    @Test fun `direct shared IP includes self without duplicates or transitive matches`() {
        val repository = fixture()
        assertEquals(setOf(a, b), repository.getSubAccount(a).toSet())
        assertEquals(2, repository.getSubAccount(a).size)
        assertEquals(setOf(a, b, c), repository.getSubAccount(b).toSet())
        assertEquals(setOf(b, c), repository.getSubAccount(c).toSet())
    }

    @Test fun `unknown UUID returns empty and repeated searches return the same matches`() {
        val repository = fixture()
        assertTrue(repository.getSubAccount(UUID.randomUUID()).isEmpty())
        repeat(3) { assertEquals(setOf(a, b), repository.getSubAccount(a).toSet()) }
    }

    @Test fun `names resolve from existing player data and SQL input is literal`() {
        val repository = fixture()
        assertEquals(a, repository.findUuid("Alice"))
        assertNull(repository.findUuid("Nobody"))
        assertNull(repository.findUuid("' OR 1=1 --"))
        assertEquals(a, repository.findUuid("Alice"))
    }

    @Test fun `database failure is not an empty success`() {
        val repository = JdbcAltCheckRepository { throw SQLException("offline") }
        assertThrows(SQLException::class.java) { repository.getSubAccount(a) }
        DefaultAltCheckApi(repository).use { api ->
            val error = assertThrows(ExecutionException::class.java) {
                api.getSubAccountAsync(a).get(5, TimeUnit.SECONDS)
            }
            assertInstanceOf(SQLException::class.java, error.cause)
        }
    }

    @Test fun `async API returns the same result and shutdown rejects new work`() {
        val api = DefaultAltCheckApi(fixture())
        assertEquals(setOf(a, b), api.getSubAccountAsync(a).get(5, TimeUnit.SECONDS).toSet())
        assertEquals(setOf(a, b), api.getSubAccount(a).toSet())
        api.close()
        assertTrue(api.getSubAccountAsync(a).isCompletedExceptionally)
        assertThrows(IllegalStateException::class.java) { api.getSubAccount(a) }
    }

    @Test fun `command lookup accepts names and UUIDs without requiring player data for UUIDs`() {
        DefaultAltCheckApi(fixture()).use { api ->
            assertEquals(setOf(a, b), api.lookupAsync("Alice").get(5, TimeUnit.SECONDS).toSet())
            assertEquals(setOf(b, c), api.lookupAsync(c.toString()).get(5, TimeUnit.SECONDS).toSet())
            assertTrue(api.lookupAsync("Nobody").get(5, TimeUnit.SECONDS).isEmpty())
        }
    }

    @Test fun `Player overload captures UUID on calling thread and preserves results`() {
        val callingThread = Thread.currentThread()
        val player = java.lang.reflect.Proxy.newProxyInstance(
            org.bukkit.entity.Player::class.java.classLoader,
            arrayOf(org.bukkit.entity.Player::class.java)
        ) { _, method, _ ->
            if (method.name != "getUniqueId") error("Unexpected Player access: ${method.name}")
            assertSame(callingThread, Thread.currentThread())
            a
        } as org.bukkit.entity.Player
        DefaultAltCheckApi(fixture()).use { api ->
            assertEquals(setOf(a, b), api.getSubAccount(player).toSet())
            assertEquals(setOf(a, b), api.getSubAccountAsync(player).get(5, TimeUnit.SECONDS).toSet())
        }
    }

    @Test fun `shutdown during name resolution prevents the second database lookup`() {
        val url = "jdbc:h2:mem:${UUID.randomUUID()};MODE=MySQL;DB_CLOSE_DELAY=-1"
        DriverManager.getConnection(url).use { connection ->
            connection.createStatement().use { statement ->
                statement.execute("CREATE TABLE player_data (uuid VARCHAR(36), mcid VARCHAR(16))")
                statement.execute("INSERT INTO player_data VALUES ('$a','Alice')")
                statement.execute("CREATE TABLE connection_log (uuid VARCHAR(36), ip VARCHAR(45))")
            }
        }
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val connections = java.util.concurrent.atomic.AtomicInteger()
        val worker = java.util.concurrent.atomic.AtomicReference<Thread>()
        val api = DefaultAltCheckApi(JdbcAltCheckRepository {
            connections.incrementAndGet()
            worker.set(Thread.currentThread())
            started.countDown()
            // Model JDBC I/O that does not terminate when shutdown interrupts its thread.
            while (release.count > 0) {
                try { release.await() } catch (_: InterruptedException) { }
            }
            DriverManager.getConnection(url)
        })
        try {
            val result = api.lookupAsync("Alice")
            assertTrue(started.await(5, TimeUnit.SECONDS))
            api.close()
            release.countDown()
            worker.get().join(5000)
            assertFalse(worker.get().isAlive)
            assertTrue(result.isCompletedExceptionally)
            assertEquals(1, connections.get())
        } finally {
            release.countDown()
            api.close()
        }
    }

    @Test fun `shutdown completes queued and running futures`() {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val api = DefaultAltCheckApi(JdbcAltCheckRepository {
            started.countDown()
            release.await()
            throw SQLException("stopped")
        })
        try {
            val first = api.getSubAccountAsync(a)
            assertTrue(started.await(5, TimeUnit.SECONDS))
            val futures = (1..110).map { api.getSubAccountAsync(a) } + first
            assertTrue(futures.any { it.isCompletedExceptionally }, "Bounded queue rejects overload")
            api.close()
            assertTrue(futures.all { it.isDone })
        } finally {
            release.countDown()
            api.close()
        }
    }
}
