/*
 * Copyright © 2025 Sorekill
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package net.chumbucket.paytoggle;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Locale;

public final class Notify {

    private static final LegacyComponentSerializer AMP =
            LegacyComponentSerializer.legacyAmpersand();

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

    public void play(Player player, String path) {
        if (player == null) return;

        String key = plugin.getConfig().getString(path);
        if (key == null || key.isBlank()) return;

        try {
            Sound sound = Sound.valueOf(key.toUpperCase(Locale.ROOT));
            player.playSound(player.getLocation(), sound, 1f, 1f);
        } catch (IllegalArgumentException ignored) {
            // Invalid sound name → silently ignore
        }
    }

    private String colorize(String s) {
        return s.replace("&", "§");
    }
}
