# 仓库整理任务 / 库存模型开发规划

> 目标：在不影响正常入库速度的前提下，让仓库管理员能够发起「同类归并、低数量进坚固库、过滤不符搬迁、高数量进黄铜库」等整理任务。
>
> 核心约束：
>
> 1. **整理包裹不得直接从源仓库进入目标仓库**。必须走 `源仓库 -> 中间仓库（staging） -> 检查站分拣 -> 目标仓库`。
> 2. **正常入库优先**。整理任务只能使用剩余打包/包裹端口带宽，不能把正常入库饿死。
> 3. **staging 地址由玩家手动填写并持久化**，不自动探测包裹端口。
> 4. 服务端重启后，任务、已发送的在途包裹、staging 内容、目标预留都不能凭空消失。
> 5. 日常规划读缓存，不每次遍历真实库存；真实库存靠「事件失效 + 低频对账」修正。
> 6. **网络自治优先**：被接管的容器尽量只由检查站/站点/任务修改；外部直接插入会绕过预留，产生“规划后、到达前被塞满”的竞态，不属于受支持的正常并发路径。到达时仍需保留容量校验/退回/改道等防御，但设计上应优先避免外部修改。

---

## 1. 分层架构

```text
真实容器 / 锁链 / 包裹端口 / PackageEntity
        │  低频审计（每 10 tick 一个仓库，轮流）
        ▼
WarehouseSnapshot 持久缓存  ←── 事件脏标记（保险库内容变化、站点地址变化）
        │
        ├── WarehouseLedger（每个维度一份 SavedData）
        └── WarehouseTaskSavedData（任务、最近发送时间、暂停原因）
                    │
                    ├── 规划器：只读「实际缓存 + 在途账本 - 预留」
                    ├── 执行器：先写 intent，再抽源，再发 staging
                    └── 检查站：正常入库优先，整理包裹限速
```

### 1.1 为什么不是“文件即真相”

文件/账本只记录**我们已知的操作意图**，真实容器和锁链才是最终权威：

- 玩家可以手动往仓库塞东西；
- 其他模组/漏斗可以改容器；
- 区块卸载时锁链包裹不可见；
- 崩溃可能发生在“已扣库存、未发包裹”之间。

所以采用：

```text
ProjectedStock = auditedActualStock + inTransitInbound - reservations
```

定时对账修正 `auditedActualStock`；账本只负责解释差异。

---

## 2. 数据模型

### 2.1 Inventory snapshot（本轮已实现）

```text
WarehouseSnapshot
  items: Map<ItemStackKey, long>         // 同 item + components 才合并
  fluids: Map<FluidStackKey, long>
  version: long                          // 内容变化时 +1
  auditedAt: long                        // 游戏 tick
  present: boolean                       // 站点目标是否仍然存在
```

`WarehouseLedgerSavedData` 按 `(networkFrequency, address)` 保存快照。

### 2.2 任务账本（后续阶段）

```text
WarehouseTask
  taskId, type, createdAt, state
  stagingAddress
  policies / parameters
  selected source addresses
  selected target addresses

TransferRecord
  transferId, taskId
  sourceAddress, stagingAddress, targetAddress
  resourceType, resourceKey, amount
  packageCount, packageIds
  state: PLANNED | PACKED | TO_STAGING | IN_STAGING | TO_TARGET | DELIVERED | FAILED | ORPHAN
  createdAt, sentAt, expiresAt

Batch
  batchId, targetAddress, resourceKey
  plannedAmount, packedAmount
  packageLimit, flushAt
```

### 2.3 包裹清单组件（后续阶段）

每个由我们生成的包裹写入：

```text
create_vault_logistics:transfer_id
create_vault_logistics:task_id
create_vault_logistics:package_sequence
```

这样锁链/漏斗/玩家搬运后仍能认领包裹；无法识别的包裹进入 `ORPHAN`，只告警，不自动销毁。

---

## 3. 分阶段实施

### P1 库存快照模型（本轮已完成）

- 新增 `WarehouseSnapshot`：物品/流体的类型-数量聚合。
- 新增 `WarehouseLedgerSavedData`：按维度持久化，每个 `(frequency,address)` 一份。
- 数量用 `long`，避免黄铜库/大量堆叠溢出。
- 物品按 `ItemStack.isSameItemSameComponents` 合并，不同 NBT 视为不同物品。

验收：

- 同物品不同数量合并；
- 同物品不同组件分开；
- NBT 存读后数量、类型、版本不丢。

### P2 事件失效 + 低频对账（本轮已完成）

- 保险库内容变化时标记对应站点快照为脏。
- 站点地址变化/加载时标记为脏。
- `ServerTickEvent` 每 10 tick 审计一个站点；脏站点优先，其余轮流。
- 读取 `stockContents()` 和 `fluidContents()`，更新版本号。
- 区块/世界停止时清理运行时索引。
- 新增 `/vaultlogistics warehouse`、`audit` 命令用于观察。

验收：

- 往保险库塞东西后，下一次审计能看到数量变化；
- 没有变化时不递增 version；
- 服务端重启后，账本仍在，且所有记录重新标记为待审计。

### P3 锁链包裹索引（本轮已完成基础索引）

- Mixin 在 `ChainConveyorBlockEntity.tick` 注册（重复注册无副作用），`invalidate` 注销。
- 扫描 `getLoopingPackages()` + `getTravellingPackages()`，按 `netId` 去重。
- 只统计已加载锁链；未加载的包裹不会被误判为丢失。
- `/vaultlogistics warehouse packages` 查看当前已加载锁链包裹。

后续：

- 将包裹中的 `transfer_id` 与账本关联；
- 对未加载区间保留在途记录，等待重新出现；
- 超时/目的地不存在的包裹进入 `ORPHAN`。

### P4 staging 地址（已完成基础版）

- 新增独立的「仓库整理」界面 `WarehouseTaskScreen`，由潜行右键仓储管理员（烈焰人/坐骑）打开。
- 检查站方块潜行右键仍然只打开排序阈值（`SortingConfigScreen`），两个 GUI 已分离。
- 在任务界面手动输入 staging 地址，写入检查站 block entity NBT（`StagingAddress`）。
- **staging 是包裹路由地址，不要求是仓库站点**：可以直接填 Frogport、锁链端口或其他包裹接收端；不检查它是否已经注册为仓库站点。
- 空字符串表示清除；地址长度限制 64，去掉玩家习惯输入的 `#` 前缀。
- 地址输入后会在短暂空闲（约 0.5 秒）自动保存；关闭界面时再兜底保存一次，不需要每次都重新输入。
- 地址是否能真正送达由 Create 物流网络在发送时决定；任务规划/执行阶段再做可达性检查。
- `/vaultlogistics inbound` 调试输出会显示当前 `staging=...`。
- “不能等于源仓库/目标仓库”属于具体任务规划约束，留到 P6 执行。

验收：

- [x] 输入地址后重进世界仍存在（写入 block entity NBT，客户端同步标签也包含）；
- [x] 任意非空包裹接收端地址可保存（包括蛙港地址）；
- [x] 任务规划前能读到 staging 地址；
- [x] 服务端自检覆盖任意地址、清空、NBT 写入/读取往返。

### P5 整理任务 UI 与任务对象（基础版已完成）

- 潜行右键仓储管理员打开独立的「仓库整理」界面，与检查站的排序阈值界面分开。
- 界面支持：
  - 填写/保存 staging 地址；
  - 循环选择任务类型；
  - 设置数量阈值（只对低数量/高数量类型生效）；
  - 创建任务、删除任务、查看当前任务状态。
- 任务类型：
  - `CONSOLIDATE` 同类归并；
  - `LOW_COUNT_TO_STURDY` 低数量/不可堆叠 -> 坚固库；
  - `FILTER_MISMATCH` 过滤不符 -> 其他库；
  - `HIGH_COUNT_TO_BRASS` 高数量 -> 黄铜库。
- 任务持久化到 `WarehouseTaskSavedData`，按检查站坐标归属；创建时快照 staging 地址。
- 当前任务状态只到 `PLANNED`；规划器/执行器在 P6/P7 接入。
- **每个检查站只能有一条任务**；新建前必须先删除旧任务。旧存档中同一检查站的多条任务迁移时只保留最新一条。

### P6 规划器（同类归并第一版已完成）

只读 `WarehouseSnapshot + TransferRecord + Reservation`：

1. 枚举候选资源（类型/数量/NBT）。
2. 按任务策略选源仓库和目标仓库。
3. 排除：
   - staging 自身；
   - 未 READY 的站点；
   - 目标容量不足；
   - 已有冲突预留；
   - 资源在途重复计算。
4. 生成 `MovePlan`，按 `目标地址 + 资源 key` 分批。
5. 规划器**不抽物品**。

当前已实现 `CONSOLIDATE` 第一版：

- 一次性预计算整份计划，再执行；
- 只有“已经拥有该物品且过滤接受”的仓库能作为目标；
- 目标必须已经拥有该物品且过滤接受；显式过滤接受优先于无过滤仓库，即使无过滤仓库数量更多；
- 同组内优先选择已拥有该物品最多的仓库，再按优先级、地址顺序、容量；
- 其余拥有同物品的仓库都可以作为源；
- 源仓库自己的过滤拒绝该物品不改变它作为源，因此 A 过滤拒绝木板、B 有 1 个木板时，A 的木板仍会流向 B；
- 如果没有任何仓库已拥有该物品，则不动；
- 源仓库 -> staging 地址 -> 现有检查站分拣 -> 目标仓库；
- 按“源地址 + 目标地址”合批，每包最多 9 格，尽量装满；
- 每轮最多发送 16 个包，允许多个源仓库同时发包。

### P7 执行器与批次

- 先写 `TransferRecord(PLANNED)`，再抽取源库存。
- 抽取成功 -> `PACKED`，再交给 SendPort/包裹端口。
- 发送到 staging -> `TO_STAGING`。
- staging 检查站识别到 `transfer_id` -> `IN_STAGING`，进入正常分拣队列。
- 目标仓库到达 -> `DELIVERED`，释放在途和预留。
- 失败/超时 -> `FAILED`，按记录回滚或告警。

打包规则：

- 同目标 + 同资源合批；
- 同目标不同物品可共用一个 9 格包裹；
- 流体一包一种，最多 10B；
- 达到满包、超时、staging 空闲、紧急补货时 flush。

### P8 正常入库优先

- 检查站维护两个队列：`NORMAL_INBOUND`、`REBALANCE`。
- 每个 tick/每次调度先处理正常入库。
- 整理包裹使用独立预算：
  - 每 tick 最大整理包数；
  - 每仓库在途上限；
  - staging 占用上限；
  - 正常入库等待时整理暂停。
- 预算写进配置，不用硬编码。

### P9 恢复与对账

启动后：

1. 读取 `WarehouseTaskSavedData`。
2. 所有 `WarehouseSnapshot` 标记为待审计。
3. `TO_STAGING`/`TO_TARGET` 记录等待包裹重新出现。
4. 扫描：
   - 仓库库存；
   - SendPort 队列/heldBox；
   - 包裹端口；
   - PackageEntity；
   - 已加载锁链包裹。
5. 数量对不上时：
   - 先修缓存；
   - 再修任务/在途；
   - 无法解释的进入 `ORPHAN` 并记录。

---

## 4. 性能预算（硬约束）

- 不允许每 tick 扫描所有仓库。
- 不允许每次 UI 刷新都扫描所有锁链。
- 审计：每 10 tick 最多一个站点/维度；脏站点优先。
- 锁链：只遍历已加载的已注册链式传送带；`netId` 去重。
- 单次审计的槽位遍历是 O(该仓库槽位)，不是 O(世界)。
- 大仓库/黄铜库优先用类型表，不把每种物品展开成百万个 `ItemStack`。
- 包裹/在途记录只保留活跃项；`DELIVERED` 定期清理。

---

## 5. 命令与可观测性

本轮：

```text
/vaultlogistics inbound [pos]            检查站分拣诊断：work/dispatchWhy/包裹分类/计划/端口/预留
/vaultlogistics inbound force [pos]      无视排序阈值立即尝试一次分拣，并输出 done/sent/stagingWork
/vaultlogistics inbound log start|stop|status [pos]  检查站诊断日志（权限 2）
/vaultlogistics warehouse                 列出当前维度账本快照
/vaultlogistics warehouse audit           强制审计当前维度所有站点
/vaultlogistics warehouse packages        列出已加载锁链包裹
/vaultlogistics warehouse tasks           列出整理任务/状态/阈值/staging
/vaultlogistics warehouse <address>       查看单个仓库快照明细
/vaultlogistics records ...               保险库记录 list/orphans/delete/restore/gc
```

`inbound` 不带坐标时从玩家视线 8 格内找检查站；也可以直接给坐标。

`dispatchWhy=retry cooldown` 现在会附带 `lastFailure=...`（并持久化到检查站 NBT），例如：

```text
lastFailure=send ports full: need 12, free 0
lastFailure=no send port for address G
lastFailure=no gas target accepted 高能燃料空气
lastFailure=fluid 水 x10000mB has no target capacity/filter
lastFailure=item destination rejected 3 stack(s)
```

发送端口就是贴在中转容器上的原版打包机，每个最多持有一个 `heldBox`；`heldBox` 非空时 `hasRoom()=false`，所以四台打包机各卡一个包裹就会全部无法接单。`inbound` 会显示 `portProblem=4/4 ... held=4` 和 `portFor=<地址> free=0`，需要在每台打包机正上方接 Frogport（或别的能抽走 heldBox 的自动化），或先取走 held 包裹。

---

## 6. 当前实现边界

- 已完成快照、持久化、脏标记、轮流审计、锁链索引、调试命令。
- 已完成 staging 地址输入框、网络校验（仅格式）、NBT 持久化和调试输出。
- 已完成「检查站排序阈值」与「仓储管理员整理任务」两个潜行右键 GUI 的分离。
- 已完成 P5 基础版：`WarehouseTask`、`WarehouseTaskSavedData`、任务创建/删除/列表 UI。
- 已完成物品疏散：过滤优先的源/目标选择，源仓库 -> staging -> 现有检查站分拣 -> 目标；旧 weak/strong 物品合并已删除。
- 已删除旧 `warehouse_manager` 方块；仓库绑定只要求同网络 Packager，不检查任何特定包裹运输方式。
- **还没有**接入正常入库限速、失败回滚。

---

## 7. 统一整理策略（当前实现）

P5 的四种任务类型已经合并成一条 **仓库整理任务**。任务参数：

```text
sturdyThreshold: 低数量阈值（0 = 关闭）
brassThreshold: 高数量阈值（0 = 关闭）
maxInFlight: 源 -> staging 的最大并行包裹数
stagingAddress
```

流体/气体固定弱合并，没有可选项；物品整理不使用合并模式。

### 7.1 过滤是封闭域

- 容器有非空过滤且接受物品 X：X 只能去同样接受 X 的容器，不能去无过滤容器。
- 容器有非空过滤且拒绝 X：X 必须搬走。
- 空过滤是中性，不算“拒绝”。
- 受过滤保护的 X 不会为了腾容量被搬去无过滤容器；接受容器满时，多出来的 X 进入 staging。
- 优先级只用于“同样合法、同样有容量”的候选之间。

### 7.2 分类策略

物品按全局数量分类（不是按单个容器里的数量）：

- 不可堆叠（最大堆叠为 1）：坚固板。
- 可堆叠且全局数量低于 `sturdyThreshold`：坚固板。
- 可堆叠且全局数量高于 `brassThreshold`：黄铜。
- 其余：普通物品容器（箱子、桶、物品/安山保险库）。
- 阈值设为 0 表示关闭该侧分类；两侧都为 0 时全部按普通容器处理。
- 铜保险库只存流体、气密库只存气体，都不参与物品分类。

### 7.3 物品疏散（旧弱/强合并已删除）

物品整理只有一条路径：把放错位置的物品搬到允许它的容器，装不下就进 staging 交给普通入库分拣。

- **过滤决定目标域**：有过滤接受者时，目标只能是这些接受者；一个都没有时才使用无过滤容器。
- **过滤拒绝必须搬走**：所在容器有过滤且拒绝该物品时，无论阈值如何都释放。
- **过滤接受不被阈值驱逐**：容器接受该物品时，它就留在原位，不会因为全库数量跨过阈值被搬走。
- **无过滤容器**：如果存在过滤接受者，物品搬到接受者；没有接受者时才按 7.2 的阈值判断是否放错。
- **先腾空再分配**：规划时先抽走所有要搬的物品，把源槽视为未来空格，再给它们分配目标；同一轮里腾出的空间可以接住其他物品。
- **目标顺序**：优先 `preferred` 类型（坚固板/黄铜/普通），然后按地址优先级和顺序；不会回到源容器。
- **在途预留先占容量**：规划前从每个目标容量里扣除检查站已经承诺但还没到货的数量；规划成功后立刻为目标预留本批容量，正常入库和后续整理都不能再抢这些位置。包裹到 staging 后不会重复预留同一批物品，重规划/删除任务会释放未发送批次的预留，已发送的预留在到货或 TTL 到期后失效。
- **预留跨重启**：已发送的物品预留、流体预留和气体预留写入检查站 NBT；物品预留只保存 `sent` 条目并恢复 ID 计数器，未发送的计划预留故意不落盘，重启后由重新规划重建，避免幽灵占用。
- **不回流**：过滤接受者满时不退回无过滤容器，剩余部分进入 staging。
- **staging 兜底**：装不下的物品目标地址留空，由检查站的普通入库分拣再次分配；分拣不接受就留在 staging，任务不会把它们塞回原容器。
- 物品不再有 weak/strong 合并；流体/气体也固定弱合并（见 7.7.2）。

### 7.4 包裹目标路由

规划器选出的最终目标不能交给检查站按自己的优先级重新选。整理包裹会带
`create_vault_logistics:rebalance_target` 组件；检查站分拣时只考虑该地址，并在生成下一段包裹前剥掉组件，避免污染真实库存。

### 7.5 最大并行包裹

`maxInFlight` 限制源仓库 -> staging 的在途包裹数。当前实现采用保守策略：发出一个批次后等待 staging 出现再继续，
因此不会在包裹仍在路上时重复发包；staging 超时会告警并继续，避免任务永久卡死。

### 7.6 铜流体

- 铜按“每个方块一个流体槽”的容量工作，目标只选铜库；**每个槽的容量由该方块自己的等级决定**。
- 一般 `IFluidHandler` 流体容器也可以作为整理目标；共享容量的多流体储罐只作为来源（用户决定，入库分拣可正常填它）。
- **按槽分配，不按站点总容量分配**：一个槽只能装一种流体；已经有别的流体的槽不能借给新流体，空槽一次只分配给一种流体。
- 同种流体优先留在已有槽；目标按该流体可用槽容量从大到小选，装不下就换下一个。
- 弱合并会把同种流体的**最小存量槽**整体并进另一个已有同种流体的槽，源槽清空、占用格减少；不会为了普通合并占用空槽。
- 组合铜流体处理器抽取时先抽同种里**存量最少**的槽，规划必须按这个顺序选择源槽，否则会抽错槽、导致源槽清不空。
- 过滤与物品同一套语义：
  - 当前槽所在地址过滤拒绝该流体 -> 必须搬到 staging；目标装不下也先离开原槽，由 staging 缓冲；
  - 不再为过滤拒绝的流体做槽位交换，统一交给 staging 的普通入库分拣；
  - 优先搬到“显式接受该流体”的地址，其次才是无过滤地址；
  - 当前地址无过滤且存在接受者 -> 优先搬到接受者；
  - 当前地址无过滤且存在显式接受该流体的过滤目标 -> 也先搬出，给后续资源腾槽；
  - 没有接受者且不是过滤拒绝时，流体保持原位；只有能整体并进已有同种槽时才腾槽；
  - 强制搬迁时允许占用空槽/空类型槽。
- 一个流体包裹只装一种流体，单包不超过流体物流上限（通常 10B）。
- 流体包裹同样带目标地址组件，检查站按目标分拣。

### 7.7 气密保险库与气体物流（CCB 可选）

- 气密保险库是 CCB 的可选兼容：没有 `createcraftedbeginning` 时四个气密变体不注册，基础模组正常启动。
- 每个气密库方块一个气体槽，只能存一种气体；每方块名义体积 80k/160k/240k/400k L，实际 GU 容量 = 体积 × 维度环境气压 / 100,000（主世界 1 atm 时即 80k/160k/240k/400k GU，下界 ×1.6，末地 ×0.4）。
- `GasHandler` / `GasInventoryIdentifierProvider` 已接入；气闸管、气闸打包机和气闸气球可识别该库。
- 仓库账本把气体保存为 CCB 的 virtual gas ItemStack，核心代码不依赖 CCB 类型；`/vaultlogistics warehouse` 会显示气体总量和种类。
- 检查站把 staging 里的气闸气球按目标地址/气体过滤重新写地址，并排入发送端口；气球作为包裹飞到目标气体拆包机，由拆包机灌入对应气密库。
- 整理任务有独立气体计划：按槽分配、同种续槽、空槽一次只给一种气体，然后通过气球走 `源库 -> staging -> 检查站转发 -> 目标拆包机 -> 目标气密库`。
- 气体弱合并会把**第一个匹配气体槽**整体并进已有同种气体槽；源槽清空后类型槽才释放，普通弱合并不主动占空类型槽。
- 气体过滤与物品/流体同一套语义：
  - 当前气密库过滤拒绝该气体 -> 必须搬到 staging；目标没有空类型槽也先离开原库，由 staging 缓冲；
  - 不再为过滤拒绝的气体做槽位交换，统一交给 staging 的普通入库分拣；
  - 优先搬到显式接受该气体的气密库，其次是无过滤气密库；
  - 当前气密库无过滤且存在接受者 -> 优先搬到接受者；
  - 当前气密库无过滤且存在显式接受该气体的过滤目标 -> 也先搬出，给后续气体腾类型槽；
  - 目标装不下的过滤拒绝气体进入 staging，不再把 `unresolved` 当成“留在原库”的理由；
  - 强制搬迁时允许占用空的气体槽。
- 检查站的过滤槽可以放物品过滤器或 CCB 气体过滤器；物品过滤器不会把物品送进气密库，气体过滤器不会把气体送进物品库。

### 7.7.1 容量配置

- 服务端配置 `create_vault_logistics-server.toml`：
  - `tier_multipliers.gold/diamond/netherite`，默认 2/3/5；铁固定 1x；三项必须为正整数且非递减。
  - `capacities.copper_buckets` 默认 20 B；`capacities.brass_types` 默认 1；`capacities.sturdy_items` 默认 400；`capacities.air_volume_liters` 默认 80,000 L。
- 物品库/安山库继续使用 Create 的 `vaultCapacity`，不额外覆盖。
- 配置只在**新放置的方块**上冻结到方块 NBT；已存在方块保留放置时的容量，改配置不会立即改变旧容器。

### 7.7.2 合并策略固定为弱合并（2026-12-11）

用户决定：不再把“合并强度”当成系统要解决的问题，只处理过滤、数量和槽位识别。因此：

- 删除 `WarehouseMergeMode`、任务 NBT `MergeMode`、检查站 NBT `TaskMode`、任务界面的模式按钮和网络字段；
  旧存档里的这些键直接忽略。
- 流体/气体固定弱合并：
  - 只把同种资源并进**已经装着它**的槽；普通情况下不再为了“集中”去占用空槽；
  - 能整体搬空一个槽时优先做（铜按存量最少的槽、气体按第一个匹配槽），源槽释放；
  - 过滤拒绝/存在显式接受者的强制搬迁仍可占用空槽，否则资源没有去处。
- 修复流体规划器在弱合并下把“资源已经在合法槽里、只是没有可合并目标”误报为 `unresolved` 的问题：
  现在只有**必须搬走**却没地方放的量才计入 `unresolved`，不会再让任务以 `no destination` 暂停。
- 单测同步：删除强合并用例，新增“弱合并不占空槽”“不把静止资源算 unresolved”等用例。

### 7.9 检查站日志

命令（权限 2）：

```text
/vaultlogistics inbound log start [pos]
/vaultlogistics inbound log stop [pos]
/vaultlogistics inbound log status [pos]
```

- 每份日志写到 `logs/create_vault_logistics/inbound/`，文件名包含维度、检查站坐标和启用时间；
- 主文件按时间顺序记录：`SESSION`、`CONFIG`、`DISPATCH`、`ITEM`、`FLUID`、`GAS`、`TASK`、`RESERVE`、`WAREHOUSE`、`ERROR`；
- 启用时额外生成同名 `.snapshot.log`，记录检查站配置、站点和保险库的初始物品/流体/气体，避免主日志被大体量初始库存淹没；
- 快照物品写成 `名称 x存量/最大堆叠`，只显示非默认组件；流体/气体写成 `x存量/容量`；
- 检查站 NBT 保存日志文件名；服务器重启或区块重新加载会继续追加同一份文件，`stop` 后清空；
- 普通运行时不会创建文件；只有显式 `start` 的检查站才写日志。

### 7.8 当前边界

- 过滤规则已有规划器单测覆盖“接受/拒绝”之外的分支；带真实过滤物品的集成测试还需补。
- 正常入库与整理任务在 staging 已分离（正常优先分拣）；独立的每 tick 带宽配额还未做。
- 物品/流体/气体目标在检查站都有在途预留；物品规划器在分配前扣除预留，并在规划成功后预留本批目标容量，staging 转发时不重复预留。三类预留都会写入检查站 NBT，物品只持久化已发送条目。铜流体仍按真实每方块槽位模拟，气体按 CCB 的 FULL_ONLY 压力计划模拟。
- staging 只剩整理包裹且 1200 tick 无法清空时任务进入 PAUSED 并周期重试，避免无限空转；正常入库期间任务让路。

---

## 8. 测试清单

本轮：

- [x] 同物品合并；
- [x] 不同组件分开；
- [x] 快照 NBT 往返；
- [x] version 语义（无变化不递增）；
- [x] 构建；
- [x] 服务端自检；
- [x] staging 地址任意接收端/清空与 NBT 往返；
- [x] 任务创建快照 staging、按检查站归属、删除；
- [x] 任务 SavedData NBT 往返；
- [x] 旧存档同检查站多任务迁移为最新一条。
- [x] 旧任务类型/阈值迁移到双阈值；旧的合并模式字段被忽略。
- [x] 低数量可堆叠 -> 坚固板。
- [x] 高数量可堆叠 -> 黄铜。
- [x] 不可堆叠 -> 坚固板。
- [x] 中数量留在普通容器，不被来回搬。
- [x] 阈值设 0 时关闭对应分类。
- [x] 坚固板超过阈值时移出到普通容器。
- [x] 装不下的物品目标地址留空，进入 staging。
- [x] 铜流体按槽分配：三槽全被不同流体占用时不再接第四种流体。
- [x] 同种流体优先续槽，空槽一次只分配给一种流体。
- [x] 流体/气体固定弱合并：只清空能整体并进同种槽的槽位，不为了合并占用空槽；强制搬迁仍可占空槽。
- [x] 检查站/站点地址列表使用目标容器方块图标。
- [x] 正常入库与整理包裹在 staging 分离处理：正常包裹先分拣，整理包裹留在 staging。
- [x] 整理包裹带目标地址，检查站不会按自己的优先级改目标。
- [x] 铜流体按可用容量从大到小 best-fit，单包一种流体。
- [x] CCB 可选：有 CCB 时 23 个变体/26 条配方，无 CCB 时 19 个变体/22 条配方。
- [x] 气密库每方块一个气体槽，满类型库拒绝新气体；气体过滤器不被物品路径使用。
- [x] 气体仓库快照 NBT 往返；气体整理计划按槽分配。
- [x] 气闸气球在 staging 按目标地址/过滤器灌入气密库。
- [x] 混合 staging 中物品/流体/气体互不阻塞；整理气体在本轮有正常入库时不抢先。
- [x] 流体源包逐个试算：水装不下时奶仍可单独发送，失败的包不留下半份容量占用。
- [x] 普通流体包裹遵守站点 enabled/filter。
- [x] 物品/流体/气体在途量与类型槽位预留（目标到达后自动释放）。
- [x] 物品规划器扣除现有预留，且规划后为目标预留整批容量；staging 转发时不再重复预留整理包裹。
- [x] 已发送的物品/流体/气体预留、物品预留 ID 计数器写入检查站 NBT；未发送的物品计划预留重启后丢弃。
- [x] 任务的最近发送时间和暂停原因写入 `WarehouseTaskSavedData`，重启后不会提前完成或丢失暂停诊断。
- [x] 同一包裹同时含流体资源和物品时拆分后再分拣，避免丢内容。
- [x] staging 只剩整理包裹且长期无法清空时任务 PAUSED，不再空转。
- [x] 任务界面每秒向服务端刷新一次任务状态，待执行 → 执行中 → 已完成 不再停留在打开时的快照。
- [x] 任务设置（坚固阈值/黄铜阈值/在途上限）按检查站 NBT 持久化；默认 20 / 1280 / 8。
- [x] 过滤拒绝的气体/流体即使目标没有空类型槽也先送到 staging；staging 只剩气体/流体时不阻塞物品/流体任务。
- [x] 已完成/已取消/失败的任务不再占用创建名额；点击创建时自动关闭旧任务。

后续：

- [ ] staging 地址跨完整世界重启（当前由 block entity NBT 保证，后续补重启自检）；
- [ ] 正常入库期间整理任务不抢占；
- [ ] 包裹在 staging 被检查站分拣到目标；
- [ ] 目标满/过滤变化时任务失败可回滚；
- [ ] 锁链卸载再加载后不重复计数、不丢失。
- [ ] 检查站日志命令在真实存档中的文件写入、停止和重启续写。
