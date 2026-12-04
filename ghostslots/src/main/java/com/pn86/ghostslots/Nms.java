package com.pn86.ghostslots;

import io.netty.channel.Channel;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 极薄的 NMS 反射层（Mojang 映射）。所有调用都吞异常，出错只影响单个功能。 */
final class Nms {

    private static final Map<String, Field> FIELDS = new ConcurrentHashMap<>();
    private static final Map<String, Method> METHODS = new ConcurrentHashMap<>();

    static final Class<?> SET_SLOT = find("net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket");
    private static final Class<?> ITEM_STACK = find("net.minecraft.world.item.ItemStack");
    private static final Class<?> CONTENT = find("net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket");

    static final String HANDLER_NAME = "pn86_ghostslots";

    static volatile String lastError = "";

    private Nms() {}

    private static Class<?> find(String name) {
        try { return Class.forName(name); } catch (Throwable t) { return null; }
    }

    static boolean ok() {
        return SET_SLOT != null && ITEM_STACK != null && CONTENT != null;
    }

    private static Field field(Class<?> type, String... names) {
        String key = type.getName() + '|' + String.join(",", names);
        Field cached = FIELDS.get(key);
        if (cached != null) return cached;
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (String n : names) {
                try {
                    Field f = c.getDeclaredField(n);
                    f.setAccessible(true);
                    FIELDS.put(key, f);
                    return f;
                } catch (NoSuchFieldException ignored) { }
            }
        }
        throw new IllegalStateException("找不到字段 " + String.join("/", names) + " @ " + type.getSimpleName());
    }

    static Object get(Object owner, String... names) {
        try { return field(owner.getClass(), names).get(owner); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    static int getInt(Object owner, String... names) {
        Object v = get(owner, names);
        return v instanceof Number ? ((Number) v).intValue() : -999;
    }

    private static Method method(Class<?> type, String name, int params) {
        String key = type.getName() + '#' + name + '/' + params;
        Method cached = METHODS.get(key);
        if (cached != null) return cached;
        for (Method m : type.getMethods()) {
            if (m.getName().equals(name) && m.getParameterCount() == params) {
                m.setAccessible(true);
                METHODS.put(key, m);
                return m;
            }
        }
        throw new IllegalStateException("找不到方法 " + name + " @ " + type.getSimpleName());
    }

    static Object handle(Player p) {
        try { return method(p.getClass(), "getHandle", 0).invoke(p); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    private static Object listener(Object handle) { return get(handle, "connection"); }

    private static Object connection(Object handle) { return get(listener(handle), "connection"); }

    static Channel channel(Player p) {
        try { return (Channel) get(connection(handle(p)), "channel"); }
        catch (Throwable t) { return null; }
    }

    private static Object menu(Object handle) { return get(handle, "containerMenu"); }

    static int containerId(Player p) {
        try { return getInt(menu(handle(p)), "containerId"); }
        catch (Throwable t) { return -1; }
    }

    private static int stateId(Object menu) {
        try { return getInt(menu, "stateId"); }
        catch (Throwable t) {
            try { return ((Number) method(menu.getClass(), "getStateId", 0).invoke(menu)).intValue(); }
            catch (Throwable t2) { return 0; }
        }
    }

    private static Object emptyItem() {
        try { return field(ITEM_STACK, "EMPTY").get(null); }
        catch (Throwable t) { return null; }
    }

    private static Method asNmsCopy;

    static Object nmsItem(ItemStack bukkit) {
        try {
            if (bukkit == null || bukkit.getType().isAir()) return emptyItem();
            if (asNmsCopy == null) {
                Class<?> c = bukkit.getClass();
                while (c != null && !c.getName().endsWith("CraftItemStack")) c = c.getSuperclass();
                if (c == null) {
                    try { c = Class.forName("org.bukkit.craftbukkit.inventory.CraftItemStack"); }
                    catch (Throwable t) {
                        c = Class.forName(org.bukkit.Bukkit.getServer().getClass().getPackage().getName() + ".inventory.CraftItemStack");
                    }
                }
                asNmsCopy = c.getMethod("asNMSCopy", ItemStack.class);
                asNmsCopy.setAccessible(true);
            }
            return asNmsCopy.invoke(null, bukkit);
        } catch (Throwable t) { return emptyItem(); }
    }

    private static void send(Object handle, Object packet) {
        if (packet == null) return;
        try {
            Object l = listener(handle);
            method(l.getClass(), "send", 1).invoke(l, packet);
        } catch (Throwable ignored) { }
    }

    /** 按 record 组件名构造包，避免同类型参数顺序错位；不是 record 就退回构造器。 */
    private static Object build(Class<?> type, Map<String, Object> byName) {
        Object rec = buildRecord(type, byName);
        if (rec != null) return rec;
        return buildCtor(type, byName);
    }

    /** 非 record 时的兜底：找 (int,int,int,ItemStack) 构造器。 */
    private static Object buildCtor(Class<?> type, Map<String, Object> byName) {
        Object item = byName.get("itemStack");
        if (item == null) return null;
        Object wid = byName.get("containerId"), sid = byName.get("stateId"), slot = byName.get("slot");
        if (wid == null || sid == null || slot == null) return null;
        for (Constructor<?> c : type.getDeclaredConstructors()) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length == 4 && p[0] == int.class && p[1] == int.class && p[2] == int.class && p[3].isInstance(item)) {
                try {
                    c.setAccessible(true);
                    return c.newInstance(((Number) wid).intValue(), ((Number) sid).intValue(), ((Number) slot).intValue(), item);
                } catch (Throwable ignored) { }
            }
        }
        return null;
    }

    private static Object buildRecord(Class<?> type, Map<String, Object> byName) {
        try {
            if (!type.isRecord()) return null;
            RecordComponent[] comps = type.getRecordComponents();
            Object[] args = new Object[comps.length];
            Class<?>[] types = new Class<?>[comps.length];
            for (int i = 0; i < comps.length; i++) {
                String n = comps[i].getName();
                if (!byName.containsKey(n) || byName.get(n) == null && !n.equals("itemStack") && !n.equals("item")) return null;
                args[i] = byName.get(n);
                types[i] = comps[i].getType();
            }
            Constructor<?> ctor = type.getDeclaredConstructor(types);
            ctor.setAccessible(true);
            return ctor.newInstance(args);
        } catch (Throwable ignored) { return null; }
    }

    /** 让某窗口的某槽位在客户端显示成 item（纯客户端，不动服务端数据）。 */
    static void sendSetSlot(Player p, int windowId, int slot, ItemStack item) {
        try {
            Object h = handle(p);
            Object menu = menu(h);
            int wid = windowId >= 0 ? windowId : getInt(menu, "containerId");
            Object nms = nmsItem(item);
            Map<String, Object> f = new HashMap<>();
            f.put("containerId", wid);
            f.put("windowId", wid);
            f.put("stateId", stateId(menu));
            f.put("slot", slot);
            f.put("itemStack", nms);
            f.put("item", nms);
            Object pkt = build(SET_SLOT, f);
            if (pkt == null) { lastError = "build=null"; return; }
            send(h, pkt);
        } catch (Throwable t) { lastError = t.toString(); }
    }

    /** 发一次完整的窗口内容：既能一次性铺满幽灵，也能把客户端（含光标）还原成服务端真实状态。 */
    static void sendContent(Player p, java.util.Map<Integer, org.bukkit.inventory.ItemStack> ghosts,
                            boolean blankRest) {
        try {
            Object h = handle(p);
            Object m = menu(h);
            java.util.List<?> slotList = slotList(m);
            if (slotList == null) return;
            java.util.List<Object> items = new java.util.ArrayList<>();
            for (int i = 0; i < slotList.size(); i++) {
                Object cs = slotList.get(i);
                Object nms = cs == null ? null : invokeNoArg(cs, "getItem");
                org.bukkit.inventory.ItemStack g = ghosts.get(i);
                if (g != null) {
                    Object conv = nmsItem(g);
                    if (conv != null) nms = conv;
                } else if (blankRest && i <= 45) {
                    nms = emptyStack();
                }
                items.add(nms == null ? emptyStack() : nms);
            }
            Object empty = emptyStack();
            Object pkt = null;
            for (Constructor<?> c : CONTENT.getDeclaredConstructors()) {
                Class<?>[] pt = c.getParameterTypes();
                if (pt.length == 4 && pt[0] == int.class && pt[1] == int.class
                        && java.util.List.class.isAssignableFrom(pt[2]) && pt[3].isAssignableFrom(empty.getClass())) {
                    c.setAccessible(true);
                    pkt = c.newInstance(0, stateId(m), items, empty);
                    break;
                }
            }
            if (pkt == null) pkt = build(CONTENT, mapOf("containerId", 0, "windowId", 0,
                    "stateId", stateId(m), "items", items, "itemStacks", items, "carriedItem", empty));
            if (pkt != null) send(h, pkt);
            else lastError = "content=null";
        } catch (Throwable t) { lastError = "content:" + t; }
    }

    private static java.util.Map<String, Object> mapOf(Object... kv) {
        java.util.Map<String, Object> m2 = new HashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) m2.put((String) kv[i], kv[i + 1]);
        return m2;
    }

    private static Object emptyStack() {
        try {
            Field f = ITEM_STACK.getField("EMPTY");
            return f.get(null);
        } catch (Throwable t) { return null; }
    }

    private static java.util.List<?> slotList(Object menu) {
        try {
            Field f = field(menu.getClass(), "slots");
            if (f != null) return (java.util.List<?>) f.get(menu);
        } catch (Throwable ignored) { }
        return null;
    }

    private static Object invokeNoArg(Object target, String name) {
        try {
            java.lang.reflect.Method mm = method(target.getClass(), name, 0);
            return mm == null ? null : mm.invoke(target);
        } catch (Throwable t) { return null; }
    }

    /** 读服务端此刻某个容器槽位里的真实物品（用来把幽灵槽位还原成本来的东西，而不是空气）。 */
    static org.bukkit.inventory.ItemStack serverSlotItem(Player p, int slot) {
        try {
            Object h = handle(p);
            Object m = menu(h);
            Object containerSlot = method(m.getClass(), "getSlot", 1) == null ? null : null;
            java.lang.reflect.Method getSlot = null;
            for (java.lang.reflect.Method mm : m.getClass().getMethods()) {
                if (mm.getName().equals("getSlot") && mm.getParameterCount() == 1
                        && mm.getParameterTypes()[0] == int.class) { getSlot = mm; break; }
            }
            if (getSlot == null) return null;
            Object cs = getSlot.invoke(m, slot);
            if (cs == null) return null;
            Object nms = null;
            for (java.lang.reflect.Method mm : cs.getClass().getMethods()) {
                if (mm.getName().equals("getItem") && mm.getParameterCount() == 0) { nms = mm.invoke(cs); break; }
            }
            if (nms == null) return null;
            Class<?> craft = Class.forName("org.bukkit.craftbukkit.inventory.CraftItemStack");
            java.lang.reflect.Method copy = craft.getMethod("asBukkitCopy", ITEM_STACK);
            return (org.bukkit.inventory.ItemStack) copy.invoke(null, nms);
        } catch (Throwable t) { lastError = "slotItem:" + t; return null; }
    }

    /** 逐步跑一遍反射链，返回每一步的结果，方便排查。 */
    static String selftest(Player p) {
        StringBuilder sb = new StringBuilder("ok=").append(ok());
        try {
            Object h = handle(p);
            sb.append("; handle=").append(h.getClass().getSimpleName());
            Object l = listener(h);
            sb.append("; listener=").append(l.getClass().getSimpleName());
            Object c = connection(h);
            sb.append("; conn=").append(c.getClass().getSimpleName());
            Channel ch = channel(p);
            sb.append("; channel=").append(ch != null);
            Object m = menu(h);
            sb.append("; menu=").append(m.getClass().getSimpleName());
            sb.append("; wid=").append(getInt(m, "containerId"));
            sb.append("; sid=").append(stateId(m));
            sb.append("; item=").append(nmsItem(new org.bukkit.inventory.ItemStack(org.bukkit.Material.DIAMOND)).getClass().getSimpleName());
            Map<String, Object> f = new HashMap<>();
            f.put("containerId", 0); f.put("windowId", 0); f.put("stateId", stateId(m));
            f.put("slot", 0); f.put("itemStack", nmsItem(new org.bukkit.inventory.ItemStack(org.bukkit.Material.DIAMOND)));
            f.put("item", nmsItem(new org.bukkit.inventory.ItemStack(org.bukkit.Material.DIAMOND)));
            sb.append("; rec=").append(SET_SLOT.isRecord());
            if (SET_SLOT.isRecord()) {
                StringBuilder cn = new StringBuilder();
                for (RecordComponent rc : SET_SLOT.getRecordComponents()) cn.append(rc.getName()).append(',');
                sb.append(" comps=").append(cn);
            } else {
                sb.append(" ctors=").append(SET_SLOT.getDeclaredConstructors().length);
            }
            sb.append("; pkt=").append(build(SET_SLOT, f) != null);
        } catch (Throwable t) { sb.append("; ERR=").append(t); }
        return sb.toString();
    }
}
