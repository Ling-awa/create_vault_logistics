# Create: Vault Logistics

**A Create addon for large-scale vault storage and package-driven warehouse logistics.**

English first, then Chinese. / 先英文，后中文。

> Short introduction / 精简介绍: [INTRODUCTION.md](INTRODUCTION.md)

---

# English

## What is Create: Vault Logistics?

**Create: Vault Logistics** is an addon for [Create](https://modrinth.com/mod/create) on Minecraft 1.21.1 / NeoForge. It does not replace Create's storage or logistics; it extends them with:

- a matrix of tiered **vaults** for items, fluids, bulk storage and gases, in horizontal and vertical forms;
- an **Inbound Checkpoint** that reads packages, plans destinations and sends them back into the Create package network;
- **Warehouse Stations** that expose a container's contents, capacity and package address;
- **transit / staging warehouses** and a configurable transit address;
- **address conflict detection** (duplicate storage addresses or multiple stations on one container), red address marks in the checkpoint UI, and red outlines with goggles;
- **goggles diagnostics** for checkpoint configuration and sorting failure reasons;
- client UI, Ponder scenes, Jade integration, diagnostics and optional compatibility with other Create addons.

The design goal is to reuse Create mechanics wherever possible: package items, packagers, frogports, chain conveyors, Stock Links, Stock Tickers, filters, brass/sturdy storage semantics and Ponder.

> **Status: stable (1.1.0).** Back up worlds before updating.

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

The vanilla `create:item_vault` is deliberately left untouched: it is the iron + vanilla item combination and is not re-registered by this addon. Every other function/tier combination is registered in both horizontal and vertical forms; the iron item combination also has a vertical form. That is **19 horizontal variants** (excluding the vanilla block) and **20 vertical variants**, with air/gas forms added only when CCB is present.

Vertical vaults have a 3×3 cross-section and extend along Y. They form multiblocks, use connected textures and follow the same capacity and upgrade rules as horizontal vaults. A shapeless crafting recipe converts one vault block item between its horizontal and vertical forms (including `create:item_vault` ↔ `iron_item_vault_vertical`); the upgrade kit preserves the current orientation. Horizontal and vertical vaults never merge into one multiblock.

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

**Right-click a Warehouse Station** to open its UI. The station address is edited directly in a Create-style address tag row:

- the address quick-input uses Create's address dropdown and no-shadow address typography;
- `#`-prefixed, unchecked clipboard lines are read from the main inventory, the off-hand and clipboard blocks within 32 blocks;
- addresses already used by another storage station on the same network are excluded from the dropdown;
- transit addresses are allowed to repeat; they are not treated as occupied storage addresses;
- the X on the tag row clears the field, and the check button saves and closes the screen.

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

### Address conflicts and goggles diagnostics

Storage addresses are the input side of the network and must stay unique. Transit addresses are outbound-only and may be shared.

The checkpoint detects two conflict cases:

1. **Duplicate storage address** on the same logistics network;
2. **Multiple stations attached to the same container or vault**.

All stations involved in a conflict are excluded from sorting, fluid/gas targeting and the warehouse ledger. In the checkpoint's address list the affected address is shown in red, and hovering it explains whether the cause is a duplicate address or a shared container. Wearing Create goggles also draws a red, Create-style outline (`0xFF7171`) around the conflicting station blocks.

Looking at an Inbound Checkpoint with goggles shows its configuration (frequency, transit address, sorting thresholds and address settings with priority, parallelism and filter). If sorting failed, it also shows a human-readable failure category: item/fluid/gas capacity, no valid target, missing send port, full send queue, unreadable source package, unsupported mixed package or unknown/other. Sneaking reveals the raw last-failure detail.

### Send ports and package movement

A send port is a **plain packager** attached to a transit container. Packagers that are Stock-Linked or redstone-powered are deliberately skipped. Each port also needs a frogport (or another valid package path) to clear its queue.

The checkpoint plans packages per source container, reserves target capacity, and then sends. If a port cannot accept a package, that address waits instead of duplicating items.

### Fluids and gases

- Fluid package support requires **Create: Fluid Logistics**.
- Gas storage and gas package support require **Create: Crafted Beginning (CCB)**.
- Stock Ticker/Stock Keeper orders use only packagers whose attached Stock Link belongs to the same frequency and whose type matches the ordered resource. An unlinked or wrong-network fluid/gas packager is neither advertised as sellable nor used to send.
- Within one dispatch, fluid amounts for the same target and fluid are consolidated up to the Fluid Logistics per-package limit. Gas-only, single-gas balloons within the local packing limit are repacked into fewer balloons; balloons with item/fluid cargo or mixed gases are left whole.
- Without those mods, the corresponding optional features are not registered or are unavailable; item logistics still works.

### Removed feature: warehouse tasks

The older **warehouse rebalancing task** feature (task UI, task executor, rebalancing planners and their tests) has been removed. Existing task data is not executed, and no new task packages are generated. The legacy `rebalance_target` component has also been removed; old task packages are not supported. The transit address and staging warehouses remain because they are still used by the Inbound Checkpoint as transit sources.

If you are upgrading from a build that had tasks, clean up any old task packages or staging leftovers after taking a backup.

---

## Other features

- **Ponder**: an Inbound Checkpoint scene explains frequency binding, station addresses and clipboard quick-input, outbound packagers, transit packagers, sorting thresholds, filtering/priority order, package movement and parallelism.
- **Goggles**: checkpoint configuration and sorting failure reasons; conflicting station blocks are outlined in Create-style red.
- **Jade**: vault and logistics information; when CCB + Jade are present, gas entries are merged per gas type.
- **Create threshold switch**: an additional slot-occupancy display source.
- **Sable**: compatibility for vault blocks moved into Sable sub-levels; vault records remain reference-based so contents are not duplicated or lost when structures move.
- **Deployer**: optional compatibility for package request handling.
- **Create: Biotech**: filled cardboard boxes are Create `PackageItem`s whose virtual contents are the box itself; the checkpoint recognizes them and forwards the box as an item with its captured entity data intact.
- **Clipboard quick-fill**: hold a Create clipboard and right-click a Warehouse Station to assign the first unchecked `#` address from that clipboard that is not occupied on the network; a status message is shown instead of opening the station editor.
- **Diagnostics**: `/vaultlogistics inbound`, `/vaultlogistics warehouse`, `/vaultlogistics warehouse audit`, `/vaultlogistics warehouse packages`, and opt-in checkpoint logging under `logs/create_vault_logistics/inbound/`. Gas forwarding retries back off and summarize failures instead of flooding the log; checkpoint log writes are buffered, and expensive log details are only built while logging is active.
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
9. Use Stock Links on outbound packagers if the Stock Ticker should be able to order from those warehouses. Ordering only uses packagers on the same network; fluid and gas orders additionally need a matching fluid/gas packager, never an unlinked one.

---

## Possible risks and limitations

This is the 1.1.0 release. Back up worlds before updating.

- **Data loss or duplication**: package routing, vault records, multiblock changes, upgrades and Sable movement are all complex. Back up the world before testing or updating.
- **Package loops and stuck ports**: a malformed or blocked package path can leave packages in transit, fill packager queues, or cause repeated dispatch. Check frogports, packager queues and the diagnostic logs. Recent infinite-package bugs were fixed, but regressions are possible.
- **Not a production storage system**: do not put irreplaceable items in a test world without backups.
- **Performance**: very large vaults, many stations, large inventories and verbose checkpoint logging can cost server tick time. Stop diagnostic logging when finished.
- **AI-generated behavior**: logic, edge cases and compatibility can be wrong in ways a human-written mod might not be. Review before using on a public server.
- **Optional mod versions**: CCB, Fluid Logistics, Create: Biotech, Jade, Sable and Deployer integrations depend on their APIs and versions; mismatches can break loading or specific features.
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
| Create: Crafted Beginning (`createcraftedbeginning`) | Air/gas vaults, gas packages, gas pipes and merged gas Jade entries; requires 0.2.1+ (older versions disable gas features with a warning) |
| Create: Fluid Logistics (`fluidlogistics`) | Fluid packages in checkpoint sorting |
| Create: Biotech (`create_biotech`) | Filled cardboard boxes are recognized as Create packages and forwarded as item stacks; selftest verified with 2.2.1.1 |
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

**This project is developed in a Vibe Coding style. All code was generated by AI.** The human author supplied requirements, prompts, in-game testing, bug reports and design decisions; the implementation itself was produced by AI coding tools. The README was also drafted with AI assistance. The author is also the only tester; testing coverage is limited to the author's own world.

AI-generated code can contain logic errors, incomplete edge cases, compatibility regressions, performance problems or security issues. It is not reviewed line-by-line as a traditional human-written codebase. Treat this as experimental software, keep backups, and review the code before production or public-server use.

---

## Resource sources and licensing

- **Code**: declared as **MIT** in the project metadata (`gradle.properties`).
- **Create art is All Rights Reserved (ARR), not MIT.** Create's code license does not grant permission to relicense its art.
- **Vault textures**: all vault block textures are recolors of Create's vault textures. The recoloring pipeline lives in `art/colors/` and `tools/`.
- **Inbound Checkpoint texture/model**: based on Create's **Contraption Controls** (`create:contraption_controls`).
- **Warehouse Station texture/model**: based on Create's **Display Link** (`create:display_link`).
- **Brass vault design inspiration**: **Create Specialized Infinite Vaults**, which provides a vault with broadly equivalent functionality. This project's brass vault is an original implementation inspired by that design.
- **Vertical vault concept**: inspired by **Create: Connected**'s vertical Item Silo and its vault ↔ silo conversion recipe. This project's vertical vault implementation and textures are its own, adapted to the tiered vault variants and multiblock system.
- **Other Create-derived assets**: any other art, models or sounds derived from Create remain subject to Create's ARR terms. They are **not** covered by this project's MIT code license.
- **Optional mods**: assets and code from CCB, Fluid Logistics, Create: Biotech, Jade, Sable and Deployer are not bundled as part of this repository's code and remain under their own licenses.
- If you are a rights holder and believe an asset is used incorrectly, please contact the repository owner so it can be corrected or removed.

**Do not describe the whole jar as MIT-licensed.** The MIT declaration covers the original source code only; the derived Create art is excluded. Verify permission before redistributing modified art or using it commercially.

---

## Credits

- **Create** by simibubi and contributors, and the Create addon community.
- **Ponder** and Create's UI/animation tooling.
- **Create Specialized Infinite Vaults** for the brass vault design inspiration.
- **Create: Connected** by hlysine and contributors for the vertical vault concept and conversion recipe inspiration.
- The authors of CCB, Create: Fluid Logistics, Jade, Sable and Deployer for their optional APIs.
- The author, Ling, who is also the sole tester.
- AI coding tools used for the Vibe Coding implementation.

Create and all other mod names are trademarks of their respective owners. This addon is unofficial and is not affiliated with the Create team.

Related mod source links are collected in [INTRODUCTION.md](INTRODUCTION.md).

---

# 中文

## Create: Vault Logistics 是什么？

**Create: Vault Logistics** 是 Minecraft 1.21.1 / NeoForge 上 [机械动力（Create）](https://modrinth.com/mod/create) 的附属模组。它不替换机械动力的存储和物流，而是在其基础上增加：

- 面向物品、流体、大宗存储和气体的多等级**保险库**矩阵，支持横向和竖向形态；
- **入库检查站**：读取包裹、规划目标并把包裹重新发回机械动力包裹网络；
- **仓库站点**：报告容器内容、容量和包裹地址；
- **中转/暂存仓库**与可配置的中转地址；
- **地址冲突检测**：重复存储地址或同一容器上挂多个站点，检查站地址列表标红，佩戴护目镜时站点方块显示红色轮廓；
- **护目镜诊断**：查看检查站配置与无法分拣的原因；
- 客户端界面、Ponder 思索场景、Jade 集成、诊断日志，以及与其他机械动力附属的可选兼容。

设计目标是在能复用机械动力机制的地方尽量复用：包裹、打包机、蛙港、锁链传动轮、仓储链接站、仓储发报机、过滤器、黄铜/坚固板存储语义以及 Ponder。

> **状态：正式版（1.1.0）。** 更新前请备份世界。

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

原版 `create:item_vault` 被有意保持原样：它是“铁框 + 原版物品功能”的组合，本附属不会重新注册它。其余每种功能/等级组合都同时注册横向和竖向形态；铁框物品保险库单独补一个竖向形态。即 **19 个横向变体**（不含原版方块）和 **20 个竖向变体**；安装 CCB 时还会增加气体变体。

竖向保险库截面为 3×3、长轴沿 Y，同样会组成多方块、使用连接纹理，容量和升级规则与横向一致。工作台的无序配方可以在一个保险库方块物品的横向与竖向形态之间互相转换（包括 `create:item_vault` ↔ `iron_item_vault_vertical`）；升级套件会保持当前方向。横向和竖向保险库不会合并成同一个多方块。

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

**右键仓库站点**会打开界面。站点地址直接在上方的 Create 风格地址标签行中编辑：

- 地址输入使用 Create 地址框的下拉提示和无阴影字体；
- 从主背包、副手以及 32 格内的剪贴板方块读取未勾选、以 `#` 开头的剪贴板条目；
- 自动排除同一网络中其他**存储站点**已经使用的地址；
- 中转地址允许重复，不作为已占用的存储地址过滤；
- 标签行右侧的 X 清空输入框，底部确认按钮保存并关闭界面。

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

### 地址冲突与护目镜诊断

存储地址属于网络的输入侧，必须唯一；中转地址只用于输出，可以由多个站点共用。

检查站会检测两类冲突：

1. 同一物流网络上的**重复存储地址**；
2. **多个站点连接在同一个容器或保险库上**。

所有涉及冲突的站点都会从物品、流体、气体分拣目标以及仓库账本中排除。检查站的地址列表中，对应地址会显示为红色，鼠标悬停时可以查看冲突原因（重复地址或同容器多站点）。佩戴 Create 护目镜时，冲突的站点方块还会显示 Create 风格的红色轮廓（`0xFF7171`）。

佩戴护目镜查看入库检查站时，会显示其配置（频率、中转地址、排序阈值，以及各地址的优先级、并行上限和过滤器）。如果最近一次分拣失败，还会显示可读的原因类别：物品/流体/气体容量不足、没有可用目标、缺少发送端口、发送队列已满、中转包裹无法读取、不支持的混合包裹或其他未知原因。潜行时会额外显示原始失败详情。

### 发送端口与包裹移动

发送端口是贴在中转容器上的**普通打包机**。接了仓储链接站或通电的打包机会被跳过。每个端口还需要蛙港（或其他有效包裹通道）清空队列。

检查站按来源容器分别规划包裹，预留目标容量后发送。如果某个端口无法接收，对应地址会等待，而不是复制物品。

### 流体与气体

- 流体包裹支持需要 **Create: Fluid Logistics**。
- 气体存储和气体包裹支持需要 **Create: Crafted Beginning（CCB）**。
- 从仓储发报机/管理员下单时，只会使用仓储链接站频率与检查站相同、且类型匹配的打包机。未接入网络或网络不对的流体/气体打包机既不会显示为可售，也不会发包。
- 同一轮分拣中，发往同一目标、同一种流体的量会合并到 Fluid Logistics 的单包上限；只有气体、单一气体且不超过本地气球装载上限的气球也会合并成更少的气球。带物品/流体货物或混合气体的气球保持原样。
- 没装对应模组时，相应可选功能不会注册或不可用；物品物流仍然可用。

### 已移除的功能：仓库整理任务

旧版的**仓库整理任务**（任务界面、任务执行器、整理规划器及测试）已经移除。旧任务数据不会执行，也不会产生新的任务包裹。旧的 `rebalance_target` 组件也已删除，旧整理任务包裹不再支持。中转地址和暂存仓库保留，因为入库检查站仍会把它们当作中转来源。

如果你从带整理任务的旧版本升级，请先备份，再清理旧的整理任务包裹或暂存残留。

---

## 其他功能

- **Ponder**：入库检查站思索场景会讲解频率绑定、站点地址与剪贴板快速输入、出库打包机、中转打包机、排序阈值、过滤/优先级顺序、包裹移动和并行。
- **护目镜**：显示检查站配置和无法分拣的原因；冲突的站点方块会显示 Create 风格红色轮廓。
- **Jade**：显示保险库和物流信息；同时安装 CCB 与 Jade 时，气体会按类型合并显示。
- **机械动力阈值开关**：额外的槽位占用显示源。
- **Sable**：让被搬入 Sable 子层级的保险库方块保持兼容；保险库记录使用引用方式，结构移动时不会复制或丢失内容。
- **Deployer**：可选的包裹请求/打包机兼容。
- **Create: Biotech**：装生物的生物纸箱是 Create 的 `PackageItem`，其虚拟包裹内容是纸箱本身；检查站能识别它，并把纸箱连同生物数据作为物品转发。
- **剪贴板快速填址**：手持 Create 剪贴板右键仓库站点，会自动填入该剪贴板中第一条未勾选、且未被当前网络占用的 `#` 地址；会显示状态提示，而不是打开站点编辑界面。
- **诊断**：`/vaultlogistics inbound`、`/vaultlogistics warehouse`、`/vaultlogistics warehouse audit`、`/vaultlogistics warehouse packages`，以及按需开启的 `logs/create_vault_logistics/inbound/` 检查站日志。气体转发失败时会退避并汇总日志，检查站日志采用缓冲写入，且只在日志开启时构建详细的日志字符串。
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
9. 如果希望仓储发报机能够从仓库下单，在出库打包机上贴仓储链接站。下单只会使用同一网络内的打包机；流体和气体订单还需要对应类型的流体/气体打包机，不会从未接入网络的打包机发包。

---

## 可能的风险与限制

这是 1.1.0 正式版。更新前请备份世界。

- **数据丢失或复制**：包裹路径、保险库记录、多方块变化、升级和 Sable 移动都很复杂。测试或升级前请备份世界。
- **包裹循环和端口堵塞**：错误或堵塞的包裹路径可能让包裹卡在中转、塞满打包机队列，或反复发送。请检查蛙港、打包机队列和诊断日志。最近的无限包裹问题已修复，但仍可能出现回归。
- **不是生产级存储**：不要在测试世界中放入不可替代的物品而不备份。
- **性能**：超大型保险库、大量站点、巨大库存和详细检查站日志都会占用服务器 tick 时间。调试完请停止日志。
- **AI 生成行为**：逻辑、边界情况和兼容性可能出现人类手写模组不会出现的问题。用于公共服务器前请审查。
- **可选模组版本**：CCB、Fluid Logistics、Create: Biotech、Jade、Sable 和 Deployer 的兼容依赖其 API 和版本；版本不匹配可能导致加载失败或功能异常。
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
| Create: Crafted Beginning（`createcraftedbeginning`） | 空气/气体保险库、气体包裹、气体管道、Jade 气体合并显示；要求 0.2.1+（更旧版本会输出警告并禁用气体功能） |
| Create: Fluid Logistics（`fluidlogistics`） | 检查站分拣中的流体包裹 |
| Create: Biotech（`create_biotech`） | 装有生物的生物纸箱会被识别为 Create 包裹并按物品转发；自检使用 2.2.1.1 验证 |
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

**本项目采用 Vibe Coding 方式开发，所有代码均由 AI 生成。** 人类作者负责提出需求、编写提示词、游戏内测试、反馈问题和做设计决策；具体实现由 AI 编程工具完成。README 也由 AI 协助起草。作者同时是唯一测试者，测试覆盖范围仅限于作者自己的存档。

AI 生成的代码可能包含逻辑错误、未覆盖的边界情况、兼容性回归、性能问题或安全问题，并没有按照传统人类代码库的方式逐行审查。请把本模组当作实验性软件，保留备份，并在用于生产环境或公共服务器前审查代码。

---

## 资源来源与许可

- **代码**：项目元数据（`gradle.properties`）声明为 **MIT**。
- **机械动力的美术资源是 All Rights Reserved（ARR），不是 MIT。** 机械动力代码的许可证并不授权重新许可其美术资源。
- **保险库贴图**：所有保险库方块贴图都来自机械动力保险库贴图的换色。换色流程在 `art/colors/` 与 `tools/` 中。
- **入库检查站贴图/模型**：来自机械动力的**动态结构控制器**（`create:contraption_controls`）。
- **仓库站点贴图/模型**：来自机械动力的**显示链接站**（`create:display_link`）。
- **黄铜保险库设计灵感**：**Create Specialized Infinite Vaults**，它提供了一个功能基本一致的保险库。本模组的黄铜保险库是受其启发实现的独立版本。
- **竖向保险库概念**：受 **Create: Connected** 的竖向 Item Silo（物品筒仓）及其保险库 ↔ 物品筒仓转换配方启发。本项目的竖向保险库实现和贴图是为自身等级变体与多方块系统适配的独立实现。
- **其他机械动力衍生资源**：其他来自机械动力的美术、模型或声音仍受机械动力 ARR 条款约束，**不**适用本项目的 MIT 代码许可。
- **可选模组**：CCB、Fluid Logistics、Jade、Sable、Deployer 的代码和资源不随本仓库打包，仍适用其各自许可证。
- 如果你是权利持有人，认为某项资源使用不当，请联系仓库维护者，以便修正或移除。

**不要把整个 jar 描述为 MIT 许可。** MIT 声明只覆盖原创源代码；机械动力衍生的美术资源不在 MIT 范围内。重新分发修改后的美术资源或将其用于商业用途前，请先确认授权。

---

## 致谢与来源

- **Create（机械动力）**：simibubi 及贡献者，以及机械动力附属社区。
- **Ponder**：机械动力的思索/界面动画工具。
- **Create Specialized Infinite Vaults**：黄铜保险库设计灵感来源。
- **Create: Connected**（作者 hlysine 及贡献者）：竖向保险库概念与转换配方灵感来源。
- CCB、Create: Fluid Logistics、Jade、Sable、Deployer 的作者：提供可选 API 和兼容目标。
- 作者 Ling：同时是唯一测试者。
- Vibe Coding 过程中使用的 AI 编程工具。

Create 及其他模组名称归各自权利人所有。本附属是非官方作品，与 Create 团队无隶属关系。

相关模组的出处链接统一放在 [INTRODUCTION.md](INTRODUCTION.md)。
