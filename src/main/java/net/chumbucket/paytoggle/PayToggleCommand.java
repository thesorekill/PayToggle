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
import org.bukkit.OfflinePlayer;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.stream.Collectors;

public final class PayToggleCommand implements CommandExecutor, TabCompleter {

    private final JavaPlugin plugin;
    private final PayToggleStore store;
    private final Notify notify;

    public PayToggleCommand(JavaPlugin plugin, PayToggleStore store, Notify notify) {
        this.plugin = plugin;
        this.store = store;
        this.notify = notify;
    }

    private String cfgMsg(String key) {
        return plugin.getConfig().getString("messages." + key, "");
    }

    private void send(CommandSender sender, String key) {
        String m = cfgMsg(key);
        if (m == null || m.isBlank()) return;
        sender.sendMessage(color(m));
    }

    private void send(Player player, String key) {
        notify.send(player, cfgMsg(key)); // Notify.send already ignores blank
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {

        // ✅ Allow /paytoggle reload from console too
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {

            // Players need admin permission; console is allowed
            if (sender instanceof Player p) {
                if (!p.hasPermission("paytoggle.admin")) {
                    send(p, "noPerm");
                    notify.play(p, "pay.not_sent_sound");
                    return true;
                }
            }

            plugin.reloadConfig();

            // Send reload message from config (messages.reload)
            if (sender instanceof Player p) {
                send(p, "reload");
                notify.play(p, "pay.toggle_sound");
            } else {
                send(sender, "reload");
            }

            return true;
        }

        // Everything else requires a player (toggling yourself / others)
        if (!(sender instanceof Player p)) {
            sender.sendMessage(color(cfgMsg("onlyPlayers")));
            return true;
        }

        if (!p.hasPermission("paytoggle.use")) {
            send(p, "noPerm");
            notify.play(p, "pay.not_sent_sound");
            return true;
        }

        if (args.length == 0) {
            boolean enabled = store.toggle(p.getUniqueId());
            send(p, enabled ? "enabled" : "disabled");
            notify.play(p, "pay.toggle_sound");
            return true;
        }

        String a0 = args[0].toLowerCase(Locale.ROOT);

        if (a0.equals("on") || a0.equals("off") || a0.equals("toggle")) {
            boolean enabled = switch (a0) {
                case "on" -> store.setEnabled(p.getUniqueId(), true);
                case "off" -> store.setEnabled(p.getUniqueId(), false);
                default -> store.toggle(p.getUniqueId());
            };
            send(p, enabled ? "enabled" : "disabled");
            notify.play(p, "pay.toggle_sound");
            return true;
        }

        // Admin toggling others
        if (!p.hasPermission("paytoggle.admin")) {
            send(p, "noPerm");
            notify.play(p, "pay.not_sent_sound");
            return true;
        }

        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[0]);
        if (target == null) target = Bukkit.getOfflinePlayer(args[0]);

        if (target == null || target.getUniqueId() == null) {
            send(p, "unknownPlayer");
            notify.play(p, "pay.not_sent_sound");
            return true;
        }

        String mode = (args.length >= 2) ? args[1].toLowerCase(Locale.ROOT) : "toggle";
        boolean enabled = switch (mode) {
            case "on" -> store.setEnabled(target.getUniqueId(), true);
            case "off" -> store.setEnabled(target.getUniqueId(), false);
            default -> store.toggle(target.getUniqueId());
        };

        String who = (target.getName() == null || target.getName().isBlank())
                ? args[0]
                : target.getName();

        String adminSet = cfgMsg("adminSet");
        if (adminSet != null && !adminSet.isBlank()) {
            notify.send(p, adminSet
                    .replace("%player%", who)
                    .replace("%state%", enabled ? "Enabled" : "Disabled"));
        }

        notify.play(p, "pay.toggle_sound");
        return true;
    }

    private String color(String s) {
        return s == null ? "" : s.replace("&", "§");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> base = Arrays.asList("on", "off", "toggle", "reload");
            List<String> players = Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
            return concatAndFilter(base, players, args[0]);
        }
        if (args.length == 2) {
            return Arrays.asList("on", "off", "toggle").stream()
                    .filter(s -> s.startsWith(args[1].toLowerCase(Locale.ROOT)))
                    .collect(Collectors.toList());
        }
        return Collections.emptyList();
    }

    private List<String> concatAndFilter(List<String> a, List<String> b, String prefix) {
        String p = (prefix == null ? "" : prefix).toLowerCase(Locale.ROOT);
        ArrayList<String> out = new ArrayList<>(a.size() + b.size());
        out.addAll(a);
        out.addAll(b);
        return out.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(p)).toList();
    }
}
