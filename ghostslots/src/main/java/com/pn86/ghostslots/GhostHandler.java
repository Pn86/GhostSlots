package com.pn86.ghostslots;

import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;

/** 把落在幽灵槽位上的点击包吞掉，交给 GhostView 处理。 */
final class GhostHandler extends ChannelDuplexHandler {

    private final GhostView view;

    GhostHandler(GhostView view) { this.view = view; }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (Nms.CLICK != null && Nms.CLICK.isInstance(msg)) {
            try {
                int windowId = Nms.getInt(msg, "containerId");
                int slot = Nms.getInt(msg, "slotNum", "slot");
                if (view.matches(windowId) && view.hasGhost(slot)) {
                    String type = String.valueOf(Nms.get(msg, "clickType"));
                    int button = Nms.getInt(msg, "buttonNum", "button");
                    view.packetClick(slot, type, button);
                    return;
                }
            } catch (Throwable ignored) { }
        }
        ctx.fireChannelRead(msg);
    }
}
