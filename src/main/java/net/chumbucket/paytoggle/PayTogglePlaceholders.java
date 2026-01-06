package net.chumbucket.paytoggle;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Locale;

public final class PayTogglePlaceholders extends PlaceholderExpansion {

    private final JavaPlugin plugin;
    private final PayToggleStore store;

    public PayTogglePlaceholders(JavaPlugin plugin, PayToggleStore store) {
        this.plugin = plugin;
        this.store = store;
    }

    @Override public String getIdentifier() { return "paytoggle"; } // %paytoggle_...%
    @Override public String getAuthor() { return "Chumbucket"; }
    @Override public String getVersion() { return plugin.getPluginMeta().getVersion(); }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (player == null || player.getUniqueId() == null || params == null) return "";

        boolean enabled = store.isEnabled(player.getUniqueId());

        return switch (params.toLowerCase(Locale.ROOT)) {
            case "enabled" -> enabled ? "Enabled" : "Disabled";
            case "enabled_bool" -> enabled ? "true" : "false";
            default -> "";
        };
    }
}
