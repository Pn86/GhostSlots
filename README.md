# GhostSlots

往玩家背包、甚至任何容器里放“只在客户端存在”的按钮 —— 纯 NMS 反射，无任何前置。

## 它解决什么

Bukkit 没法在玩家自己的背包（尤其合成成品格）里显示菜单按钮：你改了服务端物品，
玩家看到的就是真物品，会被拿走、被合成、被丢掉。GhostSlots 走的是客户端渲染：
服务端背包一格都不动，客户端看起来有一个按钮，点击由插件自己接。

## 用法

```java
GhostSlots.init(this);                  // onEnable

GhostView v = GhostSlots.view(player);
v.set(0, itemStack);                    // 0 = 玩家背包的合成成品格
v.onClick(0, (p, clickType, button) -> p.sendMessage("hi"));

GhostSlots.shutdown();                  // onDisable
```

- `set(slot, item)` —— 客户端显示，`null`/空气等于移除
- `onClick(slot, cb)` —— 点在幽灵槽位上时回调，`clickType` 是 NMS 点击枚举名
  （`PICKUP` / `QUICK_MOVE` / `SWAP` / `THROW` ...），`button` 是 0/1
- `remove(slot)` / `clear()` —— 清掉
- 槽位用容器原始槽位：玩家背包窗口 `0`=合成成品格、`1-4`=合成格、`5-8`=盔甲、
  `9-44`=背包、`45`=副手；打开工作台等容器时就是那个容器的槽位

## 实现要点

1. 反射把 Netty 管线挂到玩家连接上（`pipeline.addBefore("packet_handler", ...)`）；
2. 每 2 tick 发一次 `ClientboundContainerSetSlot`（windowId 跟随当前打开的容器），
   把假物品重新钉回客户端 —— 服务端的全量同步冲掉它也能立刻补回来；
3. 入站的 `ServerboundContainerClickPacket` 命中幽灵槽位时直接吞掉，
   服务端永远看不到这次点击，插件回调里想干什么都行；
4. 吞掉之后补发光标槽位（服务端真实 `carried`）并重发幽灵物品，
   消掉客户端预测出来的幽灵物品。

## 兼容性

Paper / Folia 1.21+（Mojang 映射，Java 21）。反射拿不到东西时 `init` 返回 false，
调用方自行降级即可，不会抛异常。

## 构建

`mvn package`，产物 `ghostslots/target/ghostslots-0.1.0.jar`，
演示插件 `demo/target/PnGhostDemo-0.1.0.jar`（`/ghostdemo`、`/ghostdemo table`、`/ghostdemo off`）。
