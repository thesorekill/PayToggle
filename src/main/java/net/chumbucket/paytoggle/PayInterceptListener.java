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

    public PayInterceptListener(JavaPlugin plugin, PayToggleStore store, Notify notify, EconomyHook economyHook) {
        this.plugin = plugin;
        this.store = store;
        this.notify = notify;
        this.economyHook = economyHook;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if (!plugin.getConfig().getBoolean("pay.intercept", true)) return;
        if (!economyHook.isReady()) return;

        String msg = e.getMessage(); // includes leading "/"
        if (msg == null || msg.length() < 2) return;

        String noSlash = msg.substring(1);
        String[] parts = noSlash.split("\\s+");
        if (parts.length == 0) return;

        String label = parts[0].toLowerCase(Locale.ROOT);

        List<String> commands = plugin.getConfig().getStringList("pay.commands");
        boolean matches = commands.stream().anyMatch(c -> c.equalsIgnoreCase(label));
        if (!matches) return;

        // Don't interfere with /paytoggle etc
        if (label.equalsIgnoreCase("paytoggle")) return;

        // We own this command now
        e.setCancelled(true);

        Player sender = e.getPlayer();

        if (parts.length < 3) {
            sendList(sender, "pay.messages.usage", null, null, null);
            return;
        }

        String targetName = parts[1];
        String amountStr = parts[2];

        Double amount = parseAmount(amountStr);
        if (amount == null) {
            sendList(sender, "pay.messages.invalidAmount", null, null, null);
            return;
        }

        double min = plugin.getConfig().getDouble("pay.minAmount", 0.01);
        if (amount < min) {
            sendList(sender, "pay.messages.invalidAmount", null, null, null);
            return;
        }

        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(targetName);
        if (target == null) target = Bukkit.getOfflinePlayer(targetName);

        if (target == null || target.getUniqueId() == null) {
            sendList(sender, "pay.messages.playerNotFound", sender.getName(), targetName, amount);
            return;
        }

        // Prevent paying self
        if (target.getUniqueId().equals(sender.getUniqueId())) {
            sendList(sender, "pay.messages.invalidAmount", sender.getName(), target.getName(), amount);
            return;
        }

        // Respect your payments toggle: receiver must be enabled
        if (!store.isEnabled(target.getUniqueId())) {
            sendList(sender, "pay.messages.blocked", sender.getName(), safeName(target, targetName), amount);
            return;
        }

        var eco = economyHook.eco();

        // Check balance
        if (eco.getBalance(sender) < amount) {
            sendList(sender, "pay.messages.noMoney", sender.getName(), safeName(target, targetName), amount);
            return;
        }

        // Withdraw then deposit (refund if deposit fails)
        EconomyResponse w = eco.withdrawPlayer(sender, amount);
        if (!w.transactionSuccess()) {
            sendList(sender, "pay.messages.noMoney", sender.getName(), safeName(target, targetName), amount);
            return;
        }

        EconomyResponse d = eco.depositPlayer(target, amount);
        if (!d.transactionSuccess()) {
            eco.depositPlayer(sender, amount); // refund best-effort
            sendList(sender, "pay.messages.playerNotFound", sender.getName(), safeName(target, targetName), amount);
            return;
        }

        String targetDisplay = safeName(target, targetName);

        // Sender message
        sendList(sender, "pay.messages.sender", sender.getName(), targetDisplay, amount);

        // Receiver message (only if online)
        Player onlineTarget = Bukkit.getPlayer(target.getUniqueId());
        if (onlineTarget != null && onlineTarget.isOnline()) {
            sendList(onlineTarget, "pay.messages.receiver", sender.getName(), targetDisplay, amount);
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

    private void sendList(Player player, String path, String sender, String target, Double amount) {
        List<String> lines = plugin.getConfig().getStringList(path);
        if (lines == null || lines.isEmpty()) return;

        String amt = (amount == null) ? "" : formatAmount(amount);

        for (String line : lines) {
            if (line == null || line.isBlank()) continue;
            String out = line;
            if (sender != null) out = out.replace("%sender%", sender);
            if (target != null) out = out.replace("%target%", target);
            out = out.replace("%amount%", amt);
            notify.send(player, out);
        }
    }

    private String formatAmount(double amount) {
        // simple formatting; change if you want commas/2dp forced
        if (Math.floor(amount) == amount) return String.valueOf((long) amount);
        return String.valueOf(amount);
    }
}
