# Inbound Checkpoint — 开发路线（工作文档）

> `PLAN.md` 是整个模组的历史设计/决策记录，内容多但**不会影响开发**；日常开发以本文件为准，
> 需要背景时再回查 `PLAN.md` 的对应小节。
>
> 分支：`feature/inbound-checkpoint`

## 目标

让中转仓库里的包裹经过入库检查站：

1. 读取包裹内容；
2. 查询各仓库站点的**剩余可插入容量**；
3. 按优先级 + 同类亲和 + 容量拆包/并包；
4. 生成带目标地址的包裹；
5. 塞进**贴在同一个中转容器上的原版打包机**，由正上方 Frogport 抽走；
6. 目标仓库用原版 Packager 拆包入库；
7. 失败可退回，不吞包。

## 设计原则：网络自治优先（重要）

- 被仓库站点/检查站接管的容器应尽量只由网络自己修改：入库、整理、出库、退回都走检查站/站点/任务，不鼓励玩家或其他模组直接往目标容器里塞东西。
- 规划器的容量预留只覆盖网络自己已经承诺的包裹和暂存预分配，**不覆盖**外部并发插入。外部修改会绕过预留，产生“规划后、到达前被塞满”的竞态。
- 因此不要把“目标容器不会被外部修改”当成绝对前提；到达时仍应做容量校验/退回/改道等防御。但设计上应优先把外部修改视为要避免的边界，而不是正常并发路径。
- 讨论新功能时先问：这次修改是否由网络事务管理？是否会绕过预留？如果会，必须明确写出它的竞态和兜底行为。

## 非目标（第一版）

- 不做全服中央物流调度；
- 不做跨维度远程查询；
- 不做流体包裹（铜保险库单独处理）；
- 不做自动改配方/合成；
- 不依赖 mixin，不修改 Create 的 Repackager。

## 架构

```text
[仓库站点] --address/capacity--> [检查站] --job--> [贴在容器上的打包机] --> Frogport
       ^                                                              |
       |                                                              v
       +---------------- 原版 Packager <---------------- 目标 Frogport
```

- **仓库站点**：贴容器/保险库，发布地址、内容摘要、容量；可选预留。
- **检查站**：读中转包裹，规划并拆包，分配 job。
- **发送端口**：不再有独立方块。检查站背面贴着的那个中转容器（多方块保险库算整个
  多方块）上贴着的普通打包机就是发送端口；检查站把带地址包裹放进它的
  `queuedExitingPackages`，托盘动画/heldBox/唤醒正上方 Frogport 全部由原版打包机完成。
  接库存链接或被红石通电的打包机不当作端口（它们会自己从仓库打包/把仓库内容广播成库存）。
- **接收侧**：Frogport + 原版 Packager，使用我们的 `VaultUnpackingHandler`。

## 阶段

### P0 容量 API（已完成）

- `vault/capacity/CapacitySnapshot`
  - 可变模拟器：`insert(stack)` 返回接受数量，`copy()` 独立推演；
- `CapacityProvider`：
  - `VaultBlockEntity` 实现，聚合整个多方块；
- 实现：
  - 普通物品槽：标准堆叠模拟；
  - 坚固板：剩余件数，任意物品；
  - 黄铜：已有类型几乎无限，新类型消耗类型位；
  - 铜：物品容量为 0；
  - 通用 `IItemHandler`：槽位副本模拟。
- 测试：`CapacitySnapshotTest`（物品槽、坚固板、黄铜类型位、组合、铜）。

### P1 仓库站点

- 新方块/方块实体：
  - 贴容器/保险库；
  - 地址（玩家配置）；
  - 发布 `address -> contents + capacity + version + loaded`；
  - 注册到仓储网络（按 frequency）。
- 第一版先做“被动摘要”：检查站可在同一服务端读取。
- 预留/ack 如果复杂度高，放到 P4。

### P2 检查站（只规划，不发货）

- 读中转仓库包裹（`PackageItem.getContents`）；
- 展平为 `(ItemStack, count)`；
- 查询站点容量快照；
- 输出 `ShipmentPlan`：
  - 每个目标地址的包裹列表；
  - 每个包裹最多 9 格；
  - 同类亲和优先，其次优先级/容量。
- 先写日志/UI，不生成实体包裹。

### P3 发送端口

- 新方块：
  - 9 格包裹缓冲；
  - 接收检查站 job；
  - `PackageItem.containing` + `addAddress`；
  - 放入下方容器，让 Frogport 抽取。
- 不做地址配置；地址完全来自 job。

### P4 并行、预留、失败处理

- 每个地址 `maxParallel`（默认 1）；
- 空闲发送端口分配；
- `reserve(address, contents)` / `release(token)`；
- 在途 token、TTL、失败退回；
- 同类亲和 + 优先级 + 容量匹配。

### P5 UI/收尾

- 检查站界面：站点列表、优先级、并行数、在途数；
- 站点界面：地址、容量、连接状态；
- 配方/模型/贴图/语言；
- 失败提示/日志；
- 性能：缓存、版本号、只在变化时更新。

## 关键数据契约

```java
record WarehouseAdvertisement(
    String address,
    ResourceKey<Level> dimension,
    BlockPos pos,
    long version,
    boolean loaded,
    InventorySummary contents,
    CapacitySnapshot capacity
);

record SendJob(
    String address,
    List<ItemStack> contents,
    Reservation reservation
);
```

- 容量快照必须**可复制**，检查站只在副本上做分配；
- 地址唯一；站点拆除/区块卸载要注销/标记；
- 发送端口不保存地址。

## 第一版验收

- [ ] 物品/安山/黄铜/坚固板/铜的容量 API 正确；
- [ ] 一个站点能发布地址 + 容量；
- [ ] 一个检查站能把一个三物品包裹拆成两个地址；
- [ ] 一个发送端口能生成带地址包裹并被 Frogport 抽走；
- [ ] 目标仓库满时包裹退回/保留，不消失；
- [ ] 多个发送端口并行时不会超卖（至少默认 1 个在途）；
- [ ] 单测 + 自检不回归。

## 待定

1. 站点用 `BlockCapability` 还是直接 `BlockEntity` 查询；
2. 站点是一个多方块一个，还是允许每个部件一个；
3. ~~检查站和发送端口如何连接（相邻/频率/线缆）~~ → 已定：贴在检查站背面容器上的普通打包机（P19）；
4. 预留 ack 用站点回包还是超时轮询；
5. 包裹成本/是否复用原包裹盒。


---

## P2a 规划器（已完成）

`vault/inbound/ShipmentPlanner` 目前已经能脱离方块运行：

- 输入：物品列表 + `WarehouseCandidate`（地址、priority、order、FilterItem、contents、容量快照）；
- 按 `filter -> 容量 -> 同类亲和 -> priority -> order -> 剩余容量` 分配；
- 输出：`地址 -> PackagePlan（每包最多 9 格）` + `unassigned`；
- 单测覆盖：A 只能收一组、B 收剩余；同类亲和压过更高 priority；priority 相同按列表顺序；9 格切包；无容量留 unassigned。

## UI/配置（用户已确认）

### 地址

- 手动输入；
- 复用 Create `AddressEditBox` + `AddressEditBoxHelper`：
  - 玩家背包剪贴板（`#address`）自动补全；
  - 附近剪贴板；
  - 相邻 Packager/Frogport 地址作为 `localAddress` 优先建议；
- 自动发现站点地址作为候选列表，但允许手动输入未发现地址（保存但规划时跳过）。

### 过滤

- 每个地址一个 `FilterItem` 幽灵槽（参考 `StockKeeperCategoryMenu` 的 `InactiveItemHandlerSlot`）；
- 空槽 = 接受全部；
- 非空用 `FilterItemStack.of(filter).test(level, stack, false)`；
- 过滤器不消耗、可取出。

### 优先级

- 数字越大越优先；
- 数字相同按地址列表顺序（order 小的先）；
- UI 提供上移/下移。

### 并行（用户修正）

- `maxWorkers` = 最多分配给该地址的入库发送机/理包机数量，**不是**在途包裹上限；
- 每个发送口一次一个 job，交给 Frogport 后进入 `sendCooldownTicks`（默认 4 tick）再空闲；
- 不等待包裹到达，避免长距离降低吞吐；
- 在途数量只用于容量预留/超时/UI 状态。

### 发送端口

- 不做原版 Repackager 复用；新增薄发送端口：
  - 9 格包裹缓冲；
  - 接收 `(address, contents)`；
  - `PackageItem.containing` + `addAddress`；
  - 放到下方 Frogport 可抽取的容器；
  - 端口自身不配置地址。
- 接收侧：原版 Frogport + Packager + `VaultUnpackingHandler`。


---

## P1a 仓库站点（最小版本，已完成）

- 新方块 `create_vault_logistics:warehouse_station`（仓库站点），已放入创造页；
- 像 Stock Link 一样**面贴附**，有 floor / ceiling / wall 姿态；
  - 只读取它**贴着的那一个方块**，不再扫描周围容器；
  - 优先 `CapacityProvider`（我们的任意保险库，含整个多方块容量），否则普通 `IItemHandler`；
- 地址：
  - P1 用 Create 剪贴板右键设置：取第一条非空文本，可带前导 `#`；
  - 地址存入 BE NBT，并注册到 `InboundNetwork`（按维度 + 地址去重）；
  - 右键空手显示当前地址；
- 发布：
  - `WarehouseAdvertisement(address, dimension, pos, contents, capacity, loaded, version)`；
  - `contents` 用于同类亲和，`capacity` 是 `CapacitySnapshot` 副本；
- 站点拆除/卸载会从 `InboundNetwork` 注销；服务器停止清空注册表；
- 完整 `AddressEditBox` + 过滤槽 GUI 仍在 P5；P1 先用剪贴板验证数据链路。

**验证**：`gradlew build` 绿、76 单测、自检 PASS（创造页 24 格含站点）。


---

## P1b 物流网络绑定 + Stock Link 外观（已完成）

- 站点物品改为 `LogisticallyLinkedBlockItem` 子类：
  - 必须先对着 **Stock Link** 绑定频率（沿用 Create 的 `Freq` + BLOCK_ENTITY_DATA）；
  - 未绑定频率时**拒绝放置**，并提示；
  - 绑定后正常放置，BlockItem 的 BE 数据会写入站点 BE 的 `Freq`；
- `InboundNetwork` 改为：
  `dimension -> frequency -> address -> station`；
  - 检查站/站点只有同一频率才能互通；
  - 地址只在同一频率内去重；
- 站点方块模型/贴图暂用 `create:block/stock_link/block_vertical`，后续换正式美术；
- 站点地址仍需剪贴板右键设置；没有频率时不允许设置/注册；
- `advertisement` 带上 `network = freqId`。

**验证**：构建绿、76 单测、自检 PASS。


---

## P2b 检查站方块（最小版本，已完成）

- 新方块 `create_vault_logistics:inbound_checkpoint`（入库检查站），创造页第 25 格；
- 和仓库站点一样用 `LogisticallyLinkedBlockItem`：
  - 先在 Stock Link 上绑定频率，未绑定不允许放置；
  - 只查询同 frequency 的 `InboundNetwork` 站点；
- 自动找相邻 `IItemHandler` 作为**中转仓库**；
- 空手右键：
  1. 读取中转仓库里所有 `PackageItem` 的内容（不消耗包裹）；
  2. 拉取同频率站点 contents + capacity；
  3. 调用 `ShipmentPlanner`；
  4. 在聊天栏打印“地址 -> 包裹内容”方案；
- 不生成包裹、不发送；P3 才接发送端口；
- 外观暂用 `create:block/stock_ticker`。

**P2 当前限制**：

- 站点 priority 尚未配置，统一 0，按地址排序；
- 过滤/并行/在途/预留尚未接；
- 检查站没有 GUI，只用聊天栏输出；
- 检查站目标固定为第一个相邻物品容器，不能选择。

**验证**：构建绿、76 单测、自检 PASS（创造页 25 格）。


---

## P1c 面贴附姿态（已完成）

- `warehouse_station` 改为 `FaceAttachedHorizontalDirectionalBlock`：
  - 有 `face=floor/ceiling/wall` + `facing` 姿态；
  - 只支持贴在实心方块面上；目标方块 = 它贴着的方块，不再扫描周围；
  - 支持方块被拆时站点掉落；
- blockstate 使用 Stock Link 的 12 种姿态旋转；
- 物品模型改用 Stock Link 横向模型；
- 目标容器仍通过该方块的 `CapacityProvider` / `IItemHandler` 读取容量和内容。

**验证**：构建绿、自检 PASS。


---

## P3 发送端口 + 最小发货（已完成）

- 新方块 `create_vault_logistics:send_port`：
  - 无地址；
  - 必须绑定物流网络频率才能放置；
  - 9 格包裹缓冲，只接受 `PackageItem`；
  - `ItemHandler.BLOCK` 暴露缓冲，Frogport 从它下方抽取包裹；
- `SendPortBlockEntity.enqueue(address, contents)`：
  - `PackageItem.containing` + `addAddress`；
  - 放进自己的缓冲；
- `InboundNetwork` 增加同频率的发送端口注册表；
- 检查站：
  - 空手右键 = 打印方案；
  - **潜行 + 空手右键 = 最小发货**：
    - 只有全部物品都分配成功、且端口空位足够才执行；
    - 从相邻中转仓库抽出源包裹；
    - 每个方案包裹 `enqueue` 到同频率端口；
    - P3 不做容量预留/并行调度，失败回滚不完整，P4 补。

## 碰撞箱

- 仓库站点：`AllShapes.STOCK_LINK.get(connectedDirection)`，和 Stock Link 一致；
- 检查站：`AllShapes.STOCK_TICKER`，和 Stock Ticker 一致。

**验证**：构建绿、76 单测、自检 PASS（创造页 26 格）。


### P3 修复

- `getConnectedDirection()` 在 MC 里指向**外侧**，支撑方块是它的 opposite；之前站点目标/支撑方向用反了，导致“贴在空气上”。已修正：
  - `canSurvive` / `updateShape` 用 opposite 作为支撑方向；
  - 站点目标方块 = `pos.relative(connectedDirection.getOpposite())`；
- 仓库站点物品模型改回 Create 原版 `stock_link/block_vertical`；
- 发送端口物品模型改为 `repackager/item`；
- 检查站/发送端口 block model 增加 `render_type: minecraft:cutout_mipped`，修复透明部分变黑；
- 碰撞箱沿用 Stock Link / Stock Ticker。


---

## P3 发送端口改为 Packager 动画

- `SendPortBlockEntity` 改为继承 Create `PackagerBlockEntity`：
  - 复用打包机托盘/手臂姿态、`AnimationTicks`、`AllSoundEvents.PACKAGER`、铁活板门音效；
  - 检查站 job 只进入 `queuedExitingPackages`；
  - 动画结束后包裹进入 `heldBox`，此时 Frogport 才能抽取，玩家右键才能取到物品栏；
  - `attemptToSend` 清空，不再从目标容器自动打包。
- `SendPortBlock` 继承 `PackagerBlock`：
  - 使用原版 Packager 的 facing/powered/linked 状态、模型、右键取包；
  - blockstate 直接使用 `create:block/packager/*` 模型；
  - ItemHandler capability 暴露 `inventory`（heldBox）。
- 修 `getConnectedDirection`：它指外侧，支撑/目标是 opposite；站点不再贴空气。
- 仓库站点物品模型改回 `stock_link/block_vertical`；
- 检查站 blockstate 改为引用我们自己的 wrapper 模型，wrapper 设置 `render_type: minecraft:cutout`；
- 发送端口改用 Packager 模型，托盘自带 cutout。


### P3 渲染修复

- 发送端口黑屏/无动画的根因：它使用 Packager 方块模型，但缺失 Create 的
  `PackagerRenderer`（托盘/舱门/heldBox 都是 BER 渲染，不在 block model 里）。
- 新增 `SendPortRenderer`：
  - 复制 PackagerRenderer 的 hatch/tray/heldBox 渲染；
  - 始终走 fallback，不依赖 Flywheel 的 PackagerVisual（我们的 BE 类型没有 visual）；
  - 固定使用普通 Packager 托盘；
  - 动画、托盘位置和 heldBox 显示与 Packager 一致。
- 发送端口 blockstate/item 改用 Create `packager` 资产。
- 检查站 blockstate 已指向自己的 wrapper 模型，wrapper 上设置 `render_type: cutout`。
- 验证：构建、自检 PASS。


### P3 渲染层修复（真正根因）

- Create 的 Packager / Stock Ticker 不仅使用模型 render_type，还在方块注册时调用
  `addLayer(() -> RenderType::cutoutMipped)`。
- 只写 model JSON 的 `render_type` 不够；方块还必须注册 **chunk render layer**，
  否则透明像素会走 solid 渲染成黑色。
- `VaultClientSetup.registerBlockRenderLayers(FMLClientSetupEvent)` 现在给：
  - `inbound_checkpoint` -> `RenderType.cutoutMipped()`
  - `send_port` -> `RenderType.cutoutMipped()`
- 发送端口的 PackagerRenderer 仍然保留；它负责托盘/舱门/heldBox 动画。


---

## P4a 容量预留 + 多地址并行（已完成）

- 新增 `ReservationLedger`：
  - `reserve(address, contents, now, ttl)` 返回 token；
  - `adjust(address, actualCapacity)` 用“把预留物品插回容量副本”的方式扣减空位；
  - `releaseExpired(now)` / `release(token)`；
  - 默认 TTL 600 tick（30s）。
- 检查站：
  - `buildPlan` 使用扣掉预留后的容量；
  - `dispatch` 先为所有方案包裹 reserve，再选端口入队；
  - 入队失败会释放本次全部预留并回滚源包裹；
  - 默认每个地址最多一个发送端口，不同地址尽量用不同端口并行。
- 测试：`ReservationLedgerTest`（扣减、释放、过期、地址隔离）；总计 79 个单测。
- 构建、自检 PASS。

### P4 尚未完成

- 每地址 `priority` / `FilterItem` 配置（目前统一 priority=0、filter 空）；
- `maxWorkers` 可配置（目前每地址 1 个端口）；
- 0.2s 发送冷却/节流；
- 到达 ack（目前只靠 TTL 释放预留）；
- 检查站/站点配置 GUI。


## P4b 地址配置 / maxWorkers / 冷却（已完成核心）

- `CheckpointAddressSettings`：
  - priority（默认 0）；
  - maxWorkers（默认 1）；
  - FilterItem（默认空）；
  - enabled；
  - order（同优先级列表顺序）。
- 检查站：
  - 设置持久化到 NBT；
  - 规划时使用 priority/order/filter；
  - 发货时按 maxWorkers 选择端口；
  - 已有同地址工作的端口优先复用；
  - 空闲端口有 4 tick（0.2s）的 enqueue 冷却。
- `SendPortBlockEntity`：
  - 记录 assignedAddress / lastEnqueueTick；
  - 一个端口同时只服务一个地址；
  - 地址工作完成后自动释放。
- 设置目前只有 API，GUI/命令仍在 P5；默认 priority=0、maxWorkers=1、filter 空。
- 到达 ack 尚未实现，预留仍靠 600 tick TTL 释放。


### P4 端口分配修复（三地址只发第一个）

- 原因：调度器按地址选择端口时，每个地址独立找端口，没有跨地址的 used 集合；
  三个地址都选中了同一个空闲端口。
- 第一个地址 enqueue 后端口 assignedAddress=A；第二个地址 enqueue 被拒绝，
  于是只有第一个包裹动画，检查站回滚并提示失败，源包裹保留。
- 修复：整个调度批次维护 `Set<SendPortBlockEntity> usedPorts`，
  一个端口只能分配给一个地址批次；不同地址会选不同端口并行。
- 这是 P4 maxWorkers/多地址并行的回归修复。


---

## P5a 仓储分类 UI（已开始并接通）

- 检查站：
  - 复用 `STOCK_KEEPER_CATEGORY_*` 贴图；
  - 地址卡片列表，顺序即优先级；
  - 上/下移动；
  - 点击卡片进入过滤编辑叠层（FilterItem 槽 + 只读地址）；
  - 没有新建/删除；
  - 关闭时把过滤和顺序保存到检查站。
- 仓库站点：
  - 同一套编辑叠层风格；
  - 站点物品图标 + 可编辑地址 EditBox；
  - 关闭时保存地址。
- 菜单/界面：
  - 注册 `INBOUND_CHECKPOINT_MENU` / `WAREHOUSE_STATION_MENU`；
  - 检查站右键打开配置；潜行右键仍执行发货；
  - 站点空手右键打开地址编辑；
  - 配置通过 `InboundConfigNetwork` 保存；
  - BE 通过 update tag 同步地址列表/设置到客户端。
- 删除 X 不绘制（裁剪 entry 贴图右侧），新建行不绘制。
- `maxWorkers` 仍默认 1，未暴露到本次 UI。

**验证**：构建绿、79 单测、服务端自检 PASS；客户端启动无 UI 注册异常。


### P4 过滤/回退顺序修正

- 用户规则：
  1. 先看“有过滤”的仓库，过滤接受才进入候选；
  2. 有过滤候选中优先已有同类物品，再按 priority/order；
  3. 所有有过滤仓库都不接受时，才回退到“无过滤”仓库；
  4. 回退组内同样优先已有同类物品，再按 priority/order。
- `ShipmentPlanner.sortCandidates` 现在把 filtered / unfiltered 分成两组，
  组内使用 hasItem -> priority -> order -> free capacity 排序，filtered 整组优先。
- 这样木板会被 B 的白名单优先接走，而不是因为 A 已有木板就被 A 的亲和要求抢走；
  去皮木在 B 过滤拒绝后，回退到无过滤的 A。


### P5b 并行数输入

- 检查站编辑叠层 footer 增加 Create `ScrollInput`：
  - 范围 1..10，滚轮/Shift 调整；
  - 标题“并行数”，数字标签显示当前值；
  - 写入当前地址的 `maxWorkers`。
- 配置包新增 `MaxWorkers`；
- 服务端应用时保留旧 enabled/maxWorkers 兼容，读取新值；
- 菜单打开数据也带上 maxWorkers，首次打开即正确。
- 编辑器标题改用我们自己的语言键，不再显示原始 `gui.stock_ticker.category_editor`。


### P5c 卡片悬停提示

- 鼠标悬停地址卡片时显示：
  - 过滤标题；
  - 空过滤显示“无过滤”；
  - 非空过滤直接使用 `Screen.getTooltipFromItem` 的 FilterItem tooltip（与 Create 过滤器显示一致）；
  - 并行数。
- 点击区域仍只覆盖卡片左侧，不包含上下箭头。


---

## P6a 仓库-打包机绑定模型（已完成）

- `WarehouseBindingStatus`：
  - `READY`：有地址、同网络 Packager、上方 Frogport；
  - `NO_STATION`：有 Packager，但目标容器没有站点；
  - `NO_PACKAGER`：有站点，但容器周围没有同网络 Packager；
  - `PACKAGER_OFFLINE`：有 Packager，但没有相邻 Stock Link；
  - `WRONG_NETWORK`：Packager 的 Stock Link 频率不匹配；
  - `NO_FROGPORT`：Packager 同网络，但上方没有 Frogport。
- `WarehouseBindingScanner`：
  1. 先遍历同频率 Stock Link 的 Packager；
  2. 再围绕站点目标容器扫描，补未入网/错网络的 Packager；
  3. 以容器 key（保险库归一到控制器）合并站点与 Packager；
  4. 站点没有 Packager → NO_PACKAGER；
  5. 网络 Packager 没有站点 → NO_STATION。
- `WarehouseBinding` 暴露 address/container/packagers/status，只有 READY 可下单。
- 站点暴露 `target()` / `containerBlocks()` 供扫描器使用。

**验证**：编译、构建绿；下一步接仓库管理员方块/UI。


### P6b 仓库管理员方块/只读 UI（已完成）

- 新方块 `warehouse_manager`：
  - 必须绑定物流网络频率才能放置；
  - 贴检查站；
  - 右键打开按仓库分开的只读列表。
- 绑定扫描结果按仓库显示：
  - address / container；
  - 状态（READY / NO_STATION / NO_PACKAGER / PACKAGER_OFFLINE / WRONG_NETWORK / NO_FROGPORT）；
  - Packager 数量；
  - 真实库存数量（`stockContents`，不合并）。
- UI 复用 `STOCK_KEEPER_CATEGORY_*` 资产；每仓库一行，悬停显示状态、Packager 数和库存。
- 菜单打开数据带完整快照，避免第一次打开读到旧数据。
- 尚未接下单；只有 READY 的绑定保留给下一步 `attemptToSend`。


### P6c 管理员 keeper + 虚拟来源 + 自定义出库入口

- `warehouse_manager` 复制 Stock Ticker 的 keeper 检测：
  - 下方/相邻座位上的实体；
  - 烈焰人燃烧室 HEATER；
  - 没有 keeper 时不开 UI。
- 右键坐在座位上的实体也能打开管理员（复制 StockTickerInteractionHandler 的定位逻辑）。
- 新增 `create_vault_logistics:warehouse_ref` data component：
  - 只加在 UI/订单的展示副本上；
  - `WarehouseRef.strip` 在真实出库前移除。
- 管理员库存视图使用带 warehouse_ref 的假 ItemStack，不合并不同仓库。
- `WarehouseOrderNetwork` 自定义出库包：
  - 检测 warehouse + READY binding；
  - 去掉假标签得到真实 ItemStack；
  - 找该 binding 上方有 Frogport 的 Packager；
  - `attemptToSend(PackagingRequest)`，不走 broadcastPackageRequest。
- 尚未把 Stock Keeper 请求 UI 接上；当前管理员仍是状态列表 + 悬停库存。


### P6d 仓库管理员下单 UI（MVP）

- 管理员界面上方为仓库标签（最多 4 个），下方为当前仓库的独立库存网格；
- 库存使用带 `warehouse_ref` 的假物品显示，不合并；
- 点击仓库行切换；点击物品选中；
- 底部包裹地址输入框 + 发送按钮；
- 发送时只允许 READY 仓库，调用 `WarehouseOrderPayload`：
  - 校验 binding；
  - 去掉假标签；
  - 找该仓库上方有 Frogport 的 Packager；
  - 直接 `attemptToSend`。
- 当前每个物品一次发送一个堆叠，尚无数量输入/搜索/滚动。


### P6e 检查站直接复用 Stock Ticker（进行中）

- `InboundCheckpointBlock` 改为继承 `StockTickerBlock`；
- `InboundCheckpointBlockEntity` 改为继承 `StockTickerBlockEntity`；
- 检查站本身成为管理员工作台：
  - 有 keeper（座位实体/HEATER）→ 原版 Stock Keeper Request UI；
  - 没有 keeper / 潜行右键 → 检查站配置 UI；
  - 右键 keeper 实体由 Create 原版 handler 打开。
- 覆盖 `getRecentSummary` / `getAccurateSummary` / `broadcastPackageRequest`：
  - 库存使用带 warehouse_ref 的假物品；
  - 下单按仓库找 Packager。
- `warehouse_manager` 方块不再放入创造页；旧方块保留兼容。
- 检查站 NBT 改用 `StockTickerBlockEntity.write/read`。


### P6f 检查站分类 + 旧管理员方块停用

- 旧 `warehouse_manager` 方块改为惰性兼容方块，不再打开 UI；创造页已移除。
- 检查站本身作为 Stock Ticker：
  - keeper 存在 → 原版 Stock Keeper Request UI；
  - 无 keeper/潜行 → 检查站配置。
- 分类实现：
  - `categories` 由仓库地址生成（仓库站点图标 + 地址名）；
  - 覆盖 `receiveStockPacket`，按 `warehouse_ref` 把假库存分到对应分类；
  - 同一物品在不同仓库会出现在不同地址分类下。


### P6g 检查站分类/烈焰人管理员修正

- 烈焰人燃烧室通过 Mixin 修改 `BlazeBurnerBlockEntity.getStockTicker`：
  - 相邻检查站被识别为 Stock Ticker；
  - `stockKeeper` 稳定为 true，不再每 10 tick 闪烁；
  - 帽子/热态稳定；右键烈焰人由原版 BlazeBurnerBlock 打开检查站 UI。
- 检查站右键只打开检查站配置，不再打开 Stock Keeper UI。
- 座垫上的生物仍由 Create EntityHats/StockTickerInteractionHandler 处理。
- Stock Keeper 分类：
  - 分类 = 仓库地址；
  - `receiveStockPacket` 按 `warehouse_ref` 分组；
  - 打开 UI 前 refresh/sync categories。


### P6h 分类客户端兜底

- 原因：服务端 categories 已生成，但通过烈焰人打开 UI 时客户端 block entity 的 categories 可能还没收到更新；
- 修复：`receiveStockPacket` 在 categories 为空时，直接从库存里的 `warehouse_ref` 推导分类（仓库站点图标 + 地址名），再按地址分组。
- 这样即使 block update 晚到，第一次打开 UI 也能显示仓库分类。


### P6i 分类崩溃修复

- 崩溃：`StockKeeperRequestScreen.refreshSearchResults` 里
  `currentItemSource.size()` 大于 `categories.size()`；
- 原因：客户端先收到库存快照，后收到 categories block update，二者数量不一致；
- 修复：覆盖 `getClientStockSnapshot()`，发现
  `lastClientsideStockSnapshot.size() != categories.size() + 1`
  时，用 `lastClientsideStockSnapshotAsSummary` 按当前 categories 重新分组。


### P6j 分类改为客户端派生

- Create 的 categories 存在服务端，是因为它们是玩家配置的持久过滤器，需要共享/编辑；
- 我们的仓库地址分类是从 warehouse_ref 派生的只读视图，不需要服务端持久化；
- 因此：
  - 不再在服务端写/同步 categories；
  - `receiveStockPacket` 每次从快照的 warehouse_ref 重建客户端 categories；
  - 分类数量与快照分组始终一致，避免分类同步竞态崩溃。


### P6k 分类闪现修复

- 原因：打开 UI 后客户端又收到一次 block entity update；原版 `StockTickerBlockEntity.read`
  把空的 server categories 写回客户端，覆盖了由 warehouse_ref 派生出的分类。
- 修复：客户端 `read` 后如果 categories 为空，从同步的 `ClientStations` 重建仓库分类。


### P6l 分类顺序稳定

- 分类原本按库存快照里的 warehouse_ref 顺序生成；InventorySummary 的 Map 顺序不稳定，导致 b/a/c 来回变。
- 现在优先使用检查站同步的 `clientStations` 顺序（即地址列表/优先级顺序），
  快照里多出的地址再按 TreeSet 排序追加。


### P6m 分类严格跟随检查站顺序

- 客户端 read 后不再只在 categories 为空时重建；
- 只要 clientStations 非空，就按它的顺序重建 categories，并立即按新顺序重建库存快照；
- clientStations 来自检查站 addresses()（settings.order），因此分类顺序与检查站地址列表/优先级一致。


### P7 多包裹出库 + 理包兼容

- 多包裹：`Packager.attemptToSend` 一次只生成一个包裹；自定义出库改为循环调用，
  直到 `PackagingRequest` 数量为 0 或没有进展。
- 理包信息：
  - 每个仓库订单使用同一个 orderId；
  - `packageCounter` 从 0 开始（之前误传 1）；
  - `PackageOrderWithCrafts` 使用去掉 warehouse_ref 的真实 BigItemStack 构建；
  - `attemptToSend` 会给每个包裹写入 PACKAGE_ORDER_DATA、orderId、fragmentIndex、final 标志。


### P7b 跨仓库订单碎片

- 一个 UI 订单现在共用一个 orderId；
- 每个仓库分配一个 linkIndex；
- 只有最后一个仓库请求 finalLink=true；
- 每个链接的 packageCounter 从 0 开始；
- PackageOrderWithCrafts 使用全局去 warehouse_ref 的 orderedStacks + orderedCrafts；
- 理包机可以把 A/B 两个仓库的木板碎片识别为同一订单并合并/合成。


### P7c 仓储管理员地址保存

- StockTickerBlockEntity 正常在 broadcastPackageRequest 中更新 previouslyUsedAddress；
- 我们的自定义 override 漏了这一步，导致下次打开 UI 地址为空；
- 现在同样设置 previouslyUsedAddress 并 notifyUpdate，地址会随 block entity 持久化/同步。


### P8 不可打包物品

- 只有 READY 仓库的物品可被下单；其他状态仍显示，但带 `warehouse_unsellable` 与 lore “无法打包出库”。
- 客户端 `lastClientsideStockSnapshotAsSummary` 排除 unsellable：
  - StockKeeper 的 revalidateOrders 会把不可售条目数量归零并移除；
  - JEI/EMI 从 summary 取数量，因而无法自动下单。
- 服务端 `broadcastPackageRequest` 仍只接受 READY binding。


### P8b 不可出库选择/蛙港

- `WarehouseBindingScanner` 不再要求 Packager 上方有 Frogport；READY 只要求同网络 Packager。
- 移除 checkpoint/network 的 Frogport 过滤。
- 新增 `StockKeeperRequestScreenMixin`：
  - 在 `revalidateOrders` 头部移除所有 `warehouse_unsellable` 订单条目；
  - 发送按钮会先 revalidate，因此不可出库物品不会进入实际订单；
  - JEI/EMI 仍从排除 unsellable 的客户端 summary 取数量。


### P9 自动整理阈值

- 潜行右键管理员（烈焰人/坐垫实体，或检查站方块）打开整理设置。
- 三组条件：到货时间（秒，存 ticks）、包裹数、物品组数；各 0..上限。
- `0` 表示关闭该边界；上限为 0 表示不设上限。
- 所有启用的下限都满足，或任一上限达到（>=），自动调用检查站 `dispatch`。
- 失败进入 100 tick 冷却，不重置到货计时；成功重置。
- 配置写入 checkpoint NBT，并同步。


### P10 保险库输入兼容

- 检查站优先使用相邻 `VaultBlockEntity.getItemHandlerForSide()`；
- 如果直接相邻的 handler 没有包裹，会以检查站为中心 2 格范围扫描保险库，
  取第一个实际包含 `PackageItem` 的处理器；
- 修复坚固板/新变体多方块延长后，检查站贴着的是非 controller 部件、或能力缓存尚未刷新的情况。


### P11 混合输入

- 中间仓库输入不再只读 PackageItem：
  - 包裹内容全部展开；
  - 非包裹物品直接作为散装输入。
- 自动整理指标：
  - 包裹数只统计实际包裹；
  - 物品组数统计包裹内容 + 散装物品；
  - 到货时间只要有任意输入就开始计时。
- `dispatch` 会提取包裹和散装物品；失败时统一回滚源物品和已排入发送端口的包裹。


### P12 散装物品的计数语义

- 每个散装物品堆 = 1 个包裹单位 + 1 个物品组；
- 包裹内容仍按总数量 ceil(total/maxStack) 聚合计算组数；
- 自动整理包裹数 = 实际包裹数 + 散装堆数；
- 这修复了只放散装物品时包裹数下限永远不满足、导致不触发的问题。


### P13 可选 Create: Fluid Logistics

- 编译期依赖：`libs/fluidlogistics-1.3.3-mc1.21.1.jar`（compileOnly）。
- `FluidPackageCompat` 在 `fluidlogistics` 存在时读取流体包裹资源；
  - 纯流体包：`PackageResources.inspectPackage` resources 非空、ordinaryItems 为空。
- 自动整理指标：
  - 流体包裹计入包裹数；
  - 每个流体包裹计 1 组。
- `dispatch` 先处理流体包裹：
  - 按检查站地址顺序找有 `IFluidHandler` 的仓库站点；
  - 模拟容量足够后直接 `fill`；
  - 成功才提取源包裹。
- 目的地支持铜保险库/流体储罐等带流体能力的容器；不需要发送端口。
- 无 fluidlogistics 时通过 ModList 判断，API 类不会加载。


### P14 流体按仓库显示/出库

- 每个 READY 仓库的流体库存生成 fluid key，带 warehouse_ref 加入 StockKeeper summary；
- 分类、库存数量、仓库分离沿用物品路径；
- 没有流体 ResourcePackager 的仓库，流体条目标记 unsellable；
- 流体订单从对应仓库的 FluidPackager 出库，使用 ResourcePackagers.attemptToSend；
- 目的地仍是原 StockKeeper 地址，不经过检查站直接插入。


### P15 流体合并与包裹发送

- 入库流体改为：读取源流体包 -> 按流体种类合并 -> 按目标容器容量分配 -> 每包单流体、最多 10B -> 通过 SendPort 队列发送。
- 不再直接 fill 目标铜保险库。
- 出库：每个仓库地址的 fluid key 通过该仓库的 Fluid Packager 发送。
- 增加 Fluid Logistics `PackageResources.normalizeKey` mixin，保留 `warehouse_ref`/unsellable，修复流体分类和下单。
- 流体 key 仍是 Fluid Logistics 的虚拟物品，分类、合并、数量显示复用物品路径。


### P16 流体分类/下单修复

- Fluid Logistics 的 `InventorySummaryMixin` 会调用 `PackageResources.normalizeKey`，丢掉 `warehouse_ref`；
- 新增带 `@Pseudo` 的 `FluidPackageResourcesMixin`，在 normalizeKey 返回后重新附加 warehouse_ref/unsellable；
- @Pseudo 使 Fluid Logistics 缺席时自动跳过，不影响其他 mixin；
- 流体下单仍从对应仓库 Fluid Packager 出库。


### P17 混合包裹分拣修复

- **三类互相独立**：item / fluid / gas 各自规划、各自消费。某一类找不到目标（铜库满、气密库满、没有发送端口）时，只保留该类包裹，不再让 `dispatch` 提前返回而饿死另外两类。
- **流体包逐个尝试**：每个源流体包独立做容量试算；某个包（例如水）装不下时只把它自己留在 staging，不会扣住同批次里装得下的另一个包（例如奶）。试算用目标容量快照的副本，失败的包不会留下半份容量占用。
- **正常优先覆盖气体**：气体气球和物品/流体一样先按 `REBALANCE_TARGET` 分类；staging 同时存在正常与整理工作时，整理气球本轮不转发。
- **流体目标校验补齐**：普通流体包裹也会检查站点 `enabled` 和 `FilterItem`，不会再把流体送进被禁用或过滤不接受的仓库。
- **在途预留**：
  - 物品 `ReservationLedger` 也记录发出时目标的已有数量；包裹到达后只扣未到达的差额，不会“实际库存 + 预留”重复计算把仓库凭空占满；
  - 流体按“目标地址 + 流体类型”记录在途量，下一次分拣会把它叠加到目标容量模拟上，避免两个包裹同时认领最后一个空槽；
  - 气体按“目标地址 + 气体类型 + GU 量”记录；`canAccept` 用“当前气球 + 在途量”做 FULL_ONLY 校验，既保留 3 槽 3 种气体的类型上限，也不会让同种气体的多个气球超卖同一格容量；
  - 预留记录目标当时的实际量，包裹真正到达后自动释放；过期时间 600 tick，仅存内存（与物品 `ReservationLedger` 一致）。
- **混合内容包裹**：一个包裹同时带流体资源和普通物品时，先用 Fluid Logistics 的 `splitPackage` 在中转仓拆成纯流体包 + 纯物品包，保留地址/订单元数据；拆不开时保持原样，绝不只消费其中一半。
- **流体源包裹原子消费**：所有目标包入队后才提取源包裹；提取中途失败会回滚队列并恢复已提取的源包，不再出现“目标已发包、源包还在”的复制。
- **整理任务卡死保护**：staging 只剩整理包裹且长时间无法清空时，任务进入 `PAUSED`（仍会周期重试），不再无限空转；staging 有正常入库时始终让路。
- 回归测试：`FluidReservationsTest`、`GasReservationsTest`（含 1×1×3 / 六种气体只接受三种、同种气体重复预留只占一个类型槽）。


### P18 一般流体容器与多流体储罐

- 任何带 `IFluidHandler` 的仓库站点都可参与入库分拣；单流体/独立槽容器按每槽容量模拟（`FluidTargetCapacity.of(handler)`）。
- Fluid Logistics 的**黄铜多流体储罐**实现 `SharedCapacityFluidHandler`，它的 `getTanks()` 是 4 个**类型槽**，每个 `getTankCapacity()` 都返回同一个总容量，实际是“总容量共享、最多 4 种流体”。核心代码用反射识别该接口，按“一个容量池 + N 个类型槽”模拟：
  - 已存在的流体继续续装，只占容量；
  - 新流体必须还有空类型槽，并且总剩余容量足够；
  - 不再把 4 个 `getTankCapacity()` 当成 4 份独立容量（否则会高估 4 倍）。
- 整理任务：
  - 普通独立流体容器现在可以作为整理目标；
  - 共享容量的多流体储罐**只作为来源，不作为整理目标**（用户决定，2026-12-09）。把它当目标需要同时求解“总容量 + 类型槽 + 多流体分配”，自动整理容易在类型槽之间来回腾挪；入库分拣已经可以正确填它，整理任务不会误判它的容量。
- 目标仓库仍需有 Fluid Logistics 的流体拆包机/打包机支持，否则流体包裹会在目标侧被退回。


### P19 发送端口改回原版打包机（2026-12-11）

- 删除 `send_port` 方块/物品/方块实体/专用渲染器、`InboundNetwork` 的发送端口注册表、
  `SEND_PORT_BE` 的物品能力注册，以及对应的 blockstate/物品模型和创造页槽位。
- **识别规则**：检查站背面贴着的那个容器（多方块保险库取 controller 的 `parts()`；Create 原版
  物品保险库按 controller 的宽高还原）上贴着的普通打包机就是发送端口，打包机背面必须真的落在
  该容器的某个方块上；扫描范围仅限这个容器，不需要频率。
- **发送**：检查站只把建好的带地址包裹加进 `PackagerBlockEntity.queuedExitingPackages`；
  托盘动画、heldBox、动画结束唤醒正上方 Frogport、Frogport 抽走 heldBox（对打包机跳过自身
  地址过滤）全部由原版完成。
- **不再持久化端口状态**：队列余量 = `16 - queued - held`；当前地址 = heldBox/队首包裹的
  `PackageItem.getAddress`；同地址才继续塞（避免一个 Frogport 目标混发多个地址）。
- **排除的打包机**：接了库存链接（会把中转仓内容广播成可下单库存，也可能被网络要求从仓库
  打包）或被红石通电（会自己从仓库打包）的打包机不算端口；诊断里显示 `skipped=N`。
- `SendPorts` 工具类承接 `createPackage`、扫描、入队/回滚。
- 自检同步：创造页少一格（`VaultVariants.count() + 6`），不再断言 `send_port`。
