# Create: Vault Logistics

**Large-scale vault storage and package-driven warehouse logistics for Create.**

Minecraft 1.21.1 · NeoForge · Create 6.0.10+ · Version 1.1.0

## English

### Main features

- **Tiered vault matrix** — iron, gold, diamond and netherite tiers across item, andesite, copper, brass and sturdy storage. The vanilla `create:item_vault` combination is left untouched. Optional air/gas vaults appear when Create: Crafted Beginning 0.2.1+ is installed.
- **Vault records** — contents are keyed by UUID, so upgrades, movement and Sable sub-levels keep their contents. Recovery commands, tooltips, threshold-switch occupancy and Jade integration are included.
- **Inbound Checkpoint** — reads packages from its transit container, selects destinations by *filter → matching item → priority*, reserves target capacity, repackages the contents and sends them through Create packagers, frogports and chain conveyors.
- **Warehouse Stations** — attach one station to a container to publish its contents, capacity and package address. Storage addresses are unique; transit addresses may be shared by multiple stations.
- **Create-style address input** — edit a station address directly in its tag row, with Create's address dropdown, no-shadow text, and `#` clipboard entries from the inventory, off-hand and nearby clipboard blocks.
- **Transit without attachment** — an Inbound Checkpoint can be unattached when stations sharing its transit address supply the transit containers.
- **Conflict detection** — duplicate storage addresses and multiple stations on one container are marked in red in the checkpoint address list with a reason tooltip. Conflicting stations are excluded from sorting, and goggles draw a red Create-style outline around them.
- **Goggles diagnostics** — inspect checkpoint configuration and the latest sorting failure: capacity, missing target, send port, queue, source package, mixed package or unknown cause.
- **Optional compatibility** — Create: Fluid Logistics, Create: Crafted Beginning 0.2.1+, Jade, Sable and Deployer. Includes Ponder and opt-in diagnostic logging.

### Quick start

1. Install NeoForge for Minecraft 1.21.1 and Create 6.0.10.
2. Bind the checkpoint/station to a logistics frequency with a Stock Ticker.
3. Put a station on each storage container and give it a unique address.
4. Attach the checkpoint to a transit container, or configure a transit address with matching stations.
5. Add plain packagers and frogports to the transit containers, then configure filters, priority, parallelism and sorting thresholds.

See [README.md](README.md) for full details, compatibility, risks, licensing and the AI/Vibe Coding declaration.

---

## 中文

### 主要功能

- **多等级保险库矩阵**：铁、金、钻石、下界合金四个等级，覆盖物品、安山合金、铜、黄铜和坚固板存储；原版 `create:item_vault` 组合保持不变。安装 Create: Crafted Beginning 0.2.1+ 时增加空气/气体保险库。
- **保险库记录**：内容按 UUID 保存，升级、搬移和 Sable 子层级移动后仍保留内容；提供恢复命令、提示、阈值开关占用显示和 Jade 集成。
- **入库检查站**：从中转容器读取包裹，按“过滤器 → 已有同类物品 → 优先级”选择目标，预留容量，再重新打包并通过机械动力打包机、蛙港和锁链传动轮发送。
- **仓库站点**：一个容器对应一个站点，报告内容、容量和包裹地址。存储地址必须唯一，中转地址可由多个站点共用。
- **Create 风格地址输入**：直接在地址标签行中编辑，采用 Create 地址下拉、无阴影文字，支持主背包、副手和附近剪贴板方块中以 `#` 开头的条目。
- **无需贴容器的中转**：只要存在同中转地址的站点提供中转容器，入库检查站可以不贴任何容器使用。
- **冲突检测**：重复存储地址、同容器多个站点会在检查站地址列表中标红并显示原因；冲突站点不参与分拣，佩戴护目镜时显示 Create 风格红色轮廓。
- **护目镜诊断**：显示检查站配置和最近一次分拣失败原因，包括容量不足、没有有效目标、缺少发送端口、队列堵塞、包裹无法读取、混合包裹或其他原因。
- **可选兼容**：Create: Fluid Logistics、Create: Crafted Beginning 0.2.1+、Jade、Sable、Deployer；包含 Ponder 和按需开启的诊断日志。

### 快速开始

1. 安装 Minecraft 1.21.1 的 NeoForge 和 Create 6.0.10。
2. 用仓储发报机为检查站/站点绑定物流频率。
3. 为每个存储容器贴上仓库站点，并设置唯一地址。
4. 把检查站贴在中转容器上，或者设置中转地址并放置同地址站点。
5. 在中转容器上安装普通打包机和蛙港，然后配置过滤、优先级、并行上限和排序阈值。

完整说明、兼容性、风险、许可和 AI/Vibe Coding 声明见 [README.md](README.md)。
