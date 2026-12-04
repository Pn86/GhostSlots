package com.pn86.ghostdemo;

import com.pn86.ghostslots.GhostSlots;
import com.pn86.ghostslots.GhostView;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Arrays;

public final class GhostDemoPlugin extends JavaPlugin implements Listener {

    @Override
    public void onEnable() {
        boolean ok = GhostSlots.init(this);
        getLogger().info("GhostSlots 可用: " + ok);
        Bukkit.getPluginManager().registerEvents(this, this);
    }

    @Override
    public void onDisable() {
        GhostSlots.shutdown();
    }

    /** 测试用：玩家一进来就在背包成品格放按钮，并把点击打到控制台。 */
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!p.isOnline()) return;
            GhostView v = GhostSlots.view(p);
            v.set(0, button());
            v.onClick(0, (pl, type, bt) -> {
                getLogger().info("GHOSTCLICK " + pl.getName() + " type=" + type + " button=" + bt);
                pl.sendMessage("§a点到了！type=" + type);
            });
            getLogger().info("GHOSTSET " + p.getName() + " window=" + v.windowId());
            getLogger().info("SELFTEST " + GhostSlots.selftest(p));
            getLogger().info("LASTERR [" + GhostSlots.lastError() + "]");
        }, 20L);
    }

    private ItemStack button() {
        ItemStack it = new ItemStack(Material.DIAMOND);
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§b§l背包菜单");
            meta.setLore(Arrays.asList("§7点我试试", "§8（我是假的，不在服务端）"));
            it.setItemMeta(meta);
        }
        return it;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("只能玩家执行");
            return true;
        }
        GhostView view = GhostSlots.view(p);
        String sub = args.length > 0 ? args[0].toLowerCase() : "";

        switch (sub) {
            case "off" -> {
                view.clear();
                p.sendMessage("§e已清空幽灵槽位");
            }
            case "table" -> {
                p.openInventory(Bukkit.createInventory(null, InventoryType.WORKBENCH));
                Bukkit.getScheduler().runTaskLater(this, () -> view.set(0, button()), 3L);
                p.sendMessage("§a工作台成品格已塞入按钮，点一下看看");
            }
            default -> {
                view.set(0, button());
                view.onClick(0, (player, type, button) ->
                        player.sendMessage("§a点到了！clickType=" + type + " button=" + button));
                p.sendMessage("§a背包成品格已塞入按钮，按 E 打开背包看看");
            }
        }
        return true;
    }
}
