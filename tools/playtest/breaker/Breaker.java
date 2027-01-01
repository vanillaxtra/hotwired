import org.bukkit.plugin.java.JavaPlugin;

/** Test plugin for the error watch: version 2 throws a second after it starts, version 1 doesn't. */
public final class Breaker extends JavaPlugin {
    @Override
    public void onEnable() {
        if (!getPluginMeta().getVersion().equals("2")) return;
        getServer().getScheduler().runTaskLater(this, () -> { throw new IllegalStateException("broken on purpose"); }, 20L);
    }
}
