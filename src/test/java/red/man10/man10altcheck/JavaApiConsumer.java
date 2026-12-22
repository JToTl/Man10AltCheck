package red.man10.man10altcheck;

import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicesManager;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Compilation fixture: Java callers can obtain the service and use every public overload. */
final class JavaApiConsumer {
    CompletableFuture<List<UUID>> async(ServicesManager services, UUID uuid) {
        AltCheckApi api = services.load(AltCheckApi.class);
        if (api == null) throw new IllegalStateException("Man10AltCheck is not enabled");
        return api.getSubAccountAsync(uuid);
    }
    CompletableFuture<List<UUID>> async(AltCheckApi api, Player player) {
        return api.getSubAccountAsync(player);
    }
    List<UUID> sync(AltCheckApi api, UUID uuid) throws SQLException {
        return api.getSubAccount(uuid);
    }
    List<UUID> sync(AltCheckApi api, Player player) throws SQLException {
        return api.getSubAccount(player);
    }
}
