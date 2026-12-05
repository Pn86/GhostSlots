# GhostSlots

> **说明：本项目的代码与文档由 AI 生成**，人类负责提出需求、测试与验收。
> 使用前请自行 review，生产环境风险自负。

往任意容器里放“只在客户端存在”的槽位 —— 纯 NMS 反射，无任何前置依赖。

服务端的数据一格都不动，客户端却能看见一个物品；点它的时候回调到你自己的代码。
它不绑定任何用途：菜单、HUD 面板、商店、技能栏、小游戏 UI、信息展示……只要你想
“给客户端看一个不存在的东西”，都能直接用它。

## 典型用途

- 在玩家自己的背包（尤其是合成成品格）里画按钮 / 状态图标，不占用、不污染真实背包
- 给容器界面加一个纯展示的物品（排行、余额、进度、冷却条），真实格子留给玩家放东西
- 小游戏里做技能栏、倒计时图标、选择面板
- 任何“服务端不该真有这个物品，但玩家要看到并能点”的场景

## 用法

```java
GhostSlots.init(this);                  // onEnable，返回 false 表示反射链不可用

GhostView v = GhostSlots.view(player);
v.set(0, itemStack);                    // 0 = 玩家背包的合成成品格
v.onClick(0, (p, clickType, button) -> p.sendMessage("hi"));

GhostSlots.shutdown();                  // onDisable
```

常用 API：

- `GhostSlots.init(plugin)` —— 注册监听 + 2 tick 重发任务；反射不可用时返回 `false`
- `GhostSlots.view(player)` / `existing(player)` —— 取（或创建）某个玩家的视图
- `GhostSlots.close(player)` / `shutdown()` —— 清掉视图
- `v.set(slot, item)` —— 客户端显示，`null`/空气等于移除
- `v.onClick(slot, cb)` —— 点在幽灵槽位上时回调，`clickType` 是点击类型名
  （`PICKUP` / `QUICK_MOVE` / `SWAP` / `THROW` …），`button` 是 0/1
- `v.remove(slot)` / `clear()` —— 清掉（`clear()` 会整包还原服务端真实内容）
- `v.clearQuiet()` —— 只清本地记录、不发包，用于重画界面（避免闪一下真实物品）
- `v.blank(true)` —— 空白模式：除幽灵槽位外全部发空气
- `v.refreshNow()` —— 立刻按当前状态整包同步一次（点完东西马上补一帧）
- `v.isGhost(slot)` —— 这个槽位现在有没有幽灵

槽位用容器原始槽位：玩家背包窗口 `0`=合成成品格、`1-4`=合成格、`5-8`=盔甲、
`9-35`=背包、`36-44`=快捷栏、`45`=副手；打开箱子/工作台等容器时就是那个容器的槽位。

## 实现要点

1. **只发包，不拦包**：每 2 tick 给客户端补发一次 `ClientboundContainerSetSlot`
   （windowId 跟随当前打开的容器），服务端的全量同步冲掉它也会被补回来；
2. **点击走 Bukkit 事件**：`InventoryClickEvent` 在 `LOWEST` 优先级把命中幽灵槽位的点击
   `setCancelled(true)` 并回调。服务端看到的是合法点击，不会和反作弊打架；
3. **窗口守卫**：只有当玩家开着窗口 `0`（自己背包）时才发包，避免把按钮画到别人的容器上；
4. **空白模式**：`blank(true)` 时整包发送“除幽灵外全空气”，并顺带清掉光标上的残留物品；
5. **还原不抹真物品**：清掉幽灵时读服务端槽位真实物品再回发，不会把合成成品闪没。

## 兼容性

Paper / Folia 1.21+（Mojang 映射，Java 21）。反射拿不到东西时 `init` 返回 `false`，
调用方自行降级即可，不会抛异常。

已验证：Paper 1.21.8 / Leaf 1.21.11。

## 构建

`mvn package`，产物：

- `ghostslots/target/ghostslots-0.1.0.jar`
- `demo/target/PnGhostDemo-0.1.0.jar`（演示插件，指令 `/ghostdemo`、`/ghostdemo table`、`/ghostdemo off`）

## 许可

MIT
