package net.chumbucket.paytoggle;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

public final class PayTogglePlugin extends JavaPlugin {

    private PayToggleStore store;
    private Notify notify;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.store = new PayToggleStore(this);
        this.notify = new Notify(this);

        PayToggleCommand cmd = new PayToggleCommand(this, store, notify);
        getCommand("paytoggle").setExecutor(cmd);
        getCommand("paytoggle").setTabCompleter(cmd);

        new PayTogglePlaceholders(this, store).register();

        // Vault economy hook
        EconomyHook eco = new EconomyHook(this);
        eco.setup();

        // Intercept /pay and fully control messaging
        Bukkit.getPluginManager().registerEvents(new PayInterceptListener(this, store, notify, eco), this);

        // Keep your stub listener if you want; it does nothing right now
        Bukkit.getPluginManager().registerEvents(new RedisEcoPayListener(this, store), this);

        getLogger().info("PayToggle enabled.");
    }

    @Override
    public void onDisable() {
        if (store != null) store.close();
    }
}
