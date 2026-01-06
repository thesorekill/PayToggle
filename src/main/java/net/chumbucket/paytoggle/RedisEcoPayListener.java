package net.chumbucket.paytoggle;

import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

public final class RedisEcoPayListener implements Listener {

    @SuppressWarnings("unused")
    private final JavaPlugin plugin;

    @SuppressWarnings("unused")
    private final PayToggleStore store;

    public RedisEcoPayListener(JavaPlugin plugin, PayToggleStore store) {
        this.plugin = plugin;
        this.store = store;
    }

    // Keep empty until we wire the correct RedisEconomy event class for your version.
}
