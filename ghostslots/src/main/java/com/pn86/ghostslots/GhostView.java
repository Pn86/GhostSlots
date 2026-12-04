package com.pn86.ghostslots;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 一个玩家的幽灵槽位视图。槽位就是容器原始槽位（玩家背包窗口 0 = 合成成品格）。
 * 物品只存在于客户端，服务端一格都不改。
 */
public final class GhostView {

    private final Player player;
    private final Map<Integer, ItemStack> ghosts = new LinkedHashMap<>();
    private final Map<Integer, GhostClick> clicks = new LinkedHashMap<>();
    int windowId;
    private boolean closed;

    GhostView(Player player) {
        this.player = player;
        this.windowId = Nms.containerId(player);
        Nms.inject(player, this);
    }

    public Player player() { return player; }

    /** 当前跟踪的容器窗口号（玩家背包是 0）。 */
    public int windowId() { return windowId; }

    public GhostView set(int slot, ItemStack item) {
        if (closed) return this;
        if (item == null || item.getType().isAir()) return remove(slot);
        ghosts.put(slot, item.clone());
        push(slot);
        return this;
    }

    public GhostView onClick(int slot, GhostClick handler) {
        if (handler == null) clicks.remove(slot);
        else clicks.put(slot, handler);
        return this;
    }

    public GhostView remove(int slot) {
        ghosts.remove(slot);
        clicks.remove(slot);
        if (!closed) Nms.sendSetSlot(player, windowId, slot, null);
        return this;
    }

    public GhostView clear() {
        for (Integer slot : ghosts.keySet()) Nms.sendSetSlot(player, windowId, slot, null);
        ghosts.clear();
        clicks.clear();
        return this;
    }

    public void close() { GhostSlots.close(player); }

    boolean matches(int otherWindowId) { return !closed && otherWindowId == windowId; }

    boolean hasGhost(int slot) { return ghosts.containsKey(slot); }

    void push(int slot) {
        ItemStack item = ghosts.get(slot);
        if (item != null) Nms.sendSetSlot(player, windowId, slot, item);
    }

    /** 点到幽灵槽位：先修好客户端预测，再回调。 */
    void packetClick(int slot, String clickType, int button) {
        Bukkit.getScheduler().runTask(GhostSlots.plugin(), () -> {
            if (closed || !player.isOnline()) return;
            boolean sameWindow = Nms.containerId(player) == windowId;
            for (Integer s : ghosts.keySet()) push(s);
            Nms.sendCursor(player);
            if (!sameWindow) return;
            GhostClick handler = clicks.get(slot);
            if (handler != null) {
                try { handler.onClick(player, clickType, button); }
                catch (Throwable t) { t.printStackTrace(); }
            }
        });
    }

    void tick() {
        if (closed || !player.isOnline()) { GhostSlots.close(player); return; }
        windowId = Nms.containerId(player);
        if (ghosts.isEmpty()) return;
        for (Integer slot : ghosts.keySet()) push(slot);
    }

    void dispose() {
        closed = true;
        ghosts.clear();
        clicks.clear();
        Nms.uninject(player);
    }
}
