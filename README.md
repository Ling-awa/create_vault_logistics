# Create: Vault Logistics

**A Create addon for large-scale vault storage and package-driven warehouse logistics.**

English first, then Chinese. / 先英文，后中文。

---

# English

## What is Create: Vault Logistics?

**Create: Vault Logistics** is an addon for [Create](https://modrinth.com/mod/create) on Minecraft 1.21.1 / NeoForge. It does not replace Create's storage or logistics; it extends them with:

- a matrix of tiered **vaults** for items, fluids, bulk storage and gases;
- an **Inbound Checkpoint** that reads packages, plans destinations and sends them back into the Create package network;
- **Warehouse Stations** that expose a container's contents, capacity and package address;
- **transit / staging warehouses** and a configurable transit address;
- client UI, Ponder scenes, Jade integration, diagnostics and optional compatibility with other Create addons.

The design goal is to reuse Create mechanics wherever possible: package items, packagers, frogports, chain conveyors, Stock Links, Stock Tickers, filters, brass/sturdy storage semantics and Ponder.

> **Status: alpha (0.1.0), work in progress.** Back up worlds before testing. This is not production-ready software.

---

## Vaults

### Tiers and capacity

| Tier | Capacity multiplier |
|---|---|
| Iron | 1× |
| Gold | 2× |
| Diamond | 3× |
| Netherite | 5× |

Each tier is available for the supported storage functions. Upgrading a vault to the next tier is done with a vault upgrade kit; upgrade one tier at a time. Vault contents are stored by UUID and are intended to survive upgrades and re-placement.

### Storage functions

| Function | Role |
|---|---|
| Item | General item storage; nonzero tiers add larger item vaults |
| Andesite | Long item vault; much longer length-to-cross-section ratio than the vanilla vault |
| Copper | Fluid vault; one fluid tank per block, combined when formed into a multiblock |
| Brass | Type-limited bulk vault; stores a limited number of item types with very large quantities per type |
| Sturdy | Many-typed vault; arbitrary item slots with a shared budget, suited to many different items |
| Air | Gas vault; one gas type per block, only registered when **Create: Crafted Beginning** is installed |

The vanilla `create:item_vault` is deliberately left untouched: it is the iron + vanilla item combination and is not re-registered by this addon. The addon registers **19 base variants** across the item, andesite, copper, brass and sturdy functions, excluding that vanilla combination. Air/gas variants are added only when CCB is present.

Vaults form multiblocks, join their inventories/tanks across the structure, use connected textures, and expose combined capabilities. Vaults of different variants do not merge into one storage.

### Vault records and tooltips

Vault contents are persisted in a per-world vault record keyed by a UUID rather than being embedded entirely in the block entity. This allows upgrades, movement and recovery workflows. The mod provides:

- `/vaultlogistics records list`
- `/vaultlogistics records orphans`
- `/vaultlogistics records delete <uuid>`
- `/vaultlogistics records restore <uuid> <variant>`
- `/vaultlogistics records gc [days] [force]`

Vault tooltips show tier, function, capacity and slot usage. A slot-occupancy display source is also provided for Create's threshold switch, alongside Create's own fill-level source.

---

## Inbound Checkpoint and warehouse logistics

### What the checkpoint does

The **Inbound Checkpoint** is the sorting brain:

1. It reads packages (and loose stacks) from its transit inventory.
2. It queries the warehouse stations on the same logistics frequency.
3. It filters and selects a destination using the configured rules.
4. It plans capacity, creates reservations, and repackages the contents into addressed packages.
5. It sends those packages through plain packagers on the transit container(s).
6. Frogports and chain conveyors carry the packages to the destination warehouses.

It does not teleport items. Everything travels through Create's package network.

### Destination selection order

For each item, the checkpoint uses this order:

1. **A container whose filter matches the item.**
2. **A container that already holds the same item.**
3. **Warehouse priority** (and the configured order/parallel settings).

This is the behavior described in the in-game Ponder scene.

### Warehouse Stations

A Warehouse Station attaches to **one container** (vault, barrel, chest, tank, etc.) and reports:

- the container's inventory contents;
- capacity;
- the station's package address;
- its icon and status.

Rules:

- one station per container;
- storage addresses must be unique on the network;
- a station whose address equals the checkpoint's **transit address** becomes a **transit / staging warehouse**, not a storage destination;
- transit addresses may be shared by multiple stations;
- a station needs a plain packager on its container to send packages;
- stations are bound to a logistics frequency through Create's Stock Ticker interaction.

**Right-click a Warehouse Station** to open its UI. The UI supports:

- manual address editing;
- **clipboard address candidates** read from the player's main inventory and off-hand;
- automatic filtering of addresses already used by other stations on the same network;
- confirmation through the Create-style station screen.

### Transit warehouse and staging warehouses

A **transit warehouse** is a container the checkpoint reads packages from. It can be:

- the container directly behind an attached Inbound Checkpoint; or
- a container linked to a Warehouse Station whose address equals the checkpoint's transit address.

This means an Inbound Checkpoint can be placed **without being attached to a container**, as long as a station with the same transit address supplies the transit container. If both an attached container and matching stations exist, all of them are used as transit sources; duplicate containers are de-duplicated.

Transit/staging containers are **not storage destinations**. They:

- are excluded from destination selection;
- are not filtered or prioritized as storage;
- may share their address;
- hold packages temporarily, as manual buffers or overflow;
- need their own plain packagers and frogports to send.

### Send ports and package movement

A send port is a **plain packager** attached to a transit container. Packagers that are Stock-Linked or redstone-powered are deliberately skipped. Each port also needs a frogport (or another valid package path) to clear its queue.

The checkpoint plans packages per source container, reserves target capacity, and then sends. If a port cannot accept a package, that address waits instead of duplicating items.

### Fluids and gases

- Fluid package support requires **Create: Fluid Logistics**.
- Gas storage and gas package support require **Create: Crafted Beginning (CCB)**.
- Without those mods, the corresponding optional features are not registered or are unavailable; item logistics still works.

### Removed feature: warehouse tasks

The older **warehouse rebalancing task** feature (task UI, task executor, rebalancing planners and their tests) has been removed. Existing task data is not executed, and no new task packages are generated. The transit address and staging warehouses remain because they are still used by the Inbound Checkpoint as transit sources.

If you are upgrading from a build that had tasks, clean up any old task packages or staging leftovers after taking a backup.

---

## Other features

- **Ponder**: an Inbound Checkpoint scene explains frequency binding, station addresses, outbound packagers, transit packagers, sorting thresholds, filtering/priority order, package movement and parallelism.
- **Jade**: vault and logistics information; when CCB + Jade are present, gas entries are merged per gas type.
- **Create threshold switch**: an additional slot-occupancy display source.
- **Sable**: compatibility for vault blocks moved into Sable sub-levels; vault records remain reference-based so contents are not duplicated or lost when structures move.
- **Deployer**: optional compatibility for package request handling.
- **Diagnostics**: `/vaultlogistics inbound`, `/vaultlogistics warehouse`, `/vaultlogistics warehouse audit`, `/vaultlogistics warehouse packages`, and checkpoint logging under `logs/create_vault_logistics/inbound/`.
- **Localization**: English and Simplified Chinese.

---

## Notes and practical setup

1. Install NeoForge for Minecraft 1.21.1 and Create 6.0.10 first.
2. Put the mod jar in `mods/` on both client and server. Client is required for the UI and Ponder.
3. Bind a frequency: hold the Inbound Checkpoint or Warehouse Station and right-click a Stock Ticker, following Create's normal frequency-copy behavior.
4. Place Warehouse Stations on containers and give each storage container a unique address.
5. Place the checkpoint on a transit container, or leave it unattached and configure a transit address with matching stations.
6. Attach plain packagers and frogports to the transit container(s). Do not Stock-Link or power the send ports.
7. Configure filters, priority, max workers and sorting trigger thresholds in the checkpoint.
8. Insert packages through an Item Hatch into the transit warehouse, or route packages there with Create logistics.
9. Use Stock Links on outbound packagers if the Stock Ticker should be able to order from those warehouses.

---

## Possible risks and limitations

This is an alpha release. Expect bugs.

- **Data loss or duplication**: package routing, vault records, multiblock changes, upgrades and Sable movement are all complex. Back up the world before testing or updating.
- **Package loops and stuck ports**: a malformed or blocked package path can leave packages in transit, fill packager queues, or cause repeated dispatch. Check frogports, packager queues and the diagnostic logs. Recent infinite-package bugs were fixed, but regressions are possible.
- **Not a production storage system**: do not put irreplaceable items in a test world without backups.
- **Performance**: very large vaults, many stations, large inventories and verbose checkpoint logging can cost server tick time. Stop diagnostic logging when finished.
- **AI-generated behavior**: logic, edge cases and compatibility can be wrong in ways a human-written mod might not be. Review before using on a public server.
- **Optional mod versions**: CCB, Fluid Logistics, Jade, Sable and Deployer integrations depend on their APIs and versions; mismatches can break loading or specific features.
- **Licensing**: derived Create art is not MIT. See the resource section below before redistributing assets.
- **No warranty**: the software is provided as-is, without any guarantee of fitness, correctness or data safety.

---

## Compatibility

| Component | Version / notes |
|---|---|
| Minecraft | 1.21.1 |
| NeoForge | 21.1.265 tested; NeoForge 21.x |
| Create | 6.0.10 (maven build 6.0.10-280 tested); declared range `[6.0.10,6.1.0)` |
| Java | 21 |
| Side | Client + server; not client-only |

### Optional integrations

| Mod | Optional support |
|---|---|
| Create: Crafted Beginning (`createcraftedbeginning`) | Air/gas vaults, gas packages, gas pipes and merged gas Jade entries; built against 0.2.1 |
| Create: Fluid Logistics (`fluidlogistics`) | Fluid packages in checkpoint sorting |
| Jade (`jade`) | Vault and logistics tooltips |
| Sable (`sable`) | Sub-level / mounted structure compatibility |
| Deployer | Package request / packager compatibility mixins |

Other Create addons are not guaranteed. Use matching versions and test in a copy world first.

---

## Building from source

```bash
./gradlew build
```

The jar is written to `build/libs/`. On Windows use `gradlew.bat build`.

Development runs:

```bash
./gradlew runClient
./gradlew runServer
```

The self-test can be run with:

```bash
./gradlew runServer -PvvSelfTest=true
```

---

## AI declaration

**This project is developed in a Vibe Coding style. All code was generated by AI.** The human author supplied requirements, prompts, in-game testing, bug reports and design decisions; the implementation itself was produced by AI coding tools. The README was also drafted with AI assistance.

AI-generated code can contain logic errors, incomplete edge cases, compatibility regressions, performance problems or security issues. It is not reviewed line-by-line as a traditional human-written codebase. Treat this as experimental software, keep backups, and review the code before production or public-server use.

---

## Resource sources and licensing

- **Code**: declared as **MIT** in the project metadata (`gradle.properties`).
- **Create art is All Rights Reserved (ARR), not MIT.** Create's code license does not grant permission to relicense its art.
- **Vault textures**: all vault block textures are recolors of Create's vault textures. The recoloring pipeline lives in `art/colors/` and `tools/`.
- **Inbound Checkpoint texture/model**: based on Create's **Contraption Controls** (`create:contraption_controls`).
- **Warehouse Station texture/model**: based on Create's **Display Link** (`create:display_link`).
- **Brass vault design inspiration**: **Create Specialized Infinite Vaults**, which provides a vault with broadly equivalent functionality. This project's brass vault is an original implementation inspired by that design.
- **Other Create-derived assets**: any other art, models or sounds derived from Create remain subject to Create's ARR terms. They are **not** covered by this project's MIT code license.
- **Optional mods**: assets and code from CCB, Fluid Logistics, Jade, Sable and Deployer are not bundled as part of this repository's code and remain under their own licenses.
- If you are a rights holder and believe an asset is used incorrectly, please contact the repository owner so it can be corrected or removed.

**Do not describe the whole jar as MIT-licensed.** The MIT declaration covers the original source code only; the derived Create art is excluded. Verify permission before redistributing modified art or using it commercially.

---

## Credits

- **Create** by simibubi and contributors, and the Create addon community.
- **Ponder** and Create's UI/animation tooling.
- **Create Specialized Infinite Vaults** for the brass vault design inspiration.
- The authors of CCB, Create: Fluid Logistics, Jade, Sable and Deployer for their optional APIs.
- Players and testers who reported routing, UI and package-loop issues.
- AI coding tools used for the Vibe Coding implementation.

Create and all other mod names are trademarks of their respective owners. This addon is unofficial and is not affiliated with the Create team.

---

# 中文

## Create: Vault Logistics 是什么？

**Create: Vault Logistics** 是 Minecraft 1.21.1 / NeoForge 上 [机械动力（Create）](https://modrinth.com/mod/create) 的附属模组。它不替换机械动力的存储和物流，而是在其基础上增加：

- 面向物品、流体、大宗存储和气体的多等级**保险库**矩阵；
- **入库检查站**：读取包裹、规划目标并把包裹重新发回机械动力包裹网络；
- **仓库站点**：报告容器内容、容量和包裹地址；
- **中转/暂存仓库**与可配置的中转地址；
- 客户端界面、Ponder 思索场景、Jade 集成、诊断日志，以及与其他机械动力附属的可选兼容。

设计目标是在能复用机械动力机制的地方尽量复用：包裹、打包机、蛙港、锁链传动轮、仓储链接站、仓储发报机、过滤器、黄铜/坚固板存储语义以及 Ponder。

> **状态：alpha（0.1.0），仍在开发中。** 测试前请备份世界。这不是生产级软件。

---

## 保险库

### 等级与容量

| 等级 | 容量倍率 |
|---|---|
| 铁 | 1× |
| 金 | 2× |
| 钻石 | 3× |
| 下界合金 | 5× |

每个等级都有对应的存储功能。使用保险库升级套件可以升到下一等级，一次只能升一级。保险库内容按 UUID 记录，设计上支持升级和重新放置后保留内容。

### 存储功能

| 功能 | 作用 |
|---|---|
| 物品 | 通用物品存储；非铁等级提供更大的物品保险库 |
| 安山合金 | 长条物品保险库；长宽比比原版保险库更宽松 |
| 铜 | 流体保险库；每方块一个流体罐，组成多方块后合并 |
| 黄铜 | 类型限定的大宗保险库；限制物品类型数量，每种物品可存极大数量 |
| 坚固板 | 多类型保险库；任意物品槽位共享预算，适合大量不同物品 |
| 空气 | 气体保险库；每方块一种气体；仅在安装 **Create: Crafted Beginning（CCB）** 时注册 |

原版 `create:item_vault` 被有意保持原样：它是“铁框 + 原版物品功能”的组合，本附属不会重新注册它。本附属注册了 **19 个基础变体**，覆盖物品、安山合金、铜、黄铜和坚固板功能，并排除上述原版组合；安装 CCB 时还会增加气体变体。

保险库会组成多方块，跨结构合并物品栏/储罐，使用连接纹理，并暴露合并后的能力。不同变体的保险库不会合并成同一个存储。

### 保险库记录与提示

保险库内容保存在按世界存储、以 UUID 为键的保险库记录中，而不是全部塞进方块实体 NBT。这样可以支持升级、搬移和恢复流程。相关命令：

- `/vaultlogistics records list`
- `/vaultlogistics records orphans`
- `/vaultlogistics records delete <uuid>`
- `/vaultlogistics records restore <uuid> <variant>`
- `/vaultlogistics records gc [days] [force]`

保险库提示会显示等级、功能、容量和槽位占用。模组还为机械动力的阈值开关提供了一个“槽位占用”显示源，与机械动力自己的填充度显示源并存。

---

## 入库检查站与仓库物流

### 检查站做什么

**入库检查站**是分拣中枢：

1. 从中转容器读取包裹（以及散装物品）；
2. 查询同一物流频率上的仓库站点；
3. 按配置规则过滤并选择目标；
4. 规划容量、建立预留，并把内容重新打包成带地址的包裹；
5. 通过中转容器上的普通打包机发出；
6. 由蛙港和锁链传动轮把包裹送到目标仓库。

它不会直接传送物品，所有物品都通过机械动力的包裹网络移动。

### 目标选择顺序

对每件物品，检查站按以下顺序选择目标：

1. **过滤器匹配的容器**；
2. **已经存有相同物品的容器**；
3. **仓库优先级**（以及配置的顺序/并行设置）。

这就是 Ponder 中展示的分拣顺序。

### 仓库站点

仓库站点贴在一个容器上（保险库、木桶、箱子、储罐等），报告：

- 容器内容；
- 容量；
- 站点包裹地址；
- 图标和状态。

规则：

- 每个容器只能有一个仓库站点；
- 存储地址在同一网络中必须唯一；
- 地址等于检查站**中转地址**的站点会变成**中转/暂存仓库**，不是存储目标；
- 中转地址允许多个站点共用；
- 站点所贴的容器上需要有普通打包机才能发件；
- 站点通过机械动力的仓储发报机交互绑定物流频率。

**右键仓库站点**会打开界面。界面支持：

- 手动编辑地址；
- 从玩家主背包和副手的**剪贴板地址候选**中选取；
- 自动排除同一网络中其他站点已经使用的地址；
- 通过机械动力风格的界面确认保存。

### 中转仓库与暂存仓库

**中转仓库**是检查站读取包裹的容器，可以是：

- 贴在入库检查站背面的容器；或
- 地址等于检查站中转地址的仓库站点所链接的容器。

因此，只要存在同中转地址的仓库站点提供中转容器，入库检查站**可以不贴着任何容器使用**。如果同时存在贴着的容器和匹配站点，它们都会作为中转来源；同一个容器会去重，不会重复读取。

中转/暂存容器**不是存储目标**：

- 不参与目标分拣；
- 不按存储过滤或优先级处理；
- 地址可以共用；
- 只临时暂存包裹，作为手动缓冲或溢流；
- 需要自己的普通打包机和蛙港才能发件。

### 发送端口与包裹移动

发送端口是贴在中转容器上的**普通打包机**。接了仓储链接站或通电的打包机会被跳过。每个端口还需要蛙港（或其他有效包裹通道）清空队列。

检查站按来源容器分别规划包裹，预留目标容量后发送。如果某个端口无法接收，对应地址会等待，而不是复制物品。

### 流体与气体

- 流体包裹支持需要 **Create: Fluid Logistics**。
- 气体存储和气体包裹支持需要 **Create: Crafted Beginning（CCB）**。
- 没装对应模组时，相应可选功能不会注册或不可用；物品物流仍然可用。

### 已移除的功能：仓库整理任务

旧版的**仓库整理任务**（任务界面、任务执行器、整理规划器及测试）已经移除。旧任务数据不会执行，也不会产生新的任务包裹。中转地址和暂存仓库保留，因为入库检查站仍会把它们当作中转来源。

如果你从带整理任务的旧版本升级，请先备份，再清理旧的整理任务包裹或暂存残留。

---

## 其他功能

- **Ponder**：入库检查站思索场景会讲解频率绑定、站点地址、出库打包机、中转打包机、排序阈值、过滤/优先级顺序、包裹移动和并行。
- **Jade**：显示保险库和物流信息；同时安装 CCB 与 Jade 时，气体会按类型合并显示。
- **机械动力阈值开关**：额外的槽位占用显示源。
- **Sable**：让被搬入 Sable 子层级的保险库方块保持兼容；保险库记录使用引用方式，结构移动时不会复制或丢失内容。
- **Deployer**：可选的包裹请求/打包机兼容。
- **诊断**：`/vaultlogistics inbound`、`/vaultlogistics warehouse`、`/vaultlogistics warehouse audit`、`/vaultlogistics warehouse packages`，以及 `logs/create_vault_logistics/inbound/` 下的检查站日志。
- **本地化**：英文和简体中文。

---

## 注意事项与搭建流程

1. 先安装 Minecraft 1.21.1 的 NeoForge 和 Create 6.0.10。
2. 把模组 jar 放进客户端和服务端的 `mods/`。界面和 Ponder 需要客户端。
3. 绑定频率：手持入库检查站或仓库站点，右键仓储发报机，沿用机械动力的复制频率交互。
4. 把仓库站点贴在容器上，并为每个存储容器设置唯一地址。
5. 把检查站贴在中转容器上，或者不贴容器，改为设置中转地址并放置同地址站点。
6. 在中转容器上贴普通打包机和蛙港。发送端口不要接仓储链接站，也不要通电。
7. 在检查站里配置过滤、优先级、并行上限和排序触发阈值。
8. 通过物品舱口把包裹放进中转仓库，或用机械动力物流把包裹送进去。
9. 如果希望仓储发报机能够从仓库下单，在出库打包机上贴仓储链接站。

---

## 可能的风险与限制

这是 alpha 版本，请预期会有 bug。

- **数据丢失或复制**：包裹路径、保险库记录、多方块变化、升级和 Sable 移动都很复杂。测试或升级前请备份世界。
- **包裹循环和端口堵塞**：错误或堵塞的包裹路径可能让包裹卡在中转、塞满打包机队列，或反复发送。请检查蛙港、打包机队列和诊断日志。最近的无限包裹问题已修复，但仍可能出现回归。
- **不是生产级存储**：不要在测试世界中放入不可替代的物品而不备份。
- **性能**：超大型保险库、大量站点、巨大库存和详细检查站日志都会占用服务器 tick 时间。调试完请停止日志。
- **AI 生成行为**：逻辑、边界情况和兼容性可能出现人类手写模组不会出现的问题。用于公共服务器前请审查。
- **可选模组版本**：CCB、Fluid Logistics、Jade、Sable 和 Deployer 的兼容依赖其 API 和版本；版本不匹配可能导致加载失败或功能异常。
- **许可**：来自机械动力的衍生美术不是 MIT。重新分发前请阅读下方资源来源部分。
- **无保证**：软件按“现状”提供，不保证适用性、正确性或数据安全。

---

## 兼容性

| 组件 | 版本 / 说明 |
|---|---|
| Minecraft | 1.21.1 |
| NeoForge | 21.1.265 已测试；NeoForge 21.x |
| Create | 6.0.10（maven 构建 6.0.10-280 已测试）；声明范围 `[6.0.10,6.1.0)` |
| Java | 21 |
| 端 | 客户端 + 服务端；不是仅客户端模组 |

### 可选集成

| 模组 | 可选支持 |
|---|---|
| Create: Crafted Beginning（`createcraftedbeginning`） | 空气/气体保险库、气体包裹、气体管道、Jade 气体合并显示；按 0.2.1 编译 |
| Create: Fluid Logistics（`fluidlogistics`） | 检查站分拣中的流体包裹 |
| Jade（`jade`） | 保险库和物流提示 |
| Sable（`sable`） | 子层级/装置结构兼容 |
| Deployer | 包裹请求/打包机兼容 mixin |

其他机械动力附属不保证兼容。请使用匹配版本，并先在测试世界验证。

---

## 从源码构建

```bash
./gradlew build
```

jar 输出到 `build/libs/`。Windows 使用 `gradlew.bat build`。

开发运行：

```bash
./gradlew runClient
./gradlew runServer
```

自检：

```bash
./gradlew runServer -PvvSelfTest=true
```

---

## AI 声明

**本项目采用 Vibe Coding 方式开发，所有代码均由 AI 生成。** 人类作者负责提出需求、编写提示词、游戏内测试、反馈问题和做设计决策；具体实现由 AI 编程工具完成。README 也由 AI 协助起草。

AI 生成的代码可能包含逻辑错误、未覆盖的边界情况、兼容性回归、性能问题或安全问题，并没有按照传统人类代码库的方式逐行审查。请把本模组当作实验性软件，保留备份，并在用于生产环境或公共服务器前审查代码。

---

## 资源来源与许可

- **代码**：项目元数据（`gradle.properties`）声明为 **MIT**。
- **机械动力的美术资源是 All Rights Reserved（ARR），不是 MIT。** 机械动力代码的许可证并不授权重新许可其美术资源。
- **保险库贴图**：所有保险库方块贴图都来自机械动力保险库贴图的换色。换色流程在 `art/colors/` 与 `tools/` 中。
- **入库检查站贴图/模型**：来自机械动力的**动态结构控制器**（`create:contraption_controls`）。
- **仓库站点贴图/模型**：来自机械动力的**显示链接站**（`create:display_link`）。
- **黄铜保险库设计灵感**：**Create Specialized Infinite Vaults**，它提供了一个功能基本一致的保险库。本模组的黄铜保险库是受其启发实现的独立版本。
- **其他机械动力衍生资源**：其他来自机械动力的美术、模型或声音仍受机械动力 ARR 条款约束，**不**适用本项目的 MIT 代码许可。
- **可选模组**：CCB、Fluid Logistics、Jade、Sable、Deployer 的代码和资源不随本仓库打包，仍适用其各自许可证。
- 如果你是权利持有人，认为某项资源使用不当，请联系仓库维护者，以便修正或移除。

**不要把整个 jar 描述为 MIT 许可。** MIT 声明只覆盖原创源代码；机械动力衍生的美术资源不在 MIT 范围内。重新分发修改后的美术资源或将其用于商业用途前，请先确认授权。

---

## 致谢与来源

- **Create（机械动力）**：simibubi 及贡献者，以及机械动力附属社区。
- **Ponder**：机械动力的思索/界面动画工具。
- **Create Specialized Infinite Vaults**：黄铜保险库设计灵感来源。
- CCB、Create: Fluid Logistics、Jade、Sable、Deployer 的作者：提供可选 API 和兼容目标。
- 反馈路由、界面和包裹循环问题的玩家与测试者。
- Vibe Coding 过程中使用的 AI 编程工具。

Create 及其他模组名称归各自权利人所有。本附属是非官方作品，与 Create 团队无隶属关系。
