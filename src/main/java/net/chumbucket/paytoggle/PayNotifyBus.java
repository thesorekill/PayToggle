package net.chumbucket.paytoggle;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import redis.clients.jedis.*;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

public final class PayNotifyBus {

    private static final String VERSION = "pn1";

    private final JavaPlugin plugin;
    private final Notify notify;
    private final PayToggleStore store;

    private final JedisPool pool;
    private final String channel;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private Thread subThread;

    public PayNotifyBus(JavaPlugin plugin, Notify notify, PayToggleStore store) {
        this.plugin = plugin;
        this.notify = notify;
        this.store = store;

        var c = plugin.getConfig();

        String host = c.getString("redis.host", "127.0.0.1");
        int port = c.getInt("redis.port", 6379);
        String password = c.getString("redis.password", "");
        boolean ssl = c.getBoolean("redis.ssl", false);
        int db = c.getInt("redis.database", 0);
        int timeoutMs = c.getInt("redis.timeoutMs", 2000);

        String keyPrefix = c.getString("redis.keyPrefix", "paytoggle:");
        this.channel = keyPrefix + "paynotify";

        JedisClientConfig clientConfig = DefaultJedisClientConfig.builder()
                .password(password == null || password.isBlank() ? null : password)
                .database(db)
                .ssl(ssl)
                .timeoutMillis(timeoutMs)
                .build();

        this.pool = new JedisPool(new HostAndPort(host, port), clientConfig);
    }

    public void publishReceive(UUID receiverUuid, String senderName, String receiverName, double amount) {
        if (receiverUuid == null) return;

        try (Jedis j = pool.getResource()) {
            j.publish(channel, encodeReceive(receiverUuid, senderName, receiverName, amount));
        } catch (Exception ex) {
            plugin.getLogger().warning("Failed to publish pay notify: " + ex.getMessage());
        }
    }

    public void start() {
        if (!running.compareAndSet(false, true)) return;

        subThread = new Thread(this::runSubscriber, "PayToggle-PayNotifyBus");
        subThread.setDaemon(true);
        subThread.start();
    }

    public void stop() {
        running.set(false);
        try {
            pool.close();
        } catch (Exception ignored) {}
    }

    private void runSubscriber() {
        JedisPubSub sub = new JedisPubSub() {
            @Override
            public void onMessage(String ch, String message) {
                if (!running.get() || message == null || message.isBlank()) return;

                Packet pkt = decode(message);
                if (pkt == null) return;

                Bukkit.getScheduler().runTask(plugin, () -> {
                    Player r = Bukkit.getPlayer(pkt.receiverUuid);
                    if (r == null || !r.isOnline()) return;

                    // 🔒 Respect payalerts toggle
                    if (!store.isPayAlertsEnabled(r.getUniqueId())) return;

                    String template = plugin.getConfig().getString("messages.pay_receiver", "");
                    if (template == null || template.isBlank()) return;

                    String out = template
                            .replace("%sender%", pkt.senderName)
                            .replace("%target%", safeName(r))
                            .replace("%amount%", formatAmount(pkt.amount));

                    notify.send(r, out);
                    notify.play(r, "pay.receive_sound");
                });
            }
        };

        try (Jedis j = pool.getResource()) {
            j.subscribe(sub, channel);
        } catch (Exception ex) {
            if (running.get()) {
                plugin.getLogger().warning("PayNotifyBus stopped: " + ex.getMessage());
            }
        }
    }

    private static String safeName(Player p) {
        return p.getName() == null ? "player" : p.getName();
    }

    private String formatAmount(double amount) {
        if (Math.floor(amount) == amount) return String.valueOf((long) amount);
        return String.valueOf(amount);
    }

    // ===== Packet =====

    private static String encodeReceive(UUID receiverUuid, String senderName, String receiverName, double amount) {
        return VERSION + "|recv|" + receiverUuid + "|" + esc(senderName) + "|" + esc(receiverName) + "|" + amount;
    }

    private static Packet decode(String s) {
        try {
            String[] p = s.split("\\|", -1);
            if (p.length != 6 || !VERSION.equals(p[0])) return null;
            return new Packet(
                    UUID.fromString(p[2]),
                    unesc(p[3]),
                    unesc(p[4]),
                    Double.parseDouble(p[5])
            );
        } catch (Exception e) {
            return null;
        }
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("|", "\\p");
    }

    private static String unesc(String s) {
        return s.replace("\\p", "|").replace("\\\\", "\\");
    }

    private record Packet(UUID receiverUuid, String senderName, String receiverName, double amount) {}
}
