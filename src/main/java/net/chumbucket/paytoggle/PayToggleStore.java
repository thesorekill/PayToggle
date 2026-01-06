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

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import redis.clients.jedis.*;

import java.util.UUID;

public final class PayToggleStore {

    private final JedisPooled jedis;
    private final String keyPrefix;
    private final boolean defaultEnabled;

    public PayToggleStore(JavaPlugin plugin) {
        FileConfiguration c = plugin.getConfig();

        String host = c.getString("redis.host", "127.0.0.1");
        int port = c.getInt("redis.port", 6379);
        String password = c.getString("redis.password", "");
        boolean ssl = c.getBoolean("redis.ssl", false);
        int db = c.getInt("redis.database", 0);
        int timeoutMs = c.getInt("redis.timeoutMs", 2000);

        this.keyPrefix = c.getString("redis.keyPrefix", "paytoggle:");
        this.defaultEnabled = c.getBoolean("defaults.enabled", true);

        JedisClientConfig clientConfig = DefaultJedisClientConfig.builder()
                .password(password == null || password.isBlank() ? null : password)
                .database(db)
                .ssl(ssl)
                .timeoutMillis(timeoutMs)
                .build();

        this.jedis = new JedisPooled(new HostAndPort(host, port), clientConfig);
    }

    private String key(UUID uuid) {
        return keyPrefix + uuid;
    }

    /** @return true if payments are enabled */
    public boolean isEnabled(UUID uuid) {
        String v = jedis.get(key(uuid));
        if (v == null) return defaultEnabled;
        return v.equalsIgnoreCase("1")
                || v.equalsIgnoreCase("true")
                || v.equalsIgnoreCase("enabled");
    }

    public boolean setEnabled(UUID uuid, boolean enabled) {
        jedis.set(key(uuid), enabled ? "1" : "0");
        return enabled;
    }

    public boolean toggle(UUID uuid) {
        boolean now = !isEnabled(uuid);
        setEnabled(uuid, now);
        return now;
    }

    public boolean isPayAlertsEnabled(UUID uuid) {
        String v = jedis.get(key(uuid) + ":alerts");
        if (v == null) return true; // default ON
        return v.equalsIgnoreCase("1") || v.equalsIgnoreCase("true");
    }

    public void setPayAlertsEnabled(UUID uuid, boolean enabled) {
        jedis.set(key(uuid) + ":alerts", enabled ? "1" : "0");
    }

    public boolean togglePayAlerts(UUID uuid) {
        boolean now = !isPayAlertsEnabled(uuid);
        setPayAlertsEnabled(uuid, now);
        return now;
    }

    public void close() {
        try {
            jedis.close();
        } catch (Exception ignored) {}
    }
}
