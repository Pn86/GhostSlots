package com.pn86.ghostslots;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 一个玩家的幽灵槽位视图。槽位就是容器原始槽位（玩家背包窗口 0：0 合成成品、1-4 合成格、
 * 5-8 盔甲、9-35 背包、36-44 快捷栏、45 副手）。
 *
 * 只往外发包，绝不碰服务端数据；不管别人（反作弊/其他插件）怎么记账，服务端看到的都是真实物品。
 */
public final class GhostView {

    /** 幽灵固定发往玩家自己的背包窗口（0）。开着箱子时一律不发，免得画到别人的格子上。 */
    private static final int PLAYER_WINDOW = 0;

    private final Player player;
    private final Map<Integer, ItemStack> ghosts = new LinkedHashMap<>();
    private final Map<Integer, GhostClick> clicks = new LinkedHashMap<>();
    private boolean closed;

    GhostView(Player player) { this.player = player; }

    public Player player() { return player; }

    public int windowId() { return PLAYER_WINDOW; }

    /** 现在能不能往客户端发（背包界面在开着、并且不是别的容器）。 */
    private boolean active() {
        return !closed && player.isOnline() && Nms.containerId(player) == PLAYER_WINDOW;
    }

    public GhostView set(int slot, ItemStack item) {
        if (closed) return this;
        if (item == null || item.getType().isAir()) return remove(slot);
        ghosts.put(slot, item.clone());
        if (active()) push(slot);
        return this;
    }

    public GhostView onClick(int slot, GhostClick handler) {
        if (handler == null) clicks.remove(slot);
        else clicks.put(slot, handler);
        return this;
    }

    public GhostView remove(int slot) {
        boolean had = ghosts.remove(slot) != null;
        clicks.remove(slot);
        if (had && active()) restore(slot);
        return this;
    }

    public GhostView clear() {
        if (ghosts.isEmpty()) { clicks.clear(); return this; }
        if (active()) {
            for (Integer slot : ghosts.keySet()) restore(slot);
        }
        ghosts.clear();
        clicks.clear();
        return this;
    }

    /**
     * 把槽位还原成服务端真实物品。
     * 注意不能直接发空气：那样会把客户端上的合成成品也抹掉（会「闪一下然后成品不出现」）。
     */
    private void restore(int slot) {
        org.bukkit.inventory.ItemStack real = Nms.serverSlotItem(player, slot);
        Nms.sendSetSlot(player, PLAYER_WINDOW, slot, real);
    }

    public void close() { GhostSlots.close(player); }

    boolean hasGhost(int slot) { return !closed && ghosts.containsKey(slot); }

    GhostClick handler(int slot) { return clicks.get(slot); }

    void push(int slot) {
        ItemStack item = ghosts.get(slot);
        if (item != null) Nms.sendSetSlot(player, PLAYER_WINDOW, slot, item);
    }

    void tick() {
        if (closed || !player.isOnline()) { GhostSlots.close(player); return; }
        if (ghosts.isEmpty()) return;
        if (!active()) return;
        for (Integer slot : ghosts.keySet()) push(slot);
    }

    void dispose() {
        closed = true;
        ghosts.clear();
        clicks.clear();
    }
}
