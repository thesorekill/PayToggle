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

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class PresenceHeartbeatTask implements Runnable {

    private final JavaPlugin plugin;
    private final PresenceStore presence;

    public PresenceHeartbeatTask(JavaPlugin plugin, PresenceStore presence) {
        this.plugin = plugin;
        this.presence = presence;
    }

    @Override
    public void run() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            presence.heartbeat(p.getUniqueId(), p.getName());
        }
    }

    /** schedule repeating heartbeat */
    public void start() {
        int seconds = plugin.getConfig().getInt("presence.heartbeatSeconds", 30);
        long ticks = Math.max(20L, seconds * 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, this, ticks, ticks);
    }
}
