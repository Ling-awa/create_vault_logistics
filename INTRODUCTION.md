# Create: Vault Logistics

**A Create addon for large-scale vault storage and package-driven warehouse logistics.**

Minecraft 1.21.1 · NeoForge · Create 6.0.10+ · Version 1.1.0

> **Development and testing note**
> This project is built in a Vibe Coding workflow with AI assistance. It has been tested by **only one person: the author**. There has been no wider playtest, independent QA or production use. Back up your world before installing or updating.
>
> **开发与测试说明**
> 本项目采用 Vibe Coding 方式并借助 AI 开发。**测试者只有作者一人**，没有更大范围的试玩、独立 QA 或生产环境验证。安装或更新前请备份世界。

---

## English

### Main features

**Tiered vault storage**

- Iron, gold, diamond and netherite tiers across five storage families: item, andesite long vault, copper fluid vault, brass type-limited bulk vault and sturdy many-typed vault.
- Every family also has a **vertical** form (3×3 cross-section, long axis along Y). A shapeless crafting recipe converts one vault block item between horizontal and vertical; the upgrade kit keeps the orientation.
- Optional air/gas vaults when Create: Crafted Beginning 0.2.1+ is installed.
- Vault contents are stored by UUID, so upgrades, movement and Sable sub-levels keep their contents. Includes recovery commands, threshold-switch occupancy and Jade support.

**Inbound Checkpoint**

- Reads packages from a transit container, chooses destinations by **filter → matching item → priority**, reserves destination capacity and repackages the contents.
- Sends everything through normal Create packagers, frogports and chain conveyors; no item teleporting.
- Can work without being attached to a container when Warehouse Stations with its transit address supply the transit containers.

**Warehouse Stations**

- One station per container; reports its contents, capacity and package address.
- Create-style address editor in the station tag row, with a dropdown from `#` clipboard entries in the inventory, off-hand and nearby clipboard blocks. Holding a clipboard and right-clicking a station fills the first unchecked, unused `#` address with a status message instead of opening the editor.
- Storage addresses must be unique. Transit addresses are outbound-only and may be shared by several stations.

**Conflicts and goggles**

- Duplicate storage addresses and multiple stations on one container are detected automatically.
- Affected addresses are shown in red in the checkpoint address list with a reason tooltip; conflicting stations are excluded from sorting and warehouse accounting.
- With goggles worn, conflicting station blocks get a red, Create-style outline.
- Goggles on an Inbound Checkpoint show its configuration and the latest sorting-failure reason (capacity, missing target, port, queue, unreadable package, mixed package or unknown).

**Quality of life and compatibility**

- Ponder tutorial, Jade integration, opt-in diagnostic logging and recovery commands.
- Optional compatibility: Create: Fluid Logistics, Create: Crafted Beginning 0.2.1+, Create: Biotech (cardboard boxes), Jade, Sable and Deployer.

### Quick start

1. Install NeoForge for Minecraft 1.21.1, Create 6.0.10+ and this mod on both client and server.
2. Bind the Inbound Checkpoint or Warehouse Station to a logistics frequency with a Stock Ticker.
3. Attach a Warehouse Station to each storage container and give it a unique address.
4. Attach the checkpoint to a transit container, or set a transit address and place stations with that address.
5. Put plain packagers and frogports on the transit container(s). Do not Stock-Link or power the send ports.
6. Configure filters, priority, parallelism and sorting thresholds in the checkpoint.

### Development, testing and safety

This addon is unofficial and is not affiliated with or endorsed by the Create team.

The code is generated with AI coding tools; the human author supplied the design, requirements and testing. **Testing has been done only by the author, so expect edge cases.** Back up worlds, especially before updating, moving vaults, changing large networks or testing new Create addons. Diagnostic logging is optional and can cost tick time while enabled.

### License and credits

**Code:** released under **MIT**.

**Art:** the jar contains assets derived from Create, which remain under Create's **All Rights Reserved (ARR)** terms and are **not** covered by MIT. Vault textures are recolored from Create; the Inbound Checkpoint texture/model is based on Create's Contraption Controls, and the Warehouse Station is based on Create's Display Link. Do not treat the whole jar as MIT-licensed when redistributing or relicensing assets.

**Inspiration:** the brass vault concept was inspired by **Create Specialized Infinite Vaults**; the vertical vault concept and conversion recipe were inspired by **Create: Connected**'s Item Silo. This project's implementations are original.

**Optional mods:** CCB, Create: Fluid Logistics, Jade, Sable and Deployer code and assets are not bundled and remain under their own licenses.

**Credits:** Create by simibubi and contributors; Ponder and Create's UI/animation tooling; the authors of Create: Crafted Beginning, Create: Fluid Logistics, Jade, Sable and Deployer; dga606 for Create Specialized Infinite Vaults; hlysine and contributors for Create: Connected's vertical vault inspiration; the AI coding tools used for the Vibe Coding implementation; and Ling, the author and sole tester.

### Related mods and sources

| Mod | CurseForge | Modrinth |
|---|---|---|
| Create | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/create) | [Modrinth](https://modrinth.com/mod/create) |
| Create: Crafted Beginning | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/create-crafted-beginning) | Not listed at time of writing |
| Create: Fluid Logistics | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/create-fluidlogistic) | [Modrinth](https://modrinth.com/mod/createfluidlogistic) |
| Create: Connected (vertical vault inspiration) | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/create-connected) | [Modrinth](https://modrinth.com/mod/create-connected) |
| Jade | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/jade) | [Modrinth](https://modrinth.com/mod/jade) |
| Sable | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/sable) | [Modrinth](https://modrinth.com/mod/sable) |
| Deployer (Create: Deployer API) | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/deployer) | [Modrinth](https://modrinth.com/mod/deployer) |
| Create Specialized Infinite Vaults (inspiration) | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/create-specialized-infinite-vaults) | Not listed at time of writing |

Full setup, compatibility, risks and asset notes: [README.md](README.md).

---

## 中文

### 主要功能

**多等级保险库存储**

- 铁、金、钻石、下界合金四个等级，覆盖物品、安山合金长条库、铜流体库、黄铜限类型大宗库和坚固板多类型库。
- 每种功能都有**竖向**形态（截面 3×3、长轴沿 Y）。工作台的无序配方可以在横向与竖向方块物品之间转换；升级套件会保持方向。
- 安装 Create: Crafted Beginning 0.2.1+ 时提供可选的空气/气体保险库。
- 保险库内容按 UUID 存储，升级、搬移和 Sable 子层级移动后仍保留内容；包含恢复命令、阈值开关占用显示和 Jade 支持。

**入库检查站**

- 从中转容器读取包裹，按照 **过滤器 → 已有同类物品 → 优先级** 选择目标，预留目标容量，再重新打包物品。
- 所有物品都通过机械动力的普通打包机、蛙港和锁链传动轮移动，不会直接传送。
- 只要存在同中转地址的仓库站点提供中转容器，检查站可以不贴任何容器工作。

**仓库站点**

- 每个容器对应一个站点，报告容器内容、容量和包裹地址。
- 在站点地址标签行中提供 Create 风格地址编辑，可从主背包、副手和附近剪贴板方块中读取 `#` 开头的条目。手持剪贴板右键站点时，会直接填入第一条未勾选、未占用的 `#` 地址并显示提示，而不是打开编辑界面。
- 存储地址必须唯一；中转地址只用于输出，可由多个站点共用。

**冲突与护目镜**

- 自动检测重复的存储地址和同一容器上的多个站点。
- 检查站地址列表中，冲突地址会显示为红色并附带原因提示；冲突站点不参与分拣和仓库账本统计。
- 佩戴护目镜时，冲突站点方块显示 Create 风格的红色轮廓。
- 佩戴护目镜查看入库检查站时，会显示配置和最近一次分拣失败原因（容量不足、缺少目标、端口、队列、包裹无法读取、混合包裹或其他未知原因）。

**其他体验与兼容**

- Ponder 思索教程、Jade 集成、可选诊断日志和恢复命令。
- 可选兼容：Create: Fluid Logistics、Create: Crafted Beginning 0.2.1+、Create: Biotech（生物纸箱）、Jade、Sable 和 Deployer。

### 快速开始

1. 在客户端和服务端安装 Minecraft 1.21.1 的 NeoForge、Create 6.0.10+ 和本模组。
2. 用仓储发报机为入库检查站或仓库站点绑定物流频率。
3. 给每个存储容器贴一个仓库站点，并设置唯一地址。
4. 把检查站贴在中转容器上，或者设置中转地址并放置同地址站点。
5. 在中转容器上安装普通打包机和蛙港；发送端口不要接仓储链接站，也不要通电。
6. 在检查站中配置过滤、优先级、并行上限和排序阈值。

### 开发、测试与安全

本附属是非官方模组，与 Create 团队没有关联，也未获其认可。

代码由 AI 编程工具生成，人类作者负责设计、需求和测试。**测试者只有作者一人，因此仍可能遇到边界情况。** 请备份世界，尤其是在更新、搬移保险库、修改大型物流网络或测试新的 Create 附属之前。诊断日志为可选项，开启时可能增加服务器 tick 开销。

### 许可与致谢

**代码：** 以 **MIT** 许可发布。

**美术资源：** jar 内含来自 Create 的衍生资源，这些资源仍适用 Create 的 **All Rights Reserved（ARR）** 条款，**不**受 MIT 覆盖。保险库贴图基于 Create 贴图改色；入库检查站贴图/模型基于 Create 的 Contraption Controls；仓库站点基于 Create 的 Display Link。重新分发或再许可资源时，不要把整个 jar 当作 MIT 作品。

**设计灵感：** 黄铜保险库概念受到 **Create Specialized Infinite Vaults** 启发；竖向保险库的概念与转换配方受到 **Create: Connected** 的 Item Silo 启发。本项目的实现为原创。

**可选模组：** CCB、Create: Fluid Logistics、Jade、Sable 和 Deployer 的代码与资源未随本模组打包，仍适用各自许可证。

**致谢：** Create 的作者 simibubi 与贡献者；Ponder 以及 Create 的界面/动画工具；Create: Crafted Beginning、Create: Fluid Logistics、Jade、Sable、Deployer 的作者；Create Specialized Infinite Vaults 的作者 dga606；Create: Connected 的作者 hlysine 与贡献者（竖向保险库灵感）；Vibe Coding 使用的 AI 编程工具；以及作者兼唯一测试者 Ling。

### 相关模组与出处

| 模组 | CurseForge | Modrinth |
|---|---|---|
| Create | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/create) | [Modrinth](https://modrinth.com/mod/create) |
| Create: Crafted Beginning | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/create-crafted-beginning) | 撰写时未找到页面 |
| Create: Fluid Logistics | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/create-fluidlogistic) | [Modrinth](https://modrinth.com/mod/createfluidlogistic) |
| Create: Connected（竖向保险库灵感） | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/create-connected) | [Modrinth](https://modrinth.com/mod/create-connected) |
| Jade | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/jade) | [Modrinth](https://modrinth.com/mod/jade) |
| Sable | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/sable) | [Modrinth](https://modrinth.com/mod/sable) |
| Deployer（Create: Deployer API） | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/deployer) | [Modrinth](https://modrinth.com/mod/deployer) |
| Create Specialized Infinite Vaults（设计灵感） | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/create-specialized-infinite-vaults) | 撰写时未找到页面 |

完整搭建流程、兼容性、风险与资源说明：[README.md](README.md)。
