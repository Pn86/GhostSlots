package com.pn86.ghostslots;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * GhostSlots —— 往玩家背包界面里塞“只在客户端存在”的按钮。
 *
 * <pre>
 * GhostSlots.init(this);
 * GhostView v = GhostSlots.view(player);
 * v.set(0, item);
 * v.onClick(0, (p, type, button) -> p.sendMessage("hi"));
 * </pre>
 *
 * 实现要点：只发 ClientboundContainerSetSlot（每 2 tick 重发一次），服务端背包一格不动；
 * 点击不做任何 netty 拦截（那会和包监听型反作弊打架），而是在 InventoryClickEvent 里
 * 取消掉对幽灵槽位的点击并回调，服务端收到的是合法点击，反作弊不会崩。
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

            @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
            public void onClick(InventoryClickEvent e) {
                if (!(e.getWhoClicked() instanceof Player)) return;
                Player p = (Player) e.getWhoClicked();
                GhostView v = VIEWS.get(p.getUniqueId());
                if (v == null) return;
                if (e.getView().getTopInventory().getType() != InventoryType.CRAFTING) return;
                int raw = e.getRawSlot();
                if (raw < 0 || !v.hasGhost(raw)) return;
                e.setCancelled(true);
                GhostClick handler = v.handler(raw);
                if (handler == null) return;
                try { handler.onClick(p, typeOf(e), buttonOf(e)); }
                catch (Throwable t) { t.printStackTrace(); }
            }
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

    private static String typeOf(InventoryClickEvent e) {
        ClickType c = e.getClick();
        if (c == ClickType.SHIFT_LEFT || c == ClickType.SHIFT_RIGHT) return "QUICK_MOVE";
        if (c == ClickType.SWAP_OFFHAND || c == ClickType.NUMBER_KEY) return "SWAP";
        if (c == ClickType.DROP || c == ClickType.CONTROL_DROP) return "THROW";
        return "PICKUP";
    }

    private static int buttonOf(InventoryClickEvent e) {
        return e.isRightClick() ? 1 : 0;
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
