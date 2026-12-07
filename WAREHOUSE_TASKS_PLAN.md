# 仓库整理任务 / 库存模型开发规划

> 目标：在不影响正常入库速度的前提下，让仓库管理员能够发起「同类归并、低数量进坚固库、过滤不符搬迁、高数量进黄铜库」等整理任务。
>
> 核心约束：
>
> 1. **整理包裹不得直接从源仓库进入目标仓库**。必须走 `源仓库 -> 中间仓库（staging） -> 检查站分拣 -> 目标仓库`。
> 2. **正常入库优先**。整理任务只能使用剩余打包/包裹端口带宽，不能把正常入库饿死。
> 3. **staging 地址由玩家手动填写并持久化**，不自动探测包裹端口。
> 4. 服务端重启后，任务、在途、staging 内容、目标预留都不能凭空消失。
> 5. 日常规划读缓存，不每次遍历真实库存；真实库存靠「事件失效 + 低频对账」修正。

---

## 1. 分层架构

```text
真实容器 / 锁链 / 包裹端口 / PackageEntity
        │  低频审计（每 10 tick 一个仓库，轮流）
        ▼
WarehouseSnapshot 持久缓存  ←── 事件脏标记（保险库内容变化、站点地址变化）
        │
        ├── WarehouseLedger（每个维度一份 SavedData）
        └── WarehouseTaskSavedData（任务、批次、在途、预留）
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
create_varied_vaults:transfer_id
create_varied_vaults:task_id
create_varied_vaults:package_sequence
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
- 新增 `/variedvaults warehouse`、`audit` 命令用于观察。

验收：

- 往保险库塞东西后，下一次审计能看到数量变化；
- 没有变化时不递增 version；
- 服务端重启后，账本仍在，且所有记录重新标记为待审计。

### P3 锁链包裹索引（本轮已完成基础索引）

- Mixin 在 `ChainConveyorBlockEntity.tick` 注册（重复注册无副作用），`invalidate` 注销。
- 扫描 `getLoopingPackages()` + `getTravellingPackages()`，按 `netId` 去重。
- 只统计已加载锁链；未加载的包裹不会被误判为丢失。
- `/variedvaults warehouse packages` 查看当前已加载锁链包裹。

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
- `/variedvaults inbound` 调试输出会显示当前 `staging=...`。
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
/variedvaults warehouse                 列出当前维度账本快照
/variedvaults warehouse audit           强制审计当前维度所有站点
/variedvaults warehouse packages        列出已加载锁链包裹
/variedvaults warehouse <address>       查看单个仓库快照明细
```

后续：

```text
/variedvaults warehouse staging <address>   设置当前管理员的 staging
/variedvaults warehouse tasks                列出任务/在途
/variedvaults warehouse reconcile            手动触发一次全量对账
```

---

## 6. 当前实现边界

- 已完成快照、持久化、脏标记、轮流审计、锁链索引、调试命令。
- 已完成 staging 地址输入框、网络校验（仅格式）、NBT 持久化和调试输出。
- 已完成「检查站排序阈值」与「仓储管理员整理任务」两个潜行右键 GUI 的分离。
- 已完成 P5 基础版：任务类型枚举、`WarehouseTask`、`WarehouseTaskSavedData`、任务创建/删除/列表 UI。
- 已完成同类归并第一版：过滤优先的源/目标选择，源仓库 -> staging -> 现有检查站分拣 -> 目标。
- 已删除旧 `warehouse_manager` 方块；仓库绑定只要求同网络 Packager，不检查任何特定包裹运输方式。
- **还没有**接入其他任务类型、在途账本、批次合并、正常入库限速、失败回滚。

---

## 7. 测试清单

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

后续：

- [ ] staging 地址跨完整世界重启（当前由 block entity NBT 保证，后续补重启自检）；
- [ ] 正常入库期间整理任务不抢占；
- [ ] 包裹在 staging 被检查站分拣到目标；
- [ ] 目标满/过滤变化时任务失败可回滚；
- [ ] 锁链卸载再加载后不重复计数、不丢失。
