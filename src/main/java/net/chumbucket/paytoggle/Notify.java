package net.chumbucket.paytoggle;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class Notify {

    private static final LegacyComponentSerializer AMP = LegacyComponentSerializer.legacyAmpersand();

    private final JavaPlugin plugin;

    public Notify(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void send(Player player, String legacyMessage) {
        if (player == null || legacyMessage == null || legacyMessage.isBlank()) return;

        boolean chat = plugin.getConfig().getBoolean("notify.chat", true);
        boolean actionbar = plugin.getConfig().getBoolean("notify.actionbar", false);

        if (!chat && !actionbar) return;

        if (chat) {
            player.sendMessage(colorize(legacyMessage));
        }
        if (actionbar) {
            Component c = AMP.deserialize(legacyMessage);
            player.sendActionBar(c);
        }
    }

    private String colorize(String s) {
        return s.replace("&", "§");
    }
}
