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
import org.bukkit.plugin.java.JavaPlugin;

public final class PayTogglePlugin extends JavaPlugin {

    private PayToggleStore store;
    private PresenceStore presence;
    private Notify notify;
    private PayNotifyBus payNotifyBus;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.store = new PayToggleStore(this);
        this.presence = new PresenceStore(this);
        this.notify = new Notify(this);

        // Vault economy
        EconomyHook eco = new EconomyHook(this);
        eco.setup();

        // Cross-server pay receive notifications
        this.payNotifyBus = new PayNotifyBus(this, notify, store);
        this.payNotifyBus.start();

        // /paytoggle
        PayToggleCommand toggleCmd = new PayToggleCommand(this, store, notify);
        if (getCommand("paytoggle") != null) {
            getCommand("paytoggle").setExecutor(toggleCmd);
            getCommand("paytoggle").setTabCompleter(toggleCmd);
        }

        // /payalerts
        PayAlertsCommand alertsCmd = new PayAlertsCommand(this, store, notify);
        if (getCommand("payalerts") != null) {
            getCommand("payalerts").setExecutor(alertsCmd);
        }

        // Placeholders
        new PayTogglePlaceholders(this, store, eco).register();

        // Presence tracking (network-wide)
        Bukkit.getPluginManager().registerEvents(new PresenceListener(presence), this);
        new PresenceHeartbeatTask(this, presence).start();

        // /pay (real command, cross-server tab complete)
        PayCommand payCmd = new PayCommand(this, store, notify, eco, presence, payNotifyBus);
        if (getCommand("pay") != null) {
            getCommand("pay").setExecutor(payCmd);
            getCommand("pay").setTabCompleter(payCmd);
        }

        // Optional safety net: still intercept raw /pay if another plugin grabs it
        Bukkit.getPluginManager().registerEvents(
                new PayInterceptListener(this, store, notify, eco, payNotifyBus),
                this
        );

        getLogger().info("PayToggle enabled.");
    }

    @Override
    public void onDisable() {
        if (payNotifyBus != null) payNotifyBus.stop();
        if (store != null) store.close();
        if (presence != null) presence.close();
    }
}
