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

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.java.JavaPlugin;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

public final class PayTogglePlaceholders extends PlaceholderExpansion {

    private final JavaPlugin plugin;
    private final PayToggleStore store;
    private final EconomyHook economyHook;

    // RedisEconomy API (optional)
    private final RedisEcoFacade redisEco;

    public PayTogglePlaceholders(JavaPlugin plugin, PayToggleStore store, EconomyHook economyHook) {
        this.plugin = plugin;
        this.store = store;
        this.economyHook = economyHook;
        this.redisEco = new RedisEcoFacade();
    }

    @Override public String getIdentifier() { return "paytoggle"; }
    @Override public String getAuthor() { return "Chumbucket"; }
    @Override public String getVersion() { return plugin.getPluginMeta().getVersion(); }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (player == null || player.getUniqueId() == null || params == null) return "";

        String raw = params.trim();
        if (raw.isEmpty()) return "";

        // Split: <base>[_<currency>]
        // ex: balance_short_gems  -> base=balance_short, currency=gems
        // ex: balance            -> base=balance, currency=null
        String p = raw.toLowerCase(Locale.ROOT);
        String base = p;
        String currency = null;

        int lastUnderscore = p.lastIndexOf('_');
        if (lastUnderscore > 0) {
            // only treat it as currency suffix for known bases that support it
            String maybeBase = p.substring(0, lastUnderscore);
            String maybeCurrency = p.substring(lastUnderscore + 1);
            if (supportsCurrencySuffix(maybeBase) && !maybeCurrency.isBlank()) {
                base = maybeBase;
                currency = maybeCurrency;
            }
        }

        // Toggle state (receiving payments)
        boolean enabled = store.isEnabled(player.getUniqueId());
        switch (base) {
            case "enabled": return enabled ? "Enabled" : "Disabled";
            case "enabled_bool": return enabled ? "true" : "false";
        }

        // Pay alerts state
        boolean alerts = store.isPayAlertsEnabled(player.getUniqueId());
        switch (base) {
            case "alerts": return alerts ? "Enabled" : "Disabled";
            case "alerts_bool": return alerts ? "true" : "false";
        }

        // BALANCE source:
        // - if currency != null: try RedisEconomy API (multi-currency)
        // - else: use Vault (default currency)
        BalanceSource src;
        if (currency != null) {
            src = redisEco.getBalance(player, currency);
            if (!src.ok) return "";
        } else {
            if (!economyHook.isReady()) return "";
            Economy eco = economyHook.eco();
            double bal = eco.getBalance(player);
            src = BalanceSource.ok(bal, eco);
        }

        final double bal = src.balance;

        switch (base) {
            // Raw numeric outputs
            case "bal":
            case "balance":
                return stripTrailingZeros(bal);

            // Provider formatting (Vault Economy#format when available)
            case "balance_fmt":
            case "bal_fmt":
            case "balance_formatted":
                if (src.eco != null) return safeFormat(src.eco, bal);
                return formatCommas(bal);

            // Commas + configurable decimals from config
            case "balance_commas":
            case "bal_commas":
                return formatCommas(bal);

            // 1.2K / 3.4M / 5.6B / 7.8T / 9.0Qa / 1.2Qi ...
            case "balance_short":
            case "bal_short":
                return formatShort(bal);

            // Currency names (only meaningful for Vault path)
            case "currency_singular":
                return (src.eco == null) ? "" : nullToEmpty(src.eco.currencyNameSingular());
            case "currency_plural":
                return (src.eco == null) ? "" : nullToEmpty(src.eco.currencyNamePlural());

            // Optional: symbol from RedisEconomy currency (when using suffix)
            case "currency_symbol":
                return (currency == null) ? "" : redisEco.getSymbol(currency);

            default:
                return "";
        }
    }

    private boolean supportsCurrencySuffix(String base) {
        return switch (base) {
            case "bal", "balance",
                 "balance_fmt", "bal_fmt", "balance_formatted",
                 "balance_commas", "bal_commas",
                 "balance_short", "bal_short",
                 "currency_symbol"
                    -> true;
            default -> false;
        };
    }

    private String safeFormat(Economy eco, double amount) {
        try {
            String f = eco.format(amount);
            return f == null ? "" : f;
        } catch (Throwable ignored) {
            return formatCommas(amount);
        }
    }

    private String formatCommas(double amount) {
        int decimals = plugin.getConfig().getInt("economy.format.decimals", 2);
        boolean grouping = plugin.getConfig().getBoolean("economy.format.grouping", true);

        String pattern = grouping ? "#,##0" : "0";
        if (decimals > 0) pattern += "." + "0".repeat(decimals);

        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.US);
        DecimalFormat df = new DecimalFormat(pattern, symbols);
        df.setGroupingUsed(grouping);
        return df.format(amount);
    }

    private String formatShort(double amount) {
        int decimals = plugin.getConfig().getInt("economy.short.decimals", 1);

        String k = plugin.getConfig().getString("economy.short.thousand", "K");
        String m = plugin.getConfig().getString("economy.short.million", "M");
        String b = plugin.getConfig().getString("economy.short.billion", "B");
        String t = plugin.getConfig().getString("economy.short.trillion", "T");
        String qa = plugin.getConfig().getString("economy.short.quadrillion", "Qa");
        String qi = plugin.getConfig().getString("economy.short.quintillion", "Qi");
        String sx = plugin.getConfig().getString("economy.short.sextillion", "Sx");
        String sp = plugin.getConfig().getString("economy.short.septillion", "Sp");
        String oc = plugin.getConfig().getString("economy.short.octillion", "Oc");
        String no = plugin.getConfig().getString("economy.short.nonillion", "No");
        String dc = plugin.getConfig().getString("economy.short.decillion", "Dc");

        final String[] suffix = {"", k, m, b, t, qa, qi, sx, sp, oc, no, dc};

        double abs = Math.abs(amount);
        if (abs < 1000d) return stripTrailingZeros(amount);

        int tier = 0;
        double v = amount;
        while (Math.abs(v) >= 1000d && tier < suffix.length - 1) {
            v /= 1000d;
            tier++;
        }

        if (tier == suffix.length - 1 && Math.abs(v) >= 1000d) {
            return formatScientific(amount, decimals);
        }

        String pattern = "0";
        if (decimals > 0) pattern += "." + "#".repeat(decimals);

        DecimalFormat df = new DecimalFormat(pattern, DecimalFormatSymbols.getInstance(Locale.US));
        return df.format(v) + suffix[tier];
    }

    private String formatScientific(double amount, int decimals) {
        if (amount == 0d) return "0";

        String pattern = "0";
        if (decimals > 0) pattern += "." + "0".repeat(decimals);
        pattern += "E0";

        DecimalFormat df = new DecimalFormat(pattern, DecimalFormatSymbols.getInstance(Locale.US));
        return df.format(amount).replace("E", "e");
    }

    private String stripTrailingZeros(double v) {
        if (Math.floor(v) == v) return String.valueOf((long) v);
        return String.valueOf(v);
    }

    private String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    private static final class BalanceSource {
        final boolean ok;
        final double balance;
        final Economy eco; // non-null only when using Vault path

        private BalanceSource(boolean ok, double balance, Economy eco) {
            this.ok = ok;
            this.balance = balance;
            this.eco = eco;
        }

        static BalanceSource ok(double balance, Economy eco) {
            return new BalanceSource(true, balance, eco);
        }

        static BalanceSource fail() {
            return new BalanceSource(false, 0d, null);
        }
    }

    /**
     * Optional RedisEconomy integration:
     * - If RedisEconomy isn't installed, everything still works for Vault/default currency placeholders.
     * - If installed, supports %paytoggle_balance_<currency>% etc.
     */
    private static final class RedisEcoFacade {

        BalanceSource getBalance(OfflinePlayer player, String currencyName) {
            try {
                // RedisEconomyAPI api = RedisEconomyAPI.getAPI();
                Class<?> apiCls = Class.forName("dev.unnm3d.rediseconomy.api.RedisEconomyAPI");
                Object api = apiCls.getMethod("getAPI").invoke(null);
                if (api == null) return BalanceSource.fail();

                // Currency currency = api.getCurrencyByName("vault");
                Object currency = apiCls.getMethod("getCurrencyByName", String.class).invoke(api, currencyName);
                if (currency == null) return BalanceSource.fail();

                // currency.getBalance(offlinePlayer)
                double bal = ((Number) currency.getClass()
                        .getMethod("getBalance", OfflinePlayer.class)
                        .invoke(currency, player)).doubleValue();

                // Currency in RedisEconomy implements Vault Economy, but we won't rely on that here.
                return new BalanceSource(true, bal, null);
            } catch (Throwable t) {
                // Don’t spam console; just fail quietly
                return BalanceSource.fail();
            }
        }

        String getSymbol(String currencyName) {
            try {
                Class<?> apiCls = Class.forName("dev.unnm3d.rediseconomy.api.RedisEconomyAPI");
                Object api = apiCls.getMethod("getAPI").invoke(null);
                if (api == null) return "";

                Object currency = apiCls.getMethod("getCurrencyByName", String.class).invoke(api, currencyName);
                if (currency == null) return "";

                // Common pattern is getSymbol(); if not present, ignore
                try {
                    Object sym = currency.getClass().getMethod("getSymbol").invoke(currency);
                    return sym == null ? "" : String.valueOf(sym);
                } catch (NoSuchMethodException ignored) {
                    return "";
                }
            } catch (Throwable t) {
                return "";
            }
        }
    }
}
