package net.chumbucket.paytoggle;

import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

public final class PayCommand implements CommandExecutor, TabCompleter {

    private final PayTogglePlugin plugin;
    private final PayToggleStore store;
    private final Notify notify;
    private final EconomyHook economyHook;
    private final PresenceStore presence;
    private final PayNotifyBus payNotifyBus;

    public PayCommand(PayTogglePlugin plugin,
                      PayToggleStore store,
                      Notify notify,
                      EconomyHook economyHook,
                      PresenceStore presence,
                      PayNotifyBus payNotifyBus) {
        this.plugin = plugin;
        this.store = store;
        this.notify = notify;
        this.economyHook = economyHook;
        this.presence = presence;
        this.payNotifyBus = payNotifyBus;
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

    private void fail(Player p, String key, String sender, String target, Double amount) {
        sendKey(p, key, sender, target, amount);
        notify.play(p, "pay.not_sent_sound");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {

        if (!(sender instanceof Player p)) {
            sender.sendMessage("Players only.");
            return true;
        }

        // ✅ FIX: correct permission node
        if (!p.hasPermission("paytoggle.use")) {
            notify.send(p, plugin.getConfig().getString("messages.noPerm"));
            return true;
        }

        if (!economyHook.isReady()) {
            fail(p, "pay_invalidAmount", p.getName(), null, null);
            return true;
        }

        if (args.length < 2) {
            fail(p, "pay_usage", p.getName(), null, null);
            return true;
        }

        String targetName = args[0];
        Double amount = parseAmount(args[1]);
        if (amount == null) {
            fail(p, "pay_invalidAmount", p.getName(), null, null);
            return true;
        }

        double min = plugin.getConfig().getDouble("pay.minAmount", 0.01);
        if (amount < min) {
            fail(p, "pay_invalidAmount", p.getName(), null, null);
            return true;
        }

        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(targetName);
        if (target == null || target.getUniqueId() == null) {
            fail(p, "pay_playerNotFound", p.getName(), targetName, amount);
            return true;
        }

        if (target.getUniqueId().equals(p.getUniqueId())) {
            fail(p, "pay_self", p.getName(), targetName, amount);
            return true;
        }

        String targetDisplay = target.getName() == null ? targetName : target.getName();

        if (!store.isEnabled(target.getUniqueId())) {
            fail(p, "pay_blocked", p.getName(), targetDisplay, amount);
            return true;
        }

        var eco = economyHook.eco();

        if (eco.getBalance(p) < amount) {
            fail(p, "pay_noMoney", p.getName(), targetDisplay, amount);
            return true;
        }

        EconomyResponse w = eco.withdrawPlayer(p, amount);
        if (!w.transactionSuccess()) {
            fail(p, "pay_noMoney", p.getName(), targetDisplay, amount);
            return true;
        }

        EconomyResponse d = eco.depositPlayer(target, amount);
        if (!d.transactionSuccess()) {
            eco.depositPlayer(p, amount);
            fail(p, "pay_playerNotFound", p.getName(), targetDisplay, amount);
            return true;
        }

        // ✅ Sender always notified
        sendKey(p, "pay_sender", p.getName(), targetDisplay, amount);
        notify.play(p, "pay.send_sound");

        // ✅ Receiver only if alerts enabled
        Player onlineTarget = Bukkit.getPlayer(target.getUniqueId());
        if (onlineTarget != null && onlineTarget.isOnline()) {
            if (store.isPayAlertsEnabled(onlineTarget.getUniqueId())) {
                sendKey(onlineTarget, "pay_receiver", p.getName(), targetDisplay, amount);
                notify.play(onlineTarget, "pay.receive_sound");
            }
        } else {
            // ✅ Only publish cross-server if alerts enabled
            if (store.isPayAlertsEnabled(target.getUniqueId())) {
                payNotifyBus.publishReceive(target.getUniqueId(), p.getName(), targetDisplay, amount);
            }
        }

        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return presence.listOnlineNames().stream()
                    .filter(n -> n.toLowerCase(Locale.ROOT).startsWith(prefix))
                    .limit(50)
                    .toList();
        }
        return List.of();
    }

    private Double parseAmount(String s) {
        try {
            double v = Double.parseDouble(s);
            return (Double.isNaN(v) || Double.isInfinite(v)) ? null : v;
        } catch (Exception ignored) {
            return null;
        }
    }

    private String formatAmount(double amount) {
        if (Math.floor(amount) == amount) return String.valueOf((long) amount);
        return String.valueOf(amount);
    }
}
