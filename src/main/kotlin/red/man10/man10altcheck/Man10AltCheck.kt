package red.man10.man10altcheck

import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.plugin.IllegalPluginAccessException
import org.bukkit.plugin.ServicePriority
import org.bukkit.plugin.java.JavaPlugin
import java.sql.DriverManager
import java.util.Properties
import java.util.logging.Level

class Man10AltCheck : JavaPlugin() {
    private var api: DefaultAltCheckApi? = null
    @Volatile private var acceptingCommands = false

    override fun onEnable() {
        saveDefaultConfig()
        try {
            Class.forName("com.mysql.cj.jdbc.Driver")
            val host = requireNotNull(config.getString("mysql.host"))
            val database = requireNotNull(config.getString("mysql.db"))
            val port = readMysqlPort(config)
            require(host.isNotBlank() && database.isNotBlank() && port in 1..65535) { "Invalid mysql configuration" }
            val properties = Properties().apply {
                setProperty("user", requireNotNull(config.getString("mysql.user")))
                setProperty("password", requireNotNull(config.getString("mysql.pass")))
                setProperty("connectTimeout", "10000")
                setProperty("socketTimeout", "30000")
            }
            val url = "jdbc:mysql://$host:$port/$database"
            val service = DefaultAltCheckApi(JdbcAltCheckRepository { DriverManager.getConnection(url, properties) })
            api = service
            server.servicesManager.register(AltCheckApi::class.java, service, this, ServicePriority.Normal)
            acceptingCommands = true
        } catch (error: Exception) {
            logger.log(Level.SEVERE, "Man10AltCheckの初期化に失敗しました。MySQL設定と依存ライブラリを確認してください。", error)
            server.pluginManager.disablePlugin(this)
        }
    }

    override fun onDisable() {
        acceptingCommands = false
        server.servicesManager.unregisterAll(this)
        api?.close()
        api = null
    }

    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<out String>): Boolean {
        if (!sender.hasPermission("man10altcheck.admin")) {
            message(sender, "§c権限がありません。")
            return true
        }
        if (args.size != 1 || !TARGET.matches(args[0])) {
            message(sender, "§e/altcheck <プレイヤー名またはUUID>")
            return true
        }
        val service = api
        if (!acceptingCommands || service == null) {
            message(sender, "§cMan10AltCheckは利用できません。")
            return true
        }
        val target = args[0]
        message(sender, "§7${target}の接続履歴を検索しています…")
        service.lookupAsync(target).whenComplete { accounts, error ->
            if (!acceptingCommands) return@whenComplete
            try {
                server.scheduler.runTask(this, Runnable {
                    if (!acceptingCommands || (sender is Player && !sender.isOnline)) return@Runnable
                    if (!sender.hasPermission("man10altcheck.admin")) return@Runnable
                    if (error != null) {
                        logger.log(Level.WARNING, "サブアカウント検索に失敗しました。", error)
                        message(sender, "§c検索に失敗しました。管理者はサーバーログを確認してください。")
                    } else if (accounts.isEmpty()) {
                        message(sender, "§e対象のプレイヤーまたは一致する接続履歴がありません。")
                    } else {
                        message(sender, "§a${target}の同一IP候補: ${accounts.size}件（本人を含む）")
                        accounts.forEach { message(sender, "§f$it") }
                        message(sender, "§7同じ回線を利用しているだけの可能性もあります。")
                    }
                })
            } catch (_: IllegalPluginAccessException) {
                // The plugin was disabled between the state check and task registration.
            }
        }
        return true
    }

    override fun onTabComplete(sender: CommandSender, command: Command, alias: String, args: Array<out String>): List<String> {
        if (!sender.hasPermission("man10altcheck.admin") || args.size != 1) return emptyList()
        return server.onlinePlayers.map { it.name }.filter { it.startsWith(args[0], ignoreCase = true) }
    }

    private fun message(sender: CommandSender, text: String) {
        sender.sendMessage("§b[§dMan10AltCheck§b] $text")
    }

    companion object {
        private val TARGET = Regex("(?:[A-Za-z0-9_]{1,16}|[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})")
    }
}
