package com.pn86.ghostslots;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * GhostSlots —— 往玩家背包 / 任意容器里塞“只在客户端存在”的按钮。
 *
 * <pre>
 * GhostSlots.init(this);
 * GhostView v = GhostSlots.view(player);
 * v.set(0, item);
 * v.onClick(0, (p, type, button) -> p.sendMessage("hi"));
 * GhostSlots.shutdown();
 * </pre>
 */
public final class GhostSlots {

    private static Plugin plugin;
    private static BukkitTask task;
    private static final Map<UUID, GhostView> VIEWS = new ConcurrentHashMap<>();

    private GhostSlots() {}

    /** @return 反射是否可用（false 时调用方自行降级，不会抛异常）。 */
    public static boolean init(Plugin owner) {
        if (plugin != null) return Nms.ok();
        plugin = owner;
        if (!Nms.ok()) return false;
        Bukkit.getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void onQuit(PlayerQuitEvent e) { close(e.getPlayer()); }
        }, owner);
        task = Bukkit.getScheduler().runTaskTimer(owner, GhostSlots::tickAll, 1L, 2L);
        return true;
    }

    public static boolean available() { return Nms.ok(); }

    /** 反射链自检，出错时把每一步打出来。 */
    public static String selftest(Player player) { return Nms.selftest(player); }

    /** 最近一次发包失败的原因（空串表示没出错）。 */
    public static String lastError() { return Nms.lastError; }

    static Plugin plugin() { return plugin; }

    public static GhostView view(Player player) {
        return VIEWS.computeIfAbsent(player.getUniqueId(), u -> new GhostView(player));
    }

    public static GhostView existing(Player player) { return VIEWS.get(player.getUniqueId()); }

    public static void close(Player player) {
        GhostView v = VIEWS.remove(player.getUniqueId());
        if (v != null) v.dispose();
    }

    private static void tickAll() {
        if (VIEWS.isEmpty()) return;
        for (UUID id : new HashSet<>(VIEWS.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p == null || !p.isOnline()) { closeById(id); continue; }
            GhostView v = VIEWS.get(id);
            if (v != null) v.tick();
        }
    }

    private static void closeById(UUID id) {
        GhostView v = VIEWS.remove(id);
        if (v != null) v.dispose();
    }

    public static void shutdown() {
        if (task != null) task.cancel();
        task = null;
        for (GhostView v : VIEWS.values()) v.dispose();
        VIEWS.clear();
        plugin = null;
    }
}
