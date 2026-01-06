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

    private void send(Player player, String key) {
        notify.send(player, cfgMsg(key));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {

        if (!(sender instanceof Player p)) {
            sender.sendMessage(color(cfgMsg("onlyPlayers")));
            return true;
        }

        if (!p.hasPermission("paytoggle.use")) {
            send(p, "noPerm");
            return true;
        }

        // /paytoggle
        if (args.length == 0) {
            boolean enabled = store.toggle(p.getUniqueId());
            send(p, enabled ? "enabled" : "disabled");
            return true;
        }

        String a0 = args[0].toLowerCase(Locale.ROOT);

        // /paytoggle on|off|toggle (self)
        if (a0.equals("on") || a0.equals("off") || a0.equals("toggle")) {
            boolean enabled = switch (a0) {
                case "on" -> store.setEnabled(p.getUniqueId(), true);
                case "off" -> store.setEnabled(p.getUniqueId(), false);
                default -> store.toggle(p.getUniqueId());
            };
            send(p, enabled ? "enabled" : "disabled");
            return true;
        }

        // /paytoggle <player> [on|off|toggle] (admin)
        if (!p.hasPermission("paytoggle.admin")) {
            send(p, "noPerm");
            return true;
        }

        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[0]);
        if (target == null) target = Bukkit.getOfflinePlayer(args[0]); // may be offline

        if (target == null || target.getUniqueId() == null) {
            send(p, "unknownPlayer");
            return true;
        }

        String mode = (args.length >= 2) ? args[1].toLowerCase(Locale.ROOT) : "toggle";
        boolean enabled = switch (mode) {
            case "on" -> store.setEnabled(target.getUniqueId(), true);
            case "off" -> store.setEnabled(target.getUniqueId(), false);
            default -> store.toggle(target.getUniqueId());
        };

        String adminTemplate = cfgMsg("adminSet");
        String stateWord = enabled ? "Enabled" : "Disabled";
        String who = (target.getName() == null || target.getName().isBlank()) ? args[0] : target.getName();

        notify.send(p, adminTemplate
                .replace("%player%", who)
                .replace("%state%", stateWord));

        return true;
    }

    private String color(String s) {
        return s == null ? "" : s.replace("&", "§");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> base = Arrays.asList("on", "off", "toggle");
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
