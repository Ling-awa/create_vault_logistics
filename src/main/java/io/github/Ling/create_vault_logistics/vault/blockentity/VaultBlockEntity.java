package io.github.Ling.create_vault_logistics.vault.blockentity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.simibubi.create.api.connectivity.ConnectivityHandler;
import com.simibubi.create.api.packager.InventoryIdentifier;
import com.simibubi.create.content.logistics.vault.ItemVaultBlock;
import com.simibubi.create.content.logistics.vault.ItemVaultBlockEntity;
import com.simibubi.create.content.redstone.thresholdSwitch.ThresholdSwitchObservable;
import com.simibubi.create.foundation.ICapabilityProvider;
import com.simibubi.create.foundation.blockEntity.behaviour.inventory.VersionedInventoryWrapper;
import com.simibubi.create.foundation.utility.SameSizeCombinedInvWrapper;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.VaultDrops;
import io.github.Ling.create_vault_logistics.vault.VaultVariant;
import io.github.Ling.create_vault_logistics.vault.block.VaultBlock;
import io.github.Ling.create_vault_logistics.vault.compat.VaultSubLevelCompat;
import io.github.Ling.create_vault_logistics.vault.capacity.CapacityProvider;
import io.github.Ling.create_vault_logistics.vault.capacity.CapacitySnapshot;
import io.github.Ling.create_vault_logistics.vault.capacity.CapacitySnapshots;
import io.github.Ling.create_vault_logistics.vault.data.ItemTemplateTable;
import io.github.Ling.create_vault_logistics.vault.data.VaultDataStore;
import io.github.Ling.create_vault_logistics.vault.data.VaultDataStores;
import io.github.Ling.create_vault_logistics.vault.data.VaultKind;
import io.github.Ling.create_vault_logistics.vault.data.VaultOwner;
import io.github.Ling.create_vault_logistics.vault.data.VaultRecord;
import io.github.Ling.create_vault_logistics.vault.data.VaultTemplateStores;
import io.github.Ling.create_vault_logistics.vault.compat.ccb.GasCompatLoader;
import io.github.Ling.create_vault_logistics.vault.storage.PhysicalFluidVaultHandler;
import io.github.Ling.create_vault_logistics.vault.storage.VaultStorage;
import io.github.Ling.create_vault_logistics.vault.storage.VaultStorages;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * 保险库方块实体：**内存里是普通库存，磁盘上在侧车记录里**。
 *
 * <p>区块 NBT 只写 {@code VaultId}（+ 多方块连接信息）；内容在第一次访问时从
 * {@code data/create_vault_logistics/<dim>/<xx>/<uuid>.dat} 懒加载，改动后标脏、由
 * {@link io.github.Ling.create_vault_logistics.vault.VaultServerEvents} 每 100 tick 落盘。
 *
 * <p>为什么继承 {@link ItemVaultBlockEntity} 而不是从零写：多方块连通、扳手拆解、装置判定、
 * {@code large} 状态这些逻辑跟"内容物存哪"无关，白拿。代价是父类有几处只认原版方块的静态判定，
 * 必须逐个覆盖（{@link #removeController}、{@link #notifyMultiUpdated}）。
 */
public class VaultBlockEntity extends ItemVaultBlockEntity
    implements CapacityProvider, ThresholdSwitchObservable,
    io.github.Ling.create_vault_logistics.vault.compat.display.VaultSlotOccupancy {

    /** 侧车记录的键。方块 NBT 里只有这一个 16 字节的东西（加连接信息）。 */
    public static final String NBT_VAULT_ID = "VaultId";
    /** 该方块实体保存时所在 Sable SubLevel 的 UUID；复制出来的结构会拿到新 UUID（§10.20）。 */
    public static final String NBT_SUB_LEVEL_ID = "SubLevelId";
    /**
     * 只在**创造中键**产出的物品里出现。带这个标记时，{@link #NBT_VAULT_ID} 指的是
     * {@code creative_snapshots/} 里的一份快照，放下时复制成新记录（PLAN §4.11.2）。
     */
    public static final String NBT_SNAPSHOT = "CreativeSnapshot";
    public static final String NBT_CAPACITY_SLOTS = "VaultCapacitySlots";
    public static final String NBT_CAPACITY_FLUID_MB = "VaultCapacityFluidMb";
    public static final String NBT_CAPACITY_GAS_LITERS = "VaultCapacityGasLiters";

    private final VaultVariant variant;
    /** 真正的内容物：按功能类型是物品槽 / 计件额度 / 类型表 / 流体槽（见 {@link VaultStorage}）。 */
    private VaultStorage storage;
    /** 放置时冻结的容量；配置改动不会修改已存在方块。 */
    private int capacitySlots;
    private int capacityFluidMb;
    private long capacityGasLiters;

    /** 流体能力（只有铜有；父类只有物品能力）。 */
    protected ICapabilityProvider<IFluidHandler> fluidCapability = null;

    private UUID vaultId;
    private UUID subLevelId;
    /** 该记录当前引用的 controller 模板表；旧记录/非坚固板为 null。 */
    private UUID templateTableId;
    private boolean pendingSnapshot;

    /** 拆方块时是否掉落方块物品本身。创造模式破坏不掉（与原版一致），只掉内容物。 */
    private boolean dropBlockItem = false;
    /** 只有玩家真正破坏时才为真；装置/活塞/命令替换方块时内容必须留在侧车记录里（§10.14）。 */
    private boolean playerBroke;

    /** 扳手拆开之后，下一次 tick 不要自动重组回去（否则扳手等于白点）。 */
    private boolean suppressReform;

    /** 被装置/火车引用式搬运时置真：内容照常落盘，但不再做"方块还在世界里的"更新（§8.2.3）。 */
    private boolean mounted;

    /** 内容是否已经从侧车加载/建好。所有入口都必须先过 {@link #ensureContents()}。 */
    private boolean contentsReady;
    private boolean loading;
    private boolean dropping;

    public VaultBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.variant = ((VaultBlock) state.getBlock()).variant();

        // 父类会按 vaultCapacity 建一份 handler。换成 0 格占位，让区块 NBT 里永远不出现真实库存。
        this.inventory = new ItemStackHandler(0);

        this.capacitySlots = variant.slotsPerBlock();
        this.capacityFluidMb = variant.fluidCapacityMb();
        this.capacityGasLiters = variant.gasCapacityUnits();
        this.storage = VaultStorages.create(variant, capacitySlots, capacityFluidMb,
            capacityGasLiters);
        this.storage.setChangeListener(this::onStorageChanged);
    }

    private void rebuildStorage() {
        this.storage = VaultStorages.create(variant, capacitySlots, capacityFluidMb,
            capacityGasLiters);
        this.storage.setChangeListener(this::onStorageChanged);
        // GasVaultBlockEntity caches its combined handler; a capacity snapshot rebuild
        // must invalidate that cache before capabilities are queried again.
        refreshCapabilities();
    }

    /** 内容变了：比较器、脏标记、侧车落盘（加载/掉落期间由 {@code loading}/{@code dropping} 屏蔽）。 */
    private void onStorageChanged() {
        if (loading || dropping) {
            return;
        }
        io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseLedgerEvents.onVaultChanged(this);
        if (!mounted) {
            updateComparators();
            if (level != null) {
                level.blockEntityChanged(worldPosition);
            }
        }
        persistContents();
    }

    /** 被装置搬运时调用：之后只落盘，不再通知比较器/邻居（方块已经被装置拿走了）。 */
    public void setMounted(boolean mounted) {
        this.mounted = mounted;
    }

    public boolean isMounted() {
        return mounted;
    }

    /**
     * 装置拆卸时，把引用式搬运里累积的内容写回这个方块（PLAN §8.2.3）。
     * 用 save/load 而不是逐格复制：四种存储（物品槽/额度/类型表/流体）各自知道自己怎么读写。
     */
    public void replaceContents(VaultStorage source) {
        ensureContents();
        if (level == null) {
            return;
        }
        storage.load(source.save(level.registryAccess()), level.registryAccess());
        persistContents();
    }

    /** 直接拿下层存储（自检、命令、以及 P2 的功能测试）。 */
    public VaultStorage storage() {
        ensureContents();
        return storage;
    }

    /** 多方块整体的容量快照；入库站点贴在任意部件上都能拿到完整容量。 */
    @Override
    public CapacitySnapshot capacitySnapshot() {
        VaultBlockEntity controller = getControllerBE() instanceof VaultBlockEntity resolved ? resolved : this;
        if (controller.variant.kind() == VaultKind.COPPER
            || controller.variant.kind() == VaultKind.GAS) {
            return CapacitySnapshots.empty();
        }
        List<CapacitySnapshot> parts = new ArrayList<>();
        for (VaultBlockEntity part : controller.parts()) {
            parts.add(part.storage().capacitySnapshot());
        }
        return CapacitySnapshots.composite(parts);
    }

    public VaultVariant variant() {
        return variant;
    }

    public boolean isVertical() {
        return variant.isVertical();
    }

    public UUID getVaultId() {
        return vaultId;
    }

    public int slots() {
        return capacitySlots;
    }

    /** 由 {@code VaultBlock#playerWillDestroy} 调用：创造模式破坏时设为 false。 */
    public void setDropBlockItem(boolean drop) {
        this.dropBlockItem = drop;
    }

    /** 由 {@link VaultBlock#playerWillDestroy} 调用：标记这是玩家破坏，才允许掉内容。 */
    public void markPlayerBroke() {
        this.playerBroke = true;
    }

    public boolean isPlayerBroke() {
        return playerBroke;
    }

    public boolean shouldDropBlockItem() {
        return dropBlockItem;
    }

    // ------------------------------------------------------------------ 内容加载 / 落盘

    /** 第一次真正访问内容时调用：建记录或按 §4.11.1 认领，然后把 payload 读进内存库存。 */
    public void ensureContents() {
        if (contentsReady || level == null || level.isClientSide) {
            return;
        }
        if (variant.kind() == io.github.Ling.create_vault_logistics.vault.data.VaultKind.GAS) {
            boolean wasLoading = loading;
            loading = true;
            try {
                GasCompatLoader.applyAmbientPressure(storage, level, worldPosition);
            } finally {
                loading = wasLoading;
            }
        }
        VaultDataStore store = VaultDataStores.of(level);
        VaultOwner owner = owner();

        CompoundTag payload;
        UUID actualSubLevel = VaultSubLevelCompat.subLevelId(level, worldPosition);
        boolean inSubLevel = actualSubLevel != null;
        // NBT 里记录的 SubLevel 和当前实际 SubLevel 不一致 = 这个方块是从别的物理结构复制过来的：
        // 复制件必须从空库开始，绝不共享原记录（§10.20）。
        boolean subLevelCopy = inSubLevel && subLevelId != null && !subLevelId.equals(actualSubLevel);
        boolean fromSubLevel = subLevelId != null;
        boolean sourceSubLevelAlive = fromSubLevel && VaultSubLevelCompat.isSubLevelAlive(level, subLevelId);
        if (!inSubLevel) {
            // 下面会在各分支里把 subLevelId 清掉；先留一个本地标记判断"来自物理结构"。
        }
        if (pendingSnapshot && vaultId != null) {
            // 创造中键物品：uuid 指向 creative_snapshots/ 里的一份快照，这里复制成新记录，
            // 快照本身保留（同一个物品可能被复制成多份，每次放下都应该能复制出内容）。
            VaultRecord snapshot = VaultDataStores.creative(level).get(vaultId).orElse(null);
            payload = snapshot == null ? new CompoundTag() : snapshot.payload().copy();
            VaultRecord record = store.createEmpty(variant.kind(), variant.tier(), slots(), owner).withPayload(payload);
            store.put(record);
            vaultId = record.uuid();
            pendingSnapshot = false;
        } else if (vaultId != null) {
            VaultRecord existing = subLevelCopy ? null : store.get(vaultId).orElse(null);
            boolean ownerInThisDimension = existing != null
                && existing.owner().dimension().equals(level.dimension().location());
            net.minecraft.core.BlockPos ownerPos = existing == null ? null : new net.minecraft.core.BlockPos(
                existing.owner().x(), existing.owner().y(), existing.owner().z());
            boolean ownerInSubLevel = ownerInThisDimension
                && VaultSubLevelCompat.isSubLevel(level, ownerPos);
            // owner 在 plot 网格里、但 plot 的 SubLevel 已经标记 removed（方块化回主世界）：
            // 也允许接管，否则 claimRawNbt 会因 plot 区块不可确认而给空记录（§10.17）。
            boolean ownerInPlot = ownerInThisDimension
                && !ownerPos.equals(worldPosition)
                && VaultSubLevelCompat.isPlotPosition(level, ownerPos)
                && !(level.getBlockEntity(ownerPos) instanceof VaultBlockEntity other
                    && vaultId.equals(other.getVaultId()));
            if (subLevelCopy) {
                // 复制出来的物理结构：建一条空记录，原记录一个字节都不动。
                VaultRecord record = store.createEmpty(variant.kind(), variant.tier(), slots(), owner);
                vaultId = record.uuid();
                subLevelId = actualSubLevel;
                payload = record.payload();
            } else if (inSubLevel) {
                // 物理结构里的方块：只读引用，绝不认领。否则它会看到"同 uuid 的方块还在 plot 坐标上"
                // （就是它自己），把自己判成复制品（EMPTY_DUPLICATE），内容就丢了（§10.17）。
                subLevelId = actualSubLevel;
                if (existing == null) {
                    VaultRecord record = store.createEmpty(variant.kind(), variant.tier(), slots(), owner);
                    vaultId = record.uuid();
                    payload = record.payload();
                } else {
                    payload = existing.payload();
                }
            } else if (ownerInSubLevel || ownerInPlot) {
                // 刚从物理结构方块化回主世界：记录 owner 还指着 plot 坐标，直接接管（§10.17）。
                subLevelId = null;
                VaultDataStore.ClaimResult result = store.claim(
                    variant.kind(), variant.tier(), slots(), vaultId, owner, VaultDataStore.ClaimSource.MOVE
                );
                vaultId = result.record().uuid();
                payload = result.record().payload();
            } else if (fromSubLevel && !sourceSubLevelAlive) {
                // 从物理结构搬出来，但记录 owner 还在旧的主世界坐标：按 MOVE 接管（§10.20）。
                subLevelId = null;
                VaultDataStore.ClaimResult result = store.claim(
                    variant.kind(), variant.tier(), slots(), vaultId, owner, VaultDataStore.ClaimSource.MOVE
                );
                vaultId = result.record().uuid();
                payload = result.record().payload();
            } else if (fromSubLevel && sourceSubLevelAlive) {
                // 带着"活的 SubLevel 身份"被粘贴到别处：这是复制件，必须空库（§10.20）。
                VaultRecord record = store.createEmpty(variant.kind(), variant.tier(), slots(), owner);
                vaultId = record.uuid();
                subLevelId = null;
                payload = record.payload();
            } else {
                subLevelId = null;
                VaultDataStore.ClaimResult result = store.claim(
                    variant.kind(), variant.tier(), slots(), vaultId, owner, VaultDataStore.ClaimSource.RAW_NBT
                );
                vaultId = result.record().uuid();
                payload = result.record().payload();
            }
        } else {
            VaultRecord record = store.createEmpty(variant.kind(), variant.tier(), slots(), owner);
            vaultId = record.uuid();
            payload = record.payload();
        }

        loadPayload(payload);
        contentsReady = true;
    }

    private void loadPayload(CompoundTag payload) {
        if (level == null) {
            return;
        }
        loading = true;
        try {
            CompoundTag actual = payload;
            templateTableId = null;
            if (variant.kind() == VaultKind.STURDY
                && payload.contains(ItemTemplateTable.TAG_TABLE, net.minecraft.nbt.Tag.TAG_INT_ARRAY)) {
                templateTableId = payload.getUUID(ItemTemplateTable.TAG_TABLE);
                actual = VaultTemplateStores.of(level).decode(payload);
                if (actual == payload) {
                    CreateVaultLogistics.LOGGER.warn(
                        "[vv] sturdy vault at {} references missing template table {}; contents stay unresolved",
                        worldPosition, templateTableId);
                }
            }
            // 槽位数/种类数/额度的权威值来自变体，不是 NBT 里的旧 Size（PLAN §7.5）。
            storage.load(actual, level.registryAccess());
        } finally {
            loading = false;
        }
    }

    private void persistContents() {
        if (!contentsReady || vaultId == null || level == null || level.isClientSide) {
            return;
        }
        VaultDataStore store = VaultDataStores.of(level);
        VaultRecord record = store.get(vaultId).orElse(null);
        if (record == null) {
            return;
        }

        CompoundTag payload = storage.save(level.registryAccess());
        if (variant.kind() == VaultKind.STURDY) {
            UUID tableId = templateTableId;
            if (getControllerBE() instanceof VaultBlockEntity controller && controller.getVaultId() != null) {
                tableId = controller.getVaultId();
            }
            if (tableId != null) {
                ItemTemplateTable table = VaultTemplateStores.of(level).getOrCreate(tableId);
                payload = table.encode(payload, level.registryAccess());
                templateTableId = tableId;
            }
        }
        store.put(record.withPayload(payload));
    }

    private VaultOwner owner() {
        return new VaultOwner(level.dimension().location(), worldPosition.getX(), worldPosition.getY(),
            worldPosition.getZ());
    }

    // ------------------------------------------------------------------ 掉落 / 中键

    /**
     * 拆方块（PLAN §4.8.3，用户 2026-12-04 定）：**内容物原地掉出来**，记录删除，
     * 掉落的只是一个空的保险库方块物品。
     *
     * <p>所以"拆下来的保险库"不再携带内容——想搬走内容就用创造中键（那条路会存快照）。
     */
    public void dropOnBreak() {
        ensureContents();
        if (!(level instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
            return;
        }
        io.github.Ling.create_vault_logistics.CreateVaultLogistics.LOGGER.debug(
            "[vv] dropOnBreak pos={} uuid={} used={} mounted={} playerBroke={}",
            worldPosition, vaultId, storage.usedUnits(), mounted, playerBroke);
        if (!playerBroke) {
            // 非玩家破坏（装置放置覆盖、爆炸、命令、动态结构被毁……）：同一 tick 末再决定。
            // 坐标上重新出现保险库 = 装置把同 uuid 的方块放回来了，不能掉；否则按普通容器掉内容（§10.15）。
            VaultDrops.defer(serverLevel, worldPosition, vaultId, variant);
            return;
        }
        dropping = true;
        try {
            storage.dropContents(serverLevel, worldPosition);
        } finally {
            dropping = false;
        }
        if (vaultId != null) {
            VaultDataStores.of(level).delete(vaultId);
            vaultId = null;
        }
    }

    /**
     * 创造中键：把当前内容**快照**到 {@code creative_snapshots/}，物品里只带快照 uuid。
     * 这样原件被拆掉也不影响这件物品，放下时从快照复制成一条新记录（PLAN §4.11.2）。
     */
    public void writePickBlockData(ItemStack stack) {
        ensureContents();
        if (vaultId == null || level == null || level.isClientSide) {
            return;
        }
        VaultRecord current = VaultDataStores.of(level).get(vaultId).orElse(null);
        if (current == null) {
            persistContents();
            current = VaultDataStores.of(level).get(vaultId).orElse(null);
        }
        if (current == null) {
            return;
        }

        VaultDataStore creative = VaultDataStores.creative(level);
        VaultRecord snapshot = new VaultRecord(
            UUID.randomUUID(), current.kind(), current.tier(), current.slots(), owner(),
            level.getGameTime(), current.payload().copy()
        );
        creative.put(snapshot);
        creative.flush();

        CompoundTag tag = new CompoundTag();
        tag.putUUID(NBT_VAULT_ID, snapshot.uuid());
        tag.putBoolean(NBT_SNAPSHOT, true);
        net.minecraft.world.item.BlockItem.setBlockEntityData(stack, getType(), tag);
    }

    // ------------------------------------------------------------------ 序列化

    @Override
    protected void read(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(compound, registries, clientPacket);
        int savedSlots = compound.contains(NBT_CAPACITY_SLOTS)
            ? compound.getInt(NBT_CAPACITY_SLOTS) : capacitySlots;
        int savedFluidMb = compound.contains(NBT_CAPACITY_FLUID_MB)
            ? compound.getInt(NBT_CAPACITY_FLUID_MB) : capacityFluidMb;
        long savedGasLiters = compound.contains(NBT_CAPACITY_GAS_LITERS)
            ? compound.getLong(NBT_CAPACITY_GAS_LITERS) : capacityGasLiters;
        if (savedSlots != capacitySlots || savedFluidMb != capacityFluidMb
            || savedGasLiters != capacityGasLiters) {
            capacitySlots = Math.max(1, savedSlots);
            capacityFluidMb = Math.max(1, savedFluidMb);
            capacityGasLiters = Math.max(1, savedGasLiters);
            rebuildStorage();
        }
        if (clientPacket) {
            // A block update after a multiblock upgrade must invalidate the
            // client-side cached combined handler as well.
            refreshCapabilities();
            return;
        }
        if (compound.contains(NBT_VAULT_ID)) {
            vaultId = compound.getUUID(NBT_VAULT_ID);
        }
        subLevelId = compound.contains(NBT_SUB_LEVEL_ID) ? compound.getUUID(NBT_SUB_LEVEL_ID) : null;
        pendingSnapshot = compound.getBoolean(NBT_SNAPSHOT);
    }

    @Override
    protected void write(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(compound, registries, clientPacket);
        // 父类会写 Inventory（我们的是 0 格占位）与 StorageType，这里清掉，区块 NBT 只留身份。
        compound.remove("Inventory");
        compound.remove("StorageType");
        compound.putInt(NBT_CAPACITY_SLOTS, capacitySlots);
        compound.putInt(NBT_CAPACITY_FLUID_MB, capacityFluidMb);
        compound.putLong(NBT_CAPACITY_GAS_LITERS, capacityGasLiters);
        if (!clientPacket && vaultId != null) {
            compound.putUUID(NBT_VAULT_ID, vaultId);
        }
        if (!clientPacket) {
            UUID actualSubLevel = level == null ? null : VaultSubLevelCompat.subLevelId(level, worldPosition);
            if (actualSubLevel != null) {
                compound.putUUID(NBT_SUB_LEVEL_ID, actualSubLevel);
            } else {
                compound.remove(NBT_SUB_LEVEL_ID);
            }
        }
    }

    // ------------------------------------------------------------------ 父类里"只认原版方块"的地方

    @Override
    public Direction.Axis getMainConnectionAxis() {
        Direction.Axis axis = VaultBlock.axisOf(getBlockState());
        return axis == null ? Direction.Axis.Y : axis;
    }

    @Override
    public int getMaxLength(Direction.Axis longAxis, int width) {
        if (isVertical()) {
            // Vertical vaults use the same length factor, but along Y instead of X/Z.
            return longAxis == Direction.Axis.Y ? width * variant.maxLengthFactor() : getMaxWidth();
        }
        // Preserve Create's horizontal behavior exactly.
        return longAxis == Direction.Axis.Y ? getMaxWidth() : width * variant.maxLengthFactor();
    }

    /** Bound-corner helper shared by InventoryIdentifier/Bounds and CCB's gas identifier. */
    public BlockPos farCorner() {
        return VaultBlock.farCorner(worldPosition, getMainConnectionAxis(),
            Math.max(1, getWidth()), Math.max(1, getHeight()));
    }

    /**
     * 用自己的分区器替代 Create 的 {@code ConnectivityHandler}。
     *
     * <p>Create 那份是"从每个部件出发各自能长多长"的软贪心，且带增量状态；挖掉一列之后，
     * 余下的 1 宽长条会输给已成型的大块，散成单方块（用户 2026-12-04 实测）。
     * 这里改成"整个连通块重新切一遍、先切最大的长方体"，语义见 {@link VaultMultiblockPartitioner}。
     */
    @Override
    protected void updateConnectivity() {
        updateConnectivity = false;
        if (level == null || level.isClientSide) {
            return;
        }
        if (suppressReform) {
            suppressReform = false;
            return;
        }
        if (!isController()) {
            return;
        }
        reformNow();
    }

    /** 立刻按分区器重排所在连通块（自检/调试用）。 */
    public void reformNow() {
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            VaultMultiblockPartitioner.reform(serverLevel, worldPosition);
        }
    }

    /**
     * Create 的父类实现只认识横向长方体（长轴 X/Z）。竖向库长轴是 Y，需要按 Y
     * 遍历表面方块，否则高层比较器不会更新。
     */
    @Override
    protected void updateComparators() {
        if (!isVertical()) {
            super.updateComparators();
            return;
        }
        if (level == null || level.isClientSide) {
            return;
        }
        VaultBlockEntity controller = getControllerBE() instanceof VaultBlockEntity resolved
            ? resolved : this;
        level.blockEntityChanged(controller.worldPosition);
        Direction.Axis axis = controller.getMainConnectionAxis();
        int width = Math.max(1, controller.getWidth());
        int length = Math.max(1, controller.getHeight());
        for (int along = 0; along < length; along++) {
            for (int a = 0; a < width; a++) {
                for (int b = 0; b < width; b++) {
                    boolean surface = along == 0 || along == length - 1
                        || a == 0 || a == width - 1 || b == 0 || b == width - 1;
                    if (!surface) {
                        continue;
                    }
                    BlockPos partPos = VaultBlock.partPosition(
                        controller.worldPosition, axis, along, a, b);
                    if (level.hasChunkAt(partPos)) {
                        level.updateNeighbourForOutputSignal(
                            partPos, controller.getBlockState().getBlock());
                    }
                }
            }
        }
    }

    /** 扳手拆开时对每个部件调用一次，避免下一 tick 又拼回去。 */
    public void suppressReformOnce() {
        suppressReform = true;
    }

    @Override
    public void removeController(boolean keepContents) {
        if (level != null && level.isClientSide) {
            return;
        }
        updateConnectivity = true;
        controller = null;
        radius = 1;
        length = 1;

        BlockState state = getBlockState();
        if (VaultBlock.isVault(state)) {
            state = state.setValue(ItemVaultBlock.LARGE, false);
            getLevel().setBlock(worldPosition, state,
                Block.UPDATE_CLIENTS | Block.UPDATE_INVISIBLE | Block.UPDATE_KNOWN_SHAPE);
        }

        itemCapability = null;
        fluidCapability = null;
        invalidateCapabilities();
        setChanged();
        sendData();
    }

    @Override
    public void notifyMultiUpdated() {
        BlockState state = getBlockState();
        if (VaultBlock.isVault(state)) {
            level.setBlock(getBlockPos(), state.setValue(ItemVaultBlock.LARGE, radius > 2),
                Block.UPDATE_CLIENTS | Block.UPDATE_INVISIBLE);
        }
        itemCapability = null;
        fluidCapability = null;
        invalidateCapabilities();
        setChanged();
    }

    /** Drop cached combined handlers after a whole-multiblock upgrade/reform. */
    public void refreshCapabilities() {
        itemCapability = null;
        fluidCapability = null;
        invalidateCapabilities();
        setChanged();
    }

    // ------------------------------------------------------------------ 能力 / 打包机

    @Override
    public ItemStackHandler getInventoryOfBlock() {
        ensureContents();
        return storage;
    }

    @Override
    public void applyInventoryToBlock(ItemStackHandler handler) {
        ensureContents();
        // 逐格"塞"而不是逐格"覆盖"：坚固板/黄铜的容量与格的语义不同，覆盖会越界。
        storage.clearAll();
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                storage.insertStacked(stack);
            }
        }
    }

    @Override
    public void clearContent() {
        // 注意：Sable 的方块搬运对非 SILENT_ASSEMBLY_REMOVAL 的方块会调用 Clearable.tryClear，
        // 而我们的内容在侧车记录里——清空会把记录一起清掉（§10.17 的丢失就是这么发生的）。
        // 真正的"拆掉掉内容"走 dropOnBreak；这里保持内容不动。
    }

    /** 这个多方块里的所有方块（含 controller；顺序与连通性拼装一致）。 */
    public List<VaultBlockEntity> parts() {
        List<VaultBlockEntity> parts = new ArrayList<>();
        forEachPart(parts::add);
        return parts;
    }

    /**
     * 比较器信号 0..15（PLAN §4.2 / §4.3 / §4.4）：多方块里所有方块一起算，单位按存储类型：
     * 物品槽 = 有东西的格数占比（和原版保险库一致）、坚固板 = 件数 / 额度、黄铜 = 占用的种类 / 上限。
     */
    public int comparatorLevel() {
        VaultBlockEntity controller = getControllerBE() instanceof VaultBlockEntity resolved ? resolved : this;
        if (controller != this) {
            return controller.comparatorLevel();
        }
        long[] sums = new long[2];
        forEachPart(part -> {
            part.ensureContents();
            sums[0] += part.storage.usedUnits();
            sums[1] += part.storage.capacityUnits();
        });
        if (sums[0] <= 0 || sums[1] <= 0) {
            return 0;
        }
        long used = Math.min(sums[0], sums[1]);
        return (int) Math.max(1, used * 15L / sums[1]);
    }

    /** 遍历这个多方块里的每一个方块（controller 自己保证 {@code radius}/{@code length} 是权威值）。 */
    public void forEachPart(java.util.function.Consumer<VaultBlockEntity> action) {
        Direction.Axis axis = getMainConnectionAxis();
        for (int along = 0; along < length; along++) {
            for (int a = 0; a < radius; a++) {
                for (int b = 0; b < radius; b++) {
                    BlockPos vaultPos = VaultBlock.partPosition(worldPosition, axis, along, a, b);
                    VaultBlockEntity part = ConnectivityHandler.partAt(getType(), level, vaultPos);
                    if (part != null) {
                        action.accept(part);
                    }
                }
            }
        }
    }

    @Override
    public InventoryIdentifier getInvId() {
        // 铜是流体仓库、气密库是气体仓库：没有物品库存，打包机的物品库存标识对它们没有意义。
        if (variant.kind() == VaultKind.COPPER || variant.kind() == VaultKind.GAS) {
            return null;
        }
        ensureItemCapability();
        return invId;
    }

    /** 物品能力入口（由 {@code VaultCapabilities} 按方块实体类型注册）。铜/气密库没有物品能力。 */
    public IItemHandler getItemHandlerForSide() {
        if (variant.kind() == VaultKind.COPPER || variant.kind() == VaultKind.GAS) {
            return null;
        }
        ensureItemCapability();
        return itemCapability == null ? null : itemCapability.getCapability();
    }

    /** 流体能力入口（只有铜有；由 {@code VaultCapabilities} 注册）。 */
    public IFluidHandler getFluidHandlerForSide() {
        ensureFluidCapability();
        return fluidCapability == null ? null : fluidCapability.getCapability();
    }

    /**
     * 与 {@link #ensureItemCapability()} 同构，但拼的是每方块 1 个流体槽（PLAN §4.4）。
     * 能力层暴露真实 tank；Jade/摘要层再聚合。
     */
    private void ensureFluidCapability() {
        if (variant.kind() != VaultKind.COPPER) {
            return;
        }
        if (fluidCapability != null && fluidCapability.getCapability() != null) {
            return;
        }
        if (level == null) {
            return;
        }
        if (!isController()) {
            if (!(getControllerBE() instanceof VaultBlockEntity controllerBE)) {
                return;
            }
            controllerBE.ensureFluidCapability();
            fluidCapability = ICapabilityProvider.of(() -> {
                if (controllerBE.isRemoved() || controllerBE.fluidCapability == null) {
                    return null;
                }
                return controllerBE.fluidCapability.getCapability();
            });
            return;
        }

        Direction.Axis axis = getMainConnectionAxis();
        IFluidHandler[] tanks = new IFluidHandler[length * radius * radius];
        for (int along = 0; along < length; along++) {
            for (int a = 0; a < radius; a++) {
                for (int b = 0; b < radius; b++) {
                    BlockPos vaultPos = VaultBlock.partPosition(worldPosition, axis, along, a, b);
                    VaultBlockEntity part = ConnectivityHandler.partAt(getType(), level, vaultPos);
                    IFluidHandler tank = part == null ? null : part.storage().asFluidHandler();
                    tanks[along * radius * radius + a * radius + b] =
                        tank != null ? tank : new FluidTank(0);
                }
            }
        }

        fluidCapability = ICapabilityProvider.of(new PhysicalFluidVaultHandler(tanks));
    }

    /**
     * 与父类 {@code initCapability} 同构，但用我们自己的类型与状态判定。
     * 父类那份是 private 且写死 {@code AllBlockEntityTypes.ITEM_VAULT}，没法复用。
     */
    private void ensureItemCapability() {
        if (variant.kind() == VaultKind.COPPER || variant.kind() == VaultKind.GAS) {
            return;
        }
        if (itemCapability != null && itemCapability.getCapability() != null) {
            return;
        }
        if (level == null) {
            return;
        }
        if (!isController()) {
            if (!(getControllerBE() instanceof VaultBlockEntity controllerBE)) {
                return;
            }
            controllerBE.ensureItemCapability();
            itemCapability = ICapabilityProvider.of(() -> {
                if (controllerBE.isRemoved() || controllerBE.itemCapability == null) {
                    return null;
                }
                return controllerBE.itemCapability.getCapability();
            });
            invId = controllerBE.invId;
            return;
        }

        Direction.Axis axis = getMainConnectionAxis();
        IItemHandlerModifiable[] inventories = new IItemHandlerModifiable[length * radius * radius];
        for (int along = 0; along < length; along++) {
            for (int a = 0; a < radius; a++) {
                for (int b = 0; b < radius; b++) {
                    BlockPos vaultPos = VaultBlock.partPosition(worldPosition, axis, along, a, b);
                    VaultBlockEntity part = ConnectivityHandler.partAt(getType(), level, vaultPos);
                    inventories[along * radius * radius + a * radius + b] =
                        part != null ? part.getInventoryOfBlock() : new ItemStackHandler();
                }
            }
        }

        itemCapability = ICapabilityProvider.of(variant.kind() == VaultKind.STURDY
            ? new VersionedInventoryWrapper(
                new io.github.Ling.create_vault_logistics.vault.storage.SturdyCombinedItemHandler(inventories))
            : new VersionedInventoryWrapper(SameSizeCombinedInvWrapper.create(inventories)));

        invId = new InventoryIdentifier.Bounds(
            BoundingBox.fromCorners(worldPosition, farCorner()));
    }

    // ------------------------------------------------------------------ stockpile switch

    private VaultBlockEntity displayController() {
        return getControllerBE() instanceof VaultBlockEntity controller ? controller : this;
    }

    @Override
    public int getMinValue() {
        return 0;
    }

    @Override
    public int getMaxValue() {
        long total = 0;
        for (VaultBlockEntity part : displayController().parts()) {
            if (part.variant().kind() == VaultKind.ITEM) {
                for (int slot = 0; slot < part.storage().getSlots(); slot++) {
                    total += Math.max(1, part.storage().getSlotLimit(slot));
                }
            } else if (part.storage() instanceof io.github.Ling.create_vault_logistics
                .vault.storage.BrassStorage brass) {
                // Brass container fill is item amount / total type-slot item capacity.
                total += brass.itemCapacity();
            } else {
                total += Math.max(0, part.storage().capacityUnits());
            }
        }
        // A zero range would make Create's fill-level division produce NaN.
        return (int) Math.max(1, Math.min(Integer.MAX_VALUE, total));
    }

    @Override
    public int getCurrentValue() {
        long total = 0;
        for (VaultBlockEntity part : displayController().parts()) {
            if (part.variant().kind() == VaultKind.ITEM) {
                for (int slot = 0; slot < part.storage().getSlots(); slot++) {
                    total += part.storage().getStackInSlot(slot).getCount();
                }
            } else if (part.storage() instanceof io.github.Ling.create_vault_logistics
                .vault.storage.BrassStorage brass) {
                total += brass.itemCount();
            } else {
                total += Math.max(0, part.storage().usedUnits());
            }
        }
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    @Override
    public MutableComponent format(int value) {
        VaultKind kind = displayController().variant().kind();
        String unit = switch (kind) {
            case STURDY -> " 件";
            case BRASS -> " 件";
            case COPPER -> " mB";
            case GAS -> " GU";
            default -> " 件";
        };
        return Component.literal(value + "/" + getMaxValue() + unit);
    }

    @Override
    public int getSlotCurrentValue() {
        VaultBlockEntity controller = displayController();
        return switch (controller.variant().kind()) {
            // Sturdy's slot occupancy and container fill are the same item budget.
            case STURDY -> controller.getCurrentValue();
            case BRASS -> brassTypeUsed(controller);
            case COPPER -> occupiedTanks(controller.getFluidHandlerForSide());
            case GAS -> GasCompatLoader.gasOccupiedTanksAt(
                controller.getLevel(), controller.getBlockPos());
            default -> occupiedItemSlots(controller);
        };
    }

    @Override
    public int getSlotMaxValue() {
        VaultBlockEntity controller = displayController();
        return switch (controller.variant().kind()) {
            case STURDY -> controller.getMaxValue();
            case BRASS -> brassTypeCapacity(controller);
            case COPPER -> {
                IFluidHandler handler = controller.getFluidHandlerForSide();
                yield handler == null ? 0 : handler.getTanks();
            }
            case GAS -> controller.parts().size();
            default -> itemSlotCount(controller);
        };
    }

    private static int brassTypeUsed(VaultBlockEntity controller) {
        int used = 0;
        for (VaultBlockEntity part : controller.parts()) {
            if (part.storage() instanceof io.github.Ling.create_vault_logistics
                .vault.storage.BrassStorage brass) {
                used += brass.usedUnits();
            }
        }
        return used;
    }

    private static int brassTypeCapacity(VaultBlockEntity controller) {
        int capacity = 0;
        for (VaultBlockEntity part : controller.parts()) {
            if (part.storage() instanceof io.github.Ling.create_vault_logistics
                .vault.storage.BrassStorage brass) {
                capacity += brass.capacityUnits();
            }
        }
        return capacity;
    }

    private static int occupiedItemSlots(VaultBlockEntity controller) {
        int occupied = 0;
        for (VaultBlockEntity part : controller.parts()) {
            for (int slot = 0; slot < part.storage().getSlots(); slot++) {
                if (!part.storage().getStackInSlot(slot).isEmpty()) {
                    occupied++;
                }
            }
        }
        return occupied;
    }

    private static int itemSlotCount(VaultBlockEntity controller) {
        int slots = 0;
        for (VaultBlockEntity part : controller.parts()) {
            slots += part.storage().getSlots();
        }
        return slots;
    }

    private static int occupiedTanks(IFluidHandler handler) {
        if (handler == null) {
            return 0;
        }
        int occupied = 0;
        for (int tank = 0; tank < handler.getTanks(); tank++) {
            if (!handler.getFluidInTank(tank).isEmpty()) {
                occupied++;
            }
        }
        return occupied;
    }

    @Override
    public void onChunkUnloaded() {
        try {
            persistContents();
        } catch (Throwable failure) {
            // Never let a side-car/table write prevent the chunk from unloading: ChunkMap will
            // otherwise keep re-scheduling this chunk forever during world save.
            CreateVaultLogistics.LOGGER.error(
                "[vv] failed to persist vault at {} during chunk unload", worldPosition, failure);
        }
        super.onChunkUnloaded();
    }
}
