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

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

public final class EconomyHook {

    private final JavaPlugin plugin;
    private Economy economy;

    public EconomyHook(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean setup() {
        if (Bukkit.getPluginManager().getPlugin("Vault") == null) {
            plugin.getLogger().warning("Vault not found; /pay interception will not work.");
            return false;
        }
        var reg = Bukkit.getServicesManager().getRegistration(Economy.class);
        if (reg == null) {
            plugin.getLogger().warning("No Vault Economy provider found.");
            return false;
        }
        economy = reg.getProvider();
        plugin.getLogger().info("Hooked Vault economy: " + economy.getName());
        return true;
    }

    public Economy eco() {
        return economy;
    }

    public boolean isReady() {
        return economy != null;
    }
}
