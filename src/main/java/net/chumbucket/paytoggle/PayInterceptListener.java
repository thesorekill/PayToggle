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

import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Locale;

public final class PayInterceptListener implements Listener {

    private final JavaPlugin plugin;
    private final PayToggleStore store;
    private final Notify notify;
    private final EconomyHook economyHook;
    private final PayNotifyBus payNotifyBus;

    public PayInterceptListener(JavaPlugin plugin,
                               PayToggleStore store,
                               Notify notify,
                               EconomyHook economyHook,
                               PayNotifyBus payNotifyBus) {
        this.plugin = plugin;
        this.store = store;
        this.notify = notify;
        this.economyHook = economyHook;
        this.payNotifyBus = payNotifyBus;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if (!plugin.getConfig().getBoolean("pay.intercept", true)) return;
        if (!economyHook.isReady()) return;

        String raw = e.getMessage(); // includes leading "/"
        if (raw == null || raw.length() < 2) return;

        String noSlash = raw.substring(1);
        String[] parts = noSlash.split("\\s+");
        if (parts.length == 0) return;

        String label = parts[0].toLowerCase(Locale.ROOT);

        // Only intercept configured command labels
        List<String> commands = plugin.getConfig().getStringList("pay.commands");
        if (commands == null || commands.isEmpty()) return;

        boolean matches = commands.stream().anyMatch(c -> c.equalsIgnoreCase(label));
        if (!matches) return;

        // Don't interfere with your own command (defensive)
        if (label.equalsIgnoreCase("paytoggle")) return;

        // We own this command now
        e.setCancelled(true);

        Player sender = e.getPlayer();

        // /pay <player> <amount>
        if (parts.length < 3) {
            sendKey(sender, "pay_usage", sender.getName(), null, null);
            notify.play(sender, "pay.not_sent_sound");
            return;
        }

        String targetName = parts[1];
        String amountStr = parts[2];

        Double amount = parseAmount(amountStr);
        if (amount == null) {
            sendKey(sender, "pay_invalidAmount", sender.getName(), null, null);
            notify.play(sender, "pay.not_sent_sound");
            return;
        }

        double min = plugin.getConfig().getDouble("pay.minAmount", 0.01);
        if (amount < min) {
            sendKey(sender, "pay_invalidAmount", sender.getName(), null, null);
            notify.play(sender, "pay.not_sent_sound");
            return;
        }

        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(targetName);
        if (target == null) target = Bukkit.getOfflinePlayer(targetName);

        if (target == null || target.getUniqueId() == null) {
            sendKey(sender, "pay_playerNotFound", sender.getName(), targetName, amount);
            notify.play(sender, "pay.not_sent_sound");
            return;
        }

        // Prevent paying self
        if (target.getUniqueId().equals(sender.getUniqueId())) {
            sendKey(sender, "pay_self", sender.getName(), safeName(target, targetName), amount);
            notify.play(sender, "pay.not_sent_sound");
            return;
        }

        String targetDisplay = safeName(target, targetName);

        // Respect toggle: receiver must have payments enabled
        if (!store.isEnabled(target.getUniqueId())) {
            sendKey(sender, "pay_blocked", sender.getName(), targetDisplay, amount);
            notify.play(sender, "pay.not_sent_sound");
            return;
        }

        var eco = economyHook.eco();

        // Check balance
        if (eco.getBalance(sender) < amount) {
            sendKey(sender, "pay_noMoney", sender.getName(), targetDisplay, amount);
            notify.play(sender, "pay.not_sent_sound");
            return;
        }

        // Withdraw then deposit (refund if deposit fails)
        EconomyResponse w = eco.withdrawPlayer(sender, amount);
        if (!w.transactionSuccess()) {
            sendKey(sender, "pay_noMoney", sender.getName(), targetDisplay, amount);
            notify.play(sender, "pay.not_sent_sound");
            return;
        }

        EconomyResponse d = eco.depositPlayer(target, amount);
        if (!d.transactionSuccess()) {
            eco.depositPlayer(sender, amount); // refund best-effort
            sendKey(sender, "pay_playerNotFound", sender.getName(), targetDisplay, amount);
            notify.play(sender, "pay.not_sent_sound");
            return;
        }

        // ✅ Sender message + sound
        sendKey(sender, "pay_sender", sender.getName(), targetDisplay, amount);
        notify.play(sender, "pay.send_sound");

        // ✅ Receiver message + sound ONLY if alerts enabled
        Player onlineTarget = Bukkit.getPlayer(target.getUniqueId());
        if (onlineTarget != null && onlineTarget.isOnline()) {
            if (store.isPayAlertsEnabled(onlineTarget.getUniqueId())) {
                sendKey(onlineTarget, "pay_receiver", sender.getName(), targetDisplay, amount);
                notify.play(onlineTarget, "pay.receive_sound");
            }
        } else {
            // ✅ Only publish cross-server if alerts enabled
            if (store.isPayAlertsEnabled(target.getUniqueId())) {
                payNotifyBus.publishReceive(target.getUniqueId(), sender.getName(), targetDisplay, amount);
            }
        }
    }

    private Double parseAmount(String s) {
        try {
            double v = Double.parseDouble(s);
            if (Double.isNaN(v) || Double.isInfinite(v)) return null;
            return v;
        } catch (Exception ignored) {
            return null;
        }
    }

    private String safeName(OfflinePlayer p, String fallback) {
        String n = p.getName();
        return (n == null || n.isBlank()) ? fallback : n;
    }

    private String msg(String key) {
        return plugin.getConfig().getString("messages." + key, "");
    }

    private void sendKey(Player player, String key, String sender, String target, Double amount) {
        String line = msg(key);
        if (line == null || line.isBlank()) return;

        String out = line;
        if (sender != null) out = out.replace("%sender%", sender);
        if (target != null) out = out.replace("%target%", target);
        if (amount != null) out = out.replace("%amount%", formatAmount(amount));

        notify.send(player, out);
    }

    private String formatAmount(double amount) {
        if (Math.floor(amount) == amount) return String.valueOf((long) amount);
        return String.valueOf(amount);
    }
}
