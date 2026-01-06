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

import java.util.*;
import java.util.stream.Collectors;

public final class PresenceStore {

    private final JedisPooled jedis;
    private final String onlineKey;
    private final String nameKeyPrefix;
    private final int ttlSeconds;

    public PresenceStore(JavaPlugin plugin) {
        FileConfiguration c = plugin.getConfig();

        String host = c.getString("redis.host", "127.0.0.1");
        int port = c.getInt("redis.port", 6379);
        String password = c.getString("redis.password", "");
        boolean ssl = c.getBoolean("redis.ssl", false);
        int db = c.getInt("redis.database", 0);
        int timeoutMs = c.getInt("redis.timeoutMs", 2000);

        String pfx = c.getString("presence.keyPrefix", "presence:");
        this.onlineKey = pfx + "online";
        this.nameKeyPrefix = pfx + "name:";
        this.ttlSeconds = c.getInt("presence.ttlSeconds", 90);

        JedisClientConfig clientConfig = DefaultJedisClientConfig.builder()
                .password(password == null || password.isBlank() ? null : password)
                .database(db)
                .ssl(ssl)
                .timeoutMillis(timeoutMs)
                .build();

        this.jedis = new JedisPooled(new HostAndPort(host, port), clientConfig);
    }

    private String nameKey(UUID uuid) {
        return nameKeyPrefix + uuid;
    }

    /** Mark a player online (with TTL). */
    public void markOnline(UUID uuid, String name) {
        if (uuid == null || name == null || name.isBlank()) return;

        jedis.sadd(onlineKey, uuid.toString());
        jedis.setex(nameKey(uuid), ttlSeconds, name);
    }

    /** Mark a player offline. */
    public void markOffline(UUID uuid) {
        if (uuid == null) return;

        jedis.srem(onlineKey, uuid.toString());
        jedis.del(nameKey(uuid));
    }

    /** Refresh TTL for an online player. */
    public void heartbeat(UUID uuid, String name) {
        markOnline(uuid, name);
    }

    /** Return network-online player names (best effort). */
    public List<String> listOnlineNames() {
        Set<String> uuids = jedis.smembers(onlineKey);
        if (uuids == null || uuids.isEmpty()) return List.of();

        ArrayList<String> out = new ArrayList<>(uuids.size());

        // best-effort fetch: per-uuid get (fine at this scale; can pipeline later if needed)
        for (String u : uuids) {
            try {
                String name = jedis.get(nameKey(UUID.fromString(u)));
                if (name != null && !name.isBlank()) out.add(name);
            } catch (IllegalArgumentException ignored) {
                // bad uuid string in set, ignore
            }
        }

        // unique + sorted (case-insensitive)
        return out.stream()
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.toList());
    }

    public void close() {
        try { jedis.close(); } catch (Exception ignored) {}
    }
}
