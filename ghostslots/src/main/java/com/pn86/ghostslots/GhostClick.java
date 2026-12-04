package com.pn86.ghostslots;

import org.bukkit.entity.Player;

/** 幽灵槽位被点击时的回调。clickType 为 NMS 点击枚举名（PICKUP / QUICK_MOVE / SWAP / THROW ...）。 */
public interface GhostClick {
    void onClick(Player player, String clickType, int button);
}
