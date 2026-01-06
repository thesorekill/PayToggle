package net.chumbucket.paytoggle;

import org.bukkit.command.*;
import org.bukkit.entity.Player;

import org.bukkit.plugin.java.JavaPlugin;

public final class PayAlertsCommand implements CommandExecutor {

    private final PayToggleStore store;
    private final Notify notify;
    private final JavaPlugin plugin;

    public PayAlertsCommand(JavaPlugin plugin, PayToggleStore store, Notify notify) {
        this.plugin = plugin;
        this.store = store;
        this.notify = notify;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {

        if (!(sender instanceof Player p)) {
            sender.sendMessage("Players only.");
            return true;
        }

        if (!p.hasPermission("paytoggle.alerts")) {
            notify.send(p, plugin.getConfig().getString("messages.noPerm"));
            return true;
        }

        boolean enabled = store.togglePayAlerts(p.getUniqueId());

        notify.send(p, plugin.getConfig().getString(
                enabled ? "messages.payalerts_enabled" : "messages.payalerts_disabled"
        ));

        // Only play sound when alerts are enabled
        if (enabled) {
            notify.play(p, "pay.toggle_sound");
        }

        return true;
    }
}

