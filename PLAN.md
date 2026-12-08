# Create: Vault Logistics —— 实施方案 v1.41

> 状态：**P0–P3 已完成；P4 已完成；P5 起步**——19 个变体 + 侧车存储 + 自有创造页 + 坚固板计件额度
> + 黄铜类型表（真实数量）+ 铜流体槽（最小优先抽取、同种合并显示）+ 打包机卸货处理器 + 22 条配方与解锁进度
> + **引用式装置/火车搬运（物品 + 流体）** + **任何破坏都像容器一样掉内容** + **孤儿记录清理命令**
> + **Sable 物理结构软兼容** + **三件容量升级工具** + **按用户色板重新上色的 19 套贴图**；
> `gradlew build` 绿、**47 个单测绿**、端到端自检 **PASS**（§10.7–§10.19）。剩 P5：tooltip/护目镜/性能。
> 本文档是实现前的唯一设计口径；§2 的结论全部来自 Create 6.0.10 源码，不是印象。
> 定稿日期 2026-12-04。
> **v1.1**：内容物持久化从"区块 NBT"改为**侧车存储**（§4.8）——坚固板满配能把约 48 MB 的 NBT
> 塞进一个区块，只加预算上限治不了。
> **v1.2**：配方改成"原版保险库 + 2 材料""围一圈升级""下界合金 1 锭无模板"；新增**升级套件**（§7.6）；
> 创造页单开（§7.7）；并查清"装置搬运不注册 = 内容静默销毁"（§8.2，R6）。
> **v1.3**：装置搬运定为**引用式、零 mixin**（§8.2.1–8.2.5）——装置里只存 `VaultId`，漏斗/机械手通过
> 适配器直接读写记录，19 种变体全覆盖。
> **v1.4**：补上两个被问到的落地问题——**文件结构**（§4.9：每方块一条记录一个文件、空记录不落盘、原子替换；
> 附精妙背包的全局单文件先例与为什么不照抄）与**对外交互契约**（§4.10：能力层是唯一边界，四条不变量）。
> **v1.5**：复制件语义定稿（§4.11）——创造中键 = 新 uuid + 深拷贝内容（需覆写 `getCloneItemStack` 才能带上 uuid）；
> 蓝图粘贴只在原件确认消失时"恢复"，否则空库；地址按**方块**分配（§4.11.4）。
> **v1.6**：套件改为**严格整单**（§7.6）——预检不过就一个方块都不动、一个套件都不扣；数量按**背包总量**统计并跨槽扣除
> （81 个套件装不进一叠 64，只数手上会让满配永远升不了）。
> **v1.7**：P1 开工。侧车存储核心已落地并通过 **13 个单元测试**（§10.2）；
> 测试跑法 `.\gradlew.bat test`，首跑竞态的坑也记在那一节。
> **v1.8**：P1 第一个变体 **`iron_andesite_vault`** 落地（原版 `create:item_vault` 未动），
> 端到端自检 **PASS**（放置→落盘→破坏带内容→放回恢复，§10.3）；贴图/模型暂用原版改名复制。
> **v1.9**：拆方块改为**内容物逐格掉出来 + 删记录**（物品是空的）；**只有创造中键**会存快照并产出带引用的物品，
> 放下时从快照复制（§4.11）。补了 §4.11.5 讲清 uuid 与坐标的分工。自检重跑 **PASS**（§10.3）。
> **v1.10**：按用户澄清拆开两种中键——**普通中键 = 空保险库**，**Ctrl+中键 = 快照物品**（客户端拦键 + 服务端拍照，
> §4.11.2）。`VaultBlock` 因此**不再**重写 `getCloneItemStack`。
> **v1.11**：**创造模式破坏不掉方块本身**（只掉内容），在 `playerWillDestroy` 里按 `isCreative()` 记意图；
> 自检加了"创造破坏只掉钻石、不掉方块"这一条，重跑 **PASS**。
> **v1.12**：大保险库落地——多方块**合并**（安山合金 3×3×24）、**2×2/3×3 一次性放置**（自研 `computeMultiPlaceTargets`，
> 带 24 长上限判断），自检 **PASS**；tooltip/护目镜按用户要求暂时不做，Ponder 以后单独写（§10.4）。
> **v1.13**：修连接纹理不生效——模型替换的 key 必须是 `stateToModelLocation(方块 id, state)`，不是模型路径（§10.3 坑 3）。
> 现在复用 Create 的 `ModelSwapper.getAllBlockStateModelLocations`，并在命中 0 个时打 WARN。
> **v1.14**：多方块改用**自己的分区器**（`VaultMultiblockPartitioner`）——先切最大长方体、再切余料，
> 修掉"挖掉一列后散成单方块"的问题；`3×3×24` 挖 4 格现在稳定得到 `3×3×20 + 2×2×4 + 4×(1×1×4)`（§10.5）。
> **v1.15**：分区策略改为**截面优先**（宽 3 > 2 > 1，同截面再比长度），并加了专门的回归场景
> `{w3xl1=1, w2xl3=1}` 钉住策略（体积优先会给出不同结果）。
> **v1.16**：**19 个变体全部注册**（19 方块 + 19 物品 + 19 个独立 BE 类型，循环生成）+ **自有创造页**
> （原版 `create:item_vault` + 19 个，排在 Create 两页之后）+ 资源脚本 `tools/gen_vault_assets.py`
> （228 张贴图 / 19 套 JSON / 中英语言 / 镐标签，一次生成）；自检加了"19 变体扫描 + 相邻不合并 + 创造页 20 格"，
> **PASS**；矩阵单测 7 条，全仓单测 20 条全绿（§10.6）。铜/黄铜/坚固板的专属存储按计划留在 P2/P3。
> **v1.17**：**P2 落地**——存储抽象 `vault/storage`（`VaultStorage` + 物品槽/计件额度/类型表三实现）；
> 坚固板额度跨格共享、黄铜同种合并/饱和/一次最多抽一组；比较器按各自语义；**36 个单测** + 自检 P2 场景全绿（§10.7）。
> **v1.18**：黄铜读取改为**真实数量**（`getStackInSlot` 返回 amount，`getSlotLimit = Integer.MAX_VALUE`），
> 抽取仍然一次最多一组——库存摘要/股票机/工厂面板终于能看到真实库存（用户 2026-12-04 定，
> 参照 Create Specialized Infinite Vaults 的做法，§10.8）。单测 37 条、自检 PASS。
> **v1.19**：**打包机卸货两个 bug 修复**（§10.9）——黄铜"一格超过一组"被默认处理器当成满、坚固板跨格额度
> 被当成每格独立，导致拒收或**丢件**；改用公开的 `UnpackingHandler.REGISTRY` 注册自研处理器（零 mixin），
> 自检新增黄铜/坚固板卸货场景，PASS。
> **v1.20**：**P3 落地**——铜 = **每方块 1 个流体槽**（20k/40k/60k/100k mB），多方块"同种续槽、异种分槽"，
> 铜不再有物品能力；顺带修掉 P1 潜伏的**多方块能力位置映射** bug（长轴被映射到 Y，3 长以上只认第一块，§10.10）。
> 单测 43 条、自检 PASS。
> **v1.21**：铜的两处体验优化（§10.11）——**抽取时同种流体先抽存量最少的槽**（20+6 取 16 剩 10 一格，
> 而不是 4+6），**对外显示同种合并成一条**（Jade 看到的是总量/可占用容量）。单测 46 条、自检 PASS。
> **v1.22**：**配方落地**——功能转换（2 板夹 1 库）、金/钻石围 8 个、下界合金 1 锭 + 钻石库；纯 JSON 枚举、
> 零自定义配方类；功能转换不提供升级工具（用户定）。
> **v1.23**：按用户澄清改为**五种功能相互独立的分支**（§10.12）——功能配方中间永远是普通保险库
> `create:item_vault`，功能之间不能互相转换；配方数收敛为 **19 条**（4 + 5 + 5 + 5）+ 19 个解锁进度；
> 自检新增负向断言"铁安山 + 铜板没有配方"。
> **v1.24**：**P4 收尾：装置/火车搬运**（§10.13）——19 个变体全部接入 Create 的 mounted storage，
> **引用式**：装置 NBT 里只存 `dimension + uuid + variant`（自检验证编码后只有这 4 个键、内容一个字不进 NBT），
> 装配直接接管方块实体的存储，拆卸写回；物品 + 流体都支持；方块从 `UNMOVABLE` 改为 `MOVABLE`，
> 并把我们的类型加进 Create 的 `fuel_blacklist`（防止火车把库存当燃料烧）。
> Registrate 从 Create 的 jar-in-jar 取出放进 `libs/` 当 **compileOnly**（运行时由 Create 提供）。
> **v1.25**：**活塞/装置放置覆盖导致流体丢失的修复**（§10.14）——用户日志证明装置 `addBlocksToWorld`
> 会先 `destroyBlock` 再放方块，旧方块走的 `dropOnBreak` 把内容清空并删了记录；现在**只有玩家真正破坏**
> 才立即掉内容/删记录，装置/活塞/命令替换一律保留记录，同 uuid 方块回位后原样认领；`dropBlockItem` 默认改为 false，
> 不再"凭空掉一个保险库"。自检新增非玩家破坏 → 同 uuid 回位的回归。
> **v1.26**：**任何破坏都掉内容**（§10.15）——用 `VaultDrops` 把非玩家破坏延迟到 tick 末结算：
> 坐标上重新出现保险库（装置搬回来）就跳过，否则像普通容器一样掉内容并删记录；爆炸/命令/动态结构被毁
> 不再把内容留在孤儿记录里。自检新增"非玩家真破坏掉 7 颗钻石"。
> **v1.27**：**孤儿记录清理命令**（§10.16）——`/vaultlogistics records list|orphans|delete|restore|gc`；
> 状态按"坐标是否加载 / 方块是否还在 / 是否被已加载装置引用"判定；`gc` 默认只删空记录，
> 有内容的必须 `force`，`unknown/mounted/其它维度` 永不自动删。自检新增 list + gc 的端到端调用。
> **v1.28**：**Sable 物理结构软兼容**（§10.17）——日志定位到真正原因是 Sable 搬运前调用
> `Clearable.tryClear(be)` 把侧车内容清空、再以 `isMoving=true` 触发 `onRemove`；现在 `clearContent()` 空实现、
> `isMoving` 移除不触发掉落/结算，并在子层级里只读引用记录、从 plot 回主世界时按 owner 接管。
> Sable 是 compileOnly（Modrinth maven + 内嵌 companion），运行时不在则不加载相关类。
> **v1.29**：**容量升级工具**（§7.6 / §10.18）——金/钻石/下界合金三件，右键整个多方块一次升级，
> 数量数整个背包、内容逐块迁移、旧记录最后删；配方由脚本生成（总配方 22）；创造页 23 格。
> 贴图暂时借用原版金锭/钻石/下界合金锭；自检验证 1×1、2 格长条、原版保险库三条路径。
> **v1.30**：**按用户色板重新上色保险库贴图**（§6.2 / §10.19）——以 12 张原版保险库图为底，
> 用 `color2.png`（4 列边框）与 `color1.png`（5 列主体）逐色、逐行替换，产出 19×12=228 张新贴图；
> 旧的 HSV 蒙版 + 白平衡占位算法退役，`gen_vault_assets.py` 改为调色板换色并合并 lang。
> **v1.31**：**套件贴图 + 模板配方定稿**——三张手绘贴图放到 `textures/item` 并命名为
> `*_vault_upgrade_kit.png`，物品模型改指向它们；套件配方改为"8 金 + 铁 / 8 钻石 + 金 / 下界合金 + 钻石"。
> **v1.32**：**复制语义收口**（§10.20）——任何复制（蓝图/结构方块/Schematicannon/Sable 子层级复制）
> 都只能得到**空的新保险库**，绝不共享内部记录；只有"移动"（装置卸载、物理结构方块化）才搬内容。
> **v1.33**：**容量配置语义对齐 Create**（§7.5）——已有方块以 payload 的 `Size` 为准，
> 调小 `vaultCapacity` 不再截断旧内容（调大也不自动扩容老方块，与 Create 一致）。

---

## 0. 导读

### 0.1 一句话

一个机械动力（Create）附属：把 **4 个容量等级（边框材质）× 5 种功能类型（主体材质）** 交叉成 **20 种保险库**，
其中「铁 + 原版」那一格就是 Create 自己的 `create:item_vault`，因此本模组实际新增 **19 个方块**。
内容物不放在区块 NBT 里，而是走世界目录下的侧车记录（§4.8）——方块只当"访问端口"。

### 0.2 环境（已实测）

| 项 | 值 | 怎么确认的 |
| --- | --- | --- |
| Minecraft | 1.21.1 | `gradle.properties` |
| NeoForge | 21.1.265 | `gradle.properties`；`gradlew build` 通过 |
| Create | **6.0.10**（maven 构建号 `6.0.10-280`） | `gradlew dependencies --configuration compileClasspath` 实测解析出 `com.simibubi.create:create-1.21.1:6.0.10-280` |
| Create 的 jar-in-jar | Registrate `MC1.21-1.3.0+67` / Flywheel `1.0.6` / Ponder `1.0.82+mc1.21.1` | 读 `create-1.21.1-6.0.10-280.jar` 的 `META-INF/jarjar/metadata.json` |
| Java | 21 | `build.gradle` toolchain |
| Parchment | 1.21.1 / `2024.11.17`（正式版） | 模板原值 `1.21.11 / 2025.12.21-nightly` 是错的，已改 |

构建与验证（唯一正确姿势）：

```powershell
cd 'D:\IDEAprojects\minecraft\Create Vault Logistics'
.\gradlew.bat build --console=plain          # 编译 + 打 jar（内含 test）
.\gradlew.bat test  --console=plain          # 只跑单元测试（JUnit 5）
.\gradlew.bat runClient                      # 起开发客户端（Create 在 run/mods 里自动带上）
```

P0 的实跑记录：

- `gradlew build` → `BUILD SUCCESSFUL`，产物 `build/libs/create_vault_logistics-0.1.0.jar`（4.5 KB，只有空壳类 + 空 lang + mixins.json + 生成的 mods.toml）。
- `gradlew runServer` → 日志里 `Found valid mod file create-1.21.1-6.0.10-280.jar with {create} mods - versions {6.0.10}`，
  随后 `Done (10.674s)!`，`Enabled Gametest Namespaces: [create_vault_logistics]`，无依赖报错。
  **这证明"Create 是必须前置"是真的在运行期生效的**，不只是写在 toml 里。

**当前进度（2026-12-04）**：P0 完成；P1 开工，**侧车存储核心已落地并通过 13 个单元测试**（§10.2）。
下一步是把它接到方块实体/能力上，做"放置→写记录→退档→重启读回→破坏带内容"的最小闭环。

### 0.3 Create 源码参考位置

Create 的 `-sources.jar` 已在 Gradle 缓存里，已解包到：

```
D:\IDEAprojects\minecraft\_research\create-6.0.10-src\com\simibubi\create\...
```

本文档里的 `ItemVaultBlockEntity.java:382` 之类行号，都是指这份解包源码。换机器/换 Create 版本时重新解包即可，
**不要**把这些源码拷进仓库（许可证与体积都不合适）。

### 0.4 本文档怎么读

- 只想知道"做什么"：§1、§3。
- 要动手写代码：先看 §2（Create 的事实，很多设计是被它逼出来的），再看 §5（类与覆写点）。
- 想验收：§10。

---

## 1. 目标与范围

### 1.1 产品目标

1. 20 个保险库变体，全部继承 Create 保险库的既有行为（多方块、扳手拆解、比较器、装置搬运、
   打包机识别、无 GUI），只在"容量 / 尺寸 / 存储内容物类型"三个维度上分化。
2. 每一格的差异必须是**玩家一眼能看出来**的：边框 = 容量等级，主体 = 功能类型。
3. 不破坏原版保险库：`create:item_vault` 的配方、数值、行为一律不动。

### 1.2 已确认的口径（2026-12-04 与用户逐条确认，以此为准）

| # | 问题 | 结论 |
| --- | --- | --- |
| 1 | 坚固板（Sturdy Sheet）的"400/800/1200/2000"是什么 | **计件制**：只数个数。10 个圆石算 10，10 本不同的附魔书也算 10，10 把铁镐也算 10。即每方块 **400/800/1200/2000 件物品的总额度** |
| 2 | 黄铜每种物品的上限 | `Integer.MAX_VALUE`（2,147,483,647） |
| 3 | 铜的"每方块 20/40/60/100B" | 每方块 **1 个流体槽**，单槽 20,000 / 40,000 / 60,000 / 100,000 mB；9×3×3 的保险库 = 81 槽 = 最多 81 种流体 |
| 4 | 多方块尺寸 | 只有**安山合金**放宽到 8:1（最大 3×3×24）；其余全部沿用 Create 的 3:1（最大 3×3×9） |
| 5 | "铁 + 原版"那一格 | 复用 `create:item_vault`，**不重复注册**；本模组只新增 19 个方块 |
| 6 | 内容物怎么持久化（2026-12-04 追加） | **侧车存储**：区块里只留 `VaultId + 摘要`，内容写在 `world/data/create_vault_logistics/`，每方块一条记录；19 个变体统一（§4.8） |
| 7 | 拆掉保险库时掉落物带不带内容 | **带**，与原版一致；铜的流体直接消失（§4.8.3） |

### 1.3 非目标（v1 明确不做）

- 不给保险库加 GUI。Create 的保险库本来就没有界面，我们保持"内容物靠物流部件进出"的设计。
- 不做 AE2 / Refined Storage 集成，不做物品形式的"便携保险库"。
- 不改 Create 的 `item_vault`（不 mixin 它、不覆盖它的数值、不抢它的配方）。
- 不做漏斗矿车的特殊兼容、不做跨维度库存索引。
- 不写 mixin：整个功能没有任何一条需求非 mixin 不可（§5.6）。

---

## 2. Create 6.0.10 事实核查（架构的地基）

以下每条都已对照源码；括号里是文件与行号。

### 2.1 原版物品保险库的三件套

| 件 | 类 | 职责 |
| --- | --- | --- |
| 方块 | `ItemVaultBlock extends Block implements IWrenchable, IBE<ItemVaultBlockEntity>`（`ItemVaultBlock.java:37`） | 状态 `axis` + `large`；放置时优先对齐已有点击面轴向；扳手竖直面拆多方块；比较器；掉落内容物 |
| 方块实体 | `ItemVaultBlockEntity extends SmartBlockEntity implements IMultiBlockEntityContainer.Inventory, Clearable`（`ItemVaultBlockEntity.java:42`） | 多方块控制器/半径/长度、每方块一份 `ItemStackHandler`、合成一个整体 `IItemHandler` 能力 |
| 物品 | `ItemVaultItem extends BlockItem`（`ItemVaultItem.java:28`） | 一次放下 3×3 截面；放置时剔除 `Size/Length/Controller/LastKnownPos`，使"带内容的保险库掉落物"能重新放下 |

### 2.2 容量：每方块一份 handler，**不是**一个整体 handler

```java
inventory = new ItemStackHandler(AllConfigs.server().logistics.vaultCapacity.get()) { ... }   // :56
```

- `vaultCapacity` 默认 **20**，范围 1..2048（`infrastructure/config/Server.java` 里 `i(20, 1, 2048, "vaultCapacity", ...)`）。
- 每个方块自己持有一份 20 格的 handler；整体能力是 `SameSizeCombinedInvWrapper.create(invs)`（`:358-372`），
  按 `长度 × 半径 × 半径` 把所有方块的 handler 拼成一个"槽位连续"的视图。
- 因此总槽位 = `vaultCapacity × 方块数`，**序列化也是每方块各存一份**（`:312-315`，写在 `Inventory` 键下）。
- 推论：我们要"每方块 40/60/100 组"，只需要换每方块 handler 的槽位数，拼接方式可以照抄。
- **我们只照抄"内存模型"**：这份 `Inventory` 不再写进区块 NBT，而是写进侧车记录（§4.8）。
  Create 的这段序列化代码我们的 BE 必须主动绕开，不能顺手 `super.write()`。

### 2.3 尺寸与联通：**联通只按方块实体类型判定**

```java
public static int getMaxLength(int radius) { return radius * 3; }   // :382-384
public int getMaxWidth() { return 3; }                             // :410-412
public int getMaxLength(Direction.Axis longAxis, int width) {      // :404-407
    if (longAxis == Direction.Axis.Y) return getMaxWidth();
    return getMaxLength(width);
}
```

- 截面最大 3×3，长度最大 `3 × 截面宽`：**3×3×9 = 81 方块**是原版上限。
- `ConnectivityHandler.formMulti` 只通过 `ConnectivityHandler.partAt(type, level, pos)` 找同伴（`ConnectivityHandler.java:91`、`:175`），
  **只比较 `BlockEntityType`，不比较方块**。

> ⚠️ **这是本模组最重要的一条约束**：如果 19 个变体共用一个方块实体类型，
> 金框和钻石框拼在一起会被合并成一个多方块，容量按谁算都错。
> **19 个变体必须 19 个 `BlockEntityType`**（每个只 `validBlocks` 自己那一个方块）。

### 2.4 其余的既有行为（我们能白拿的）

| 行为 | 位置 | 对变体的影响 |
| --- | --- | --- |
| 能力注册 | `ItemVaultBlockEntity.registerCapabilities`（`:69-80`），由 `CommonEvents` 调用 | 每个新类型都要注册 `Capabilities.ItemHandler.BLOCK` / `FluidHandler.BLOCK` |
| 比较器 | `ItemHelper.calcRedstoneFromBlockEntity`（`ItemVaultBlock.java:159-161`） | 靠能力取内容物比例；黄铜/坚固板要按"额度/种类"另算，需覆写 |
| 装置/火车搬运 | `AllMountedStorageTypes.VAULT` + `ItemVaultMountedStorage`（`:37-52`） | 见 §8.2 |
| 打包机识别 | `AllInventoryIdentifiers` 里给 `ITEM_VAULT` 注册了基于包围盒的 `InventoryIdentifier`（`:52-55`） | 我们必须给每个新方块注册同类标识，否则打包机看不到 |
| 活塞/装置判定 | `BlockMovementChecksImpl.java:326`：`state.getBlock() instanceof ItemVaultBlock` | 继承 `ItemVaultBlock` 就自动正确 |
| 放置对齐 | `ItemVaultBlock.getStateForPlacement` | 需要覆写：原版用静态 `getVaultBlockAxis`，只认 `AllBlocks.ITEM_VAULT` |
| 扳手拆解 | `ItemVaultBlock.onWrenched`（`:80-95`） | 竖直面拆多方块；继承即可（判断的是 `instanceof ItemVaultBlockEntity`） |
| 破坏掉落 | `ItemVaultBlock.onRemove`（`:97-107`） | 同上；但黄铜/铜的内容物也要掉，需覆写（§5.5） |
| 静音放置音效 | `ItemVaultBlock.SILENCED_METAL` | 继承即可 |

### 2.5 渲染：单立方体 + 连接纹理（CT）

- 方块模型就一个 0..16 的立方体，6 个面各挂一张 `_small` 贴图（`assets/create/models/block/item_vault.json`）。
- `large` 状态**不换模型**，只换 CT 的贴图偏移（`blockstates/item_vault.json` 里 `large=true/false` 同一个模型）。
- CT 贴图规格（实测自 jar）：

| 文件 | 尺寸 | 说明 |
| --- | --- | --- |
| `vault_{front,side,top,bottom}_small.png` | 16×16 | 单格 |
| `..._medium.png` / `..._large.png` | 64×64 | 4×4 的 16 格图集（每格 16×16），`AllCTTypes.RECTANGLE` |

- 偏移表在 `AllSpriteShifts.java`：`vault(String name)` 生成 `Couple<CTSpriteShiftEntry>`，`medium ? _medium : _large`。
- `ItemVaultCTBehaviour`（`:18-71`）：按轴向选 front/side/top/bottom，`connectsTo` 要求 `state == other`（即**不同变体之间不连**，正合我们的需要）。
- CT 的注册方式：`CreateRegistrate.connectedTextures(...)` 最终只是
  `CreateClient.MODEL_SWAPPER.getCustomBlockModels().register(blockKey, model -> new CTModel(model, behaviour))`
  （`CreateRegistrate.java:287-317`）。**这是公开 API**，我们不需要引入 Registrate。

### 2.6 私有/不可直接复用的点（必须自己写）

| 成员 | 位置 | 为什么不能直接用 | 对策 |
| --- | --- | --- | --- |
| `ItemVaultBlockEntity.initCapability()` | `:338-380` | `private`，且写死 `AllBlockEntityTypes.ITEM_VAULT` | 在自己的 BE 里重写一份（约 40 行），用本变体的类型 |
| `ItemVaultBlock.isVault(BlockState)` | `ItemVaultBlock.java:109-111` | 只认 `AllBlocks.ITEM_VAULT` | 自建 `VaultBlock.isVault`，并在 §5.5 列出的覆写点里替换 |
| `ItemVaultBlockEntity.removeController` | `:224-242` | 内部用上面那个 `isVault` 来复位 `large` | 覆写（照抄 + 换判定），约 18 行 |
| `ItemVaultBlockEntity.notifyMultiUpdated` | `:390-398` | 同上（设置 `large = radius > 2`） | 覆写，约 10 行 |
| `getInvId()` | `:327-331` | 走 `private initCapability` | 覆写，直接算包围盒 |
| `ItemVaultBlockEntity.getMaxLength(int)` | `:382` | `static`，不能覆写 | 改覆写实例方法 `getMaxLength(Axis, int)` |

> 这些"照抄"是本项目对 Create 版本最敏感的部分：**升级 Create 时必须逐条对照**（§9 R7）。

---

## 3. 20 格矩阵

### 3.1 命名规则

- 方块 id：`create_vault_logistics:{tier}_{function}_vault`，`tier ∈ {iron, gold, diamond, netherite}`，
  `function ∈ {item, andesite, copper, brass, sturdy}`。
- 例外：`iron_item_vault` 不存在 —— 它就是 `create:item_vault`（用户口径 5）。
- 显示名：`Gold-Framed Copper Vault` / 中文「金框铜保险库」。边框在前，一眼看出等级。

19 个 id：

```
gold_item_vault        diamond_item_vault      netherite_item_vault
iron_andesite_vault    gold_andesite_vault     diamond_andesite_vault    netherite_andesite_vault
iron_copper_vault      gold_copper_vault       diamond_copper_vault      netherite_copper_vault
iron_brass_vault       gold_brass_vault        diamond_brass_vault       netherite_brass_vault
iron_sturdy_vault      gold_sturdy_vault       diamond_sturdy_vault      netherite_sturdy_vault
```

### 3.2 四种"容量"含义不同（别混）

| 功能 | 容量的单位 | 一个"格子"是什么 |
| --- | --- | --- |
| item / andesite | **组**（stack，默认 64 件） | 一格 = 一组 |
| sturdy | **件**（count，一件 = 1，不看能否堆叠） | 一格仍是一组，但总额度按件数扣 |
| brass | **种类**（item + 组件/NBT 全等才算同一种） | 一格 = 一种，该种数量另算 |
| copper | **mB**（20B = 20,000 mB） | 一格 = 一种流体 |

### 3.3 每方块容量表

| 功能 \ 等级 | 铁（1×） | 金（2×） | 钻石（3×） | 下界合金（5×） |
| --- | --- | --- | --- | --- |
| item | 20 组（= 原版） | 40 组 | 60 组 | 100 组 |
| andesite | 20 组 | 40 组 | 60 组 | 100 组 |
| copper | 1 槽 × 20,000 mB | 1 槽 × 40,000 mB | 1 槽 × 60,000 mB | 1 槽 × 100,000 mB |
| brass | 1 种 | 2 种 | 3 种 | 5 种（每种 ≤ 2,147,483,647 件） |
| sturdy | 400 件 | 800 件 | 1,200 件 | 2,000 件 |

### 3.4 极值表（多方块拉满时）

3:1 的满配是 3×3×9 = **81 方块**；安山合金满配是 3×3×24 = **216 方块**。

| 变体 | 最大方块数 | 最大槽位/种类数 | 最大总量 |
| --- | --- | --- | --- |
| 铁·item（`create:item_vault`） | 81 | 1,620 槽 | 103,680 件 |
| 金·item | 81 | 3,240 槽 | 207,360 件 |
| 钻石·item | 81 | 4,860 槽 | 311,040 件 |
| 下界合金·item | 81 | 8,100 槽 | 518,400 件 |
| 铁·andesite | 216 | 4,320 槽 | 276,480 件 |
| 金·andesite | 216 | 8,640 槽 | 552,960 件 |
| 钻石·andesite | 216 | 12,960 槽 | 829,440 件 |
| 下界合金·andesite | 216 | 21,600 槽 | 1,382,400 件 |
| 铁·copper | 81 | 81 槽 | 1,620,000 mB（= 1,620 B） |
| 下界合金·copper | 81 | 81 槽 | 8,100,000 mB（= 8,100 B） |
| 铁·brass | 81 | 81 种 | 每种 ≤ 2^31-1 |
| 下界合金·brass | 81 | 405 种 | 405 × 2^31-1 ≈ 8.7×10¹¹ 件 |
| 铁·sturdy | 81 | 32,400 格 | 32,400 件 |
| 下界合金·sturdy | 81 | 162,000 格 | 162,000 件 |

> 坚固板的数字看着小是正常的：它卖的是"种类"不是"量"。
> 一个下界合金坚固板保险库能装 16 万件**互不相同**的东西，而同样体积的物品保险库只有 8,100 组。

---

## 4. 存储模型

四类存储都遵守同一套外围约定（§4.5），只在"内容物怎么记"上不同。

### 4.1 物品槽（item / andesite）

- 每方块一个 `ItemStackHandler`，槽位数 = `vaultCapacity × 等级倍率`。
- 整体视图 = 所有方块 handler 的拼接（照抄 `SameSizeCombinedInvWrapper` 的做法）。
- 与 Create 原版保险库**完全一致**，只是槽位多。
- 安山合金唯一的差别：`getMaxLength(axis, width) = width × 8`。

### 4.2 坚固板：计数预算模型（这是本项目最特殊的一块）

规则（用户口径 1）：

- 每方块有 **N 件** 的总额度（400/800/1200/2000）；
- 任何物品，无论能否堆叠，**一件算 1**；
- 一格仍然放一组（可堆叠 64，不可堆叠 1），但"所有格子的件数之和 ≤ 总额度"。

于是：一格 64 个圆石吃掉 64 点额度；64 把铁镐也只能吃掉 64 点（占 64 格）；10 本不同的附魔书吃 10 点（占 10 格）。

数据结构与算法：

```java
// 每方块一个 BudgetHandler extends ItemStackHandler
// capacity = 等级额度（400/800/1200/2000），每格上限 = 物品自身最大堆叠
int used();                       // Σ getStackInSlot(i).getCount()，维护增量缓存
int remaining() { return capacity - used(); }
insertItem(slot, stack, simulate):
    1) 先找 isSameItemSameComponents 的格子，可放 min(剩余空间, remaining())
    2) 否则找空格，limit = min(stack.getMaxStackSize(), remaining())
    3) remaining() == 0 → 返回原 stack（插不进去）
```

- 槽位数 = 额度（一件一格的最坏情况刚好占满）。
- 序列化：只存非空格（`ItemStackHandler` 默认存全部，这里覆写为稀疏列表 + 索引）。
- 比较器：按 `used / capacity` 出 0..15 的信号强度。
- 覆写 `applyInventoryToBlock`（装置卸载会直接写格子）：写完后重新按额度裁剪，防止"装置里多出来的东西"把额度撑爆。

**落地细节（v1.17，`SturdyStorage`）**：额度 = 槽位数，`insertItem(slot, stack, simulate)` 是**按格**的
（保持 `IItemHandler` 语义）：先看该格是不是同种/空，再用 `min(该格还能放多少, 额度剩余)` 截断——机器逐个格子塞，
自然也超不了额度。`usedUnits()` 带缓存，内容一变（`onContentsChanged` / `onLoad`）就失效。
序列化沿用 `ItemStackHandler` 的稀疏 `Items` 列表，不需要自定义格式。

> ⚠️ 性能：满配 81 方块 = 162,000 格。见 §4.7 与 §9 R3。
> 如果实测不可接受，备选方案是"已用种类紧凑排列 + 末尾一个合成槽"的视图（索引会随删格移动），
> 这条会作为 §11 的待定项由你拍板。

### 4.3 黄铜：类型表 + 大整数计数

- 每方块 N 种（1/2/3/5），整体 `N × 方块数`（下界合金满配 405）。
- 每一条记录：`{ ItemStack prototype（数量固定为 1，含全部组件）, int amount }`，`amount ∈ [0, 2^31-1]`。
- 同种判定：`ItemStack.isSameItemSameComponents`（1.21 的组件即"区分 NBT"）。
- 插入：命中同种 → `amount += count`（饱和到 int 上限）；未命中 → 占一个空类型位；类型位满 → 拒收。
- 抽取：`min(amount, requested, 该物品最大堆叠)` —— 一次调用最多给一组，避免把 >64 的堆叠泄漏给其它模组。
- 对外 `IItemHandler`（**读取与抽取刻意不对称**，v1.18 定，参考 Create Specialized Infinite Vaults）：
  `getSlots() = 类型上限`，`getStackInSlot(i)` 返回 **真实数量** `prototype.copyWithCount(amount)`
  （库存摘要 / 股票机 / 工厂面板读的就是 `getCount()`，封顶成一组会让它们以为这里只有 64 个）；
  `extractItem` 仍然一次最多给一组（`min(amount, requested, 该物品最大堆叠)`），
  `getSlotLimit = 上限`。Create 的 `ItemHelper.extract` 本来就按 `slotStack.getMaxStackSize()` 一组一组地要，
  所以"读得多、取得少"不会让它的抽取路径出问题。自己人（tooltip / 护目镜 / 我们的配方）用
  `amountInSlot(i)` 拿精确数字。
- 内部计数用 `int`，写盘用 `IntTag`；读盘时钳到 `[0, MAX]`。

**落地细节（v1.17，`BrassStorage`；v1.18 改为真实数量视图）**：类继承 `ItemStackHandler` 只是为了满足
父类 `getInventoryOfBlock()` 的签名，真正的数据在 `Entry[]`（prototype + amount）。
对外 `getSlots() = 种类上限`、`getSlotLimit = Integer.MAX_VALUE`、`getStackInSlot` 返回**真实数量**；
`insertItem` 按格：空格建类型、同种加数量（饱和到 `Integer.MAX_VALUE`）、异种拒收；
`extractItem` 一次最多一组。存盘 `Types: [{Slot, Item, Amount}]`；读到 P1 的旧 `Items` payload 会
**自动并进类型表**（升级不丢内容）。拆方块：≤64 组按组掉，超过就掉一个"超额堆叠"（拾取时原版自己拆组），
数量不丢、也不会一次刷出几十万个掉落物。

### 4.4 铜：每方块一个流体槽

- 每方块 1 个 `FluidTank`-like 记录：`{ FluidStack（含组件）, capacity = 等级 mB }`。
- 整体 `IFluidHandler`：`getTanks() = 方块数`，`getTankCapacity(i) = 等级容量`，按方块顺序线性映射。
- `fill(resource, action)`：
  1. 先找"同种且有剩余容量"的槽（同种 = `FluidStack.isSameFluidSameComponents`）；
  2. 否则找第一个空槽；
  3. 都没有 → 返回 0。
  这就是"多种流体自动分槽"的来源，也是与流体储罐（整体一罐、强制同种）的本质区别。
- `drain(resource, amount, action)`：只从同种槽抽，按槽顺序。
- 破坏方块：内容物按槽掉落成"装有该流体的桶/容器"是不现实的（Create 没有流体包裹），
  所以**方块被破坏时流体直接消失**（与原版 Create 流体储罐一致：储罐会掉出内部流体？——储罐会保留在物品里）。
  我们的选择：**不保留**，并在 tooltip/文档里写明。见 §11。
- 比较器：按所有槽的总填充比例。

**落地细节（v1.20 / v1.21，`CopperStorage` + `CombinedFluidVaultHandler`）**：每方块一个 `CopperStorage`
（`IFluidHandler`），`{Fluid}` 存进侧车记录；多方块视图按 "同种续槽 → 第一个空槽" 灌入，
`drain(resource)` 只抽同种、且**先抽存量最少的槽**，`drain(int)` 先按槽序选流体再按同样规则；
**读出时同种合并成一条**（数量 = 总量，容量 = 该种槽 + 空槽的容量和），方便 Jade 看总量；
铜**不注册物品能力**，也不进打包机库存标识；拆方块时 `dropContents` 只清空（流体消失、不掉容器）。
比较器沿用 `usedUnits/capacityUnits`（mB / 总容量）。

### 4.5 多方块装配（四类共用）

照抄 Create 的模型（这是它能和扳手、装置、打包机无缝协作的原因）：

- 每方块自己存自己的那份；只有 controller 负责拼整体能力视图。
- NBT：每方块存 `Size`（半径）、`Length`、`Controller`、`LastKnownPos`（与原版同名），外加各自的内容物键
  （`Inventory` / `Tanks` / `Types` / `Budget`）。
- 控制器变更时 `notifyMultiUpdated()` → 失效能力、`large` 状态更新。
- 拆掉一块 → `ConnectivityHandler.splitMulti` 把整体拆开，各自保留自己的内容物。

### 4.6 容量公式汇总

```
item/andesite  每方块槽位 = vaultCapacity × {1,2,3,5}        （vaultCapacity 默认 20，1..2048）
sturdy         每方块额度 = {400,800,1200,2000} 件
brass          每方块种类 = {1,2,3,5}；每种 ≤ Integer.MAX_VALUE
copper         每方块槽位 = 1；每槽 = {20,40,60,100} × 1000 mB
多方块上限     长 = 宽 × {3 | 8}，宽 ≤ 3
```

> 关于 `vaultCapacity`：物品族沿用 Create 的服务端配置作为"铁档基准"，
> 这样管理员把 `vaultCapacity` 改成 100 时，金/钻石/下界合金档会跟着变成 200/300/500，
> 而不是在 100 的服务器上出现"原版保险库比金框还大"的怪事。默认值下正好是 20/40/60/100。

### 4.7 性能预算（写代码前先定验收线）

| 场景 | 规模 | 目标 |
| --- | --- | --- |
| 满配下界合金·sturdy 的一次漏斗传输 | 162,000 格 | ≤ 0.2 ms（含 `getSlots` 扫描） |
| 满配下界合金·andesite 的一次打包机全量扫描 | 21,600 格 | ≤ 3 ms |
| 81 方块铜保险库的一次 `fill` | 81 槽 | ≤ 0.05 ms |
| 方块实体 tick | 所有变体 | 每 tick 不做 O(格数) 的事（只处理 connectivity 标志） |

测法：P5 阶段写 `VaultBenchmark`（`runServer` + 命令触发，或 gametest 里跑 10,000 次计平均值），
数字记进本文件的"实测"栏。**没有数字就不算完成。**

### 4.8 内容物的持久化：侧车存储（2026-12-04 定，本方案的核心决策）

#### 4.8.1 为什么必须改

内容物如果跟着区块的方块实体 NBT 走，区块序列化时就是**一整块 blob**。算一笔账：

| 场景 | 件数 | 平均 NBT/件 | 单个区块里的 NBT |
| --- | --- | --- | --- |
| 原版 `create:item_vault` 满配 | 1,620 格 | ~300 B | ≈ 0.5 MB（已经在"能感觉到"的量级） |
| 下界合金·item 满配 | 8,100 格 | ~300 B | ≈ 2.4 MB |
| **下界合金·sturdy 满配** | **162,000 件** | ~300 B | **≈ 48 MB** |
| 同上，但塞的是成书 | 162,000 件 | 1–50 KB | **≈ 1.6–8 GB，直接不可用** |

后果不是"客户端被踢"——Create 的保险库没有 GUI，`write()` 只在 `!clientPacket` 时写 `Inventory`
（`ItemVaultBlockEntity.java:312-315`），内容物**从不同步给客户端**。真正的代价是：

1. 每次自动保存都要单线程 zlib 一个几十 MB 的 blob → 秒级卡顿，而且**每 5 分钟一次**；
2. 读档同理，还叠加反序列化后的 `ItemStack` 对象（162,000 件 ≈ 十几 MB 常驻堆）；
3. 世界体积、区域文件条目膨胀，出错时排查困难。

单件物品的 NBT 大小**没有上限**，所以"少存点"治不了；只能让内容物离开区块。

#### 4.8.2 结构

区块里的方块实体只保留**身份 + 摘要**（约 40 字节，恒定）：

```text
VaultId:     UUID          // 数据记录的键
Size / Length / Controller / LastKnownPos   // 照旧，多方块用
Summary:     { used, capacity, kinds }      // 只给护目镜/客户端看，几十字节
```

记录本体：**每方块一条，一条一个文件**（路径、格式、读写策略见 §4.9）。
为什么不是每多方块一条、也不是全世界一条，§4.9 有写放大与文件数的对比。

记录 schema v1（我们自己的格式，带版本号，以后可迁移）：

```jsonc
{
  "v": 1,
  "kind": "item|sturdy|brass|copper",
  "tier": "gold",
  "slots": 40,                    // 该方块应有的槽位/额度，读盘时用来校验与补齐
  "owner": { "dim": "minecraft:overworld", "x": 0, "y": 64, "z": 0 },
  "savedAt": 1733380000,
  "payload": {
    // item   : [ {Slot, ItemStack}, ... ]
    // sturdy : [ {Slot, ItemStack}, ... ] + Count（件数缓存，用于校验）
    // brass  : [ {Slot, ItemStack(数量1), Amount}, ... ]
    // copper : [ {Slot, FluidStack}, ... ]
  }
}
```

#### 4.8.3 生命周期（这是最容易出数据事故的地方，逐条钉死）

| 事件 | 行为 |
| --- | --- |
| 放置一个空保险库 | 方块实体没有 `VaultId` → 新建空记录，`owner = pos` |
| 放置"带内容的物品"（拆下来的保险库） | **不再存在这种物品**：拆方块时内容物已经掉在地上、物品是空的（见下一行） |
| 放置"创造中键物品"（只带快照 uuid） | 从 `creative_snapshots/` 读快照 → **复制**成当前方块的新记录（新 uuid），快照保留不删（§4.11.2） |
| 破坏方块 | **内容物原地逐格掉出来**（像箱子），然后**删除记录**；掉落的只是一个**空的**保险库方块物品。**创造模式破坏不掉方块本身**（`playerWillDestroy` 里按 `!player.isCreative()` 记意图），只掉内容。铜的流体直接消失（§4.4） |
| 区块加载 | 只读 `VaultId` + `Summary`；**首次真正访问内容时**才惰性读盘（一次小文件读，走 OS 缓存） |
| 内容变化 | 记录标脏；每 100 tick（5 s，可配）或世界保存时入队落盘 |
| 区块卸载 | 记录不脏 → 从内存缓存驱逐；脏 → 先入队写盘再驱逐 |
| 世界保存 / 关服 | 阻塞 flush（超时 30 s 记日志并继续，绝不 hang 死服务器） |
| 蓝图 / 结构方块粘贴 | 走"裸 BE NBT"路径：只有 `owner` 处的方块**已确认消失**才接管（恢复语义）；否则**新建空记录**。不产生复制（§8.2.3） |
| 装置 / 火车搬运 | 引用式搬运（§8.2）：装配时适配器挂上记录、装置里只存 `VaultId`；拆卸时 `unmount` 改写 `owner`。内容自始至终不动 |
| `owner` 认领（移动 vs 副本） | 惰性执行：首次访问内容或 `unmount` 时。规则按**来源**分三路，见 §8.2.3 |

#### 4.8.4 线程、内存与失败模式

- **记录对象只在主线程读写**。后台线程只做"已经序列化好的 byte[] 的压缩 + 落盘 + 原子替换"
  （NBT 组装必须在主线程：`ItemStack` 不是线程安全的）。这是硬约束，不为了性能去碰它。
- 内存：`VaultDataStore` 持有 `Map<UUID, VaultRecord>`，但只缓存**被访问过的**记录；
  被加载区块中的方块实体 pin 住，卸载后 unpin，干净且无人引用就驱逐。避免"开服越久内存越大"。
- 崩溃窗口：最多丢最后一次 flush 之后（默认 5 s）的改动。这与原版（区块保存间隔）是同一量级，
  但必须写进文档，不能装作没有。
- 孤儿记录：正常流程（破坏即删）不会产生。只有"崩溃在写盘中途"这种极端情况会留下记录，
  用 `/vaultlogistics gc` 手动清理（默认**不自动删**——删错数据的代价远大于占几 KB 磁盘）。
- 记录损坏（截断/校验失败）：记日志、把方块退化为**空保险库**但保留 `.dat.broken-<时间>` 备份文件，
  **绝不**静默覆盖原文件。
- 摘要是**缓存**不是真相：`Summary` 写进区块只是为了客户端能画护目镜，记录真正加载后要按 payload 刷新它；
  两者不一致时以记录为准。
- **`owner` 认领一律惰性**（§8.2.3）：拆卸时 Create 先 `loadWithComponents` 再调 `unmount`，
  如果 BE 一加载就校验 owner，会把自己的内容当成"蓝图副本"清空。这是全项目最容易被写错的一处顺序。

#### 4.8.5 用户能感知到的语义变化（必须写进 README / tooltip / 文档）

1. **蓝图/结构方块粘贴出来的是空保险库**（除非原件已确认被拆掉，那时是"恢复"）。理由：这条路径没有"玩家意图"可判断，
   允许复制就是刷物漏洞（§8.2.3、§4.11）。
2. `/data get block` 只能看到 `VaultId`，看不到内容物。
3. **备份必须包含 `world/data/create_vault_logistics/`**，只拷 `region/` 会丢内容。
4. 拆下来的保险库物品**可能很大**（内容跟着物品走，这是玩家自己选的），放进箱子会让那个区块变大。
5. **创造模式中键选取会复制内容**：拿到的是"只带 uuid 的物品"，放下时复制成一份**独立的新记录**（新 uuid、同内容），
   之后两边各改各的，不串文件（用户在 2026-12-04 明确要求，§4.11）。

#### 4.8.6 不变的部分（所以这套改动不会把 Create 集成搞坏）

能力（`IItemHandler` / `IFluidHandler`）、打包机识别、比较器、扳手、装置搬运、CT 渲染、
多方块 connectivity——**全部只跟内存里的 live handler 打交道**，一个字节的 NBT 都不碰。
侧车只替换了"内容物从哪读、往哪写"这一步。

#### 4.8.7 为什么不直接用 `DimensionDataStorage`（vanilla 的 SavedData）

- 它把**所有** `SavedData` 常驻在内存里，没有驱逐接口；几百个保险库就是几百条记录永驻。
- 它的文件命名就是 `data/<name>.dat`，不建子目录；几万个文件平铺。
- 它的保存是"整个 world 保存时逐个写"，没有"只写脏记录"的选择，也没法异步。

所以自己写一个 `VaultDataStore`（约 250 行）+ 异步写盘（约 80 行），换来的是：只写脏记录、
可驱逐、可分桶、可原子替换。**这是本方案唯一一处"不用现成轮子"的地方，理由充分。**

#### 4.9 文件结构（决定版）

##### 4.9.1 先例：精妙背包（Sophisticated Backpacks）是怎么做的

用户提到它，我先去核对了事实（我原以为它是"存在物品 NBT 里"，**这个印象是错的**）：

- 背包物品里只存 `backpackUuid`，真正内容在 **`saves/<world>/data/sophisticatedbackpacks.dat`**
  —— 一个**全局** `PersistentState`（SavedData）文件（[社区帖](https://www.mcmod.cn/post/4038.html)、[UUID 条目](https://www.mcmod.cn/item/938540.html)）。
- 复制背包时会做 **UUID 去重**：发现重复 uuid 就给副本分配新 uuid（副本变成空背包），避免两个背包共享一份内容（[同上](https://www.mcmod.cn/item/938540.html)）。
- 1.20.1 → 1.21.1 格式变化曾导致**所有背包内容丢失**（[issue #1525](https://github.com/P3pp3rF1y/SophisticatedBackpacks/issues/1525)）——这正是"schema 必须有版本号并写迁移"的反面教材。
- 它在"还没有 storage uuid"时让 `getItemHandler` 返回空 handler，而不是顺手创建记录
  （[3.22.3.1170 changelog](https://code-efh.pages.dev/mod/sophisticated-backpacks/version/1.21.1-3.22.3.1170)）
  —— 说明**能力查询必须无副作用**，否则复制的物品会凭空造出一堆垃圾记录。

##### 4.9.2 我们的选择：每方块一条记录、一条一个文件

精妙背包能用"一个全局文件"，是因为背包最多几十格、单条记录很小。我们的单条记录可以到**几十 MB**
（下界合金坚固板塞满成书），全局单文件的写放大会直接爆炸。三种布局的对比：

| 方案 | "往某个保险库塞 1 个物品"要重写多少 | 100 个满配保险库的文件数 | 拆/并多方块 | 结论 |
| --- | --- | --- | --- | --- |
| 全局单文件（精妙背包式 SavedData） | **所有保险库的全部内容** | 1 | 无需处理 | ✗ 写放大不可接受 |
| 每多方块一个文件 | 该多方块全部（最坏 ≈16 MB） | 100 | 要拆/并文件，最易出错 | ✗ |
| **每方块一条记录（本方案）** | **该方块自己的那一条**（≈几 KB–1 MB） | ~8,100（分桶后每目录 ~30） | **零成本**（每块本来就是独立记录） | ✓ |

拆/并多方块零成本这一点很关键：Create 的语义就是"每方块一份库存"，拆一块 = 那一块带走自己的记录，
不需要在文件层面合并/切分（那是最容易写出数据事故的地方）。

##### 4.9.3 路径

根目录用 `MinecraftServer#getWorldPath(LevelResource.DATA)`（就是 vanilla 的 `data/`）：

```text
saves/<world>/data/create_vault_logistics/
    minecraft_overworld/
        a3/a3f1c0de-1b2c-4d5e-8f90-123456789abc.dat            ← 一个方块的内容
        a3/a3f1c0de-1b2c-4d5e-8f90-123456789abc.dat.tmp        ← 写入中转
        a3/a3f1c0de-1b2c-4d5e-8f90-123456789abc.dat.broken-1733380000
    minecraft_the_nether/
    minecraft_the_end/
```

- 维度名 → 目录（`:` 换 `_`）：记录天然属于某个维度，分开存避免任何跨维度歧义。
- `<uuid 前两位>` 分桶：单目录不超过几千个文件（NTFS 与 ext4 都不喜欢单目录十万文件）。
- **空记录不落盘**：文件不存在 = 空保险库。绝大多数方块是空的，这一步直接砍掉一个量级的文件数与"放置空库"的写盘。
- **没有索引文件**：文件名就是真相。不维护"清单/索引"，就不会出现"索引说有、文件没有"的经典事故；
  `gc` / `verify` 直接遍历目录。

##### 4.9.4 单条记录的大小（用来判断风险，不是估算）

| 内容 | 单条记录大小 |
| --- | --- |
| item 铁档 20 格，塞满普通物品 | ≈ 4–8 KB |
| item 下界合金 100 格，塞满带组件物品 | ≈ 30–60 KB |
| sturdy 2000 件，普通杂物 | ≈ 0.5–1 MB |
| sturdy 2000 件，成书 | 几十 MB（玩家自己塞的，只影响他自己那一条） |
| brass 5 种 | < 2 KB |
| copper 1 槽 | < 1 KB |

##### 4.9.5 读写流程与失败处理

- **读**：区块加载时只读方块 NBT（uuid + 摘要）；**第一次真正访问内容**时才 `dataStore.get(uuid)` → 读文件 →
  反序列化 → 进缓存。文件不存在 → 空 storage（不报错、不写盘）。
- **写**：内容变化 → 记录标脏 → 每 100 tick 或世界保存 → 主线程把记录序列化成 `byte[]` →
  交给写线程：写 `.tmp` → `FileChannel.force(true)` → `Files.move(ATOMIC_MOVE, REPLACE_EXISTING)`。
- **变空**：写盘前发现 payload 为空 → 直接删文件（同样只记日志，不抛异常）。
- **坏档**：解析失败 / `v` 或 `kind` 校验失败 → 把文件改名成 `.broken-<时间戳>`、记日志、方块退化为空保险库，
  **绝不覆盖原文件**（那才是真的丢数据）。
- **世界保存 / 关服**：先 flush 队列（超时 30 s 记日志），再停写线程。
- **备份**：必须包含 `saves/<world>/data/create_vault_logistics/`；只拷 `region/` 会丢内容。
  `/vaultlogistics stats` 打印这个路径与总大小。

##### 4.9.6 为什么不直接用 `DimensionDataStorage`（vanilla 的 SavedData）

- 它把每个 name 的 `SavedData` 常驻内存，没有驱逐接口；几百个保险库就是几百条记录永驻。
- 它的文件命名就是 `data/<name>.dat`，不建子目录，几万个文件平铺。
- 它的保存是"整个 world 保存时逐个写"，没有"只写脏记录"的选择，也没法异步。

精妙背包用全局 SavedData 是合理的（记录小、数量可控）；我们的记录大、写放大敏感，所以自己管。

#### 4.10 对外交互契约（为什么外部模组"看不见"这套文件）

**这一层是全部交互的边界：外界只跟内存里的 `IItemHandler` / `IFluidHandler` 打交道，永远不碰文件。**

| 外界 | 它看到什么 | 我们在这层做什么 |
| --- | --- | --- |
| 漏斗 / 溜槽 / 管道 / 机械手 | `Capabilities.ItemHandler.BLOCK`（多方块 → 拼合视图） | 视图转发到 `VaultStorage`，不碰磁盘 |
| 打包机 / 工厂仪表 / 库存请求 | 同上 + `InventoryIdentifier`（包围盒） | §8.1 |
| 装置上的漏斗 / 机械手 | `Contraption.getStorage()` 的适配器（§8.2） | 同一个 `VaultStorage`，不复制内容 |
| 直接读方块 NBT 的模组 | 只有 `VaultId` | **有意**：这是"内容不在区块"的代价，写进文档 |
| 玩家（无 GUI） | 护目镜摘要 + 比较器信号 | 摘要从 storage 现算，不读文件 |

四条必须守住的不变量（这四条就是"正确与外界交互"的全部）：

1. **单一真相在内存**：`VaultStorage` 是权威，记录只是它的序列化。外部交互只改 `VaultStorage`，由它标脏。
2. **能力查询无副作用**：`itemHandler(side)` 不能顺手创建记录/读写磁盘（精妙背包为此修过 bug[^sb-changelog]）；
   记录只在"第一次真正访问内容"或"第一次修改"时创建。这样 `/give` 复制的物品、并行模拟调用都不会造垃圾记录。
3. **`getSlots()` 稳定**：同一变体永远返回同样的槽位数，不在运行时伸缩（自动化会在两次调用之间缓存下标）。
   升级/降级只在重新加载时改。
4. **多方块变更必须失效能力**：`setController` / `notifyMultiUpdated` 之后 `invalidateCapabilities()`，
   否则打包机/机械手拿到旧视图（Create 自己也是这么做的）。

黄铜的特例：内部用 `int` 计数，`IItemHandler` 视图把每格裁到 `min(amount, 该物品最大堆叠)`；
抽取一次最多给一组，插入按"同种合并 / 空位新建"。外界看到的是普通 64 堆叠，不会因为"20 亿"而崩溃。

#### 4.11 复制件语义（用户 2026-12-04 定）与"每方块一个地址"的理由

##### 4.11.1 复制件从哪来（v1.9 修订：拆方块不再产出可复制的物品）

| 来源 | 玩家意图 | 处理 |
| --- | --- | --- |
| **创造中键选取**（`getCloneItemStack`） | 复制一个带内容的保险库 | 中键时**先把内容快照**到 `creative_snapshots/`，物品只带快照 uuid；放下时从快照**复制**成新记录（新 uuid） |
| 拆方块 | 把东西拿走 | **内容物逐格掉出来** + 删除记录；物品是空的，不带任何引用。**创造模式连空物品也不掉**（和原版一致） |
| 蓝图 / 结构方块 / 第三方世界编辑（裸 BE NBT） | 多数是建造，无法判断意图 | 只在"原件已确认消失"时接管（**恢复**）；否则**空库** |
| 装置 / 火车（引用式搬运） | 搬走 | 接管（`unmount` 改写 `owner`），不复制 |

所以现在只有**一条**能带引用的物品路径（创造中键），判定也因此简化：

```text
放下的方块带 CreativeSnapshot 标记 → 从快照复制成新记录（快照保留，物品可再复制）
其余情况（裸 BE NBT）：
    记录不存在 / owner == pos      → 正常或新建
    owner 所在区块已加载:
        该位置还有同一 uuid 的方块 → 副本 → 新建空记录（原记录不动）
        该位置没有方块             → 移动/恢复 → 接管
    owner 所在区块未加载           → 无法确认 → 新建空记录（绝不动原记录）
```

##### 4.11.2 创造中键：普通 = 空物品，Ctrl+中键 = 存快照（用户 2026-12-04 澄清）

先看 vanilla 到底怎么区分这两种中键（`Minecraft.pickBlock()`，已核对反编译源码）：

```java
itemstack = blockstate.getCloneItemStack(hitResult, level, pos, player);   // 两条路都会调
if (player.getAbilities().instabuild && Screen.hasControlDown() && blockstate.hasBlockEntity())
    blockentity = level.getBlockEntity(pos);
...
if (blockentity != null)
    addCustomNbtData(itemstack, blockentity, registryAccess());            // 只有 Ctrl+中键才加方块实体 NBT
```

所以：

| 操作 | vanilla 行为 | 我们要的行为 |
| --- | --- | --- |
| **普通中键** | `getCloneItemStack` 给一个空方块 | **干净的空保险库**（所以 `VaultBlock` 故意不重写 `getCloneItemStack`） |
| **Ctrl+中键** | 空方块 + `addCustomNbtData(be.saveWithFullMetadata())`＝一个**活的 `VaultId`** | **当场存快照**；物品只带快照 uuid |

为什么 Ctrl 这条路必须自己接管：`addCustomNbtData` 塞进去的是"指向现有一个记录"的 uuid，
原件一被拆，记录就删了，物品放下会变成空库——这是用户指出的洞。

做法：**拦下 Ctrl+中键，请服务端在选取瞬间存快照**：

```java
// vault/client/VaultPickBlockClient —— 客户端
if (event.isPickBlock() && player.isCreative() && Screen.hasControlDown()
        && level.getBlockEntity(hit.getBlockPos()) instanceof VaultBlockEntity) {
    event.setCanceled(true);                                  // 不让 vanilla 走 addCustomNbtData
    PacketDistributor.sendToServer(new VaultSnapshotRequestPayload(hit.getBlockPos()));
}
```

```java
// vault/network/VaultNetwork —— 服务端：校验（创造/距离/方块实体存在）后拍快照并发物品
ItemStack stack = new ItemStack(vault.getBlockState().getBlock());
vault.writePickBlockData(stack);      // 真正创建快照的函数
player.getInventory().add(stack);
```

`writePickBlockData` 的服务端实现（就是"另存一份创造专用文件"）：

```java
public void writePickBlockData(ItemStack stack) {
    ensureContents();
    VaultRecord current = VaultDataStores.of(level).get(vaultId).orElseThrow();
    VaultRecord snapshot = new VaultRecord(UUID.randomUUID(), current.kind(), current.tier(),
        current.slots(), owner(), level.getGameTime(), current.payload().copy());
    VaultDataStores.creative(level).put(snapshot);   // data/.../creative_snapshots/<xx>/<uuid>.dat
    VaultDataStores.creative(level).flush();          // 立刻落盘：物品可能马上被带走

    CompoundTag tag = new CompoundTag();
    tag.putUUID(NBT_VAULT_ID, snapshot.uuid());
    tag.putBoolean(NBT_SNAPSHOT, true);
    BlockItem.setBlockEntityData(stack, getType(), tag);
}
```

- 物品里**没有 payload**（不会往物品栏里塞几十 MB）；
- 放下时 `ensureContents()` 看到 `CreativeSnapshot` → 读快照 → 复制成当前方块的新记录；
- 快照**不在放置时删除**：同一个物品被复制成多份（`/give`、再 Ctrl+中键）时，每次放下都应该能复制出内容；
- 代价：快照会累积，清理交给 `/vaultlogistics gc`（默认不自动删，§9 R15）。

##### 4.11.3 快照的归属与清理

- 快照仓在 `data/create_vault_logistics/<dim>/creative_snapshots/`，与正常记录**分开目录**；
- 快照的 `owner` 字段不参与归属判定（该仓探针永远回答"没人持有"），只留个来源坐标方便排查；
- 条目里记 `savedAt`，`/vaultlogistics gc` 可按"超过 N 天没被放置"清理（默认关闭，管理员手动跑）。

##### 4.11.4 为什么是"每方块一个地址"，不是"每多方块一个地址"

用户问的第二个问题。答案：**每个方块一个 `VaultId` / 一个文件**，理由按重要性排：

1. **和 Create 的多方块语义一致**：保险库库存本来就是"每方块一份"，拼起来才是整体视图（§2.2）。
   拆掉中间一块 → 两段各自留住自己的内容。每方块一个地址时这是 O(1)；每多方块一个地址就得在拆/并时
   切分/合并库存——那是最容易写出数据事故的地方。
2. **升级套件逐块换方块**（§7.6）：每块一个地址 → 只改 `tier` / `slots` 字段，不搬数据。
3. **装置搬运逐块 mount**（§8.2）：适配器因此可以很薄。
4. **代价只是文件数**：满配 81 方块 = 81 个文件；"空记录不落盘 + 两级分桶"之后完全可接受（§4.9.3）。
5. "一个多方块一个文件"唯一的好处是"整库一个文件好拷贝"，但我们的拷贝路径是**快照**（§4.11.2），不需要文件级拷贝。

##### 4.11.5 uuid 到底和什么有关？（用户 2026-12-04 问）

**uuid 是随机生成的，和坐标无关。** 具体分工：

| 数据 | 是什么 | 什么时候变 |
| --- | --- | --- |
| `uuid` | 记录的**身份**（`UUID.randomUUID()`） | 只有"新建记录"时生成：首次放置、创造快照、蓝图副本（给空库） |
| `owner`（维度 + 坐标） | 记录的**归属**，只用于判定"原件还在不在" | 移动时改写（装置拆卸、恢复）；复制不共享 |
| `slots` / `kind` / `tier` | 这一格**该有多少槽位、属于哪种功能与档次** | 升级/降级时改，payload 不动 |

所以坐标**不是** uuid 的输入，也不是去重键；它只是"这条记录现在归谁"的元数据。
判断"两个方块是不是共用一条记录"靠的是 **uuid 相等**；而"这个 uuid 出现在第二个坐标"是复制还是搬家，
才需要 `owner` + 区块加载状态来判断（判定表见 §4.11.1）。

---

## 5. 代码结构

### 5.1 包与类

```
io.github.Ling.create_vault_logistics
├── CreateVaultLogistics                 入口（已就位）
├── vault
│   ├── VaultTier                      枚举：IRON/GOLD/DIAMOND/NETHERITE（倍率 1/2/3/5，边框材质）
│   ├── VaultFunction                  枚举：ITEM/ANDESITE/COPPER/BRASS/STURDY（主体材质、每方块容量、长宽比、存储类型）
│   ├── VaultVariant                   记录：tier + function → id、显示名、容量、maxLengthFactor、BE 工厂
│   ├── VaultVariants                  19 个常量的唯一清单（注册、资源生成、测试都从这里遍历）
│   ├── block
│   │   ├── VaultBlock extends ItemVaultBlock      （variant 字段；覆写 §5.5）
│   │   ├── VaultBlockItem extends ItemVaultItem   （多方块一次性放置，泛化到本变体）
│   │   └── VaultBlockEntityTypes                  （19 个 BlockEntityType 的生成循环）
│   ├── blockentity
│   │   ├── VaultBlockEntity extends ItemVaultBlockEntity   （统一入口，委托给 VaultStorage）
│   │   └── VaultMultiblockPartitioner                       （自研分区器，§10.5）
│   ├── storage                                            ← **已落地（§10.7）**
│   │   ├── VaultStorage                             抽象基类：used/capacity、比较器、payload 读写、掉落、清空
│   │   ├── ItemSlotStorage                          物品槽（item / andesite / P3 之前的铜）
│   │   ├── SturdyStorage                            计件额度（sturdy）
│   │   ├── BrassStorage                             类型表（brass）
│   │   ├── CopperStorage                            流体槽（copper，v1.20）
│   │   ├── CombinedFluidVaultHandler                多方块的 IFluidHandler（同种续槽、异种分槽）
│   │   └── VaultStorages                            变体 → 实现
│   ├── data                                          ← §4.8 的侧车存储（**已落地，见 §10.2**）
│   │   ├── VaultKind / VaultTier / VaultOwner       功能类型 / 容量等级 / 归属坐标
│   │   ├── VaultRecord                             uuid / kind / tier / slots / owner / payload + 带版本号的 codec
│   │   ├── VaultRecordIo                           持久化接口（读 / 写 / 删 / 存在）
│   │   ├── FileVaultRecordIo                       文件实现：分桶路径、原子替换、坏档隔离、空记录不落盘
│   │   ├── VaultDataStore                          缓存 + 归属判定（claim）+ 脏标记 + flush + 驱逐
│   │   ├── （待做）VaultDataWriter                  后台写盘线程（目前是同步 flush，异步在 P1 收尾）
│   │   └── （待做）VaultSummary                     客户端摘要（used / capacity / kinds）
│   ├── client/VaultCTBehaviour extends ConnectedTextureBehaviour.Base
│   ├── client/VaultClientSetup                      CT 注册 + 物品模型
│   ├── item
│   │   ├── VaultBlockItem extends ItemVaultItem     （见上）
│   │   └── UpgradeKitItem                           升级套件（右键整个多方块升级，§7.6）
│   ├── recipe
│   │   ├── VaultShapedUpgradeRecipe extends ShapedRecipe      （金/钻石围一圈，§7.4）
│   │   ├── VaultShapelessUpgradeRecipe extends ShapelessRecipe（基础 4 个 + 下界合金 5 个）
│   │   └── VaultPayloadTransfer                     配方共用的"搬 payload"逻辑（§7.4）
│   ├── registry/VaultCreativeTab                    自己的创造页（已落地：原版 + 19，排在 Create 两页之后，§7.7）
│   ├── network/VaultSnapshotRequestPayload          Ctrl+中键的快照请求包（§4.11.2）
│   ├── network/VaultNetwork                         包注册 + 服务端校验/拍照/发物品
│   ├── selftest/VaultSelfTest                       端到端自检（放置→落盘→破坏→快照），`-PvvSelfTest=true`
│   ├── command/VaultAdminCommand                   /vaultlogistics stats|gc|verify
│   └── compat
│       ├── VaultInventoryIdentifiers                打包机识别（§8.1）
│       ├── VaultMountedItemStorage                  引用式：item / andesite / sturdy / brass（§8.2，已落地）
│       ├── VaultMountedFluidStorage                  引用式：铜流体
│       ├── VaultMountedStorages                      类型注册（Registrate compileOnly）+ 方块关联
│       └── VaultGoggleInfo                          护目镜（§8.3）
└── infrastructure
    └── AllVaults                      DeferredRegister 的持有者与注册入口
```

> 关于继承自 `ItemVaultBlockEntity` 的那个 `inventory` 字段：物品族与坚固板真正使用它；
> 黄铜/铜把它换成 0 格（`new ItemStackHandler(0)`）当作占位，能力与序列化都走自己的 `VaultStorage`。
> connectivity、扳手拆解、装置判定、`large` 状态这些"跟内容物无关"的逻辑全部白拿。
>
> **但注意：从 §4.8 起，这个 handler 只是内存态。** 方块实体自己的 NBT 里不再有 `Inventory` 键，
> 内容的持久化统一走 `VaultDataStore`（`VaultStorage.writePayload` → `VaultRecord` → 磁盘）。
> 所以 `ItemVaultBlockEntity` 的 `read`/`write` 必须重写到"只读写 `VaultId` + `Summary`"这个程度，
> 不能简单调 `super.write(...)`（那会把内容又写回区块）。

### 5.2 注册顺序（19 个类型是循环出来的，不是手写 19 遍）

```java
// 1) 方块 + 物品：VaultVariants.ALL 里 19 条
for (VaultVariant v : VaultVariants.ALL) {
    BLOCKS.register(v.id(), () -> new VaultBlock(propsFor(v), v));   // 每个方块一个实例
    ITEMS.register(v.id(), () -> new VaultBlockItem(BLOCKS.get(v.id()).get(), itemProps, v));
}
// 2) 方块实体类型：也是 19 个，每个只 validBlocks 自己那一个
for (VaultVariant v : VaultVariants.ALL) {
    TYPES.register(v.id(), () -> BlockEntityType.Builder
        .of((pos, state) -> new VaultBlockEntity(TYPES.get(v.id()).get(), pos, state, v), BLOCKS.get(v.id()).get())
        .build(null));
}
```

> 为什么不是"5 个功能类型各一个 BE 类型、等级用方块状态"：那样金框和钻石框会合并（§2.3）。
> 也没有必要为"19 个类型"心疼：`BlockEntityType` 只是一个注册表条目，成本可忽略。

### 5.3 能力注册

```java
@EventBusSubscriber(modid = MODID, bus = EventBusSubscriber.Bus.MOD)
public final class VaultCapabilities {
    @SubscribeEvent
    static void register(RegisterCapabilitiesEvent event) {
        for (VaultVariant v : VaultVariants.ALL) {
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, v.type(), (be, side) -> be.itemHandler(side));
            if (v.function() == VaultFunction.COPPER)
                event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, v.type(), (be, side) -> be.fluidHandler(side));
        }
    }
}
```

- `itemHandler(side)` 返回 controller 拼好的视图；非 controller 返回"转到 controller"的转发器（照抄 `initCapability` 的非 controller 分支）。
- 铜没有物品能力；其余没有流体能力。

### 5.4 客户端注册

```java
@EventBusSubscriber(modid = MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class VaultClientSetup {
    @SubscribeEvent
    static void clientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            for (VaultVariant v : VaultVariants.ALL)
                CreateClient.MODEL_SWAPPER.getCustomBlockModels()
                    .register(ResourceLocation.fromNamespaceAndPath(MODID, v.id()),
                              model -> new CTModel(model, new VaultCTBehaviour(v)));
        });
    }
}
```

- 不引入 Registrate 依赖：CT 注册的公开入口就是 `CreateClient.MODEL_SWAPPER`（§2.5）。
- `VaultCTBehaviour` 照 `ItemVaultCTBehaviour` 的结构写，只是偏移表换成 `v.variantShifts()`（4 个方向的 `Couple<CTSpriteShiftEntry>`）。

### 5.5 必须覆写的清单（这张表就是施工单）

| 位置 | 覆写什么 | 为什么 |
| --- | --- | --- |
| `VaultBlock` | `getStateForPlacement` | 原版只对 `create:item_vault` 做轴向对齐 |
| | `onWrenched` / `onRemove` | 原版内部 `instanceof ItemVaultBlockEntity` 成立，但它的内容物/`large` 复位逻辑只认 `item_vault`；而且从 §4.8 起"内容转进掉落物 + 删记录"必须我们自己做。**升级套件换方块时要用守卫跳过掉落**（§7.6） |
| | `getAnalogOutputSignal` | 四类存储的"装满比例"算法不同 |
| | `getBlockEntityType` / `getBlockEntityClass` | 指向本变体的类型 |
| | `getCloneItemStack`（NeoForge 的 5 参版本） | 让创造的"中键选取"带上 `VaultId`，否则拿到的是空库（默认实现只 `new ItemStack(this)`，已核对）。见 §4.11.2 |
| `VaultBlockItem` | `place` / `tryMultiPlace` | 一次性放 3×3 截面；泛化到本变体的 BE 类型与 `isVault` |
| | `updateCustomBlockEntityTag` | 放置时剔除 `Size/Length/Controller/LastKnownPos`，然后**按 §4.11.1 分流**：有 payload → 新记录；只有 uuid → 深拷贝原记录成新记录；两者都清空物品 NBT |
| `VaultBlockEntity` | `getMaxLength(Axis, int)` | 安山合金 `width × 8`，其余 `width × 3` |
| | `removeController` / `notifyMultiUpdated` | 内部 `ItemVaultBlock.isVault` 只认原版方块，`large` 状态不会更新 |
| | `read` / `write` | **只读写 `VaultId` + `Summary`，绝不写内容物**；绝不能直接 `super.write()`（那会把 live handler 又写回区块）。槽位数校验放到记录读盘时做（§7.3） |
| | `onLoad` / `setRemoved` | 记录 pin/unpin：加载区块时 pin 住记录，方块的 BE 被移除时 unpin 并触发驱逐检查（§4.8.4） |
| | `getInvId` | 原实现走 `private initCapability` 且写死原版类型 |
| | `applyInventoryToBlock` | 坚固板要在写回后按额度裁剪（装置落地路径） |
| | 自建 `registerCapabilities`（静态） | 原方法只注册 `AllBlockEntityTypes.ITEM_VAULT` |

**明确不覆写**：`tick`、`setController`、`getControllerBE`、`isController`、`getInventoryOfBlock`、`clearContent`（除非新增内容物）、以及 `ConnectivityHandler` 的全部调用点。

### 5.6 为什么不用 mixin

| 需求 | 不用 mixin 的做法 |
| --- | --- |
| 让 19 个方块走 Create 的联通/能力/扳手 | 继承 `ItemVaultBlock` / `ItemVaultBlockEntity` |
| 让打包机识别 | 公开的 `InventoryIdentifier.REGISTRY.register` |
| 让装置/火车搬运（含漏斗、机械手在车上读写） | 公开的 `MountedItemStorageType.REGISTRY` / `MountedFluidStorageType.REGISTRY` + 自写 `MountedItemStorage`（引用式，§8.2） |
| 让不支持的变体干脆上不了车 | 公开的 `ContraptionMovementSetting.REGISTRY` |
| CT 渲染 | 公开的 `CreateClient.MODEL_SWAPPER` |
| 升级保内容 | 自定义 `ShapedRecipe` / `ShapelessRecipe` 子类（原版配方系统） |

零 mixin = 对 Create 小版本更新最友好（前提是 §2.6 那几处"照抄"跟着对照）。
**唯一的例外诱惑**是"拆卸被挡住时把内容塞回掉落物"（§8.2.1），用 `/vaultlogistics restore` 替代，不因此开 mixin 的口子。

---

## 6. 美术与资源

### 6.1 贴图规格

每个变体 12 张：`{front, side, top, bottom} × {small(16×16), medium(64×64), large(64×64)}`。
19 个变体 = 228 张。加上中/英语言、19 个 blockstate、19 个方块模型、19 个物品模型。

设计：**边框 = 等级材质，主体 = 功能材质**

| 等级 | 边框 | 功能 | 主体 |
| --- | --- | --- | --- |
| 铁 | 铁板 + 铆钉（原版质感） | item | 深蓝钢板（原版保险库主体） |
| 金 | 黄金包边 | andesite | 安山合金纹理（灰绿） |
| 钻石 | 深色金属 + 钻石镶边 | copper | 铜板（带铜绿） |
| 下界合金 | 黑曜石质感 + 紫光边 | brass | 黄铜（亮黄） |
| | | sturdy | 坚固板（深紫黑，带裂纹） |

4 边框 × 5 主体 = 20 套；我们只出 19 套（铁框 + 原版主体那套就是 `create:item_vault` 自己，不重画、不覆盖）。

### 6.2 生成流水线（已落地：`tools/gen_vault_assets.py`，v1.30 改为调色板换色）

`tools/gen_vault_assets.py`（已实现、可重复执行、幂等）：

1. 输入 **原版保险库**的 12 张图（`art/colors/vanilla/raw/vault_<face>_<size>.png`，
   4 面 × 3 尺寸：`small` 16×16，`medium`/`large` 64×64）。
2. 用用户给的两张调色板做**逐色换色**：
   - `art/colors/color2.png`：4 列（铁 / 金 / 钻石 / 下界合金）× 8 行（亮 → 暗），第一列是原版边框色；
   - `art/colors/color1.png`：5 列（物品 / 安山合金 / 铜 / 黄铜 / 坚固板）× 12 行（亮 → 暗），第一列是原版主体色。
   - 原版 20 个不透明色被分成 **8 个边框色 + 12 个主体色**；换色时按**行号一一对应**
     （最亮的边框像素 → 目标列最亮的边框像素，主体同理），所以原图的明暗层次原样保留。
3. 一次产出（19 个变体）：
   - 228 张 PNG → `assets/create_vault_logistics/textures/block/vault/<变体 id>/`；
   - 19 个 `blockstates/*.json`、19 个方块模型、19 个物品模型；
   - 19 个空战利品表（掉落由代码给，§4.8.3）+ `mineable/pickaxe` 标签；
   - `lang/en_us.json` / `lang/zh_cn.json`（名字规则见 §6.4；脚本是**合并**已有 lang，
     不会覆盖升级工具/提示文案）。
4. 素材改了重跑一次即可：脚本只写资源文件，不碰 Java。色板在 `art/colors/color1.png` / `color2.png`，
   想调色只改这两张图再跑。

> 现在的像素是**原版贴图 + 用户色板**的开发期贴图（`recolored_variants_preview.png` 可看 19 个变体）；
> 最终手绘素材到位后，把 12 张原版图换成手绘图、重跑脚本即可。

### 6.3 模型与方块状态

- 方块模型：照原版 `item_vault.json` 的 6 面立方体，纹理键换成我们的 12 张，`display.gui` 的旋转/缩放照抄（工作台里好看）。
- blockstate：`axis=x|z` × `large=true|false` → 同一个模型 + `y` 旋转（和原版一致，CT 负责"变大"的视觉）。
- 物品模型：`parent` 指向方块模型（原版保险库的物品模型也这么做）。

### 6.4 语言与 tooltip

- `en_us.json` / `zh_cn.json` 两套（用户是中文用户，zh_cn 必须有）。文件名由
  `tools/gen_vault_assets.py` 按 `<等级>-Framed <功能> Vault` / 「<等级>框<功能>保险库」生成，例如
  `Iron-Framed Andesite Vault` / 「铁框安山合金保险库」；创造页标题 `Create: Vault Logistics` /「机械动力：多元保险库」
  （中文名仍待用户拍板，§11.2）。
- 每个方块一条名字 +（以后）一条 tooltip，tooltip 必须写清三件事：**每方块容量 / 满配总量 / 最大尺寸**。
  例：
  - `金框安山合金保险库`：`每方块 40 组 · 最大 3×3×24 · 合计 8,640 组`
  - `下界合金坚固板保险库`：`每方块 2,000 件 · 按件计数（不可堆叠也算 1 件） · 合计 162,000 件`
  - `金框黄铜保险库`：`每方块 2 种 · 每种至多 2,147,483,647 件`
  - `下界合金铜保险库`：`每方块 1 种流体 · 每槽 100,000 mB`
- 数值在 tooltip 里由 `VaultVariants` 计算，不手写死，避免改了配置对不上。

---

## 7. 配方与进度

> 用户 2026-12-04 定稿（v1.23）：**五种功能是相互独立的分支**——功能配方中间永远是**普通保险库**
> （`create:item_vault`），功能之间**不能互相转换**；然后只按等级升级：
> **金/钻石 = 围一圈金锭/钻石**（中间是上一档的同功能保险库）；**下界合金 = 1 个锭 + 1 个钻石档保险库（无序）**。
> **功能升级不提供升级工具**（不同功能的容量语义不兼容，套件没法安全换算）。

### 7.1 配方总览（全部是纯 JSON 配方，共 19 条）

| 用途 | 形状 | 输入 | 产出 |
| --- | --- | --- | --- |
| 功能分支 | ` M / V / M` | **普通保险库**（`create:item_vault`）+ 2 × 功能材料 | 铁档对应功能保险库 |
| 金升级 | 8 金锭围住 `V` | 铁档任意保险库 | 金档、**同功能** |
| 钻石升级 | 8 钻石围住 `V` | 金档任意保险库 | 钻石档、**同功能** |
| 下界合金 | 无序 2 件 | 钻石档任意保险库 + 1 下界合金锭 | 下界合金档、**同功能** |

- 功能材料：`create:andesite_alloy` / `create:copper_sheet` / `create:brass_sheet` / `create:sturdy_sheet`。
- 容量材料：`minecraft:gold_ingot` / `minecraft:diamond` / `minecraft:netherite_ingot`。
- **功能之间相互独立**：`铁安山 + 2 铜板` 没有任何配方；想换功能只能从普通保险库重新做一条分支。
  `create:item_vault` 就是"铁档 + item 功能"那一格，所以 `item_vault + 2 铜板 → iron_copper_vault`、
  `item_vault + 8 金锭 → gold_item_vault`。
- **升级只改等级、不改功能**：`iron_sturdy + 8 金锭 → gold_sturdy`，`gold_brass + 8 钻石 → diamond_brass`。
- 为什么用**纯 JSON、把所有组合枚举出来**，而不是自定义"动态输出"配方：这样 JEI/EMI 能显示**准确**的输入与产出、
  配方书能用、配方管理器替我们校验数据；代价是 19 个 JSON —— 由脚本生成（§7.2），不是手写。
- **不保内容**：保险库**物品永远是空的**（内容在放置后的侧车记录里，拆方块时内容掉出来、记录删除），
  所以配方不需要 payload 迁移，也不存在"配方把内容弄丢"的问题。
- `create:item_vault` 自己的配方（铁板 + 木桶）**一个字不动**。

### 7.2 19 条配方怎么来（`tools/gen_vault_recipes.py`）

- 功能分支：4 个功能各 1 条，id 形如 `convert_iron_item_to_copper`。
- 金 / 钻石升级：每个等级步 × 5 种同档保险库（item + 4 功能）= **5 + 5** 条，
  id 形如 `upgrade_iron_sturdy_to_gold`。
- 下界合金：**5** 条，id 形如 `upgrade_diamond_brass_to_netherite`。
- 合计 **19 条**（4 + 5 + 5 + 5），与 19 个新方块一一对应；每条同时生成一个解锁进度
  （`data/create_vault_logistics/advancement/recipes/misc/<id>.json`，条件是"拿到输入保险库"），
  这样配方书里能看到。
- 脚本幂等、会先清掉旧方案的残留文件；改了变体表或材料重跑一次即可。
  自检会核对"命名空间下正好 19 条"、真的跑三次合成，并确认"铁安山 + 铜板"没有配方（功能独立），见 §10.12。

### 7.5 升级时的槽位换算（§4.8 之后的新做法）

因为内容物不再走 `ItemStackHandler` 的 NBT 往返，而是走我们自己的 `VaultRecord`，
槽位数的权威值就是记录里的 `slots` 字段。于是换算变成一件显式的事：

> **v1.33 与 Create 对齐**：已有方块加载时尊重 payload 里的 `Size`，不再强制当前 `vaultCapacity`。
> 调小配置不会截断旧内容，调大也不会自动扩容老方块（新方块才用新配置）；升级工具显式写目标容量。
> Create 原版 `ItemVaultBlockEntity.read` 就是 `inventory.deserializeNBT(...)`，`Size` 以 NBT 为准，
> 现有保险库因此保留自己创建时的容量，配置变更不会迁移旧库。

| 场景 | 处理 |
| --- | --- |
| 记录 `slots` < 当前变体应有值（升级 / 管理员调大了 `vaultCapacity`） | 按应有值**补空槽**，写回 `slots` |
| 记录 `slots` > 应有值（降级 / 配置调小） | 显式**裁剪**超出部分：能并进前面的组就并，并不了就掉落在地上（绝不静默丢） |
| 物品载荷（拆下来的保险库）`slots` 与目标变体不符 | 放置时同样走上面的换算，然后才写入新记录 |

还要在记录里存 `tier` 和 `kind`，读盘时一旦发现"记录是 copper 但方块是 sturdy"（例如被 `/setblock` 换过），
**按空保险库处理并备份原记录**，不要试图强行解释。

> ⚠️ **保留一个旧坑的警示**：如果哪天为了"兼容"把内容写成标准 `Inventory` 键塞回方块实体 NBT，
> NeoForge 的 `ItemStackHandler.deserializeNBT` 会按 NBT 里的 `Size` **重建数组（= 清空）**：

```java
public void deserializeNBT(HolderLookup.Provider provider, CompoundTag nbt) {
    setSize(nbt.contains("Size", Tag.TAG_INT) ? nbt.getInt("Size") : stacks.size());  // ← 按 NBT 里的 Size 重建
    ...
}
public void setSize(int size) { stacks = NonNullList.withSize(size, ItemStack.EMPTY); }  // ← 重建 = 清空
```

后果是"放下去的钻石框保险库只有 20 格"，而且 `SameSizeCombinedInvWrapper.create` 会退回通用
`CombinedInvWrapper`（`SameSizeCombinedInvWrapper.java:32-45`）——**不崩，只是静默少算容量**，最难查的那种。
§4.8 的方案天然规避了它；只要我们不走这条路，就不要把它捡回来。

黄铜/铜是"按方块数的容量"（种类数/槽数），换算时同样以记录里的 `slots` 为准，读盘时**钳制**条目数不超过上限。

### 7.6 升级套件（右键，整个多方块一次升级）——**已落地（v1.29）**

> v1.22 暂缓；v1.29 按本节原设计落地：3 个物品、整单升级、数量数整个背包、逐块迁移内容。
> 贴图暂时借用原版金锭/钻石/下界合金锭，正式贴图由用户后续绘制。

用户 2026-12-04 追加。解决的问题：81 方块的满配保险库，用配方升级要点 81 次、还得先拆开。

**物品**：3 个——`gold_vault_upgrade_kit`、`diamond_vault_upgrade_kit`、`netherite_vault_upgrade_kit`。

**行为**（`useOn`，不需要潜行）——**整单要么全成，要么一个方块都不动**：

1. 右键任意一个保险库方块（原版 `create:item_vault` 或我们的 19 种都行）；
2. 解析多方块：找 controller，读 `radius` / `length` / 轴向，算出**全部方块**（N = 长 × 宽 × 宽）；
3. **预检**（全部通过才继续，任何一条不满足 → 不动任何方块、不扣任何套件、动作栏红字说明原因）：
   - 当前档位必须**正好比套件低一档**（金套件只能升铁档，依此类推）。跳级/降级一律拒绝；
   - 这 N 个坐标**都在已加载区块里**且都是同功能、同档位的保险库方块（形状已是多方块，理论上成立，仍要断言）；
   - 玩家身上这套件的**总数 ≥ N**（**不是只数手上那一叠**——81 个套件装不进一叠 64，见下）；
4. **扣 N 个套件**（从手持那叠开始扣，扣完继续扣快捷栏、再扣背包；服务端一次完成）；
5. 逐块换成高一档的变体，**内容逐块保留**（下面的迁移顺序）；
6. 成功：音效 + 动作栏"已升级 N 个方块（消耗 N 个××套件）"。失败（预检不过）：
   `需要 81 个黄金升级套件，你只有 12 个` / `这个保险库已经是最高档` / `有方块所在区块未加载`。

**为什么"数量"要数整个背包**：81 块的库要 81 个套件，而一叠最多 64。只认手上的话，
**最满的那几种库永远升不了**——这不是限制，是 bug。所以：数背包总量、跨槽扣除、提示里给出准确数字。

**"整单"不是口号，是有代价的**：N 最大到 **216**（安山合金 3×3×24）。也就是说一次满配升级要 216 个套件
（≈864 张金板 + 216 张坚固板）。这是用户 2026-12-04 明确要的"全换"，好处是没有"升了一半的怪库"，
坏处是满配确实很贵——数值在 P5 调，但**不做"部分升级"这个中间态**。

**保内容的迁移顺序（防崩溃丢数据）**，对每个方块：

```
旧记录 payload ──复制──> 新记录（新 UUID，tier+1，slots 按 §7.5 扩容）
        │
        ├─ 新记录写盘成功
        ├─ 换方块（新 BE 认领新 UUID）
        └─ 删除旧记录
```

任何一步崩溃，最坏结果是**多一条孤儿记录**（可用 `/vaultlogistics gc` 清），**不会丢内容**。
反过来（先删旧再写新）就是数据事故，绝对不做。

**"整单"的两层保证**：

| 失败类型 | 结果 |
| --- | --- |
| 预检不过（数量不足/跳级/区块未加载） | **一个方块都不动、一个套件都不扣**，只出提示 |
| 换块过程中抛异常（理论上预检后不该发生） | 反向回滚已换的方块（换回旧变体、`tier`/`slots` 改回去，payload 不动），退还全部套件，日志报错 |
| 进程被强杀 | 无法跨 81 个文件做事务：可能出现一部分已升级、一部分没升级，多方块因 BE 类型不同**拆成两段**，两段内容都完好；玩家对剩下那段再点一次套件即可。这条写进文档，不假装原子 |

**实现要点**：

- 换方块要"静默"：`onRemove` 里会走"内容塞进掉落物 + 删记录"，所以用一个 `Set<BlockPos>` 守卫
  （`VaultBlockEntity.isBeingUpgraded(pos)`）跳过掉落逻辑，否则每换一块就掉一个装满的保险库物品。
- 换完所有块后对 controller 调一次 `ConnectivityHandler.formMulti` 重建多方块（形状没变，会重新连上）。
- 套件对**原版** `create:item_vault` 也生效：它的内容从 `ItemVaultBlockEntity.getInventoryOfBlock()`
  读出来转成 payload（20 格 → 40 格，走 §7.5 的补空槽）。
- 套件是 3 个独立物品（不是带组件的 1 个），这样 JEI/配方书/`/give` 都不会有"隐式 NBT"的坑。

**套件配方（v1.31 用户定稿）**：

| 套件 | 配方 |
| --- | --- |
| 金 | 8 × `minecraft:gold_ingot` 围 1 × `minecraft:iron_ingot`（有序） |
| 钻石 | 8 × `minecraft:diamond` 围 1 × `minecraft:gold_ingot`（有序） |
| 下界合金 | 1 × `minecraft:netherite_ingot` + 1 × `minecraft:diamond`（无序） |

> 套件是"批量"工具：单价按上表，但要一次凑够 N 个，方便大盘子、不方便小盘子。

### 7.7 创造模式标签页（单开一页，**已落地**）

- 类：`vault/registry/VaultCreativeTab`，`DeferredRegister<CreativeModeTab>` 注册
  id `create_vault_logistics:vault_logistics`，图标用矩阵里最满的一格 `netherite_sturdy_vault`。
- 位置：**排在 Create 的两个标签页之后**。
  `.withTabsBefore(AllCreativeModeTabs.BASE_CREATIVE_TAB.getKey(), AllCreativeModeTabs.PALETTES_CREATIVE_TAB.getKey())`
  ——已核对 21.1.265 的语义（`tabsBefore` 里的标签"在我的前面"，`CreativeModeTabRegistry` 用拓扑排序）；
  不声明的话，无约束的页只会被排到"最后一个原版页之后"，和 Create 的页谁先谁后是**按名字**排的，不可靠。
- 内容：`create:item_vault` + 我们的 19 个，共 20 个，顺序就是 `VaultVariants.ALL`
  （等级为主序、功能为次序：铁档 4 → 金档 5 → 钻石档 5 → 下界合金档 5）。
- `DisplayItemsGenerator` 按 `VaultVariants.ALL` 循环生成，不手写 20 行。
- 原版保险库的物品**现查** `BuiltInRegistries.ITEM`（`create:item_vault`），不碰 Create 的 `AllBlocks.ITEM_VAULT`：
  Create 的类签名里带 Registrate 类型，我们没这个依赖，直接引用字段编不过（§10.3 坑 1）。
- 自检会主动调一次 `CreativeModeTabs.tryRebuildTabContents(...)`，然后断言"20 格、第一格是原版、
  其余 19 格与 `VaultVariants.ALL` 一一对应"（§10.6），所以这条不是"看起来对"。

### 7.8 可选（P5 之后再定）

- 一个 Ponder 场景讲清"20 格矩阵 / 边框看等级 / 主体看功能"（Ponder 是 Create 的强项，值得做，但要做就得做对）。
- 一个进度（advancement）："集齐 20 种保险库"。

---

## 8. 兼容与集成

### 8.1 打包机 / 工厂仪表 / 库存识别

- 每个新方块都要注册 `InventoryIdentifier`（`AllInventoryIdentifiers.java:52-55` 是原版写法）：
  用 controller 的包围盒作为标识，保证同一个多方块的不同方块给出同一个 id。
- 不注册的后果：打包机、工厂仪表、机械臂看不到这些保险库 —— 那就等于半残，**这条属于 P1 必做**，不能拖到后面。

### 8.2 装置 / 火车：引用式搬运（**不需要 mixin**）

**先给结论：不注册搬运器不是"内容留在原地"，而是内容被静默销毁。** 证据链（Create 6.0.10）：

1. 装配装置时，`MountedStorageManager.addBlock` 按方块查 `MountedItemStorageType.REGISTRY` /
   `MountedFluidStorageType.REGISTRY`；查到的类型把内容复制进装置实体（`MountedStorageManager.java:174-190`）。
2. 查不到还有一条"通用兜底" `FallbackMountedStorage`——但它只接受**类恰好是 `ItemStackHandler`** 的 handler
   （`FallbackMountedStorage.isValid`：`handler.getClass() == ItemStackHandler.class`）。
   我们（和原版保险库一样）暴露的是多方块拼合视图 `CombinedInvWrapper`，**过不了这一关**。
3. 然后 `Contraption.removeBlocksFromWorld` 是这么拆方块的（`Contraption.java:1050-1060`）：

```java
world.removeBlockEntity(add);                       // 先把方块实体拿掉
int flags = UPDATE_MOVE_BY_PISTON | UPDATE_SUPPRESS_DROPS | ...;
world.setBlock(add, Blocks.AIR.defaultBlockState(), flags);   // 再放空气，且抑制掉落
```

方块实体在 `onRemove` 之前就没了 → 保险库"把内容转进掉落物"的逻辑走不到 → **内容既不留在原地、也不掉落，
直接消失**。装置上带着一个空保险库飞走。

4. 流体那边更彻底：`MountedFluidStorageType.REGISTRY` **没有**兜底 provider（只有注册表），
   所以铜保险库的流体同样会被吃掉。

#### 8.2.1 为什么不用 mixin

装置搬运是 Create 明确留给附属的公开扩展点，整条链路都有接口：

| 要做的事 | 公开 API | 需要 mixin 吗 |
| --- | --- | --- |
| 让某个方块"可被装置搬运" | `MountedItemStorageType.REGISTRY` / `MountedFluidStorageType.REGISTRY`（`SimpleRegistry`） | 否 |
| 决定搬运时怎么取内容 | 自己继承 `MountedItemStorage` / `MountedFluidStorage`，实现 `mount` 与 `IItemHandler`/`IFluidHandler` | 否 |
| 让漏斗/机械手/打包机在装置上读写 | 我们实现的 `IItemHandler` 会被 `Contraption.getStorage()` 直接拿去用 | 否 |
| 禁止搬运 | `ContraptionMovementSetting.REGISTRY` | 否 |
| 装置里的方块 NBT 原样带回 | `Contraption.captureMultiblock` / `placeBlocks` 走的是方块实体自己的 NBT | 否 |

**唯一一个"mixin 才有收益"的地方**：拆卸时目标位置被挡住，Create 会 `Block.dropResources(state, world, pos, null)`
（`Contraption.java:1135`）——掉的是**没有方块实体数据的方块物品**，`VaultId` 就丢了，记录变孤儿。
但那只是"少了一条自动恢复路径"，我们用 `/vaultlogistics restore <uuid>` 兜住即可，
**不值得为它引入 mixin**（零 mixin 是本项目对 Create 版本升级的最大保护，§5.6）。

#### 8.2.2 引用式搬运的设计（用户 2026-12-04 提议，采纳；**v1.24 已落地，见 §10.13**）

核心思想：**装置里不放内容，只放 `VaultId`**。我们给每个变体注册一个"引用式" mounted storage，
它不复制 8,100 格/162,000 件，而是在服务端直接持有那条 `VaultRecord` 的引用。

```java
// 三个适配器，逻辑都很薄（真正的存储逻辑在 VaultStorage 里，已经在方块实体层存在）
VaultMountedItemStorage  extends MountedItemStorage   // item / andesite / sturdy 共用
VaultMountedBrassStorage extends MountedItemStorage   // 黄铜：类型表视图
VaultMountedFluidStorage extends MountedFluidStorage  // 铜：多槽流体
```

序列化（装置实体 NBT / 拆卸后)只需要：

```jsonc
{ "u": "<uuid>", "s": 40 }   // uuid + 槽位数（客户端若拿到也能安全返回空）
```

生命周期：

| 阶段 | 发生什么 |
| --- | --- |
| 装配 | `Contraption.addBlock` → 我们的 `mount` 读方块实体的 `VaultId`，把记录挂到适配器上（**不复制内容**）；随后 `removeBlocksFromWorld` 删掉方块实体（不触发 `onRemove`，记录天然保留） |
| 运输 | 漏斗 / 机械手 / 打包机通过 `Contraption.getStorage()` 拿到适配器 → 直接读写记录；脏了照常按 §4.8.4 的节奏落盘 |
| 拆卸 | Create 先 `setBlock` + `loadWithComponents(tag)`（**注意顺序：BE 先加载，`unmount` 后调用**），然后 `storage.unmount(...)` → 我们把 `VaultId` 认领给新坐标、更新 `owner`、解除挂载。**内容一个字节都不用搬** |
| 拆卸被挡 | 方块被 `dropResources` 成空物品，`unmount` 不会被调用 → 记录 `owner` 指向空气 → 孤儿；`/vaultlogistics restore <uuid>` 生成一只带内容的保险库物品 |
| 装置被毁（岩浆 / `/kill`） | 同上，记录留在盘上，可 restore |
| 客户端 | `MountedStorageManager.write(..., clientPacket=true)` **只序列化 `SyncedMountedStorage`**（`MountedStorageManager.java:310-320`），我们的适配器不同步 → 客户端根本看不到它，也就不存在"客户端误写" |

#### 8.2.3 两个必须写死的顺序/归属规则

1. **BE 加载早于 `unmount`**：拆卸时 `loadWithComponents` 会带着 `VaultId` 把 BE 建起来，
   这时还不能做 `owner` 校验（否则会当成"蓝图副本"把内容清空）。所以 **`owner` 认领必须惰性**
   —— 推迟到第一次真正访问内容（或 `unmount` 显式调用 `claim`）时再做。
2. **归属判定按来源分三路**：装置拆卸 = 接管（`owner` 改成新坐标，内容不动）；
   创造中键 = 复制成新记录；蓝图/第三方 = 只有确认原件消失才接管，否则空库。
   完整判定表在 **§4.11.1**（`claim(uuid, pos, source)`），这里不重复。

> 与精妙背包的"UUID 去重"差别：它在撞车时给副本分配新 uuid 且**内容为空**；我们按用户 2026-12-04 的要求，
> 创造中键这条路撞车时**深拷贝内容**（§4.11），因为这是玩家显式的"复制这个带内容的库"的意图。
> 蓝图那条路仍保持"空库"，避免变成刷物机。

#### 8.2.4 与"复制内容"方案对比（为什么引用式更好）

| | 复制式（Create 的 `ItemVaultMountedStorage` 做法） | **引用式（本方案）** |
| --- | --- | --- |
| 装置实体 NBT | 满配坚固板 ≈ 48 MB（火车存档/同步直接爆炸） | ≈ 30 字节/方块 |
| 装配/拆卸开销 | O(格数) 拷贝 | O(1) |
| 崩溃窗口 | 拷贝途中崩溃 = 内容状态不明 | 内容根本不动，只有 `owner` 变动 |
| 代码量 | 要自己写 codec 存 162,000 条 | 适配器 ≈ 80–150 行/类 |

#### 8.2.5 工作量与落地顺序

| 步骤 | 内容 | 估算 |
| --- | --- | --- |
| 1 | `VaultMountedItemStorage` + 注册 item/andesite/sturdy 三类方块 | 半天 |
| 2 | `VaultMountedFluidStorage`（铜） | 半天 |
| 3 | `VaultMountedBrassStorage`（黄铜类型表） | 半天 |
| 4 | `claim` / 孤儿 / `restore` 命令 + gametest | 一天 |

**在 1–3 完成之前**，这个变体必须先标 `UNMOVABLE`（宁可放不上车，也不能上车就清空）：

```java
ContraptionMovementSetting.REGISTRY.register(block, () -> ContraptionMovementSetting.UNMOVABLE);
```

（`ContraptionMovementSetting.java:37` 的 `SimpleRegistry` 是公开的；`BlockMovementChecks.isMovementAllowed`
会查它，查不到才走默认的"可动"。）

### 8.3 护目镜

- 实现 `IHaveGoggleInformation`：看保险库时给出摘要
  - 物品族：`已用 37/81 槽` + 前 5 种物品
  - 坚固板：`已用 1,234/32,400 件（3%），占 87 格`
  - 黄铜：`已用 3/405 种` + 前 5 种及数量（大数字用 1.2M 这种缩写）
  - 铜：`已用 4/81 槽` + 前 5 种流体及 mB
- 这些信息不给 GUI 也不可惜：护目镜本来就是 Create 的信息入口。

### 8.4 红石比较器

按"装满比例"出信号，四类各自的分子分母：

| 类型 | 比例 |
| --- | --- |
| item / andesite | 非空槽 / 总槽（与原版一致：`ItemHelper.calcRedstoneFromBlockEntity`） |
| sturdy | 已用件数 / 总额度 |
| brass | 已用种类 / 种类上限（"数量"不参与，因为无穷大没有意义） |
| copper | Σ(当前 mB) / Σ(容量 mB) |

### 8.5 其它

- JEI/EMI：不需要插件（方块无 GUI；配方是普通的 `ShapedRecipe` / `ShapelessRecipe` 子类，默认就能显示）。
- 与其它 Create 附属：只要它们用 `IItemHandler` / `IFluidHandler`，就自动兼容；不做专门适配。
- 与 Create 本体的 `item_vault`：不同 BE 类型 → 不会误合并；`BlockMovementChecks` 靠 `instanceof` → 行为一致。

---

## 9. 风险与限位

| # | 风险 | 影响 | 缓解 / 何时决定 |
| --- | --- | --- | --- |
| R1 | 19 个变体 = 19 个 BE 类型 + 19 套资源 | 注册表条目多、资源多 | 全部由 `VaultVariants` 循环生成；手工维护的只有枚举和素材（各 20 行以内） |
| R2 | 联通按类型判定（§2.3） | 配错就串味 | 19 个类型 + gametest："金框贴钻石框不合并" |
| R3 | 坚固板满配 162,000 格 | 漏斗/打包机扫描变慢 | §4.7 的验收线；P5 基准测试；不达标就切"紧凑视图"（§11） |
| R4 | 黄铜对外表现为 ≤64 的堆叠 | 外部模组看不到"20 亿" | 文档写明；我们的 tooltip/护目镜显示真实数字；打包机按组搬运（符合预期） |
| R5 | `initCapability` / `removeController` 等是照抄 | Create 一升级就可能对不上 | 只钉 6.0.10；升级检查表见 §2.6；编译期就能报错的地方不会静默 |
| R6 | **装置搬运没注册 = 内容静默销毁**（不是"留在原地"） | 玩家把保险库装上火车/升降机，内容直接没 | 引用式搬运（§8.2）全 19 种覆盖；**做完之前一律 `UNMOVABLE`**；gametest 断言"装配前后内容一致"而不是"方块还在" |
| R7 | 升级配方/套件让"多方块的一部分"换等级 | 该方块从多方块里脱出，多方块被拆分 | 配方升级单方块（§7.2）；套件**整块**升级（§7.6），是正解 |
| R8 | `vaultCapacity` 被管理员改动 | 20/40/60/100 变成 100/200/300/500 | 这是**有意**的（§4.6），tooltip 动态计算所以不会骗人 |
| R9 | 贴图 228 张 | 美术工作量 | 生成脚本 + 9 张手绘素材（§6.2） |
| R10 | 铜/黄铜/坚固板没有 GUI | 玩家不知道怎么取东西 | 护目镜信息 + 文档 + Ponder（可选） |
| **R11** | 侧车存储：崩溃丢失窗口 | 最多丢最后一次 flush（默认 5 s）的改动 | 默认 flush 间隔 100 tick；世界保存/关服强制 flush；文档写明这是与原版同级（甚至更短）的窗口（§4.8.4） |
| **R12** | 侧车存储：蓝图/结构粘贴 | 粘出来是空保险库（除非原件已确认拆掉，那是"恢复"） | 判定表见 §4.11.1；README 写明；`/vaultlogistics verify` 能列出"同一 uuid 被两个坐标持有" |
| **R13** | 侧车存储：备份不完整 | 只备份 `region/` 会丢内容 | 文档 + README 用醒目段落写"备份必须包含 `world/data/create_vault_logistics/`"；`/vaultlogistics stats` 打印目录路径 |
| **R14** | 两套真相（记录 vs 方块实体）不一致 | 内容错位、幽灵内容 | 单一入口：BE 不直接写盘，只通过 `VaultDataStore`；记录带 `kind/tier/slots` 校验，不匹配就备份并在日志里喊（§7.3） |
| **R15** | 创造快照会累积 | `creative_snapshots/` 里的文件不会被自动删除 | 每条记 `savedAt`；`/vaultlogistics gc` 按"超过 N 天"清理（默认关闭，管理员手动跑）；只有创造中键会产生快照，量级可控（§4.11.3） |
| **R16** | 侧车目录漏进世界备份工具 | 换备份工具时丢内容 | P6 在 README 给出 `world/data/` 的路径与校验方法（`/vaultlogistics verify` 列出所有记录） |
| **R17** | 装置被毁 / 拆卸位置被挡 → 记录变孤儿 | 内容还在盘上，但世界里没有对应方块或物品 | 不自动删；`/vaultlogistics gc` 列出孤儿（带时间、大小、前几样物品），`/vaultlogistics restore <uuid>` 生成一只带内容的保险库物品（§8.2.2） |
| **R18** | 复制"装着保险库的装置物品"（`/give`、创造中键） | 装置物品里存的是 uuid，复制后两个装置引用同一条记录 = **共享**同一个库（不是各一份） | 装置物品路径没有"放置时复制"的钩子（Create 直接反序列化装置），暂按"共享"处理并在 `/vaultlogistics verify` 里报出来；文档写明。**方块形态**的复制（中键）是复制内容，见 §4.11 |
| **R19** | 记录文件数量（每方块一个） | 大基地几千个文件；备份/同步工具可能很慢 | 空记录不落盘（§4.9.3）；`<uuid 前两位>` 分桶；`/vaultlogistics stats` 报告文件数与总大小；README 说明备份要整目录拷 |
| **R20** | 第三方模组直接读方块 NBT 找内容 | 它们看到空库 | 无法兼容（内容不在区块是本方案的根基）；在 README 明确"只能用能力/管道/包裹交互"，与精妙背包同类限制 |

---

## 10. 阶段划分与验收

| 阶段 | 内容 | 验收（做到才算完） |
| --- | --- | --- |
| **P0**（已完成） | 清空模板示例；接 Create 6.0.10 必须前置；修正 Parchment；构建通过 | `gradlew build` 绿；jar 里只有空壳；`mods.toml` 里有 `create` required/AFTER/[6.0.10,6.1.0)；`dependencies` 能看到 create/ponder/flywheel；`runServer` 能连同 Create 6.0.10 一起启动 |
| **P1**（主体已完成，剩异步写盘） | `VaultTier/VaultFunction/VaultVariant/VaultVariants`；**侧车存储（§4.8）**；19 方块 + 19 物品 + 19 BE 类型；物品槽存储（item/andesite）；能力；打包机标识；创造页 | 游戏里能放出 19 个方块；物品族容量对（金 40 组/方块）；3×3 能拼、3×3×9 满配；金框贴钻石框**不合并**；打包机能抽放；**区块 NBT 恒定在 ~64 B/方块**（`/vaultlogistics stats` + `region` 文件大小对比）；拆下→放下内容不丢；`kill -9` 后最多丢 5 s。**已完成：存储核心（§10.2）；19 个变体 + 自有创造页 + 资源脚本，自检 PASS、20 个单测全绿（§10.6）。剩：异步写盘 `VaultDataWriter` 与 `/vaultlogistics stats`（当前是同步 flush）** |
| **P2**（已完成） | 坚固板（计数额度）、黄铜（类型表） | 400 件额度精确；超额度拒收；黄铜同种合并、异种占位、int 上限；拆块内容物正确保留/掉落。**已完成：存储抽象 + `SturdyStorage` + `BrassStorage`，16 条新单测 + 自检 P2 场景 PASS（§10.7）** |
| **P3**（已完成） | 铜（每方块 1 流体槽） | 泵/管道能进能出；不同流体自动分槽；81 槽上限；比较器按比例。**已完成：`CopperStorage` + `CombinedFluidVaultHandler`，6 条单测 + 自检 PASS（§10.10）** |
| **P4**（已完成，配方 + 装置搬运） | 19 个配方 + 升级套件 + 战利品表 + 标签；**引用式装置搬运全 19 种**（§8.2） | 每个配方产物正确；套件暂缓；火车装着满箱保险库开一圈回来内容一致；**装置实体 NBT 里每个保险库方块只有引用**；拆卸位置被挡时内容可用 `/vaultlogistics restore` 救回。**v1.23 配方 19 条 + v1.24 引用式搬运（物品 + 流体）已完成；自检 PASS；Aeronautics 未适配（§10.13）** |
| **P5** | 228 张正式贴图 + 模型/blockstate + 中英语言 + tooltip；性能基准；护目镜 | 20 格里每一格都能靠外观一眼分辨等级与功能；§4.7 全部达标并写进本文 |
| **P6** | Ponder/进度（可选）、README、发布检查 | `runClient` 与 `runServer` 各跑一遍无报错；存档回读一致 |

每阶段结束都必须：`gradlew build` 绿 + 手动跑一遍 `runClient` 的对应检查项。
"编译过了"不等于"功能对了"——Create 的多方块 bug 只在运行期暴露。

> **P1 的施工顺序建议（降低返工）**：先只做一个变体（铁·item）的最小闭环——
> 放置 → 写记录 → 存档退出 → 重启读回 → 破坏带内容掉落——**先证明侧车存储是对的**，
> 再铺 19 个变体、能力、打包机标识。侧车是整套方案里唯一没有现成轮子的部分，不该最后才验。

### 10.1 必写的自动化测试（NeoForge gametest）

1. 容量：物品族每方块槽位数 = `vaultCapacity × 倍率`（4 个等级各一）。
2. 联通隔离：不同变体相邻不合并；相同变体 3×3×9 能合并、拆中间一块能拆开且内容物不丢。
3. 安山合金：3×3 截面能拉到 24 长；第 25 块不并入。
4. 坚固板：额度边界（插满、超一格、抽干、再插）。
5. 黄铜：同种合并、`2^31-1` 饱和、类型位满拒收、抽取返回 ≤ 一组。
6. 铜：同种续槽、异种分槽、满槽拒收、`drain` 只抽同种。
7. 槽位换算：升级后放置、`vaultCapacity` 调大/调小、`kind/tier` 不符时都按 §7.3 的表格走。
8. **持久化：区块 NBT 不含内容物**——把 3×3×9 塞满（坚固板塞到额度上限）后，
   断言该区块序列化后的 BE NBT 大小 < 4 KB/方块（直接对 `LevelChunk` 序列化取样，不是估算）。
9. **持久化：破坏→放置往返**——带内容的保险库拆下再放下，逐格比对（含组件、黄铜计数、流体 mB）。
10. **持久化：记录不泄漏**——反复放置/破坏 1,000 次后，`data/create_vault_logistics/` 下的文件数回到基线；
    `/vaultlogistics gc` 报告 0 个孤儿。
11. **持久化：崩溃窗口**——改动后立刻 `Runtime.halt()`（模拟强杀），重启后要么是旧值要么是新值，
    **不能是半个**（验证原子替换真的生效）。
12. 版本迁移：手工构造 `v:0` 的记录，加载后升级到 `v:1`，内容与 `slots` 都正确。
13. **配方**：19 条配方逐条做出正确变体；每条都用一个"装满东西"的输入保险库跑一次，产物 payload 与输入逐格相同。
14. **升级套件**：81 方块满配上一键升级，逐块比对内容；套件不足时**整体拒绝**（不能升一半），
    且用前后快照断言"方块没变、套件数量没变"；套件分散在 3 个槽位（如 64+16+1）也能正确统计并跨槽扣除；
    跳级（铁档直接用钻石套件）拒绝；某块所在区块未加载时拒绝；对原版 `create:item_vault` 也生效。
15. **装置搬运**：3×3×9 物品族保险库装到火车/轴承装置上再卸下，内容逐格一致、多方块形状一致；
    搬运期间用漏斗往车上保险库里塞 64 个物品，卸下后逐格对得上。
16. **装置 NBT 大小**：同上场景，断言装置实体序列化后"每个保险库方块 ≤ 64 B"（引用式必须真的只存 uuid，
    这条防的是有人偷偷改回"复制内容"）。
17. **孤儿与 restore**：拆卸位置被挡住 → 记录变孤儿 → `/vaultlogistics restore <uuid>` 产出的保险库物品
    内容与拆卸前逐格一致；`/vaultlogistics gc` 能列出它而不是直接删。
18. **未完成搬运器的变体**：装配必须**失败**（不是装配成功但内容清空），用"装配前后内容物比对"断言。
19. **文件结构**：放一个空保险库 → 目录里**不产生**任何文件；塞入内容后才出现 `<uuid>.dat`；
    抽空后文件消失。写入过程中强杀 → 目标文件要么是旧内容要么是新内容（`.tmp` 不会被当成记录读）。
20. **坏档**：手工截断一个 `.dat` → 加载后该方块变空、日志有错、原文件被改名 `.broken-*` 且内容未丢。
21. **拆方块**：内容物**逐格掉出来**、记录被删除、掉落的保险库物品**不带任何 uuid/快照引用**；
    把空物品放回去是空库。**创造模式破坏**（`playerWillDestroy` 里 `isCreative()` 为真）只掉内容，
    **不掉方块物品**。
22. **中键两条路**：普通中键拿到的是**空**保险库（无 `VaultId`/快照标记）；**Ctrl+中键**生成
    `creative_snapshots/` 快照，**拆掉原件后**再用这件物品放下，内容仍能完整恢复，且新记录 uuid ≠ 快照 uuid；
    同一物品被 `/give` 复制后分别放下，两次都能拿到内容（快照不因放置而删除）。
23. **物品只带引用**：中键产出的物品里只有 `VaultId + CreativeSnapshot`，**不能**有 payload（否则中键复制会变成
    "把 48 MB 塞进物品栏"）。
24. **蓝图粘贴**：原件还在 → 粘出来是空库、原件内容不变；原件拆掉后再粘 → 内容**恢复**（接管）；
    原件在未加载区块里时粘贴 → 空库（宁可空，也不刷物）。
25. **变体矩阵（单测）**：`VaultVariantsTest` 7 条——正好 19 格、`iron_item` 不在里面、id 命名规则、
    tier-major 顺序、`byId` 往返、只有安山合金是 8:1、`kind` 与功能对应、倍率 1/2/3/5 且 `next()` 到顶（§10.6）。
26. **19 变体全扫（自检）**：逐个放下 → 变体/槽位/方块实体类型都对，19 个类型**互不相同**，物品 id 都是自己的；
    相邻的不同变体**不合并**；拆掉后侧车记录删干净；创造页强制重建后**正好 20 格**，第一格原版、
    其余与 `VaultVariants.ALL` 一一对应（§10.6）。
27. **坚固板（单测 + 自检）**：额度跨格共享、满额拒收、不可堆叠一件算 1、比较器按件数、读盘不超额度（§10.7）。
28. **黄铜（单测 + 自检）**：同种合并、异种占位、组件不同算不同种、饱和到 int 上限、读取真实数量、
    抽取一次最多一组、库存摘要能读到真实值、旧 `Items` 迁移、拆块大数额只掉一个超额堆叠（§10.7 / §10.8）。
29. **打包机卸货（自检）**：黄铜某个类型已有 200 件时仍能收一包 64 件（默认处理器会把这一格当满）；
    坚固板额度只剩 100 时一包 576 件**整包拒绝**、内容一个不变；64 件能收下且真的只加 64（§10.9）。
30. **卸货不丢件**：真实插入若有剩余（理论上不会）必须掉在方块旁并打 WARN，绝不静默丢弃（§10.9）。
31. **铜（单测 + 自检）**：容量、同种续槽、异种分槽、满槽拒收、只抽同种、存盘往返、
    拆块流体消失、铜没有物品能力（§10.10）。
32. **多方块能力覆盖（自检）**：3×3×2 物品保险库的能力视图 = 18 × 每方块槽位，写入最后一格能落到最后一个方块
    （防"长轴映射到 Y"那类位置 bug，§10.10）。
33. **铜的抽取顺序与合并显示（单测 + 自检）**：20k + 5k 抽 5k → 5k 那格先空、20k 那格不动；
    读出时同种合并成一条，容量 = 该种槽 + 空槽容量；整库为空显示一条（§10.11）。
34. **配方（自检）**：命名空间下正好 19 条配方；功能分支（普通保险库 + 2 铜板 → 铁铜）、金升级、
    下界合金各跑一次真实 `CraftingInput`；并断言"铁安山 + 2 铜板"**没有**配方（功能相互独立，§10.12）。
35. **装置搬运（自检）**：mount → 移除方块实体（不触发掉落）→ 通过 mounted 存储读写 → NBT 编码后**只有引用键**
    → 解码懒加载 → 放回方块并 unmount，物品与流体都逐项还原；方块必须是 `MOVABLE` 且关联到我们的类型（§10.13）。
36. **非玩家破坏（自检）**：`destroyBlock`（无玩家）后记录必须还在；带同一 uuid 的方块放回原坐标时
    必须按 `SAME_OWNER` 认领，1,000 mB 水原样回来（§10.14）。
37. **任何破坏掉内容（自检）**：非玩家破坏且坐标上没有重新出现保险库时，tick 末必须掉出 7 颗钻石并删记录（§10.15）。
38. **孤儿清理（自检）**：构造一条无方块、无装置引用的孤儿记录；`records list` 不误删，`records gc 0 force`
    删除成功（§10.16）。
39. **Sable 子层级（自检）**：用测试探针把某个坐标标记为子层级，同 uuid 的方块实体在那里 `ensureContents`
    必须读到原内容且不改写记录 owner；Sable 未安装时跳过（§10.17）。
40. **搬运不清理（自检）**：`clearContent()` 后内容仍在；`UPDATE_MOVE_BY_PISTON` 移除方块后记录仍在、
    内容不掉出也不删除（§10.17）。
41. **升级工具（自检）**：1×1 铁→金（内容保留、旧记录删除）、原版物品保险库→`gold_item_vault`、
    2 格长条整单升级；22 条配方含金套件合成（§10.18）。

### 10.2 P1 施工记录：侧车存储核心（2026-12-04）

**已落地**（`src/main/java/.../vault/data/`，配套 13 个 JUnit 测试全绿）：

| 类 | 职责 | 测试覆盖 |
| --- | --- | --- |
| `VaultKind` / `VaultTier` / `VaultOwner` | 功能类型 / 容量等级（倍率 1·2·3·5、`next()` 强制顺序）/ 归属坐标 | 间接 |
| `VaultRecord` | 一条记录 + 带 `v` 版本号的 codec；`slots` 是槽位权威值；payload 保持纯 NBT | 写读往返 |
| `VaultRecordIo` / `FileVaultRecordIo` | 每方块一文件、两级分桶、`.tmp` + 原子替换、坏档改名隔离 | 往返、空记录不落盘、抽空删文件、残留 `.tmp` 不算数、坏档隔离 |
| `VaultDataStore` | 缓存 + `claim` 归属判定（同坐标 / 复制 / 接管 / 给空库）+ 脏标记 + `flush` + 脏记录不许驱逐 | 归属四路 + 删除 + 驱逐保护 |

**跑法**：`.\gradlew.bat test`（第一次会自动配好 FML 的 junit 运行时，约 30 s）。

> ⚠️ **首次运行的坑（已遇到一次）**：全新 clone 后第一次跑 `gradlew test` 时，moddev 的
> `prepareNeoForgeTestFiles` 可能报
> `Failed to create MD5 hash for file 'build/moddev/junit/log4j2.xml' as it does not exist`。
> 这是插件首跑竞态，**再跑一次即好**；急的话用 `.\gradlew.bat test --no-configuration-cache`。
> 不要为此去改插件的任务输出声明。

**还没做（不在这次"先写测试"的范围里）**：

- 异步写盘线程（`VaultDataWriter`）——现在是同步 `flush`，P1 收尾时换掉；
- `VaultSummary`（护目镜摘要同步）——P5 前接上；
- 方块实体 / 19 个 BE 类型 / 能力 / `getCloneItemStack` / 装置适配器——这些需要世界，**必须用 gametest**，
  单测无法覆盖（所以 §10.1 的 8–11、19–22 现在只被"数据层那一半"覆盖了）。

### 10.3 P1 第一个变体已落地：`iron_andesite_vault`（2026-12-04）

**范围守住了**：`create:item_vault` 一个字没动（它是"铁 + 原版功能"那一格），我们只新增
`create_vault_logistics:iron_andesite_vault`（铁框 + 安山合金主体，20 组/方块，最长 3×3×24）。

落地清单：

| 层 | 文件 | 说明 |
| --- | --- | --- |
| 变体 | `vault/VaultFunction`、`VaultVariant`、`VaultVariants` | 功能 × 等级 → id / 槽位 / 最大长宽比 |
| 注册 | `vault/registry/AllVaults` | 方块 + 物品 + **独立 BE 类型**（联通只按类型判定） |
| 方块 | `vault/block/VaultBlock` | 覆写放置对齐、`onRemove`（内容进掉落物 + 删记录）、`getCloneItemStack`（带 `VaultId`） |
| 物品 | `vault/block/VaultBlockItem` | 剔除连接 NBT，保留 `VaultId`/`Payload` |
| 方块实体 | `vault/blockentity/VaultBlockEntity` | 真实库存只在内存；区块只写 `VaultId`；`getMaxLength` 安山 8:1；能力/打包机/`applyInventoryToBlock` |
| 能力 | `vault/registry/VaultCapabilities` | 按 BE 类型注册 `ItemHandler.BLOCK` |
| Create 集成 | `vault/registry/VaultCompat` | `InventoryIdentifier`（打包机可见）；**装置搬运先 `UNMOVABLE`**（§8.2 的静默清空问题） |
| 客户端 | `vault/client/VaultCTBehaviour`、`VaultClientSetup` | 连接纹理，几何照抄原版；用 `ModelEvent.ModifyBakingResult` 套 `CTModel` |
| 资源 | 12 张贴图 + 方块模型 + blockstate + 物品模型 + 中英语言 + 空战利品表 + 镐标签 | 贴图/模型**从原版复制并改名**，路径 `block/vault/iron_andesite_vault/*`，方便替换 |
| 自检 | `vault/selftest/VaultSelfTest` | `gradlew runServer -PvvSelfTest=true`，跑完自动关服 |

**自检实跑记录（v1.11，用户 2026-12-04 补"创造破坏不掉方块"后重跑）**：

```text
[selftest] using position BlockPos{x=32, y=84, z=-64}
[selftest] record ok: uuid=aa6ca435-84b5-4427-ab4b-998e44d199cc payloadKeys=2
[selftest] creative snapshot: uuid=c0b71c32-4280-4606-820a-b060aa9ce2b5
[selftest] PASS
```

链路（与用户最终定的语义一致）：

1. 放置 → 塞 5 颗钻石 → `flush` → 从**侧车记录**读出 5 颗；
2. **生存破坏**：5 颗钻石**逐格掉出来**，记录被**删除**，掉落的保险库物品**不带任何引用**；
3. **创造破坏**（`setDropBlockItem(false)`，即 `playerWillDestroy` 里 `isCreative()` 为真）：
   只掉 5 颗钻石，**不掉方块物品**；
4. 把空物品放回去 → 空库（证明不是"物品带内容"）；
5. 再装满 → 调服务端的 `writePickBlockData`（Ctrl+中键走的就是它）：生成快照文件，物品只带快照 uuid；
6. **把原件拆掉**（记录删除）→ 用这件物品放下 → 5 颗钻石完整恢复，且新记录 uuid ≠ 快照 uuid。

> ⚠️ **Ctrl+中键本身没法在无头服务器上自检**：它依赖客户端按键（`Screen.hasControlDown()`）与客户端发包。
> 自检验的是服务端那半边（`writePickBlockData` + 放置复制）。整条客户端链路需要 `runClient` 手测：
> 普通中键应得到空库；Ctrl+中键应得到带快照的物品，且拆掉原件后放下仍完整。

磁盘佐证：自检结束后 `run/world/data/create_vault_logistics/minecraft_overworld/` 下**只剩**
`creative_snapshots/<xx>/<uuid>.dat` 这类快照文件——普通记录按设计删掉、空库不落盘。

**三个踩到的坑（已写进实现）**：

1. **Registrate 不在可解析的 maven 上**（`maven.createmod.net` 返回 404）。凡是签名里暴露 Registrate 类型的 Create API
   都用不了，除非把 jar 塞进 `libs/`。所以：装置搬运注册推迟（先用 `UNMOVABLE`）。
2. **`LevelResource` 没有 `DATA`**：vanilla 的 `data/` 目录得用 `getWorldPath(LevelResource.ROOT).resolve("data")`。
3. **连接纹理的模型 key 不是模型路径**（v1.13 修）：`ModelEvent.ModifyBakingResult` 的 key 是
   `BlockModelShaper.stateToModelLocation(方块id, state)`，形如 `create_vault_logistics:iron_andesite_vault#axis=z,large=false`。
   一开始按 `block/iron_andesite_vault` 去匹配 ⇒ 一个都没命中 ⇒ "能连、但纹理不连"。
   现在直接复用 Create 的 `ModelSwapper.getAllBlockStateModelLocations(block)`，并在命中数为 0 时打 WARN。

**这一版还不做的（按计划留在后面）**：

- 护目镜摘要 / tooltip / 自有创造页（现在临时挂在 Create 的"基础"页；用户 2026-12-04 明确说这两样可以不做，
  原版保险库也没有，等以后写 Ponder 一起做）；
- 装置搬运（`UNMOVABLE`）、打包机之外的 Create 集成；
- 剩下 18 个变体、配方、升级套件、异步写盘。

### 10.4 大保险库：合并 + 2×2/3×3 一次性放置（2026-12-04）

**合并**：**用自己的分区器**（`VaultMultiblockPartitioner`，2026-12-04 用户实测后重写；原因见 §10.5）。
仍然靠我们自己的覆盖点接进 Create 的骨架：

- `VaultBlockEntity#getMaxLength(Axis, int)` 返回 `width × variant.maxLengthFactor()` —— 安山合金因此是 **3×3×24**，
  其它功能类型仍是 3×3×9；`getMaxWidth()` 沿用父类的 3；
- 每个变体一个独立 `BlockEntityType`，所以不会和 `create:item_vault` 或其它档次串在一起（§2.3）；
- `removeController` / `notifyMultiUpdated` 用我们自己的 `VaultBlock.isVault`，否则 `large` 状态不会更新。

**一次性放置**：`VaultBlockItem#place` 之后调自己的 `tryMultiPlace`（父类那份是 private 且只认原版方块）。
几何计算抽成静态方法 `computeMultiPlaceTargets(level, pos, face, stack)`，逐条对齐 Create 的规则：
被点的是我们的保险库、截面宽 ≥2、点击面沿长轴、正好落在端面那一层、目标格可替换；
**额外加一条**：`controller.getHeight() >= controller.getMaxLength(axis, width)` 时不再铺
（否则超出 24 长的那一层连不进去，会变成一个独立单方块，玩家一脸问号）。
数量校验与原版一致：非创造时 `stack.getCount() >= 目标格数` 才铺，并且逐块 `BlockItem.place`、静音播放。

**自检新增的断言（`-PvvSelfTest=true`，实跑 PASS）**：

- 摆一块 3×3×2 → `ConnectivityHandler.formMulti` 后 controller 是 `width=3, length=2`；
- `controller.getMaxLength(Axis.Z, 3) == 24`（安山合金特性）；
- 端面外一格调用 `computeMultiPlaceTargets` → 9 个目标，且都在同一层；
- **真实流程**（先放第一块再补满）：在端面放一块后再算 → 8 个目标；
- 宽度 1 的单方块 → 目标为空（和原版一致，2×2/3×3 需要玩家先手动搭出截面）。

> 自检覆盖的是"合并 + 几何计算"；**真正调 `place` 铺方块的循环需要 `runClient` 手测**
> （它依赖玩家与 `BlockPlaceContext`，无头服务器上没法造）。

**仍然保留的已知限制**：一次性放置只在已有的 2×2/3×3 截面上补层；把 1 宽聊胜于无地扩成 2×2 仍需手动
（这是 Create 原版保险库的行为，我们保持一致）。

### 10.5 自研多方块分区器（2026-12-04，修"奇怪的重组"）

**用户报告**：拆一个 3×3×24，从一端上排中间挖 4 格后，整个保险库以很奇怪的方式重新组合；
期望是 `3×3×20 + 2×2×4 + 4×(1×1×4)`。

**复现**（自检 §10.1 新增场景）：确实复现——主体 3×3×20 和 2×2×4 都对，但剩下的 16 格**散成了 16 个单方块**。

**根因**：Create 的 `ConnectivityHandler.formMulti` 是"从每个部件出发、各自能长多长"的软贪心，
且带增量状态（部件可能已经属于某个成型体）。它不会先做全局的"最大长方体"切分，所以 1 宽长条
在成型邻居旁边抢不到位置，只能退化成 1×1×1。

**改法（无 mixin）**：覆盖 `VaultBlockEntity#updateConnectivity`，改调 `VaultMultiblockPartitioner`：

1. 从起点做 6 邻接 BFS，收集**同方块、同轴向**的整个连通块
   （必须同轴向：Create 的合并也要求 `getMainConnectionAxis` 一致，否则会出现横着插进去的怪块）；
2. 重复：在剩余格子里枚举（角点 × 宽度 1..3 × 沿该轴），能长多长算多长，
   **先比截面（宽 3 > 2 > 1），同截面再比长度**，取最优的长方体划走
   （用户 2026-12-04 明确：任何时候都截面最大优先，否则玩家加方块时截面会被"降级"成细长条，大保险库不好控）；
3. 对每个长方体：设 controller（最小角）、宽、长，逐块 `notifyMultiUpdated()`（`large` 状态 + 能力失效）。

**结果**（自检断言，实跑 PASS）：

```text
[selftest] breakdown: blocks=212 shapes={w3xl20=1, w2xl4=1, w1xl4=4} covered=212
[selftest] width-priority: blocks=21 shapes={w2xl3=1, w3xl1=1}
```

第二条是专门钉"截面优先"的回归场景：一层 3×3 + 后面 2×2×3 的形状，
截面优先得到 `3×3×1 + 2×2×3`；如果按体积优先，会变成 `2×2×4 + 5 个单格`——两者结果不同，所以这条测试能锁住策略。

**配套的两处**：

- **扳手**：分区器会在下一 tick 自动重排，所以扳手拆开后必须"这一次别重组"——
  `VaultBlock#onWrenched` 先给所有部件打 `suppressReformOnce()`，`updateConnectivity` 看到标记就跳过一次；
  否则扳手等于白点（拆完自动拼回去）。
- **自检卫生**：自检世界是持久化的，之前失败会留下方块污染连通块；`checkMultiblock` / `checkBreakdown`
  现在先 `clearRegion` 再搭。

**还没被自检覆盖的**：扳手那条（需要玩家/`UseOnContext`），必须 `runClient` 手测"竖直面右键拆开 → 不会自动拼回"。

---

### 10.6 P1 收尾：19 个变体 + 自有创造页（2026-12-04）

> 后续：黄铜/坚固板在 v1.17、铜在 v1.20（§10.10）都换成了各自的专属存储，这一节的"临时物品槽"已全部退役。

**范围**：`create:item_vault` 仍然一个字没动；我们注册矩阵里剩下的 **19 个**
（铁档 4 + 金档 5 + 钻石档 5 + 下界合金档 5）。

落地清单：

| 层 | 文件 | 说明 |
| --- | --- | --- |
| 变体表 | `vault/VaultVariants` | `ALL` 由 `VaultTier × VaultFunction` 循环生成（跳过 iron/item），tier-major；`byId` 反查 |
| 注册 | `vault/registry/AllVaults` | 19 方块 + 19 物品 + 19 BE 类型，一个 `static` 循环；`blockEntityType/block/item(variant)` 走 Map |
| 能力 | `vault/registry/VaultCapabilities` | 19 个类型逐个注册 `ItemHandler.BLOCK` |
| Create 集成 | `vault/registry/VaultCompat` | 19 个方块的 `InventoryIdentifier` + `UNMOVABLE` |
| 创造页 | `vault/registry/VaultCreativeTab` | `create_vault_logistics:vault_logistics`，原版 + 19 = 20 格（§7.7） |
| 资源 | `tools/gen_vault_assets.py` + `art/base/` | 228 张贴图 + 19 套 JSON + 中英语言 + 镐标签（§6.2） |
| 测试 | `VaultSelfTest` / `VaultVariantsTest` | 19 变体扫描 + 7 条矩阵单测 |

**自检实跑**（`gradlew runServer -PvvSelfTest=true`）：

```text
[selftest] breakdown: blocks=212 shapes={w1xl4=4, w2xl4=1, w3xl20=1} covered=212
[selftest] width-priority: blocks=21 shapes={w2xl3=1, w3xl1=1}
[selftest] variant sweep: 19 variants, 19 distinct block entity types, slots 20-100
[selftest] creative tab: 20 stacks, first=create:item_vault
[selftest] PASS
```

**单测**：`.\gradlew.bat test` → `VaultDataStoreTest` 13 条 + `VaultVariantsTest` 7 条，**20 条全绿**。

**这一版故意没做的（按阶段划分）**：

- 铜的每方块流体槽（P3）、黄铜的类型表（P2）、坚固板的计件额度（P2）——**这三个功能现在暂用物品槽**
  （槽位数 = `vaultCapacity × 倍率`）。所以"铁框铜保险库"现在当物品箱是能用的，但**流体语义还没接**；
  这是刻意的中间态：先把 19 个方块、19 个 BE 类型、创造页、资源全部铺通，再一种一种替换存储；
- 19 条配方 / 升级套件 / 战利品表（P4）、引用式装置搬运（P4，现在 `UNMOVABLE`）、tooltip / 护目镜（P5）；
- 异步写盘与 `/vaultlogistics` 命令（P1 尾巴）。

**需要你在 `runClient` 里看一眼的**：

1. 创造页出现第 3 个 Create 系标签页（在"基础""调色板"之后），**20 格**：原版 + 铁/金/钻石/下界合金各档；
2. 19 个方块的贴图颜色分得开（等级看边框、功能看主体），连接纹理正常；
3. 随便挑两档贴一起**不合并**（例如铁框安山 vs 金框安山），同一变体 3×3 仍能拼、安山仍能拉到 24 长；
4. 铜 / 黄铜 / 坚固板当时**还是物品箱**——后来黄铜是类型表、坚固板是计件额度（v1.17）、铜是流体槽（v1.20）。

---

### 10.7 P2 落地：坚固板计件 + 黄铜类型表（2026-12-04）

**新增一层**：`vault/storage`，把"内容物怎么存"从方块实体里拆出来：

| 类 | 职责 |
| --- | --- |
| `VaultStorage` | 抽象基类（继承 `ItemStackHandler`，只为满足父类签名）：`usedUnits/capacityUnits` → `comparatorLevel`、`save/load`、`dropContents`、`clearAll`、`insertStacked` |
| `ItemSlotStorage` | item / andesite（以及 P3 之前的铜）：一格一组，`Items` 稀疏 NBT |
| `SturdyStorage` | 坚固板：额度跨格共享、一件算 1、满额拒收、按件数出比较器 |
| `BrassStorage` | 黄铜：类型表、同种合并、饱和到 int 上限、对外一次最多一组、`Types` 格式 + 旧 `Items` 迁移 |
| `VaultStorages` | 变体 → 实现（P3 只改这一处 + 能力注册） |

**容量口径落地**：`VaultVariant.slotsPerBlock()` 现在按功能返回 槽位 / 额度 / 种类
（`BRASS = 倍率`、`STURDY = 400 × 倍率`、item/andesite/铜仍是 `vaultCapacity × 倍率`）；
另外加了 `sturdyBudget()` / `brassTypes()` / `fluidCapacityMb()`（P3 用）。

**方块实体没变胖**：`VaultBlockEntity` 只把原来的匿名 `ItemStackHandler` 换成 `VaultStorage`，
内容变化统一走一个 `onStorageChanged()`（加载/掉落期间屏蔽）；比较器改由 `VaultBlock#getAnalogOutputSignal`
调 `comparatorLevel()`，按"所有方块的已用单位 / 总单位"算（物品槽仍是格数占比，和原版一致）。

**自检新增（`-PvvSelfTest=true`，实跑 PASS）**：

```text
[selftest] variant sweep: 19 variants, 19 distinct block entity types, slots 20-2000
[selftest] sturdy: budget 1200 exact, comparator 15 -> 7 after 640 extracted
[selftest] sturdy: 560 items dropped on break, record deleted
[selftest] brass: view=150 real count, extract<=64, 2/2 types, comparator 15
[selftest] brass: 100,000 diamonds dropped as a single oversized stack
[selftest] PASS
```

覆盖的点（都是"错了就赔数据/刷物"的）：

- 坚固板：1100 → 再塞 200 只收 100 → 满额一件不收 → 比较器 15 → 落盘读回 1200 → 抽 640 后比较器 7
  → 拆块掉 560 件、记录删；
- 黄铜：100 + 50 合并成 150、第二种占位、第三种拒收、读取真实数量（150）、一次最多抽 64、落盘读回 86 / 3、
  比较器按 2/2 种给 15、拆块按类型掉；
- 黄铜大数额：100,000 个钻石拆块时只掉 **1 个超额堆叠**、总数不丢。

**单测**：`SturdyStorageTest` 7 条 + `BrassStorageTest` 9 条（含"读盘不会超额度""旧 Items payload 迁移"），
全仓 **36 条全绿**。

**踩到的坑（自检不是"写完就能跑"）**：

1. `ItemStack#save(provider, tag)` 是**返回**新 tag 的，只往传进去的 `CompoundTag` 里写是空的 ——
   黄铜第一次存盘得到 `Item:{}`，读回来数量全是 0。`SturdyStorage`/`ItemSlotStorage` 走
   `ItemStackHandler#serializeNBT`（它用的是返回值），所以没暴露。
2. 无头服务器没有玩家，只有出生点所在区块是 **entity-ticking**；在几十格外的区域 `Block.popResource`
   确实把实体加进了世界（`addFreshEntity` 返回 true），但 `getEntitiesOfClass` / `getAll()` 都查不到
   （`EntitySectionStorage` 只遍历 accessible 的区块段）。所以"要验掉落物"的场景必须贴着出生点摆，
   这条写进了 `itemsNear` 的注释。

**这一版没做的**：铜的流体槽（P3）、配方与升级套件（P4）、tooltip / 护目镜（P5）、异步写盘（P1 尾巴）。

---

### 10.8 黄铜改为"读取真实数量"（2026-12-04）

**动机**：黄铜一格能存到 `Integer.MAX_VALUE`，但 `IItemHandler` 视图封顶一组时，Create 的库存摘要
（股票机 / 工厂面板）只会读到 64——玩家想取 100 组圆石时数字不对，每次取完还得关掉界面重开才刷新。
用户要求按 **Create Specialized Infinite Vaults** 的做法：**展示真实数量，抽取仍然一次一组**。

**改动**（`BrassStorage`，两处）：

| 方法 | v1.17 | v1.18 |
| --- | --- | --- |
| `getStackInSlot` | `min(amount, 最大堆叠)` | **`amount`（真实数量）** |
| `getSlotLimit` | 64 | **`Integer.MAX_VALUE`** |
| `extractItem` | 最多一组 | 不变（最多一组） |

`insertItem` / 比较器 / 存盘 / 掉落策略都不变。

**为什么这样是对的**（查了 Create 的读取路径与一个同行的实现）：

- Create 的 `InventorySummary.add(ItemStack)` 用 `stack.getCount()`，用 `BigItemStack`（int，`INF = 10^9`）
  存数量，并显式处理"视图堆叠超过最大堆叠"的情况 → 真实数量能被正确计入；
- `ItemHelper.extract` 每次只问 `min(剩余请求, slotStack.getMaxStackSize())` = 一组，
  所以"读得多"不会导致一次搬走一千万；
- 同类模组 **Create Specialized Infinite Vaults**（CurseForge，1.21.1 NeoForge）就是
  `getStackInSlot` 返回真实数量 + `extractItem` 封顶一组 + `getSlotLimit` = 上限，并宣称支持
  Stock Link / Packager / Funnel / Chute——说明这条路在 Create 生态里走得通。

**自检**（`-PvvSelfTest=true`）新增的断言：

```text
[selftest] brass: view=150 real count, extract<=64, 2/2 types, comparator 15
```

- 模拟库存摘要的算法（逐槽 `getCount()` 按物品累加）必须读到 **150**，不是 64；
- 抽走 64 之后，视图必须立刻变成 **86**（不用重开界面），而抽取本身仍是一次一组。

**单测**：`BrassStorageTest` 从 9 条增到 10 条（新增"读取真实数量但抽取一组"），全仓 **37 条全绿**。

**已知边界（都不阻塞）**：

- 读写不对称：`getStackInSlot` 说 100 万，`extractItem` 一次只给一组——这是刻意的，与同行一致；
  代价是第三方模组若做"读出来 → 归一化到 64 → 写回"，会被截断（任何超大堆叠都有这个风险）。
- Create 的 `InventorySummary` 里 `totalCount` / 每项 `count` 是 `int`，接近 10 亿时相加理论上会溢出；
  `BigItemStack` 有 `INF` 饱和但不是所有路径都饱和——真要堆到 10 亿，显示可能变成无限/异常，
  这是上游的边界，不是我们的存储问题。

---

### 10.9 打包机卸货的两个 bug（2026-12-04）

**用户报告**：

1. 黄铜里放了草方块之后，打包机送**草方块包裹**进不去（其他物品未测）；
2. 坚固板 400 额度、已用 300，一包 9 组（576 件）本应收不下，实际却收下了，**多出来的 476 件被丢掉**。

**根因**：Create 的 `DefaultUnpackingHandler` 在 simulate 阶段按"每格最多 `min(物品最大堆叠, getSlotLimit)`"估算：

- **黄铜**：格子里已经有 ≥64 个时，`slotLimit - getStackInSlot().getCount()` 变成负数 → 认为这格没空间 →
  整包拒收（而且因为槽上限被当成 64，哪怕只有 10 个，也只能再收 54 个）；
- **坚固板**：额度是**跨格**的，simulate 只数"每个空槽放一叠"，根本不知道总额度只剩 100 件；
  simulate 放行后，真实插入被 `insertItemStacked` 截断，而它的返回值被 Create 直接丢弃 → **丢件**。

**修法**：用公开 API `UnpackingHandler.REGISTRY` 给黄铜/坚固板（8 个方块）注册自研处理器
`VaultUnpackingHandler`（**零 mixin**）：

- 坚固板 simulate：`Σ包裹件数 ≤ Σ额度 − Σ已用`（格数 == 额度 ⇒ 这条就是充要条件）；
- 黄铜 simulate：按类型表规划——同种加进还有空间的类型，否则占一个空类型位，两个都没有就整包拒绝；
- 真实插入万一还有剩余（理论上不会），**掉在方块旁**并打 WARN，绝不静默丢；
- 物品槽 / 铜不注册，继续用默认处理器（它们的槽 ≤64，默认逻辑本来就正确）。

**自检**（`-PvvSelfTest=true`）：

```text
[selftest] unpack: brass 200->264 grass (over one stack), sturdy 576 rejected / 64 accepted
```

覆盖：黄铜已有 200 个草方块仍能收 64 个；第二种物品能占空类型位、第三种被拒；坚固板 9 组**整包拒绝且内容不变**；
64 件能收下且真的只加 64。另外断言了 `UnpackingHandler.REGISTRY` 对黄铜/坚固板返回的确实是我们的处理器
（注册生效），以及拒收时坚固板内容一件没变（不丢件）。

**仍然存在的限制（符合 Create 语义）**：包裹卸货是"整包全进或全不进"，所以额度只剩 100 时一包 576 件会
**整包卡住**，而不是部分收下——和"容器满了"一样，玩家需要先清出空间。

---

### 10.10 P3 落地：铜 = 每方块一个流体槽（2026-12-04）

**实现**：

- `CopperStorage implements IFluidHandler`（同时继承 `VaultStorage`，复用"变更通知 / 比较器单位 / 落盘 / 掉落"骨架）：
  每方块 1 个槽，容量 `fluidCapacityMb()` = 20,000 × 倍率（20k / 40k / 60k / 100k mB）；
  同种（`FluidStack.isSameFluidSameComponents`）才能续，异种必须换空槽；存盘 `{Fluid:{...}}`；
  **拆方块流体直接消失**（用户 2026-12-04 口径）；比较器按 mB 填充比例。
- `CombinedFluidVaultHandler`：`getTanks() = 方块数`；`fill` 先"同种续槽"、再"第一个空槽"；
  `drain(resource)` 只抽同种，`drain(int)` 按槽顺序抽任意。这就是"多种流体自动分槽"的来源。
- `VaultBlockEntity`：新增 `fluidCapability`（与 `itemCapability` 同构：controller 拼装、非 controller 转发），
  暴露 `getFluidHandlerForSide()`；铜不再暴露物品能力，`getInvId()` 返回 null。
- 注册：`VaultCapabilities` 对铜注册 `FluidHandler.BLOCK`（其余仍 `ItemHandler.BLOCK`）；
  `VaultCompat` 不再给铜注册打包机库存标识（流体没有物品库存）。
- 容量口径：`VaultVariant.slotsPerBlock()` 对铜 = 1（槽数）；`VaultStorages` 对铜创建
  `CopperStorage(fluidCapacityMb())`。P2 及以前铜用过物品槽，旧记录读进来就是空罐（开发期存档，无所谓）。

**顺带修掉一个 P1 的潜伏 bug**：多方块能力拼装的位置映射写成了
`alongZ ? worldPosition.offset(xOffset, yOffset, zOffset) : ...`，把**长轴映射到了 Y**。
单方块时完全看不出来；3 长以上的多方块只有第一块会被拼进能力视图（物品、流体、比较器、`parts()` 全都受影响）。
已改成 Create 原版的 `alongZ ? offset(xOffset, zOffset, yOffset) : ...`，并在自检里加了回归：
"3×3×2 物品保险库的能力视图 = 18 × 每方块槽位，且往最后一格写能落到最后一个方块"。

**自检**（`-PvvSelfTest=true`）：

```text
[selftest] copper: water 25k (tanks 20k+5k), lava 30k -> 20k, drain 5k water + 20k lava, comparator 5
```

覆盖：3 方块铁档（3 × 20,000）；水 25,000 分两槽（20k + 5k）；岩浆 30,000 只进空槽 20,000；
抽水只动水；`drain(lava)` 只抽岩浆；比较器 5；落盘读回 15,000；拆中间块 → 记录删除、无流体容器掉落、
剩下的水从 20,000 变 15,000（中间那 5,000 直接消失）。另外断言了铜**没有**物品能力、**有**多方块流体能力。

**单测**：`CopperStorageTest` 6 条（容量、异种拒、只抽同种、simulate 不改状态、存盘往返、多方块分槽），
全仓 **43 条全绿**。

**这一版没做的**：P4 的配方 / 升级套件 / 装置搬运，P5 的 tooltip / 护目镜。

---

### 10.11 铜的抽取顺序与合并显示（2026-12-04）

**用户反馈**：用流体打包机从 20 B + 6 B 的铜库里取 16 B，实际从第一格扣，剩 4 B + 6 B；希望
① 优先抽存量最少的槽（让余量集中），② 对外显示时同种流体合并成一条（方便 Jade 看总量）。

**改法**（`CombinedFluidVaultHandler`）：

- `drain(resource)`：把同种槽按存量**升序**排序后依次抽——20 + 6 取 16 会先清空 6、再从 20 拿 10，
  剩 10 集中在一格；`drain(int)` 先按槽顺序挑第一种非空流体，再按同样规则抽。
- 读出（`getTanks` / `getFluidInTank` / `getTankCapacity`）：**同种合并成一条**。
  数量 = 该种总量；容量 = "装着该种的槽 + 空槽"的容量之和，所以 `容量 − 数量` 正好是"还能再装多少这种流体"。
  整库为空时返回一条空条目（容量 = 整库容量），Jade 显示为一条。
- 写入（`fill`）不变：仍是"同种续槽 → 第一个空槽"。

**为什么能这么改**：`IFluidHandler` 的 `fill` / `drain` 本来就是**整个 handler 粒度**的，按槽索引只是"读"
（显示、容量估算），所以合并读视图不会让管道/打包机按错误的槽操作；容量按"该种能占用的槽"算，
`容量 − 数量` 与 `fill` 的实际可接收量一致。

#### 10.11.1 Jade 流体条按"该流体自己的槽"显示（2026-12-08）

**用户反馈**：3 个 20 B 槽分别装 20 B 熔岩、17 B 奶、20 B 巧克力时，Jade 显示成
`熔岩 20B/60B`、`奶 17B/60B`、`巧克力 20B/60B`，会让玩家误以为每种流体都还能再装 60 B。

**改法**（`VaultJadePlugin` / `FluidBarSummary`）：

- 每种流体的 Jade 条只合并**装着该流体的槽**：数量 = 这些槽的总量，容量 = 这些槽的容量和；
- 空槽单独一条：容量 = 所有空槽的容量和，Jade 显示为灰色的"空 40B"；
- 例：20 B 水 + 5 B 水 + 20 B 空 + 20 B 空 → `水 25B/40B`、`空 40B`；
- 这不改变流体能力视图：`CombinedFluidVaultHandler` 仍按"该种 + 空槽"报告可占用容量，供管道/打包机
  判断还能接收多少；Jade 只改玩家看到的展示，避免误导。

**自检 / 单测**：

- 自检：3 方块铁档，水 25,000（合并显示一条 25,000/60,000，内部 20k + 5k）→ 抽 5,000 →
  **第二格被清空、第一格仍 20,000**（合并显示 20,000/60,000）→ 岩浆 30,000 进两个空槽
  （合并显示两条：水 20k/20k、岩浆 30k/40k）→ 抽掉岩浆 → 水 20,000/60,000、比较器 5 →
  拆 controller → 20,000 直接消失、无流体容器掉落。
- 单测：`CopperStorageTest` 增到 9 条（合并视图、最小优先抽取、`drain(any)` 先按槽序选流体再最小优先）。

**一个需要解释的显示语义**：合并显示里的"容量"是**该种流体最多能占多少**；同时装两种流体时，
两条的容量都会包含空槽容量，所以两条相加可能大于整库容量——这是"共享空容量"必然的结果，不是 bug。

---

### 10.12 P4 上半：19 条配方 + 解锁进度（2026-12-04）

**用户口径（v1.23 更正）**：五种功能是**相互独立的分支**——功能配方中间永远是**普通保险库**
（`create:item_vault`），功能之间不能互相转换；金/钻石 = 围一圈金锭/钻石；下界合金 = 1 个锭 + 1 个钻石档保险库；
**功能升级不提供升级工具**（不同功能的容量语义不兼容）。

**落地**：`tools/gen_vault_recipes.py` 生成 **19 条纯 JSON 配方 + 19 个解锁进度**：

- 功能分支 4 条（`item_vault + 2 板`），id 形如 `convert_iron_item_to_copper`；
- 金升级 5 条、钻石升级 5 条（8 个围一圈，功能保留），id 形如 `upgrade_iron_sturdy_to_gold`；
- 下界合金 5 条（无序 2 件），id 形如 `upgrade_diamond_brass_to_netherite`。

合计 19 条，与 19 个新方块一一对应。全部是普通 `minecraft:crafting_shaped` / `crafting_shapeless`：
**零自定义配方类、零 payload 迁移**（保险库物品永远是空的，内容在侧车记录里）。

**自检**（`-PvvSelfTest=true`）：

```text
[selftest] recipes: 19 loaded, function branch / gold / netherite all craft correctly
```

- 断言命名空间下正好 19 条配方（少了 = 有 JSON 没加载，多了 = 有重复 id / 旧方案残留）；
- 真的用 `CraftingInput` 跑合成：铜板 / **普通保险库** / 铜板 → `iron_copper_vault`；
  8 金锭围住铁坚固板 → `gold_sturdy_vault`；钻石黄铜 + 下界合金锭 → `netherite_brass_vault`；
- **负向断言**：`铁安山合金 + 2 铜板` 必须找不到配方（功能之间相互独立）。

**没做的**：升级套件（用户只要求配方，§7.6 暂缓）；装置搬运（P4 剩余）；战利品表/标签沿用已有。

---

### 10.13 P4 收尾：装置/火车引用式搬运（2026-12-04）

**目标**（用户 2026-12-04）：保险库变成动态结构时不丢引用；在装置上也能被机械手/压路机当库存、
被动力钻/动力锯写入、通过移动式物品/流体接口出货。

**实现**（`vault/compat/mounted/`）：

| 类 | 职责 |
| --- | --- |
| `VaultMountedStorages` | 用 `CreateRegistrate.mountedItemStorage/mountedFluidStorage` 注册两个类型；common setup 里把 19 个方块关联过去 |
| `VaultMountedItemStorageType` | 装配时拿到方块实体，直接接管它的 `VaultStorage`（**引用**，不复制） |
| `VaultMountedFluidStorageType` | 同上，铜专用，接管 `CopperStorage` |
| `VaultMountedItemStorage` / `VaultMountedFluidStorage` | 委托给 `VaultStorage` / `IFluidHandler`；NBT 只有 `dimension + uuid + variant`；世界重载后按 uuid 懒加载记录 |

- 方块从 `ContraptionMovementSetting.UNMOVABLE` 改为 **`MOVABLE`**；同时新增
  `data/create/tags/create/mounted_item_storage_type/fuel_blacklist.json` 把 `create_vault_logistics:vault`
  加进燃料黑名单（否则火车会把保险库里的钻石当煤烧）。
- **Registrate 依赖**：Create 的类型注册入口是 `CreateRegistrate.mountedItemStorage(...)`，必须用 Registrate。
  Create 把它作为 jar-in-jar 内嵌（`META-INF/jarjar/Registrate-MC1.21-1.3.0+67.jar`），我们取出放进 `libs/`
  并声明 **compileOnly**：编译期可解析，运行时由 Create 提供，**不会进我们的 jar**（PLAN §10.3 的 maven 不可达仍然成立）。
  这也是同类模组 Create Specialized Infinite Vaults 的做法。
- **不实现 `SyncedMountedStorage`**：Create 在发往客户端的装置 NBT 里只序列化同步存储，所以客户端看不到我们、
  也就没有"客户端误写"；物品/流体的读写全在服务端，和 Create 自己的保险库一致。

**自检**（`-PvvSelfTest=true`）：

```text
[selftest] mounted storage: item + fluid contents survive mount/unmount by reference
```

- 模拟 Create 的装配顺序：`mount` → `removeBlockEntity` + 放空气（不触发 `onRemove` 掉落）→ 通过 mounted 存储
  写入 → **编码成 NBT 再解码**；
- 断言编码后的 NBT **只有** `dimension/type/uuid/variant` 四个键（内容一个字不进装置 NBT），解码后能按 uuid
  懒加载回 5 颗钻石；
- 断言方块已关联到我们的类型、且 `ContraptionMovementSetting` 是 `MOVABLE`；
- 拆下来时把方块放回、`unmount`，物品（5 钻石 + 3 绿宝石）和流体（5,000 → 8,000 mB）都要还原。

**风险与边界**（写清楚，不吹）：

- 自检覆盖的是"装配/拆卸的存储链路"，**没有**在无头环境里真的造一个 `Contraption` 实体并推着跑；
  机械手/钻头/移动式接口在装置上的实际表现需要 `runClient` 实测。
- **Create Aeronautics / Sable 物理结构未适配**：它不在我们的开发依赖里，API 未知；如果它复用的是 Create 的
  contraption 存储管理器，那么理论上自动生效；如果它有自己的一套物理结构方块存储，则不支持。
  在没有它的 jar 可测之前，不对这个模组做兼容承诺。
- 装置被摧毁时记录留在盘上（`owner` 指向旧坐标）→ 成为孤儿记录，内容不会静默丢；
  以后 `/vaultlogistics restore` 可以救回。

---

### 10.14 活塞搬运丢流体的修复（2026-12-04）

**现象**（用户复现，带 `[vv]` 日志）：两个相邻铜保险库（20,000 mB 水 + 2,250 mB 药水）用机械活塞推/拉，
第一次拉回药水消失、第二次拉回原地掉出一个保险库方块，药水又恢复；稳定复现。

**日志证据**：

```text
[vv] mountFluid pos=(-19,-60,59) uuid=b4c2... amount=2000
[vv] onRemove pos=(-19,-60,59) uuid=738b... mounted=false dropItem=false used=10000 new=air
[vv] dropOnBreak pos=(-19,-60,59) uuid=738b... used=10000 mounted=false
```

- 装置放置（`Contraption.addBlocksToWorld`）的顺序是
  `world.destroyBlock(targetPos, true)` → `setBlock` → `loadWithComponents` → `storage.unmount`；
- 目标位置如果还立着一个旧保险库，`destroyBlock` 会走我们的 `onRemove` → `dropOnBreak`：
  **掉内容 + `clearAll()` + 删侧车记录**；引用式搬运的 mounted storage 可能正引用同一份记录/存储对象，
  于是流体被清空；下一次循环又用 `Block.popResource` 掉出一个方块（`dropBlockItem` 默认 true）；
- 铜的流体本来就不会掉出来，所以表现为"药水凭空消失"。

**修复**：

1. 新增 `playerBroke` 标志：只有 `VaultBlock.playerWillDestroy`（玩家真正破坏，含创造模式）才置真；
   玩家破坏立即结算；非玩家破坏**延迟到同一 tick 末**决定（装置放回同 uuid 方块 → 保留；否则按普通容器掉内容，§10.15）。
2. `dropBlockItem` 默认改为 **false**，只有玩家生存破坏才置 true；装置/活塞/命令替换不再"凭空掉方块"。
3. 新增自检：非玩家 `destroyBlock` → 记录仍在 → 同 uuid 方块放回 → 1,000 mB 水还在。

```text
[selftest] non-player destruction keeps the record; same-uuid block reclaims it
```

**副作用（可接受）**：爆炸、`/setblock`、第三方破坏等非玩家摧毁不再把内容掉到地上，记录留在盘上成为孤儿，
以后可用 `/vaultlogistics restore` 救回；这是"绝不静默丢"的保守方向。

**仍待观察**：日志显示活塞在推/拉过程中会短暂出现"旧方块还在原位、装置又放了一份"的重叠窗口
（`onRemove ... mounted=false`），本修复让它不再造成数据损失和方块掉落；如果仍能看到重复方块，
再按 §8.2 的引用链继续查 Create 活塞的 `removeBlocksFromWorld` 偏移。

---

### 10.15 任何破坏都像普通容器掉内容（2026-12-04）

**用户口径**：任何形式的方块破坏都要把内容掉出来，包括爆炸、动态结构被破坏（例如活塞推到基岩里）；
只有"装置搬走"不能掉，否则会复制。

**做法**：`VaultDrops` 延迟队列，在 `ServerTickEvent.Post` 结算：

| 结算时坐标上是什么 | 处理 |
| --- | --- |
| 保险库方块（装置把同 uuid 的方块放回来了） | 跳过：内容已由新方块认领，不能再掉 |
| 空气 / 别的方块（爆炸、命令、真的被毁） | 从侧车记录加载内容 → `dropContents` → `delete` 记录 |

- 玩家破坏仍走立即结算（`playerBroke`），不受影响；
- 铜的流体没有物品形态，破坏时记录删除、流体消失——和"拆掉一个流体罐"一致；
- 这样 `Contraption.addBlocksToWorld` 的 `destroyBlock` 不会误伤被搬运的方块，而爆炸/命令又能正常掉内容。

**自检**：

```text
[selftest] non-player destruction keeps the record; same-uuid block reclaims it
[selftest] non-player destruction drops contents like a normal container
```

**边界**：如果装置实体被直接丢弃（不经过 `addBlocksToWorld`），Create 自己就不会把方块放回世界，
我们的记录会留在盘上成为孤儿（内容可恢复，但不会自动掉成物品）；这种情况下没有安全的通用钩子
（区块卸载和实体移除走同一批事件），先按"不静默丢"处理。

---

### 10.16 孤儿记录清理命令（2026-12-04）

**孤儿从哪来**：`EMPTY_DUPLICATE`（认领时原件区块不可确认）、跨维度搬运留下的源记录、
装置实体被丢弃（不经过 `addBlocksToWorld`）、装配矿车物品丢失等。记录留在盘上不会自己消失，需要人工清理。

**命令**（`/vaultlogistics records ...`，权限 2 才能删/恢复）：

| 命令 | 作用 |
| --- | --- |
| `list` | 列出当前维度所有记录：短 uuid、kind/tier、slots、owner 坐标、年龄、payload 大小、状态 |
| `orphans [days]` | 只列候选孤儿（默认 0 天） |
| `delete <uuid>` | 明确删除一条 |
| `restore <uuid> <variant>` | 在玩家前方（被挡则头顶上方 2 格）放一个带内容的新保险库，成功后删除原记录 |
| `gc [days] [force]` | 清理候选孤儿：默认只删空记录；`force` 才删有内容的；默认 7 天 |

**状态判定**（`statusOf`）：

| 状态 | 条件 | GC 是否处理 |
| --- | --- | --- |
| `LIVE` | owner 坐标加载、方块在、uuid 一致 | 否 |
| `MOUNTED` | 被**已加载**的装置实体的 mounted storage 引用 | 否 |
| `ORPHAN` | 坐标加载、没有匹配方块、没有被装置引用 | 是（空记录默认删，有内容要 `force`） |
| `UNKNOWN` | owner 区块未加载 | **永不** |
| `OTHER_DIM` | 记录属于别的维度 | 否（到那个维度执行） |

**安全边界（写进类注释）**：装配矿车物品放在箱子/背包里时，世界上没有实体可查，扫描不到引用；
所以 `gc` 默认只删空记录，有内容的必须显式 `force`。`restore` 要求 `record.slots == variant.slotsPerBlock()`，
避免把不同槽位布局的 payload 灌进错误的存储。

**自检**（`-PvvSelfTest=true`）：

```text
[selftest] records command: list ran, gc removed the orphan record
```

构造一条孤儿记录（拿掉 BE 再放空气、不走 `onRemove`），跑 `records list` 确认不误删，再跑
`records gc 0 force` 确认记录被删除。`restore` 需要玩家上下文，留给实机手测。

---

### 10.17 Sable 物理结构软兼容（2026-12-04）

**现象**（用户实测，安装 Sable 2.0.6 + Create Aeronautics 1.3.3）：保险库被物理装配成 SubLevel 时内容丢失。

**原因**（日志 + 字节码确认）：Sable 的 `SubLevelAssemblyHelper.moveBlocks` 在移走方块前会调用
`Clearable.tryClear(be)`；`ItemVaultBlockEntity`/我们的 BE 实现了 `Clearable`，于是
`clearContent()` → `storage.clearAll()`，**内容在搬运一开始就被清空并落盘成空记录**。
随后 `LevelChunk.setBlockState(oldPos, air, true)` 以 `isMoving=true` 触发 `onRemove`，
我们的破坏逻辑还会再走一次掉落/延迟结算。日志里源位置 `onRemove ... used=0` 就是被 `tryClear` 清过的证据。
另外，方块实体在 plot 坐标重建时如果按普通逻辑接管记录，owner 会被改到 plot 坐标，方块化回主世界时
plot 区块不可确认 → `EMPTY_DUPLICATE`，是第二层风险。

**实现**：

| 文件 | 作用 |
| --- | --- |
| `VaultSubLevelCompat` | 入口：`ModList.isLoaded("sable")` 才动态加载探针，不硬依赖 Sable |
| `SableSubLevelProbe` | 直连 `SubLevelContainer.getContainer(server)` → `inBounds(pos)` → `getPlot(chunk)` → `getSubLevel() != null && !isRemoved()` |
| `SubLevelProbe` | 隔离接口，Sable 不在时相关类完全不解析 |

- `ensureContents` 在 `isSubLevel` 为真时**只读引用**：按 uuid 取记录、**不认领、不改 owner**；
- 记录 owner 在子层级/plot 里而方块回到主世界时，用 `ClaimSource.MOVE` 直接接管（含 plot 已 removed 的情况）；
- **`clearContent()` 改为空实现**：Sable 的 `tryClear` 不能再清我们的侧车内容；
- **`onRemove` 在 `isMoving=true` 时直接返回**：活塞/物理结构搬走方块不是破坏，不触发掉落或延迟结算；
- `gradle`：`compileOnly("maven.modrinth:sable:2.0.6+mc1.21.1")` + `libs/sable-companion-common-1.21.1-1.6.0.jar`
  （Sable 的内嵌 companion，未单独发布）；运行时由用户安装的 Sable 提供，不进我们的 jar。

**自检**（`-PvvSelfTest=true`，带测试探针模拟 plot 坐标）：

```text
[selftest] Sable sub-level vault keeps its record by reference
[selftest] moving a vault keeps its contents (no clear, no drop)
[selftest] PASS
```

- 用同 uuid 在"plot 坐标"重建一个方块实体，探针标记该坐标属于子层级，`ensureContents` 必须读到 5 颗钻石，
  且原记录 owner 不能被改写；Sable 未安装时该检查自动跳过。
- `clearContent()` 后内容必须还在；以 `UPDATE_MOVE_BY_PISTON` 移除方块后记录必须还在、内容不得掉出或删除。

**边界**：Sable 的 SubLevel **复制/蓝图**（同一份 uuid 出现多份）仍会共享记录；这是引用式的固有限制，
后续可以按 §8.2.2 的引用索引做"复制即快照"。实机的物理装配/拆分还需用户复测。

---

### 10.18 升级工具落地（2026-12-04）

**物品**：`gold_vault_upgrade_kit` / `diamond_vault_upgrade_kit` / `netherite_vault_upgrade_kit`，
注册在 `AllVaults.ITEMS`，创造页排在 20 个保险库之后（共 23 格）。
三张手绘贴图已放入 `textures/item/`，模型 `layer0` 指向 `create_vault_logistics:item/<id>`（v1.31）。

**配方**（`tools/gen_vault_recipes.py` 生成，共 22 条配方 + 22 个解锁进度）：

| 套件 | 配方 |
| --- | --- |
| 金 | 8 × `minecraft:gold_ingot` 围 1 × `minecraft:iron_ingot` |
| 钻石 | 8 × `minecraft:diamond` 围 1 × `minecraft:gold_ingot` |
| 下界合金 | 1 × `minecraft:netherite_ingot` + 1 × `minecraft:diamond`（无序） |

**行为**（`VaultUpgradeKitItem.useOn`）：

- 右键任意我方保险库或原版 `create:item_vault`，从 controller 读 `axis/width/height`，枚举整个多方块；
- 预检：档位必须正好低一档（最高档有专门提示）、所有方块同档同功能且区块已加载、
  **背包（主背包 + 副手）里该套件总数 ≥ 方块数**；
- 逐块把旧内容复制成新变体的存储（物品槽/黄铜类型/坚固板额度/铜流体都走各自的存储），
  先为每块写一条**新记录并 flush**，再静默换方块（`VaultUpgradeGuard` 跳过 `onRemove` 掉落），
  最后删旧记录；
- 成功后从背包跨槽扣 N 个套件、放铁砧音效、动作栏提示；失败（预检/异常）不掉任何东西；
  换块中途抛异常会反向回滚已换方块（旧记录保留），新记录删除；
- 原版 `create:item_vault` 走"先复制、清空原 BE、移除 BE、放新方块"的路径，不会被 Create 的
  `onRemove` 再掉一份。

**自检**（`-PvvSelfTest=true`）：

```text
[selftest] upgrade kit: iron -> gold with contents, vanilla -> gold_item
```

1×1 铁安山合金 → 金安山合金（5 颗钻石保留、旧记录删除）；原版物品保险库 → `gold_item_vault`
（3 块金锭保留）；2 格长条一次升完且两块内容各自保留。22 条配方（含金套件合成）也一起验证。

**未做/边界**：贴图为占位；套件没有 tooltip；`Process` 被强杀时无法跨 N 个文件做事务，
可能出现部分升级（两段内容都完好，对剩下那段再点一次即可），这一点沿用 §7.6 的说明。

---

### 10.19 按色板重新上色 19 套保险库贴图（2026-12-04）

**输入**（用户提供）：

- `art/colors/color2.png`：4 列 × 8 行，列 = 铁 / 金 / 钻石 / 下界合金；第一列是原版边框色；
- `art/colors/color1.png`：5 列 × 12 行，列 = 物品 / 安山合金 / 铜 / 黄铜 / 坚固板；第一列是原版主体色；
- `art/colors/vanilla/raw/vault_<face>_<size>.png`：原版 Create 6.0.10 的 12 张保险库图
  （front/side/top/bottom × small/medium/large）。

**方法**：原版 12 张图合计只有 20 个不透明颜色，恰好是 8 个边框色 + 12 个主体色；
换色按**行号一一对应**（第 i 亮的边框像素 → 目标列第 i 亮；主体同理），所以高光/阴影/接缝全部保留，
不是整图糊一层色，也不再用旧的 HSV 蒙版（那会把部分抗锯齿像素分错类）。

**产出**：

- `assets/create_vault_logistics/textures/block/vault/<variant>/<face>_<size>.png`：19 × 12 = **228 张**；
- 19 个 blockstate / 方块模型 / 物品模型 / 空战利品表、`mineable/pickaxe` 标签、合并后的 lang；
- `art/colors/recolored_variants_preview.png`：19 个变体的 front_small 预览（4× 最近邻）；
- `art/colors/recolor_mapping.md`：输入/映射说明。

**验证**：脚本对 19 个变体逐一检查，生成的每个不透明像素都落在"该变体对应的边框调色板 ∪ 主体调色板"内
（0 个越界色）；`gradlew build` 绿、自检 PASS、jar 内 228 张贴图。

**边界**：套件物品贴图仍借用原版锭；保险库这套是"原版形状 + 用户色板"的正式过渡版，
等手绘素材到位时把 12 张底图替换后重跑脚本即可。
**色差修正**：`color1.png` / `color2.png` 的**第一列已替换为精确的原版 20 色**
（8 边框 + 12 主体），所以铁框变体的边框、`*_item` 变体的主体与原版逐像素一致；
其余列保持用户配色不变。

---

### 10.20 复制语义：复制件必须空库（2026-12-04）

**用户口径**：任何复制方式都不能复制内部引用，复制件只能是一个空的新保险库；只有"移动"才保留内容。

**实现**：

1. **主世界复制**（蓝图、结构方块、Schematicannon、`/setblock` 粘贴）：
   `claimRawNbt` 只在"原方块已经不在"时接管；原方块还在 → `EMPTY_DUPLICATE` 空库。
   正常情况下复制时原方块一定还在，所以复制件空；"先拆再贴"按移动处理。
2. **Sable 子层级复制**：
   - BE NBT 额外保存 `SubLevelId`；`write` 时按实际所在 SubLevel 写入（复制件会带着源 SubLevel 的 UUID）；
   - 如果在子层级里发现 `SubLevelId` 与实际 SubLevel UUID 不一致 → 这是复制件 → 建空记录；
   - 从子层级方块化回主世界：`SubLevelId` 存在且源 SubLevel 已不存在 → 明确的 MOVE，接管内容；
     源 SubLevel 还活着 → 复制件，空库。
3. **装置（Create contraption）**：引用式 mounted storage 走 `MOVE`/`replaceContents`，不受影响；
   拆卸到新坐标时旧的侧车记录会在 unmount 后删除，不会留垃圾。
4. **自检**：

```text
[selftest] main-world copied vault starts empty
[selftest] Sable sub-level vault keeps its record by reference; copies start empty
```

**边界**：

- "先拆原件、再把它的 NBT 贴到别处"在数据结构上就是一个 MOVE，会保留内容；真正的"复制"（原方块仍在）
  一律空库。
- Sable 的 **split/merge** 如果改变了 SubLevel UUID，会按复制件处理（空库）；如果实测发现拆分应该保留，
  再单独为 split 加标记。
- **Ctrl+中键**的创造快照是"把内容复制到新记录"，不是共享引用，仍然有内容；如果这也算"复制"，
  需要另外说一声改成空。

---

## 11. 决策记录与剩余待定

### 11.1 已定（用户 2026-12-04 拍板，不再讨论）

1. 坚固板 = **计件制**（10 个圆石算 10，10 本不同的书也算 10）：每方块 400/800/1200/2000 **件**的总额度。
2. 黄铜每种 = `Integer.MAX_VALUE`；铜每方块 1 槽 = 20,000–100,000 mB。
3. 尺寸：只有安山合金 8:1（最大 3×3×24），其余 3:1（最大 3×3×9）。
4. 铁 + 原版 = 复用 `create:item_vault`，只注册 19 个方块。
5. **内容物持久化 = 侧车存储（全家族）**，区块只留 `VaultId + 摘要`（§4.8）。
6. **拆方块 = 内容物逐格掉出来 + 删除记录**，掉落的保险库物品是**空的**（不带任何引用）；
   **创造模式破坏不掉方块本身**（只掉内容）；铜的流体直接消失。
7. **配方**：`create:item_vault` + 2 个材料 = 对应功能（铁档）；围一圈材料 = 升容量；**下界合金只要 1 个锭、无模板、工作台直做**；必须按顺序升（§7.1–7.3）。
8. **升级套件**：右键整个多方块**整单**升级（19 个方块全换，N = 方块数），保留内容、按 N 消耗套件；
   数量不足/跳级/区块未加载 → **一个方块都不动、一个套件都不扣**，只出提示（§7.6）。
9. **创造模式标签页单开一页**，放在 Create 的两个页之后，含原版保险库 + 我们的 19 个（§7.7）。
10. **装置搬运 = 引用式**：不 mixin，用公开的 `MountedItemStorageType` / `MountedFluidStorageType` 注册 +
    自写 `MountedItemStorage` / `MountedFluidStorage`；装置里只存 `VaultId`，漏斗/机械手通过适配器直接读写记录（§8.2）。
    19 种变体全覆盖（item/andesite/sturdy/brass/copper）。
11. **文件结构 = 每方块一条记录、一条一个文件**（`saves/<world>/data/create_vault_logistics/<dim>/<uuid前2位>/<uuid>.dat`）；
    空记录不落盘、不建索引、原子替换写入、坏档改名保留（§4.9）。**不用精妙背包那种"全局单文件"**，因为我们的单条记录大一个量级，写放大不可接受。
    地址按**方块**分配，不按多方块（§4.11.4）。
12. **复制件语义**（用户 2026-12-04 定）：**普通中键 = 干净的空保险库**；**Ctrl+中键 = 带快照的物品**——
    客户端拦下 Ctrl+中键，服务端**当场**把内容存到 `creative_snapshots/`，物品只带快照 uuid；
    放下时从快照复制成新记录（快照保留，可重复复制）。拆方块不掉带内容的物品；蓝图/结构方块只在原件确认拆掉时
    接管，否则空库（防刷物）；装置搬运接管，不复制（§4.11.1–4.11.3）。
13. **黄铜拆块的大数额**（v1.17 定的工程口径）：≤64 组按组掉；超过就掉一个"超额堆叠"（数量 = 真实值，
    拾取时原版会自己拆成多组）——**数量不丢**，也不会一次刷出几十万个掉落物把服务器拖死（§10.7）。
14. **黄铜对外读取真实数量、抽取一次最多一组**（v1.18，用户 2026-12-04 定）：库存摘要/股票机/工厂面板
    读到的就是真实数量；抽取仍然封顶一组，避免超大 ItemStack 漏给别的模组。`getSlotLimit` =
    种类上限（§10.8）。参照 Create Specialized Infinite Vaults 的做法。
15. **黄铜/坚固板的打包机卸货用自己的 `UnpackingHandler`**（v1.19）：Create 默认处理器读不懂"一格超过一组"
    与"跨格额度"，会拒收或丢件；我们按真实语义做 simulate，**整包放不下就拒收**（不部分收、不丢），
    物品槽/铜继续用默认处理器（§10.9）。
16. **铜 = 每方块 1 个流体槽**（v1.20）：容量 20k/40k/60k/100k mB；同种续槽、异种自动分槽；
    拆方块流体直接消失；比较器按 mB 填充比例；铜**不暴露物品能力**、不进打包机库存标识（§10.10）。
17. **铜的抽取与显示**（v1.21）：同种流体**先抽存量最少的槽**（余量集中）；对外**同种合并成一条**，
    容量 = 该种槽 + 空槽的容量之和（Jade 等工具看到的是总量/可占用容量，§10.11）。
18. **配方方案**（v1.23，用户 2026-12-04 定）：五种功能是**相互独立的分支**——功能配方中间永远是
    **普通保险库** `create:item_vault`，功能之间不能互相转换；金/钻石 = 围 8 个锭/钻石（功能保留）；
    下界合金 = 1 锭 + 1 个钻石档保险库（无序）；纯 JSON 共 **19 条** + 解锁进度；不保内容（物品本来空）；
    **功能升级不提供升级工具**（§7.1 / §10.12）。
19. **装置/火车搬运 = 引用式**（v1.24，用户 2026-12-04 要求）：装置 NBT 只存 `dimension + uuid + variant`，
    装配接管方块实体的存储、拆卸写回；物品 + 流体都支持；方块 `MOVABLE`，并加进 Create 的燃料黑名单。
    Registrate 仅 compileOnly（从 Create 的 jar-in-jar 取，§10.13）。
20. **破坏语义**（v1.25）：玩家破坏立即掉内容并删记录；装置/活塞等非玩家破坏延迟到 tick 末判断，
    装置把同 uuid 方块放回则保留，否则按普通容器掉内容（v1.26 §10.15）；`dropBlockItem` 默认 false（§10.14）。
21. **任何破坏都掉内容**（v1.26，用户 2026-12-04 定）：爆炸、命令、动态结构被毁同样掉内容，
    但"装置搬走"不能掉；用 `VaultDrops` 在 tick 末按坐标上是否重新出现保险库区分（§10.15）。
22. **孤儿记录清理**（v1.27）：提供 `list/orphans/delete/restore/gc`；`gc` 默认只删空记录、有内容要 `force`，
    `unknown/mounted/其它维度` 永不自动删；装配矿车物品在箱子里时扫描不到引用，必须人工确认（§10.16）。
23. **Sable 软兼容**（v1.28）：物理结构里的方块只读引用记录、不认领；从子层级回主世界时按子层级 owner 接管。
    Sable 仅 compileOnly，运行时不在则相关类不加载（§10.17）。
24. **升级工具**（v1.29，用户 2026-12-04 定）：3 个套件，右键整个多方块一次升级；档位必须正好低一档；
    数量数**整个背包**（满配 216 块，一叠 64 装不下）；内容逐块迁移、旧记录最后删；套件贴图暂借原版锭（§7.6 / §10.18）。
25. **保险库贴图**（v1.30）：原版 12 张图 + 用户 `color1/color2` 色板逐行换色，产出 228 张（§6.2 / §10.19）；
    调色只改 `art/colors/color1.png` / `color2.png` 后重跑脚本。
26. **复制语义**（v1.32，用户 2026-12-04 定）：任何复制件（蓝图/结构方块/Schematic/Sable 子层级复制）都是空库，
    不共享引用；只有移动才保留内容；Sable 用 `SubLevelId` 区分复制与搬出（§10.20）。
27. **容量配置**（v1.33）：与 Create 原版一致，已有方块以 NBT `Size` 为准，`vaultCapacity` 变更不迁移旧库；
    调小不截断，调大只影响新方块；升级工具显式换容量（§7.5）。

### 11.2 仍需要你拍板（都不阻塞 P1/P4）

1. ~~**套件配方**（§7.6 表：4 个材料 + 1 坚固板）~~ → v1.31 已按用户模板配方定稿（8 金 + 铁 / 8 钻石 + 金 / 下界合金 + 钻石）。
2. **名字**：英文 `Create: Vault Logistics`；中文我暂定「机械动力：多元保险库」。要不要换（万象 / 多样 / 变体）？

另外两条低优先级、可随时改的：升级材料数量（金/钻石现定 8 个）、是否做 Ponder。

### 11.3 已明确"暂时不做"的（用户 2026-12-04）

- **tooltip / 护目镜摘要**：原版保险库也没有这两样，先不做；等以后写 Ponder 时一起做。
  在那之前，`/vaultlogistics stats` 之类的调试命令足够排查。

---

## 附录 A：本文档的"实测/未实测"标记

| 结论 | 状态 |
| --- | --- |
| Create 6.0.10 的容量/尺寸/联通/能力/CT/装置等实现细节（§2） | **已核对源码**（解包 `-sources.jar`） |
| 依赖解析、构建、metadata 展开（§0.2） | **已实测**（`gradlew build` 绿，jar 4.5 KB） |
| Create 作为必须前置在运行期生效 | **已实测**（`gradlew runServer` → `Done (10.674s)!`，create 6.0.10 与本模组同时加载） |
| 19 个 BE 类型可行、CT 注册入口可用、`MountedItemStorageType.REGISTRY` 可用 | 源码层面确认，**待 P1 运行期验证** |
| 侧车存储（§4.8）的架构与语义 | **核心已实现并通过 13 个单测（§10.2）**；方块/能力/装置侧未接 |
| 文件结构与交互契约（§4.9/§4.10） | 文件层（分桶/原子替换/坏档隔离/空记录不落盘）**已实现并测过**；交互契约待 gametest |
| "区块 NBT 恒定在 ~64 B/方块" | **未实测**，P1 验收项（§10.1 第 8 条） |
| 装置搬运不注册 = 内容静默销毁（§8.2） | **已核对源码**（`Contraption.java:1050-1060`、`FallbackMountedStorage.isValid`、`MountedFluidStorageType` 无兜底） |
| 引用式搬运可行（公开 API、客户端不同步、拆卸先 load 后 unmount） | **已核对源码**（`MountedItemStorageType.REGISTRY`、`MountedStorageManager.write(clientPacket)`、`Contraption.java:1182-1200`） |
| 精妙背包的实际存储方式（全局 `sophisticatedbackpacks.dat` + uuid + 去重） | **已核对公开资料**（社区帖 / issue #1525 / changelog，§4.9.1 有链接） |
| 配方/套件/创造页（§7） | **已定设计，未实现**；P4 落地 |
| 性能数字（§4.7） | **未实测**，P5 出数字 |
| 贴图流水线（§6.2） | **未实现**，P5 落地 |

## 附录 B：Create 6.0.10 源码索引（本方案引用的全部位置）

| 主题 | 文件 | 行 |
| --- | --- | --- |
| 方块 | `content/logistics/vault/ItemVaultBlock.java` | 37, 54-69, 80-95, 97-107, 109-111, 159-161 |
| 方块实体 | `content/logistics/vault/ItemVaultBlockEntity.java` | 42, 56, 69-80, 224-242, 327-331, 338-380, 382-412, 390-398 |
| 物品 | `content/logistics/vault/ItemVaultItem.java` | 28, 34-41, 43-60, 62-137 |
| CT | `content/logistics/vault/ItemVaultCTBehaviour.java` + `AllSpriteShifts.java`（`vault(...)`） | 18-71 |
| 注册示例 | `AllBlocks.java` | 1833-1848 |
| 装置存储 | `content/logistics/vault/ItemVaultMountedStorage.java` / `AllMountedStorageTypes.java` | 23-59 |
| 打包机标识 | `content/logistics/packager/AllInventoryIdentifiers.java` | 52-55 |
| 联通算法 | `api/connectivity/ConnectivityHandler.java` | 33-110, 147-278 |
| 装置移动判定 | `impl/contraption/BlockMovementChecksImpl.java` | 326 |
| 原版配方 | `foundation/data/recipe/CreateStandardRecipeGen.java` | 669 |
| 配置 | `infrastructure/config/Server.java`（`vaultCapacity`） | `i(20, 1, 2048, ...)` |
| CT 注册入口 | `foundation/data/CreateRegistrate.java` | 287-317 |
| 装置装配查搬运器 | `content/contraptions/MountedStorageManager.java` | 174-190 |
| 装置拆方块（先删 BE，抑制掉落） | `content/contraptions/Contraption.java` | 1050-1060 |
| 装置拆卸：先 load BE 再 unmount | `content/contraptions/Contraption.java` | 1182-1200 |
| 拆卸被挡时 `dropResources(state, pos, null)` | `content/contraptions/Contraption.java` | 1130-1140 |
| 装置存储只在 `SyncedMountedStorage` 时发给客户端 | `content/contraptions/MountedStorageManager.java` | 310-322 |
| 通用搬运兜底（只认 ItemStackHandler） | `impl/contraption/storage/FallbackMountedStorage.java` | `isValid` |
| 禁止搬运的公开开关 | `api/contraption/ContraptionMovementSetting.java` | 37 |
| Create 的创造页 | `AllCreativeModeTabs.java` | 64, 72 |
| 创造页排序实现（含 `withTabsBefore` 语义） | NeoForge `common/CreativeModeTabRegistry.java` | 191-223 |


---

## 12. v1.34 坚固板存档去重（2026-12-05）

**问题**：坚固板是"只数件数、不看类型"的存储，旧实现用 2,000 个槽位的 `ItemStackHandler` 保存；
2,000 本**相同**的复杂 NBT 书会占 2,000 个槽、写成 2,000 份完整 NBT，文件巨大。

**实现**（`SturdyStorage`）：

- 运行时仍是普通槽位视图，保证 Create 管道/打包机的 `IItemHandler` 语义不变；
- 存档时按 `ItemStack.isSameItemSameComponents` 聚合为 `Entries: [{Item, Count}]`，
  相同 item+components 只写一份 NBT；
- 读档时按 `getMaxStackSize()` 重新展开到槽位；旧 `Items[{Slot, Item}]` 格式仍可读；
- 掉落也先聚合再 `dropStack`，相同的 2,000 本书不会变成 2,000 个实体；
- 不同 components 的物品绝不合并（单测覆盖）。

**结果**：

- 2,000 本相同复杂书：旧格式 2,000 份 NBT → 新格式 1 份 + Count=2000；
- 2,000 件**不同**复杂物品：仍要 2,000 份 NBT，这是 AE2 Omni Cells 也没有绕开的字节数；
- 单测 50 条、自检 PASS。

**未做**：运行时 map + 虚拟槽位（只省内存/类型数，不减少唯一 NBT，风险大于收益）；
若以后要省 2,000 个槽位引用，可在此基础上再做。


---

## 13. v1.35 每个 controller 的物品模板表（2026-12-05）

**范围**：只做每个多方块 controller 一张模板表，不做全存档全局表。

**数据**：

- `world/data/create_vault_logistics/templates/<controller-record-uuid>.dat`
- 同名 `.dat.bak` 是上一代备份；
- 记录 payload 不再内联同一份 Item NBT，而是
  `{TemplateTable: uuid, Templates: [{Template: id, Count: n}]}`；
- 表里 `Templates: [{Id, Item}]` 每个唯一 `item+components` 一份。

**写入/恢复**：

1. `VaultBlockEntity.persistContents()` 在 flush 时把 sturdy 的 `Entries` 交给 controller 表
   `intern`，同一份复杂 NBT 只进表一次；
2. `VaultDataStores.flushAll()` 先 flush 模板表，再 flush 引用它的记录；
3. 表文件原子写：`.dat.tmp` → 旧 `.dat` 复制成 `.dat.bak` → 原子替换；
4. 读取时当前 `.dat` 损坏就回退 `.dat.bak`；从备份恢复的表会重新写回当前文件，
   且不会用损坏内容覆盖 `.bak`；
5. 找不到模板时保留 `Template` 引用并告警，不静默删除记录。

**查找成本**：`intern` 用哈希桶 + `isSameItemAndComponents` 精确比较，O(1) 平均；
分配发生在 flush 的唯一物品上，不在 `insertItem` 的每件物品上。

**自检/单测**：

- 55 条单测：模板去重、不同 components 不合并、表 save/load、encode/decode、损坏回退 `.bak`；
- 端到端自检断言记录确实被模板编码、表文件存在、第二次新增模板后 `.bak` 存在；PASS。

**未做/边界**：

- 模板表没有自动 GC：controller 升级/拆分会留下旧表，后续需要 `/vaultlogistics` 扫描或手动清理；
- 只保留一代 `.bak`；最新一代模板若在写当前文件后、下一次备份前损坏，仍可能丢失引用；
- 跨维度表目录是全局的（controller UUID 全局唯一），但记录仍按维度存放；
- 全局（跨 controller）模板表未做。


---

## 14. v1.36 缺失模组物品的占位物（2026-12-05）

**问题**：记录里保存的是 item id + components；卸载模组后 id 解析失败，
旧逻辑会在反序列化时静默跳过，内容等于丢失。

**兜底**：新增隐藏物品 `create_vault_logistics:missing_item`（不放进创造页）。

- 未知 ItemStack 的**原始完整 NBT** 存进占位物的
  `CustomData.Original`（id + components，count 固定 1）；
- 物品槽/旧 `Items` 格式：占位物 count = 原 stack count，`PreserveCount=true`；
- Sturdy 的 `Entries`、黄铜类型表、模板表：占位物 count=1，数量由
  `Count` / `Amount` / 外层引用表达，`PreserveCount=false`；
- 模组回来后，存储加载时 `resolve` 会把占位物还原成原物品；解析失败继续保留占位物；
- `ItemSlotStorage` / `SturdyStorage` 旧 `Items` 在交给 `ItemStackHandler` 前先改写，
  避免原版 handler 静默丢未知 id；
- 模板表里的未知模板同样以占位物保存，记录引用不变。

**自检/单测**：60 条单测，覆盖未知 id 占位、已知 id 还原、旧 Items 改写、
Sturdy Count 保留、模板表占位；构建/自检 PASS。

**边界**：

- 已经被玩家/管道取出的占位物，不会因为服务器运行中装载模组而自动变回原物品；
  需要重新加载/再次经过存储加载路径（或以后再加扫描命令）。
- 占位物本身是普通物品，可被管道/玩家搬运；它的 `Original` 数据必须一起保留。
- 如果原 NBT 的 components 也损坏，占位物只能保留原始字节，无法还原成可用物品。


---

## 14.1 缺失模组流体的兜底（v1.37）

**问题**：铜保险库只存 {@code FluidStack}；fluid id 解析失败时 `FluidStack.parseOptional` 给空，旧代码会静默把槽清空。

**做法**：不注册新流体，用一个**带 CustomData 的水 FluidStack** 作为占位载体：

```text
CustomData.Original: { id: "removed_mod:fluid", amount: 1, components: {...} }
```

- 占位流体保留原数量；水只是载体，真实身份在 CustomData；
- 铜槽加载时 `MissingFluidHelper.parseOrPlaceholder`，未知 fluid 改成占位水；
- 模组回来后 `resolve` 把占位水还原成原流体和原 components；
- 普通水/已知流体不受影响；占位水的 components 非空，所以不会和真水 `isSameFluidSameComponents` 合并；
- 拆铜方块仍然按既定语义让流体消失（不尝试把流体变成物品）。

**测试**：64 条单测，新增未知流体占位、已知流体还原、CopperStorage 保存/重载、真实水不受影响。

**边界**：

- 占位水被管道抽走后就是带 CustomData 的水；离开铜槽后没有自动还原路径；
- 如果以后要更"像流体的占位物"，可以注册专用 `missing_fluid` + 颜色/贴图；当前水载体是为了不引入新流体注册和渲染。


---

## 15. v1.38 坚固板紧凑 IItemHandler（2026-12-05）

**问题**：坚固板每方块对外暴露 budget 个槽（400–2000）。3×3×9 下界合金 = 162,000 槽。
Jade、Create 打包机、仓库管理员（Stock Keeper）、Stock Ticker、AE2 Storage Bus 等
按 `getSlots()` 全扫的消费者会随容量线性变慢。存档去重只影响磁盘，不影响运行时槽数。

**实现**：

- `SturdyStorage` 的权威数据改为 `Entry(item+components, count)` 列表；
- 对外 `getSlots() = 类型数 + (未满 ? 1 : 0)`，**每种物品一个槽 + 一个空槽**；
- `getStackInSlot` 返回真实总数量（可超过 64）；`extractItem` 一次最多一组，和 Brass 一样；
- 内部仍是 400–2000 件的总额度，`usedUnits/capacityUnits` 语义不变；
- 空槽用于接收新类型；额度满时没有空槽；
- `VaultBlockEntity` 对 STURDY 使用新的 `SturdyCombinedItemHandler`（可变长度组合），
  外面仍包一层 `VersionedInventoryWrapper`（让打包机/仓库管理员的版本缓存继续生效），
  不再用要求等长的 `SameSizeCombinedInvWrapper`；
- 存档格式不变（`Entries: [{Item, Count}]`），旧 `Items` 格式继续读。

**效果**：

- 2000 件同种物品：从 2000 槽降到 **1 槽 + 1 空槽**；
- 2000 种不同物品：仍然是 2000 槽（类型数上限），但这是真实类型数；
- Jade/打包机/Stock Keeper 扫描量从"预算槽数"降到"类型数 + 1"。

**验证**：66 条单测（紧凑槽、组合 handler、原有预算/去重/模板/缺失物品），自检 PASS。

**边界**：

- `getSlots()` 是动态的；某些第三方模组若缓存了槽号，插入/取出后槽号可能移动；
- `getStackInSlot` 的数量可能 >64（与黄铜一致），按 64 假设的第三方模组需要验证；
- Create 打包机/仓库管理员按每次查询重新读槽，已在本模组自检覆盖打包机卸货；
- 组合 handler 的槽号会随各部件类型数变化。


---

## 16. v1.39 保险库物品描述（2026-12-05）

**需求**：给 19 个本模组保险库物品和原版 `create:item_vault` 加 Create 风格的 Shift 描述。

**实现**：

- 描述文案在 `VaultTooltips`：
  - item：`每个保险库可以存放 %s 组物品。`
  - andesite：`类似物品保险库，但是可以连接得更长。`
  - copper：`每个保险库可以存放一种流体最多 %s B，适合混合存储流体。`
  - brass：`每个保险库可以存放 %s 种物品，每种物品都可以存几乎无限多。适合存放大量相同物品。`
  - sturdy：`每个保险库可以存放 %s 件任意物品，适合存储大量不同的不可堆叠物品。`
- X 来自 `VaultVariant` 的每方块数值：item/andesite 组数、copper mB、brass 类型数、sturdy 件数；
- 原版 `create:item_vault` 的 X 来自 Create 服务端配置 `vaultCapacity`；
- 客户端 `VaultTooltipEvents` 用 Create 的 `ItemDescription.Builder` +
  `FontHelper.Palette.STANDARD_CREATE` 生成提示，和护目镜等 Create 物品一致：
  平时显示“按住 Shift 查看描述”，按住 Shift 才展开摘要；
- 遵守 Create 客户端 `tooltips` 开关；不装 Create 客户端类不会在服务端加载。

**重点标记（v1.40）**：摘要用 Create 的 `_..._` 高亮语法：

- item：`_X 组_`
- andesite：改为“类似物品保险库，每个保险库可以存放 _X 组_ 物品，但是可以连接得_更长_。”；
- copper：`_X B_`、`_混合存储流体_`；
- brass：`_X 种_`、`_几乎无限多_`、`_大量相同物品_`；
- sturdy：`_X 件_`、`_不同的不可堆叠物品_`；
- 三件升级工具：`_升级保险库_`、`_保留物品_`、`_整个保险库_`，
  文案为“右键保险库时：升级保险库并且保留物品。一次升级整个保险库，每方块消耗一个工具，数量不足无法升级。”

**验证**：66 单测、构建绿、自检 PASS；客户端实际 Shift 提示需要进游戏确认。


---

## 16.1 铜容量单位勘误（v1.41）

提示文案最初把内部 mB 数值直接显示成 B（20,000/40,000/60,000/100,000）。
实际每方块容量是 20/40/60/100 B；`VaultVariant.fluidCapacityBuckets()` 现在负责
`fluidCapacityMb() / 1000`，内部存储/比较仍全部使用 mB，只有提示显示 B。
