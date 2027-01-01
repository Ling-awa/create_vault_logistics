package io.github.Ling.create_vault_logistics.vault.selftest;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.AllItems;
import com.simibubi.create.api.contraption.ContraptionMovementSetting;
import com.simibubi.create.api.contraption.storage.fluid.MountedFluidStorage;
import com.simibubi.create.api.contraption.storage.item.MountedItemStorage;
import com.simibubi.create.api.contraption.storage.item.MountedItemStorageType;
import com.simibubi.create.api.packager.unpacking.UnpackingHandler;
import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour.RequestType;
import com.simibubi.create.content.logistics.packagerLink.PackagerLinkBlock;
import com.simibubi.create.content.logistics.packagerLink.PackagerLinkBlockEntity;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.simibubi.create.content.equipment.clipboard.ClipboardContent;
import com.simibubi.create.content.equipment.clipboard.ClipboardEntry;
import com.simibubi.create.content.equipment.clipboard.ClipboardOverrides.ClipboardType;
import com.simibubi.create.content.logistics.packager.PackagerBlock;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.stockTicker.StockTickerBlock;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.VaultConfig;
import io.github.Ling.create_vault_logistics.vault.VaultDrops;
import io.github.Ling.create_vault_logistics.vault.VaultFunction;
import io.github.Ling.create_vault_logistics.vault.VaultVariant;
import io.github.Ling.create_vault_logistics.vault.VaultVariants;
import io.github.Ling.create_vault_logistics.vault.block.VaultBlock;
import io.github.Ling.create_vault_logistics.vault.block.VaultBlockItem;
import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.blockentity.VaultMultiblockPartitioner;
import io.github.Ling.create_vault_logistics.vault.compat.VaultUnpackingHandler;
import io.github.Ling.create_vault_logistics.vault.compat.ccb.GasCompatLoader;
import io.github.Ling.create_vault_logistics.vault.compat.mounted.VaultMountedStorages;
import io.github.Ling.create_vault_logistics.vault.data.VaultDataStores;
import io.github.Ling.create_vault_logistics.vault.data.VaultRecord;
import io.github.Ling.create_vault_logistics.vault.inbound.FluidPackageCompat;
import io.github.Ling.create_vault_logistics.vault.inbound.InboundCheckpointBlockEntity;
import io.github.Ling.create_vault_logistics.vault.inbound.ReservationLedger;
import io.github.Ling.create_vault_logistics.vault.inbound.SendPorts;
import io.github.Ling.create_vault_logistics.vault.inbound.StationAddressCandidates;
import io.github.Ling.create_vault_logistics.vault.inbound.WarehouseBindingScanner;
import io.github.Ling.create_vault_logistics.vault.inbound.WarehouseRef;
import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;
import io.github.Ling.create_vault_logistics.vault.registry.VaultCreativeTab;
import io.github.Ling.create_vault_logistics.vault.storage.BrassStorage;
import io.github.Ling.create_vault_logistics.vault.storage.CopperStorage;
import io.github.Ling.create_vault_logistics.vault.storage.ItemSlotStorage;
import io.github.Ling.create_vault_logistics.vault.storage.SturdyStorage;
import io.github.Ling.create_vault_logistics.vault.storage.VaultStorage;
import io.github.Ling.create_vault_logistics.vault.storage.VaultStorages;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * P1 的端到端自检，覆盖用户 2026-12-04 定的两条新语义：
 *
 * <ol>
 *   <li><b>拆方块 = 内容物掉出来</b> + 记录删除 + 掉一个**空**的保险库方块；</li>
 *   <li><b>创造中键 = 存快照</b>：物品只带快照 uuid，原件被拆掉也不影响它，放下时复制成新记录。</li>
 * </ol>
 *
 * <p>只在 {@code -Dcreate_vault_logistics.selftest=true} 时跑，跑完直接关服，绝不留在正常世界里。
 */
@EventBusSubscriber(modid = CreateVaultLogistics.MODID)
public final class VaultSelfTest {

    private static final String FLAG = "create_vault_logistics.selftest";
    private static final int DIAMONDS = 5;

    private VaultSelfTest() {
    }

    @SubscribeEvent
    static void onServerStarted(ServerStartedEvent event) {
        if (!Boolean.getBoolean(FLAG)) {
            return;
        }
        MinecraftServer server = event.getServer();
        boolean passed;
        try {
            passed = run(server);
        } catch (Throwable failure) {
            CreateVaultLogistics.LOGGER.error("[selftest] crashed", failure);
            passed = false;
        }
        CreateVaultLogistics.LOGGER.info("[selftest] {}", passed ? "PASS" : "FAIL");
        server.halt(false);
    }

    private static boolean run(MinecraftServer server) {
        ServerLevel level = server.overworld();
        // 可选兼容层自检：加载 Deployer 的下单包类会触发 mixin 应用；字段/注入点不匹配会在这里直接失败。
        if (net.neoforged.fml.ModList.get().isLoaded("deployer")) {
            try {
                Class<?> packet = Class.forName(
                    "net.liukrast.deployer.lib.logistics.stockTicker.GenericOrderRequestPacket");
                boolean applied = java.util.Arrays.stream(packet.getDeclaredMethods())
                    .anyMatch(method -> method.getName().contains("routeThroughCheckpoint"));
                if (!applied) {
                    CreateVaultLogistics.LOGGER.error("[selftest] deployer compat mixin was not applied");
                    return false;
                }
                CreateVaultLogistics.LOGGER.info("[selftest] deployer compat mixin applied to {}", packet.getName());
            } catch (Throwable failure) {
                CreateVaultLogistics.LOGGER.error("[selftest] deployer compat mixin failed", failure);
                return false;
            }
        }
        if (!checkMiningTags()) {
            return false;
        }
        Block vaultBlock = AllVaults.block(VaultVariants.IRON_ANDESITE);
        BlockPos pos = findAir(level, level.getSharedSpawnPos());
        CreateVaultLogistics.LOGGER.info("[selftest] using position {}", pos);

        // ---- 1. 放置 + 塞内容 + 落盘
        level.setBlockAndUpdate(pos, vaultBlock.defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity vault)) {
            return fail("no vault block entity after placement");
        }
        vault.ensureContents();
        vault.getInventoryOfBlock().insertItem(0, new ItemStack(Items.DIAMOND, DIAMONDS), false);
        VaultDataStores.flushAll();

        VaultRecord record = VaultDataStores.of(level).get(vault.getVaultId()).orElse(null);
        if (record == null) {
            return fail("no side-car record after flush");
        }
        if (countDiamonds(record.payload(), level.registryAccess()) != DIAMONDS) {
            return fail("record does not contain " + DIAMONDS + " diamonds");
        }
        CreateVaultLogistics.LOGGER.info("[selftest] record ok: uuid={} payloadKeys={}", record.uuid(),
            record.payload().size());

        // ---- 2. 拆掉：内容物掉出来、记录删除、掉一个空保险库
        breakVault(level, pos);
        if (!VaultDataStores.of(level).get(record.uuid()).isEmpty()) {
            return fail("side-car record survived the break (should be deleted)");
        }
        List<ItemEntity> drops = itemsNear(level, pos, stack -> true);
        int droppedDiamonds = 0;
        int droppedVaults = 0;
        for (ItemEntity drop : drops) {
            ItemStack stack = drop.getItem();
            if (stack.is(Items.DIAMOND)) {
                droppedDiamonds += stack.getCount();
            } else if (stack.is(vaultBlock.asItem())) {
                droppedVaults++;
                CompoundTag tag = blockEntityTag(stack);
                if (tag != null && (tag.contains(VaultBlockEntity.NBT_VAULT_ID)
                    || tag.getBoolean(VaultBlockEntity.NBT_SNAPSHOT))) {
                    return fail("broken vault item still references data (must be empty)");
                }
            }
        }
        if (droppedDiamonds != DIAMONDS) {
            return fail("break dropped " + droppedDiamonds + " diamonds, expected " + DIAMONDS);
        }
        if (droppedVaults != 1) {
            return fail("break dropped " + droppedVaults + " vault items, expected 1");
        }
        drops.forEach(ItemEntity::discard);

        // ---- 2b. 创造模式拆：只掉内容物，不掉方块本身（用户 2026-12-04 补）
        level.setBlockAndUpdate(pos, vaultBlock.defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity creativeBreak)) {
            return fail("no vault block entity for the creative-break scenario");
        }
        creativeBreak.ensureContents();
        creativeBreak.getInventoryOfBlock().insertItem(0, new ItemStack(Items.DIAMOND, DIAMONDS), false);
        VaultDataStores.flushAll();
        creativeBreak.markPlayerBroke();
        level.destroyBlock(pos, false);
        List<ItemEntity> creativeDrops = itemsNear(level, pos, stack -> true);
        int creativeDiamonds = 0;
        int creativeVaultItems = 0;
        for (ItemEntity drop : creativeDrops) {
            if (drop.getItem().is(Items.DIAMOND)) {
                creativeDiamonds += drop.getItem().getCount();
            } else if (drop.getItem().is(vaultBlock.asItem())) {
                creativeVaultItems++;
            }
        }
        if (creativeDiamonds != DIAMONDS) {
            return fail("creative break dropped " + creativeDiamonds + " diamonds, expected " + DIAMONDS);
        }
        if (creativeVaultItems != 0) {
            return fail("creative break dropped the vault block item (should drop contents only)");
        }
        creativeDrops.forEach(ItemEntity::discard);

        // ---- 3. 空物品放回去：必须是空库
        level.setBlockAndUpdate(pos, vaultBlock.defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity replaced)) {
            return fail("no vault block entity after re-placement");
        }
        replaced.ensureContents();
        if (countDiamondsIn(replaced.getInventoryOfBlock()) != 0) {
            return fail("plain vault item restored contents (it should be empty)");
        }

        // ---- 4. 创造中键：快照 → 原件拆掉后仍能复原内容
        replaced.getInventoryOfBlock().insertItem(0, new ItemStack(Items.DIAMOND, DIAMONDS), false);
        VaultDataStores.flushAll();

        ItemStack picked = new ItemStack(vaultBlock);
        replaced.writePickBlockData(picked);
        CompoundTag pickTag = blockEntityTag(picked);
        if (pickTag == null || !pickTag.contains(VaultBlockEntity.NBT_VAULT_ID)) {
            return fail("creative pick did not carry a snapshot reference");
        }
        if (!pickTag.getBoolean(VaultBlockEntity.NBT_SNAPSHOT)) {
            return fail("creative pick is missing the snapshot flag");
        }
        if (pickTag.contains("Payload")) {
            return fail("creative pick must not embed the payload in the item");
        }
        CreateVaultLogistics.LOGGER.info("[selftest] creative snapshot: uuid={}", pickTag.getUUID(VaultBlockEntity.NBT_VAULT_ID));

        breakVault(level, pos);
        itemsNear(level, pos, stack -> true).forEach(ItemEntity::discard);

        level.setBlockAndUpdate(pos, vaultBlock.defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity fromSnapshot)) {
            return fail("no vault block entity after placing the creative item");
        }
        fromSnapshot.loadWithComponents(pickTag, level.registryAccess());
        fromSnapshot.ensureContents();
        int restored = countDiamondsIn(fromSnapshot.getInventoryOfBlock());
        if (restored != DIAMONDS) {
            return fail("snapshot placement restored " + restored + " diamonds, expected " + DIAMONDS);
        }
        if (pickTag.getUUID(VaultBlockEntity.NBT_VAULT_ID).equals(fromSnapshot.getVaultId())) {
            return fail("placed vault reused the snapshot uuid instead of creating a new record");
        }

        // ---- 6. 多方块：合并 + 2×2/3×3 一次性放置 + 安山 24 长上限
        if (!checkMultiblock(level, vaultBlock, pos)) {
            return false;
        }

        // ---- 7. 3×3×24 被挖掉一列之后，应该分裂成"最大截面优先"的矩形
        if (!checkBreakdown(level, vaultBlock, pos)) {
            return false;
        }

        // ---- 7. 截面优先：3×3 的短残段要赢过 2×2 的长段（用户 2026-12-04 明确）
        if (!checkWidthPriority(level, vaultBlock, pos)) {
            return false;
        }

        // ---- 8. 横竖全部变体注册、可放置、槽位正确、互不合并
        if (!checkAllVariants(level, pos)) {
            return false;
        }
        if (!checkVerticalVaults(level, pos)) {
            return false;
        }
        if (!checkGasDimensionCapacity(level, pos)) {
            return false;
        }
        if (!checkCapacitySnapshot(level, pos)) {
            return false;
        }
        if (!checkGasMultiblockFill(level, pos)) {
            return false;
        }
        if (!checkGasSplitFill(level, pos)) {
            return false;
        }

        // ---- 9. 坚固板：计件额度（P2）
        if (!checkSturdy(level, pos)) {
            return false;
        }

        // ---- 10. 黄铜：类型表 + 大整数计数（P2）
        if (!checkBrass(level, pos)) {
            return false;
        }

        // ---- 11. 铜：每方块 1 个流体槽（P3）
        if (!checkCopper(level, pos)) {
            return false;
        }

        // ---- 12. 配方（P4）
        if (!checkRecipes(level)) {
            return false;
        }

        // ---- 13. 装置搬运：引用式 mounted storage（P4）
        if (!checkMountedStorage(level, pos)) {
            return false;
        }

        // ---- 14. 非玩家破坏：记录保留，同 uuid 方块回位后内容还在（§10.14）
        if (!checkNonPlayerReclaim(level, pos)) {
            return false;
        }

        // ---- 15. 非玩家真破坏：同一 tick 末掉内容、删记录（§10.15）
        if (!checkNonPlayerDestruction(level, pos)) {
            return false;
        }

        // ---- 15b. 同位置换成另一座保险库：旧内容仍要掉落，旧记录不能留成孤儿
        if (!checkReplacementByDifferentVault(level, pos)) {
            return false;
        }

        // ---- 15c. 记录已被搬到另一坐标：旧坐标的延迟结算不能误删新位置的内容
        if (!checkMovedRecordIsNotDroppedAtOldPosition(level, pos)) {
            return false;
        }

        // ---- 16. /vaultlogistics records：列表 + 清理孤儿（§10.16）
        if (!checkRecordsCommand(level, pos)) {
            return false;
        }

        // ---- 17. Sable 子层级：物理结构里的方块不认领自己的记录（§10.17）
        if (!checkSubLevelClaim(level, pos)) {
            return false;
        }

        // ---- 18. 被"搬走"而不是被破坏：Clearable/活塞移动不能清内容（§10.17）
        if (!checkMovingRemoval(level, pos)) {
            return false;
        }

        // ---- 19. 升级工具：整单升级 + 内容迁移（§7.6）
        if (!checkUpgradeKit(level, pos)) {
            return false;
        }

        // ---- 20. 主世界复制：蓝图/结构方块/Schematic 粘贴必须得到空库（§10.20）
        if (!checkMainWorldCopy(level, pos)) {
            return false;
        }

        // ---- 21. 打包机卸货：黄铜"一格超过一组" + 坚固板"跨格额度"（§10.9）
        if (!checkPackagerUnpack(level, pos)) {
            return false;
        }

        // ---- 22. 仓库账本：真实站点审计 + 版本递增 + 快照聚合
        if (!checkWarehouseLedger(level, pos)) {
            return false;
        }

        // ---- 23. 仓库订单：只从同一网络且类型匹配的打包机打包
        if (!checkStockOrderPackagerSelection(level, pos)) {
            return false;
        }

        // ---- 23b. 气体订单遵循同一网络/类型规则
        if (!checkGasStockOrderPackagerSelection(level, pos)) {
            return false;
        }

        // ---- 23c. 过期预留不能挡住本次发货计划
        if (!checkExpiredItemReservationsDoNotBlockPlan(level, pos)) {
            return false;
        }

        // ---- 23d. 同种流体的小包裹合并到单包上限
        if (!checkFluidPackageConsolidation(level, pos)) {
            return false;
        }

        // ---- 23e. 同种气体的小气球合并到单气球上限（且目标必须能整只接收）
        if (!checkGasBalloonConsolidation(level, pos)) {
            return false;
        }

        // ---- 24. 发送端口：贴在检查站背面容器上的普通打包机
        if (!checkSendPorts(level, pos)) {
            return false;
        }

        // ---- 24b. 原版大箱子：两半必须当成同一个容器（两边的发送端口都要识别）
        if (!checkLargeChestContainerRecognition(level, pos)) {
            return false;
        }

        // ---- 25. 分拣仓库地址：检查站声明的地址允许重复，存储地址仍唯一
        if (!checkStagingAddressRegistry(level, pos)) {
            return false;
        }

        // ---- 26. Create: Biotech 的生物纸箱是 PackageItem，检查站要能把它当物品转发
        if (!checkBiotechCardboardBox(level, pos)) {
            return false;
        }

        // ---- 27. 手持剪贴板右键站点：选第一条未勾选、未占用的 # 地址
        if (!checkStationClipboardFill(level, pos)) {
            return false;
        }

        // ---- 28. Shift-wrenching a vault must behave like a player break: contents
        // and record settle immediately, and the empty vault block item arrives in the
        // player's inventory instead of being deferred or lost.
        if (!checkWrenchDismantle(level, pos)) {
            return false;
        }

        // ---- 29. 收尾：不污染世界
        level.removeBlock(pos, false);
        itemsNear(level, pos, stack -> true).forEach(ItemEntity::discard);
        return true;
    }

    /**
     * A broken {@code minecraft:mineable/pickaxe} tag makes every pickaxe lose the ability
     * to mine blocks. The air vaults are registered only when Create: Crafted Beginning
     * is installed, so their tag entries must be optional; otherwise the whole tag fails
     * to load in packs without CCB.
     */
    private static boolean checkMiningTags() {
        ItemStack pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
        if (!pickaxe.isCorrectToolForDrops(Blocks.STONE.defaultBlockState())
            || !Blocks.STONE.defaultBlockState().is(BlockTags.MINEABLE_WITH_PICKAXE)) {
            return fail("minecraft:mineable/pickaxe failed to load; pickaxes cannot mine stone");
        }
        Block vaultBlock = AllVaults.block(VaultVariants.IRON_ANDESITE);
        if (!pickaxe.isCorrectToolForDrops(vaultBlock.defaultBlockState())) {
            return fail("our vault block is not mineable with a pickaxe");
        }
        if (VaultVariants.airEnabled()) {
            VaultVariant air = VaultVariants.byId("iron_air_vault").orElseThrow();
            if (!pickaxe.isCorrectToolForDrops(AllVaults.block(air).defaultBlockState())) {
                return fail("the air vault lost its pickaxe tag while CCB is installed");
            }
        }
        CreateVaultLogistics.LOGGER.info("[selftest] mining tags: pickaxe can mine stone and vaults");
        return true;
    }

    /**
     * Create's wrench calls {@code onSneakWrenched} and then destroys the block
     * without a player-aware {@code playerWillDestroy} pass. The vault must mark
     * itself player-broken before that destruction, and hand the empty block item
     * to the player like Create's own wrench pickup.
     */
    private static boolean checkWrenchDismantle(ServerLevel level, BlockPos origin) {
        BlockPos wrenchPos = origin.offset(4, 0, 4);
        clearRegion(level, wrenchPos.offset(-2, -2, -2), wrenchPos.offset(2, 2, 2));

        VaultVariant variant = VaultVariants.IRON_ANDESITE;
        Block vaultBlock = AllVaults.block(variant);
        level.setBlockAndUpdate(wrenchPos, vaultBlock.defaultBlockState());
        if (!(level.getBlockEntity(wrenchPos) instanceof VaultBlockEntity vault)) {
            return fail("no vault block entity for the wrench dismantle check");
        }
        vault.ensureContents();
        ItemStack leftover = vault.getInventoryOfBlock()
            .insertItem(0, new ItemStack(Items.DIAMOND, 5), false);
        if (!leftover.isEmpty()) {
            return fail("could not prefill the vault for the wrench dismantle check");
        }
        UUID vaultId = vault.getVaultId();

        var player = FakePlayerFactory.get(level,
            new GameProfile(UUID.randomUUID(), "vault_wrench"));
        player.getInventory().clearContent();
        player.getAbilities().mayBuild = true;
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AllItems.WRENCH.get()));
        UseOnContext context = new UseOnContext(player, InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(wrenchPos), Direction.UP, wrenchPos, false));
        var result = player.getItemInHand(InteractionHand.MAIN_HAND).useOn(context);
        player.setShiftKeyDown(false);
        if (!result.consumesAction()) {
            return fail("wrench use did not dismantle the vault");
        }
        if (!level.getBlockState(wrenchPos).isAir()) {
            return fail("shift-wrench did not remove the vault block");
        }
        if (vaultId == null || !VaultDataStores.of(level).get(vaultId).isEmpty()) {
            return fail("shift-wrench left the vault record behind");
        }

        int heldVaultItems = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(vaultBlock.asItem())) {
                heldVaultItems += stack.getCount();
            }
        }
        int groundVaultItems = itemsNear(level, wrenchPos,
            stack -> stack.is(vaultBlock.asItem())).stream()
            .mapToInt(entity -> entity.getItem().getCount()).sum();
        int droppedDiamonds = itemsNear(level, wrenchPos,
            stack -> stack.is(Items.DIAMOND)).stream()
            .mapToInt(entity -> entity.getItem().getCount()).sum();
        if (heldVaultItems != 1 || groundVaultItems != 0) {
            return fail("shift-wrench vault item result: inventory=" + heldVaultItems
                + " ground=" + groundVaultItems + ", expected inventory=1 ground=0");
        }
        if (droppedDiamonds != 5) {
            return fail("shift-wrench dropped " + droppedDiamonds
                + " diamonds, expected 5");
        }

        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        itemsNear(level, wrenchPos, stack -> true).forEach(ItemEntity::discard);
        clearRegion(level, wrenchPos.offset(-2, -2, -2), wrenchPos.offset(2, 2, 2));
        CreateVaultLogistics.LOGGER.info(
            "[selftest] shift-wrench: contents settle immediately and the vault block goes to the player");
        return true;
    }

    /**
     * 发送端口 = 贴在检查站背面容器上的普通打包机。这里验证三件事：
     * 贴着的被认出来、通电的不算、只是相邻但背面朝别处的不算；并且入队后能算出地址。
     */
    private static boolean checkSendPorts(ServerLevel level, BlockPos origin) {
        BlockPos container = origin.offset(40, 10, 40);
        clearRegion(level, container.offset(-3, -3, -3), container.offset(3, 3, 3));
        level.setBlockAndUpdate(container, Blocks.CHEST.defaultBlockState());

        // 检查站贴在箱子东面：FACING=EAST，背面（反方向）正好是箱子。
        BlockPos checkpointPos = container.east();
        level.setBlockAndUpdate(checkpointPos, AllVaults.INBOUND_CHECKPOINT.get().defaultBlockState()
            .setValue(StockTickerBlock.FACING, Direction.EAST));
        if (!(level.getBlockEntity(checkpointPos) instanceof InboundCheckpointBlockEntity checkpoint)) {
            return fail("no checkpoint block entity for the send-port check");
        }

        // 北面：正常贴着（背面朝南 = 箱子）。
        BlockPos attachedPos = container.north();
        level.setBlockAndUpdate(attachedPos, AllBlocks.PACKAGER.getDefaultState()
            .setValue(PackagerBlock.FACING, Direction.NORTH));

        // 南面：贴着但被红石通电，会自己从箱子打包，不算端口。
        BlockPos poweredPos = container.south();
        level.setBlockAndUpdate(poweredPos, AllBlocks.PACKAGER.getDefaultState()
            .setValue(PackagerBlock.FACING, Direction.SOUTH)
            .setValue(PackagerBlock.POWERED, true));

        // 西面：和箱子相邻，但背面朝南，没有贴在这个箱子上，不算端口。
        BlockPos loosePos = container.west();
        level.setBlockAndUpdate(loosePos, AllBlocks.PACKAGER.getDefaultState()
            .setValue(PackagerBlock.FACING, Direction.NORTH));

        List<PackagerBlockEntity> ports = checkpoint.sendPorts();
        if (ports.size() != 1 || !ports.get(0).getBlockPos().equals(attachedPos)) {
            return fail("send-port scan found " + ports.size()
                + " packagers, expected only the one attached to the container");
        }
        if (checkpoint.skippedSendPorts() != 1) {
            return fail("powered packager was not reported as skipped");
        }

        PackagerBlockEntity port = ports.get(0);
        if (!SendPorts.enqueue(port, "selftest_addr", List.of(new ItemStack(Items.DIAMOND, 3)))) {
            return fail("attached packager refused a send-port package");
        }
        if (!"selftest_addr".equals(SendPorts.address(port))) {
            return fail("send port did not track the queued address");
        }
        if (SendPorts.canAccept(port, "other_addr")) {
            return fail("busy send port accepted a second destination address");
        }
        if (port.queuedExitingPackages.size() != 1) {
            return fail("send port queue did not receive the package");
        }

        clearRegion(level, container.offset(-3, -3, -3), container.offset(3, 3, 3));
        itemsNear(level, container, stack -> true).forEach(ItemEntity::discard);
        return true;
    }

    /**
     * Vanilla double chests have two blocks but one 54-slot inventory. A send port
     * or warehouse packager attached to either half must be recognized under the
     * same container.
     */
    private static boolean checkLargeChestContainerRecognition(ServerLevel level, BlockPos origin) {
        BlockPos primary = origin.offset(100, 10, 20);
        BlockPos other = primary.east();
        BlockPos checkpointPos = primary.south();
        clearRegion(level, primary.offset(-4, -4, -4), other.offset(6, 6, 6));
        level.setBlockAndUpdate(primary, Blocks.CHEST.defaultBlockState()
            .setValue(ChestBlock.FACING, Direction.NORTH)
            .setValue(ChestBlock.TYPE, ChestType.LEFT));
        level.setBlockAndUpdate(other, Blocks.CHEST.defaultBlockState()
            .setValue(ChestBlock.FACING, Direction.NORTH)
            .setValue(ChestBlock.TYPE, ChestType.RIGHT));
        if (!(level.getBlockEntity(primary) instanceof ChestBlockEntity primaryChest)
            || !(level.getBlockEntity(other) instanceof ChestBlockEntity otherChest)) {
            return fail("double chest did not create both chest block entities");
        }
        if (!WarehouseBindingScanner.containerKey(primaryChest)
            .equals(WarehouseBindingScanner.containerKey(otherChest))) {
            return fail("double chest halves resolved to different container keys");
        }

        level.setBlockAndUpdate(checkpointPos, AllVaults.INBOUND_CHECKPOINT.get().defaultBlockState()
            .setValue(StockTickerBlock.FACING, Direction.SOUTH));
        if (!(level.getBlockEntity(checkpointPos) instanceof InboundCheckpointBlockEntity checkpoint)) {
            return fail("no checkpoint for the double chest check");
        }
        UUID network = UUID.randomUUID();
        CompoundTag checkpointTag = new CompoundTag();
        checkpointTag.putUUID("Freq", network);
        checkpoint.loadWithComponents(checkpointTag, level.registryAccess());

        // One port on each half, both backed by the chest's 54-slot inventory.
        level.setBlockAndUpdate(primary.north(), AllBlocks.PACKAGER.getDefaultState()
            .setValue(PackagerBlock.FACING, Direction.NORTH));
        level.setBlockAndUpdate(other.south(), AllBlocks.PACKAGER.getDefaultState()
            .setValue(PackagerBlock.FACING, Direction.SOUTH));
        if (SendPorts.find(level, primary).size() != 2 || checkpoint.sendPorts().size() != 2) {
            return fail("double chest did not expose both send ports: "
                + "sendPorts=" + checkpoint.sendPorts().size());
        }

        var stationBlock = AllVaults.WAREHOUSE_STATION.get();
        BlockPos stationPos = primary.above();
        level.setBlockAndUpdate(stationPos, stationBlock.defaultBlockState()
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACING,
                Direction.NORTH)
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACE,
                net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        if (!(level.getBlockEntity(stationPos)
            instanceof io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity station)) {
            return fail("no station for the double chest check");
        }
        CompoundTag stationTag = new CompoundTag();
        stationTag.putUUID("Freq", network);
        stationTag.putString("Address", "large_chest_test");
        station.loadWithComponents(stationTag, level.registryAccess());
        if (station.containerBlocks().size() != 2
            || !station.covers(primary) || !station.covers(other)) {
            return fail("station did not cover both halves of the double chest");
        }
        var bindings = WarehouseBindingScanner.scan(level, network, List.of(station));
        var binding = bindings.stream()
            .filter(candidate -> "large_chest_test".equals(candidate.address()))
            .findFirst().orElse(null);
        if (binding == null || binding.packagers().size() != 2) {
            return fail("double chest warehouse binding missed a packager on the other half");
        }

        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.unregister(station);
        level.removeBlockEntity(checkpointPos);
        level.setBlockAndUpdate(checkpointPos, Blocks.AIR.defaultBlockState());
        clearRegion(level, primary.offset(-4, -4, -4), other.offset(6, 6, 6));
        CreateVaultLogistics.LOGGER.info(
            "[selftest] double chest: both halves share one container and both send ports");
        return true;
    }

    /**
     * 检查站声明的 staging 地址就是“分拣仓库”标记：该地址下允许任意多个站点；
     * 普通存储地址仍然只能有一个站点。
     */
    private static boolean checkStagingAddressRegistry(ServerLevel level, BlockPos origin) {
        BlockPos firstPos = origin.offset(60, 10, 60);
        BlockPos secondPos = origin.offset(62, 10, 60);
        clearRegion(level, firstPos.offset(-2, -2, -2), secondPos.offset(2, 2, 2));
        var stationBlock = AllVaults.WAREHOUSE_STATION.get();
        var state = stationBlock.defaultBlockState()
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACING,
                Direction.NORTH)
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACE,
                net.minecraft.world.level.block.state.properties.AttachFace.FLOOR);
        level.setBlockAndUpdate(firstPos, state);
        level.setBlockAndUpdate(secondPos, state);
        if (!(level.getBlockEntity(firstPos)
            instanceof io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity first)
            || !(level.getBlockEntity(secondPos)
                instanceof io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity second)) {
            return fail("no warehouse station block entities for the staging address check");
        }

        UUID network = UUID.randomUUID();
        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.registerStagingAddress(
            level, network, "staging_test");
        CompoundTag stagingTag = new CompoundTag();
        stagingTag.putUUID("Freq", network);
        stagingTag.putString("Address", "staging_test");
        first.loadWithComponents(stagingTag, level.registryAccess());
        second.loadWithComponents(stagingTag, level.registryAccess());
        if (!io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.register(first)) {
            return fail("first staging warehouse was rejected");
        }
        if (!io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.register(second)) {
            return fail("a second warehouse with the staging address was rejected");
        }
        if (io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork
            .stagingStations(level, network, "staging_test").size() != 2) {
            return fail("staging address did not expose both warehouses");
        }
        if (!first.conflictReasons().isEmpty() || !second.conflictReasons().isEmpty()) {
            return fail("staging-address duplicates were incorrectly flagged as conflicts");
        }

        // A normal storage address still rejects duplicates.
        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.unregister(first);
        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.unregister(second);
        CompoundTag storageTag = new CompoundTag();
        storageTag.putUUID("Freq", network);
        storageTag.putString("Address", "storage_test");
        first.loadWithComponents(storageTag, level.registryAccess());
        second.loadWithComponents(storageTag, level.registryAccess());
        if (!io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.register(first)) {
            return fail("first storage station was rejected");
        }
        if (io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.register(second)) {
            return fail("duplicate storage address was accepted");
        }
        if (!first.conflictReasons().contains(
                io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.ConflictReason
                    .DUPLICATE_ADDRESS)
            || !second.conflictReasons().contains(
                io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.ConflictReason
                    .DUPLICATE_ADDRESS)
            || !io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork
                .stations(level, network).isEmpty()) {
            return fail("duplicate storage address was not excluded from sorting targets");
        }

        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.unregister(first);
        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.unregister(second);
        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.unregisterStagingAddress(
            level, network, "staging_test");

        // Two stations on the same container: only the first may register.
        BlockPos containerPos = origin.offset(66, 10, 66);
        level.setBlockAndUpdate(containerPos, Blocks.CHEST.defaultBlockState());
        BlockPos topPos = containerPos.above();
        BlockPos bottomPos = containerPos.below();
        level.setBlockAndUpdate(topPos, stationBlock.defaultBlockState()
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACE,
                net.minecraft.world.level.block.state.properties.AttachFace.FLOOR)
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACING,
                Direction.NORTH));
        level.setBlockAndUpdate(bottomPos, stationBlock.defaultBlockState()
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACE,
                net.minecraft.world.level.block.state.properties.AttachFace.CEILING)
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACING,
                Direction.NORTH));
        if (!(level.getBlockEntity(topPos)
            instanceof io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity top)
            || !(level.getBlockEntity(bottomPos)
                instanceof io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity bottom)) {
            return fail("no warehouse station block entities for the container-occupancy check");
        }
        if (!io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity
            .hasStationOn(level, containerPos)) {
            return fail("attached stations were not detected on the shared container");
        }
        CompoundTag topTag = new CompoundTag();
        topTag.putUUID("Freq", network);
        topTag.putString("Address", "container_a");
        top.loadWithComponents(topTag, level.registryAccess());
        CompoundTag bottomTag = new CompoundTag();
        bottomTag.putUUID("Freq", network);
        bottomTag.putString("Address", "container_b");
        bottom.loadWithComponents(bottomTag, level.registryAccess());
        if (!io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.register(top)) {
            return fail("first station on the container was rejected");
        }
        if (io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.register(bottom)) {
            return fail("a second station on the same container was accepted");
        }
        if (!top.conflictReasons().contains(
                io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.ConflictReason
                    .SHARED_CONTAINER)
            || !bottom.conflictReasons().contains(
                io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.ConflictReason
                    .SHARED_CONTAINER)
            || !io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork
                .stations(level, network).isEmpty()) {
            return fail("stations sharing a container were not excluded from sorting targets");
        }
        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.unregister(top);
        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.unregister(bottom);

        clearRegion(level, firstPos.offset(-2, -2, -2), secondPos.offset(2, 2, 2));
        clearRegion(level, containerPos.offset(-2, -2, -2), containerPos.offset(2, 2, 2));
        CreateVaultLogistics.LOGGER.info(
            "[selftest] staging address: duplicates allowed, storage address stays unique");
        CreateVaultLogistics.LOGGER.info(
            "[selftest] one warehouse station per container");
        return true;
    }

    /**
     * Create: Biotech 的生物纸箱（{@code CapturedEntityBoxItem}）继承 Create 的
     * {@link PackageItem}，并通过 mixin 在没有普通包裹内容时把纸箱自身当作虚拟内容返回。
     * 检查站应当照常把它识别为包裹，拆出纸箱本身，再作为物品重新打包发往目标仓库。
     *
     * <p>用反射调用 Biotech 的 {@code createFilledBox}，避免为可选模组增加编译依赖。
     */
    private static boolean checkBiotechCardboardBox(ServerLevel level, BlockPos origin) {
        if (!net.neoforged.fml.ModList.get().isLoaded("create_biotech")) {
            CreateVaultLogistics.LOGGER.info(
                "[selftest] create_biotech absent; skipping cardboard box check");
            return true;
        }

        ItemStack capturedBox;
        try {
            var boxItem = BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath("create_biotech", "cardboard_box"));
            if (boxItem == Items.AIR) {
                return fail("create_biotech is loaded but create_biotech:cardboard_box is missing");
            }
            Class<?> helper = Class.forName(
                "com.nobodiiiii.createbiotech.content.cardboardbox.CapturedEntityBoxHelper");
            ItemStack filled = (ItemStack) helper
                .getMethod("createFilledBox", net.minecraft.world.item.Item.class,
                    net.minecraft.world.entity.EntityType.class)
                .invoke(null, boxItem, net.minecraft.world.entity.EntityType.PIG);
            if (filled.isEmpty() || !PackageItem.isPackage(filled)) {
                return fail("Biotech filled box is not recognized as a Create package");
            }
            ItemStackHandler inner = PackageItem.getContents(filled);
            if (inner.getSlots() == 0 || inner.getStackInSlot(0).isEmpty()
                || !ItemStack.isSameItemSameComponents(inner.getStackInSlot(0), filled)) {
                return fail("Biotech box virtual self contents are missing");
            }
            if (!filled.has(DataComponents.CUSTOM_DATA)
                || !filled.get(DataComponents.CUSTOM_DATA).copyTag().contains("CapturedEntity")) {
                return fail("Biotech box has no CapturedEntity data");
            }
            capturedBox = filled;
        } catch (ReflectiveOperationException | ClassCastException failure) {
            return fail("could not create a Biotech cardboard box: " + failure);
        }

        BlockPos stagingPos = origin.offset(-40, 10, 70);
        BlockPos checkpointPos = stagingPos.east();
        BlockPos packagerPos = stagingPos.north();
        BlockPos targetVaultPos = stagingPos.offset(6, 0, 0);
        BlockPos targetStationPos = targetVaultPos.above();
        clearRegion(level, stagingPos.offset(-3, -2, -3), targetVaultPos.offset(3, 3, 8));

        level.setBlockAndUpdate(stagingPos, Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(targetVaultPos,
            AllVaults.block(VaultVariants.byId("iron_andesite_vault").orElseThrow()).defaultBlockState());
        var stationBlock = AllVaults.WAREHOUSE_STATION.get();
        level.setBlockAndUpdate(targetStationPos, stationBlock.defaultBlockState()
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACING,
                Direction.NORTH)
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACE,
                net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        if (!(level.getBlockEntity(targetStationPos)
            instanceof io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity station)
            || !station.targetPos().equals(targetVaultPos)) {
            return fail("no attached target station for the Biotech cardboard box check");
        }
        UUID network = UUID.randomUUID();
        CompoundTag stationTag = new CompoundTag();
        stationTag.putUUID("Freq", network);
        stationTag.putString("Address", "biotech_target");
        station.loadWithComponents(stationTag, level.registryAccess());
        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.register(station);

        level.setBlockAndUpdate(checkpointPos, AllVaults.INBOUND_CHECKPOINT.get().defaultBlockState()
            .setValue(StockTickerBlock.FACING, Direction.EAST));
        level.setBlockAndUpdate(packagerPos, AllBlocks.PACKAGER.getDefaultState()
            .setValue(PackagerBlock.FACING, Direction.NORTH));
        if (!(level.getBlockEntity(checkpointPos)
            instanceof InboundCheckpointBlockEntity checkpoint)
            || !(level.getBlockEntity(packagerPos) instanceof PackagerBlockEntity packager)
            || !(level.getBlockEntity(stagingPos) instanceof net.minecraft.world.Container staging)) {
            return fail("failed to place the Biotech cardboard box staging setup");
        }
        CompoundTag checkpointTag = new CompoundTag();
        checkpointTag.putUUID("Freq", network);
        checkpoint.loadWithComponents(checkpointTag, level.registryAccess());
        checkpoint.setStagingAddress("");
        staging.setItem(0, capturedBox.copy());
        staging.setChanged();

        if (checkpoint.readIncoming().stream()
            .noneMatch(stack -> ItemStack.isSameItemSameComponents(stack, capturedBox))) {
            return fail("checkpoint did not recognize the Biotech cardboard box as an incoming item");
        }
        checkpoint.dispatch(null);
        if (packager.queuedExitingPackages.isEmpty()) {
            return fail("checkpoint did not queue the Biotech box for target biotech_target ("
                + checkpoint.lastFailure() + ")");
        }

        boolean forwarded = false;
        for (var queued : packager.queuedExitingPackages) {
            ItemStack packageStack = queued.stack;
            if (!PackageItem.isPackage(packageStack)
                || !"biotech_target".equals(PackageItem.getAddress(packageStack))) {
                continue;
            }
            ItemStackHandler contents = PackageItem.getContents(packageStack);
            for (int slot = 0; slot < contents.getSlots(); slot++) {
                ItemStack item = contents.getStackInSlot(slot);
                if (!ItemStack.isSameItemSameComponents(item, capturedBox)) {
                    continue;
                }
                if (!item.has(DataComponents.CUSTOM_DATA)
                    || !item.get(DataComponents.CUSTOM_DATA).copyTag().contains("CapturedEntity")) {
                    return fail("forwarded Biotech box lost its CapturedEntity data");
                }
                forwarded = true;
            }
        }
        if (!forwarded) {
            return fail("queued Biotech package did not contain the captured box item");
        }
        if (!staging.getItem(0).isEmpty()) {
            return fail("staging still contains the Biotech box after dispatch");
        }

        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.unregister(station);
        level.removeBlockEntity(checkpointPos);
        level.setBlockAndUpdate(checkpointPos, Blocks.AIR.defaultBlockState());
        level.removeBlockEntity(packagerPos);
        level.setBlockAndUpdate(packagerPos, Blocks.AIR.defaultBlockState());
        level.removeBlockEntity(targetStationPos);
        level.setBlockAndUpdate(targetStationPos, Blocks.AIR.defaultBlockState());
        breakVault(level, targetVaultPos);
        itemsNear(level, targetVaultPos, stack -> true).forEach(ItemEntity::discard);
        clearRegion(level, stagingPos.offset(-3, -2, -3), targetVaultPos.offset(3, 3, 8));
        CreateVaultLogistics.LOGGER.info(
            "[selftest] Biotech cardboard box: recognized as package, inner item forwarded intact");
        return true;
    }

    /**
     * The station quick-fill takes the first unchecked # entry from the held clipboard
     * that is not occupied on the network and not this station's current address.
     * It must walk pages/entries in order and advance on a second use.
     */
    private static boolean checkStationClipboardFill(ServerLevel level, BlockPos origin) {
        BlockPos base = origin.offset(-80, 10, 70);
        BlockPos chestA = base;
        BlockPos chestB = base.offset(4, 0, 0);
        BlockPos stationAPos = chestA.above();
        BlockPos stationBPos = chestB.above();
        clearRegion(level, base.offset(-3, -2, -3), chestB.offset(3, 3, 4));

        level.setBlockAndUpdate(chestA, Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(chestB, Blocks.CHEST.defaultBlockState());
        var stationBlock = AllVaults.WAREHOUSE_STATION.get();
        var stationState = stationBlock.defaultBlockState()
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACING,
                Direction.NORTH)
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACE,
                net.minecraft.world.level.block.state.properties.AttachFace.FLOOR);
        level.setBlockAndUpdate(stationAPos, stationState);
        level.setBlockAndUpdate(stationBPos, stationState);
        if (!(level.getBlockEntity(stationAPos)
            instanceof io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity stationA)
            || !(level.getBlockEntity(stationBPos)
                instanceof io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity stationB)) {
            return fail("no warehouse stations for the clipboard quick-fill check");
        }

        UUID network = UUID.randomUUID();
        CompoundTag tagA = new CompoundTag();
        tagA.putUUID("Freq", network);
        tagA.putString("Address", "current");
        stationA.loadWithComponents(tagA, level.registryAccess());
        CompoundTag tagB = new CompoundTag();
        tagB.putUUID("Freq", network);
        tagB.putString("Address", "taken");
        stationB.loadWithComponents(tagB, level.registryAccess());
        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.register(stationA);
        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.register(stationB);

        ItemStack clipboard = AllBlocks.CLIPBOARD.asStack();
        List<List<ClipboardEntry>> pages = List.of(
            List.of(
                new ClipboardEntry(true, Component.literal("#checked")),
                new ClipboardEntry(false, Component.literal("not an address")),
                new ClipboardEntry(false, Component.literal("#taken")),
                new ClipboardEntry(false, Component.literal("#current")),
                new ClipboardEntry(false, Component.literal("#"))
            ),
            List.of(
                new ClipboardEntry(false, Component.literal("#alpha")),
                new ClipboardEntry(false, Component.literal("#alpha")),
                new ClipboardEntry(false, Component.literal("#beta"))
            )
        );
        clipboard.set(AllDataComponents.CLIPBOARD_CONTENT,
            new ClipboardContent(ClipboardType.WRITTEN, pages, false));

        String first = StationAddressCandidates.nextClipboardAddress(level, stationA, clipboard);
        if (!"alpha".equals(first)) {
            return fail("clipboard quick-fill selected " + first + ", expected alpha");
        }
        if (!stationA.setAddress(first)) {
            return fail("clipboard quick-fill could not set alpha");
        }
        // On a second clipboard the previously assigned alpha is now this station's
        // current address and must be skipped; beta is the next valid entry.
        ItemStack secondClipboard = AllBlocks.CLIPBOARD.asStack();
        secondClipboard.set(AllDataComponents.CLIPBOARD_CONTENT,
            new ClipboardContent(ClipboardType.WRITTEN, List.of(List.of(
                new ClipboardEntry(false, Component.literal("#alpha")),
                new ClipboardEntry(false, Component.literal("#taken")),
                new ClipboardEntry(false, Component.literal("#beta"))
            )), false));
        String second = StationAddressCandidates.nextClipboardAddress(level, stationA, secondClipboard);
        if (!"beta".equals(second)) {
            return fail("clipboard quick-fill second use selected " + second + ", expected beta");
        }

        ItemStack noValid = AllBlocks.CLIPBOARD.asStack();
        noValid.set(AllDataComponents.CLIPBOARD_CONTENT,
            new ClipboardContent(ClipboardType.WRITTEN, List.of(List.of(
                new ClipboardEntry(false, Component.literal("#taken")),
                new ClipboardEntry(true, Component.literal("#free")),
                new ClipboardEntry(false, Component.literal("plain text"))
            )), false));
        if (StationAddressCandidates.nextClipboardAddress(level, stationA, noValid) != null) {
            return fail("clipboard quick-fill accepted an occupied/checked entry");
        }

        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.unregister(stationA);
        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.unregister(stationB);
        clearRegion(level, base.offset(-3, -2, -3), chestB.offset(3, 3, 4));
        CreateVaultLogistics.LOGGER.info(
            "[selftest] station clipboard quick-fill: first unchecked, unused # address; advances on reuse");
        return true;
    }

    /** 造一块 3×3×2 的保险库，验证合并、安山长度上限、以及一次性铺一层的目标计算。 */
    private static boolean checkMultiblock(ServerLevel level, Block vaultBlock, BlockPos origin) {
        BlockPos base = origin.offset(24, 8, 0);
        // 自检会在同一个世界反复跑，先清出一块干净区域，避免上次失败留下的方块污染连通块。
        clearRegion(level, base.offset(-2, -2, -2), base.offset(5, 5, 3));
        // defaultBlockState 的 axis 默认是 X，这里显式钉成 Z，免得把截面和长轴搞反。
        BlockState vaultState = vaultBlock.defaultBlockState()
            .setValue(com.simibubi.create.content.logistics.vault.ItemVaultBlock.HORIZONTAL_AXIS, Direction.Axis.Z);
        java.util.List<BlockPos> slab = new java.util.ArrayList<>();
        for (int l = 0; l < 2; l++) {
            for (int a = 0; a < 3; a++) {
                for (int b = 0; b < 3; b++) {
                    BlockPos p = base.offset(a, b, l);
                    level.setBlockAndUpdate(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                    level.setBlockAndUpdate(p, vaultState);
                    slab.add(p);
                }
            }
        }

        if (!(level.getBlockEntity(base) instanceof VaultBlockEntity part)) {
            return fail("no block entity for the multiblock slab");
        }
        VaultMultiblockPartitioner.reform(level, base);

        VaultBlockEntity controller = null;
        for (BlockPos p : slab) {
            if (level.getBlockEntity(p) instanceof VaultBlockEntity be && be.isController()) {
                controller = be;
                break;
            }
        }
        if (controller == null) {
            return fail("3x3x2 slab did not merge (no controller)");
        }
        if (controller.getWidth() != 3 || controller.getHeight() != 2) {
            return fail("merged slab is " + controller.getWidth() + "x" + controller.getHeight() + ", expected 3x2");
        }
        if (controller.getMaxLength(Direction.Axis.Z, 3) != 24) {
            return fail("andesite max length is " + controller.getMaxLength(Direction.Axis.Z, 3) + ", expected 24");
        }

        // 能力拼装必须覆盖**每一个**方块：P1 曾把长轴映射到 Y，导致 3 长以上的多方块只认第一块。
        int perBlock = controller.slots();
        IItemHandler combined = controller.getItemHandlerForSide();
        if (combined == null || combined.getSlots() != perBlock * 18) {
            return fail("combined item handler has " + (combined == null ? -1 : combined.getSlots())
                + " slots, expected " + perBlock * 18);
        }
        BlockPos lastPos = base.offset(2, 2, 1);
        combined.insertItem(17 * perBlock, new ItemStack(Items.DIRT, 1), false);
        if (!(level.getBlockEntity(lastPos) instanceof VaultBlockEntity lastBE)
            || !lastBE.getInventoryOfBlock().getStackInSlot(0).is(Items.DIRT)) {
            return fail("combined inventory did not write through to the last block of the multiblock");
        }

        // 两个 3×3×3 并排（宽度方向）：必须切成两个完整 3×3×3，而不是
        // 3×3×3 + 2×2×3 + 1×1×3 这种错位碎条（截图里的拼接墙）。
        BlockPos sideBase = origin.offset(24, 8, 10);
        clearRegion(level, sideBase.offset(-2, -2, -2), sideBase.offset(7, 5, 4));
        java.util.List<BlockPos> sideBlocks = new java.util.ArrayList<>();
        for (int x = 0; x < 6; x++) {
            for (int y = 0; y < 3; y++) {
                for (int z = 0; z < 3; z++) {
                    BlockPos p = sideBase.offset(x, y, z);
                    level.setBlockAndUpdate(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                    level.setBlockAndUpdate(p, vaultState);
                    sideBlocks.add(p);
                }
            }
        }
        VaultMultiblockPartitioner.reform(level, sideBase);
        java.util.Map<String, Integer> sideShapes = new java.util.TreeMap<>();
        for (BlockPos p : sideBlocks) {
            if (level.getBlockEntity(p) instanceof VaultBlockEntity be && be.isController()) {
                sideShapes.merge("w" + be.getWidth() + "xl" + be.getHeight(), 1, Integer::sum);
            }
        }
        if (!sideShapes.equals(java.util.Map.of("w3xl3", 2))) {
            return fail("two 3x3 vaults side by side partitioned as " + sideShapes
                + ", expected {w3xl3=2}");
        }
        clearRegion(level, sideBase.offset(-2, -2, -2), sideBase.offset(7, 5, 4));

        // 按 Create 的判定公式，沿着 controller 的 +Z 端再铺一层（3×3 个方块）
        BlockPos extendPos = controller.getBlockPos().relative(Direction.SOUTH, controller.getHeight());
        java.util.List<BlockPos> targets = VaultBlockItem.computeMultiPlaceTargets(
            level, extendPos, Direction.SOUTH, new ItemStack(vaultBlock)
        );
        if (targets.size() != 9) {
            return fail("multi-place targets = " + targets.size() + ", expected 9");
        }
        for (BlockPos target : targets) {
            if (target.getZ() != extendPos.getZ()) {
                return fail("multi-place target " + target + " is not on the extension plane");
            }
        }

        // 真实流程是"先放第一块，再把这一层补满"：把 extendPos 放上之后应只剩 8 个目标。
        level.setBlockAndUpdate(extendPos, vaultState);
        java.util.List<BlockPos> afterFirst = VaultBlockItem.computeMultiPlaceTargets(
            level, extendPos, Direction.SOUTH, new ItemStack(vaultBlock)
        );
        if (afterFirst.size() != 8) {
            return fail("multi-place after the first block = " + afterFirst.size() + ", expected 8");
        }
        level.setBlockAndUpdate(extendPos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());

        // 宽度 1 的单方块不允许一次性铺一层（和原版保险库一致）
        BlockPos single = base.offset(6, 0, 0);
        level.setBlockAndUpdate(single, vaultState);
        java.util.List<BlockPos> singleTargets = VaultBlockItem.computeMultiPlaceTargets(
            level, single.offset(0, 0, 1), Direction.SOUTH, new ItemStack(vaultBlock)
        );
        if (!singleTargets.isEmpty()) {
            return fail("multi-place should not trigger on a 1-wide vault");
        }
        level.setBlockAndUpdate(single, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());

        // 只清理真正放下去的方块；extendPos 那一层只是算了目标，没放。
        for (BlockPos p : slab) {
            level.setBlockAndUpdate(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        }
        itemsNear(level, lastPos, stack -> true).forEach(ItemEntity::discard);
        return true;
    }

    /**
     * 复现用户 2026-12-04 报告的场景：3×3×24，从一端"上排中间"连续挖 4 格。
     *
     * <p>期望（最大截面优先）：主体 3×3×20，端部残料形成 2×2×4 + 若干 1×1×4。
     * 这里把每一步的实际分裂结果打印出来，方便对照。
     */
    private static boolean checkBreakdown(ServerLevel level, Block vaultBlock, BlockPos origin) {
        BlockPos base = origin.offset(-40, 8, 0);
        clearRegion(level, base.offset(-2, -2, -2), base.offset(4, 4, 26));
        BlockState vaultState = vaultBlock.defaultBlockState()
            .setValue(com.simibubi.create.content.logistics.vault.ItemVaultBlock.HORIZONTAL_AXIS, Direction.Axis.Z);
        int length = 24;
        java.util.List<BlockPos> all = new java.util.ArrayList<>();
        for (int l = 0; l < length; l++) {
            for (int a = 0; a < 3; a++) {
                for (int b = 0; b < 3; b++) {
                    BlockPos p = base.offset(a, b, l);
                    level.setBlockAndUpdate(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                    level.setBlockAndUpdate(p, vaultState);
                    all.add(p);
                }
            }
        }
        if (!(level.getBlockEntity(base) instanceof VaultBlockEntity part)) {
            return fail("no block entity for the breakdown slab");
        }
        VaultMultiblockPartitioner.reform(level, base);

        // 从一端（l=0..3）的"上排中间"（x 中间、y 最高）挖 4 格；每挖一格就让它重新结算一次。
        for (int l = 0; l < 4; l++) {
            breakVault(level, base.offset(1, 2, l));
            itemsNear(level, base.offset(1, 2, l), stack -> true).forEach(ItemEntity::discard);
            if (level.getBlockEntity(base.offset(0, 0, 4)) instanceof VaultBlockEntity anchor) {
                VaultMultiblockPartitioner.reform(level, base.offset(0, 0, 4));
            }
        }

        int remaining = 0;
        int covered = 0;
        java.util.Map<String, Integer> shapes = new java.util.TreeMap<>();
        for (BlockPos p : all) {
            if (level.getBlockState(p).isAir()) {
                continue;
            }
            remaining++;
            if (level.getBlockEntity(p) instanceof VaultBlockEntity be && be.isController()) {
                int width = be.getWidth();
                int height = be.getHeight();
                covered += width * width * height;
                String shape = "w" + width + "xl" + height;
                shapes.merge(shape, 1, Integer::sum);
                CreateVaultLogistics.LOGGER.info("[selftest]   {} at {}", shape, be.getBlockPos());
            }
        }
        CreateVaultLogistics.LOGGER.info("[selftest] breakdown: blocks={} shapes={} covered={}",
            remaining, shapes, covered);
        if (covered != remaining) {
            return fail("partition covers " + covered + " blocks but " + remaining + " remain");
        }
        boolean expected = shapes.getOrDefault("w3xl20", 0) == 1
            && shapes.getOrDefault("w2xl4", 0) == 1
            && shapes.getOrDefault("w1xl4", 0) == 4;
        if (!expected) {
            return fail("breakdown is " + shapes + ", expected {w3xl20=1, w2xl4=1, w1xl4=4}");
        }

        for (int l = 0; l < length; l++) {
            for (int a = 0; a < 3; a++) {
                for (int b = 0; b < 3; b++) {
                    level.setBlockAndUpdate(base.offset(a, b, l),
                        net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                }
            }
        }
        return true;
    }

    /**
     * 形状：z=0 一整层 3×3（9 格）+ z=1..3 只有 2×2（12 格）。
     *
     * <p>截面优先 ⇒ {@code 3×3×1 + 2×2×3}；体积优先会得到 {@code 2×2×4 + 5 个单格}。
     * 这条测试就是用来钉死"任何时候都截面优先"的（用户 2026-12-04）。
     */
    private static boolean checkWidthPriority(ServerLevel level, Block vaultBlock, BlockPos origin) {
        BlockPos base = origin.offset(0, 8, 40);
        clearRegion(level, base.offset(-2, -2, -2), base.offset(5, 5, 6));
        BlockState vaultState = vaultBlock.defaultBlockState()
            .setValue(com.simibubi.create.content.logistics.vault.ItemVaultBlock.HORIZONTAL_AXIS, Direction.Axis.Z);

        java.util.List<BlockPos> placed = new java.util.ArrayList<>();
        for (int a = 0; a < 3; a++) {
            for (int b = 0; b < 3; b++) {
                level.setBlockAndUpdate(base.offset(a, b, 0), vaultState);
                placed.add(base.offset(a, b, 0));
            }
        }
        for (int l = 1; l <= 3; l++) {
            for (int a = 0; a < 2; a++) {
                for (int b = 0; b < 2; b++) {
                    level.setBlockAndUpdate(base.offset(a, b, l), vaultState);
                    placed.add(base.offset(a, b, l));
                }
            }
        }

        VaultMultiblockPartitioner.reform(level, base);

        java.util.Map<String, Integer> shapes = new java.util.TreeMap<>();
        int covered = 0;
        for (BlockPos p : placed) {
            if (level.getBlockEntity(p) instanceof VaultBlockEntity be && be.isController()) {
                shapes.merge("w" + be.getWidth() + "xl" + be.getHeight(), 1, Integer::sum);
                covered += be.getWidth() * be.getWidth() * be.getHeight();
            }
        }
        CreateVaultLogistics.LOGGER.info("[selftest] width-priority: blocks={} shapes={}", placed.size(), shapes);
        if (covered != placed.size()) {
            return fail("width-priority partition covers " + covered + " of " + placed.size());
        }
        if (shapes.getOrDefault("w3xl1", 0) != 1 || shapes.getOrDefault("w2xl3", 0) != 1) {
            return fail("width-priority is " + shapes + ", expected {w3xl1=1, w2xl3=1}");
        }

        for (BlockPos p : placed) {
            level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
        }
        return true;
    }

    /**
     * 19 个变体的"注册 + 放置 + 容量 + 隔离"扫描（P1 收尾的主验收项）：
     *
     * <ul>
     *   <li>每个变体都放得下来，方块实体认的变体、槽位数、方块实体类型都对；</li>
     *   <li>19 个变体拿到 <b>互不相同</b> 的 BE 类型（Create 的联通只按类型判定，共用就会串味）；</li>
     *   <li>19 个物品 id 都在物品注册表里、id 就是变体 id；</li>
     *   <li>铁框安山合金贴金框安山合金 <b>不合并</b>（"金框贴钻石框不合并"的正面证据）；</li>
     *   <li>拆掉之后侧车记录被删干净（不是留一堆孤儿文件）；</li>
     *   <li>创造页注册在案；强制重建后正好"原版 + 19"共 20 格，且顺序与 {@link VaultVariants#ALL} 一致。</li>
     * </ul>
     */
    private static boolean checkAllVariants(ServerLevel level, BlockPos origin) {
        BlockPos base = origin.offset(0, 8, -40);
        clearRegion(level, base.offset(-4, -2, -2),
            base.offset(VaultVariants.count() * 4 + 4, 4, 4));

        Set<BlockEntityType<?>> types = new HashSet<>();
        // 物品族的铁档基准（= vaultCapacity，默认 20）：别的档按倍率算，不写死 20。
        int itemBase = VaultVariants.IRON_ANDESITE.slotsPerBlock();
        int placed = 0;
        for (VaultVariant variant : VaultVariants.ALL) {
            BlockPos pos = base.offset(placed * 4, 0, 0);
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(pos, AllVaults.block(variant).defaultBlockState());
            if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity be)) {
                return fail("no block entity after placing " + variant.id());
            }
            if (!be.variant().equals(variant)) {
                return fail("block entity of " + variant.id() + " reports variant " + be.variant().id());
            }
            int expectedSlots = switch (variant.function()) {
                case STURDY -> variant.sturdyBudget();
                case BRASS -> variant.brassTypes();
                case COPPER -> 1;
                case AIR -> 1;
                default -> itemBase * variant.tierMultiplier();
            };
            if (be.slots() != expectedSlots) {
                return fail(variant.id() + " has " + be.slots() + " slots, expected " + expectedSlots);
            }
            boolean kindBacked = switch (variant.function()) {
                case STURDY -> be.storage() instanceof SturdyStorage;
                case BRASS -> be.storage() instanceof BrassStorage;
                case COPPER -> be.storage() instanceof CopperStorage;
                case AIR -> be.storage().getClass().getSimpleName().equals("GasVaultStorage");
                default -> be.storage() instanceof ItemSlotStorage;
            };
            if (!kindBacked) {
                return fail(variant.id() + " is not backed by the storage type of its function");
            }
            if (variant.function() == VaultFunction.AIR
                && !GasCompatLoader.selfTest(level, pos)) {
                return fail(variant.id() + " gas capability rejected a real gas");
            }
            if (variant.function() == VaultFunction.AIR
                && be.storage().capacityUnits() != variant.gasCapacityUnits()) {
                return fail(variant.id() + " gas capacity is "
                    + be.storage().capacityUnits());
            }
            if (be.getType() != AllVaults.blockEntityType(variant)) {
                return fail(variant.id() + " uses the wrong block entity type");
            }
            if (variant.isVertical() == be.getBlockState()
                .hasProperty(com.simibubi.create.content.logistics.vault.ItemVaultBlock.HORIZONTAL_AXIS)) {
                return fail(variant.id() + " has the wrong axis state for its orientation");
            }
            types.add(be.getType());
            if (!BuiltInRegistries.ITEM.getKey(AllVaults.item(variant))
                .equals(CreateVaultLogistics.asResource(variant.id()))) {
                return fail("item of " + variant.id() + " is registered under the wrong id");
            }
            placed++;
        }
        if (placed != VaultVariants.count() || VaultVariants.count() != placed) {
            return fail("variant sweep placed " + placed + " of " + VaultVariants.count() + " variants");
        }
        if (types.size() != VaultVariants.count()) {
            return fail("only " + types.size() + " distinct block entity types for "
                + VaultVariants.count() + " variants");
        }
        CreateVaultLogistics.LOGGER.info("[selftest] variant sweep: {} variants, {} distinct block entity types, "
            + "slots {}-{}", placed, types.size(), VaultVariants.ALL.get(0).slotsPerBlock(),
            VaultVariants.ALL.get(VaultVariants.ALL.size() - 1).slotsPerBlock());

        // ---- 相邻的不同变体不许合并
        VaultVariant goldAndesite = VaultVariants.byId("gold_andesite_vault").orElseThrow();
        BlockPos left = base.offset(0, 3, 0);
        BlockPos right = base.offset(1, 3, 0);
        level.setBlockAndUpdate(left, AllVaults.block(VaultVariants.IRON_ANDESITE).defaultBlockState());
        level.setBlockAndUpdate(right, AllVaults.block(goldAndesite).defaultBlockState());
        VaultMultiblockPartitioner.reform(level, left);
        VaultBlockEntity leftBE = level.getBlockEntity(left) instanceof VaultBlockEntity be ? be : null;
        VaultBlockEntity rightBE = level.getBlockEntity(right) instanceof VaultBlockEntity be ? be : null;
        if (leftBE == null || rightBE == null) {
            return fail("block entity missing for the isolation check");
        }
        if (leftBE.getWidth() != 1 || leftBE.getHeight() != 1
            || rightBE.getWidth() != 1 || rightBE.getHeight() != 1) {
            return fail("different vault variants merged: " + leftBE.getWidth() + "x" + leftBE.getHeight()
                + " next to " + rightBE.getWidth() + "x" + rightBE.getHeight());
        }
        breakVault(level, left);
        breakVault(level, right);
        itemsNear(level, left, stack -> true).forEach(ItemEntity::discard);

        // ---- 拆掉每个变体：记录必须被删掉，不掉孤儿
        for (int i = 0; i < placed; i++) {
            BlockPos pos = base.offset(i * 4, 0, 0);
            if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity be)) {
                continue;
            }
            be.ensureContents();
            UUID id = be.getVaultId();
            if (id == null) {
                return fail("variant " + be.variant().id() + " did not create a record");
            }
            breakVault(level, pos);
            if (VaultDataStores.of(level).get(id).isPresent()) {
                return fail("side-car record of " + be.variant().id() + " survived the break");
            }
            itemsNear(level, pos, stack -> true).forEach(ItemEntity::discard);
        }

        // ---- 创造页
        if (!BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(VaultCreativeTab.TAB.getKey())) {
            return fail("creative tab " + VaultCreativeTab.TAB.getKey().location() + " is not registered");
        }
        // 服务端平时要等玩家打开创造页才构建内容；这里主动触发一次，好把"20 个物品"真的断言掉。
        CreativeModeTabs.tryRebuildTabContents(level.enabledFeatures(), true, level.registryAccess());
        List<ItemStack> displayed = List.copyOf(VaultCreativeTab.TAB.get().getDisplayItems());
        if (displayed.isEmpty()) {
            return fail("creative tab contents are still empty after a forced rebuild");
        }
        CreateVaultLogistics.LOGGER.info("[selftest] creative tab: {} stacks, first={}", displayed.size(),
            BuiltInRegistries.ITEM.getKey(displayed.get(0).getItem()));
        if (displayed.size() != VaultVariants.count() + 6) {
            return fail("creative tab has " + displayed.size() + " stacks, expected "
                + (VaultVariants.count() + 6));
        }
        if (!BuiltInRegistries.ITEM.getKey(displayed.get(0).getItem())
            .equals(ResourceLocation.fromNamespaceAndPath("create", "item_vault"))) {
            return fail("creative tab does not start with create:item_vault");
        }
        for (int i = 0; i < VaultVariants.ALL.size(); i++) {
            String expected = VaultVariants.ALL.get(i).id();
            String actual = BuiltInRegistries.ITEM.getKey(displayed.get(i + 1).getItem()).getPath();
            if (!expected.equals(actual)) {
                return fail("creative tab slot " + (i + 1) + " is " + actual + ", expected " + expected);
            }
        }
        String[] kits = {"gold_vault_upgrade_kit", "diamond_vault_upgrade_kit", "netherite_vault_upgrade_kit"};
        int kitStart = 1 + VaultVariants.count();
        for (int i = 0; i < kits.length; i++) {
            String actual = BuiltInRegistries.ITEM.getKey(displayed.get(kitStart + i).getItem()).getPath();
            if (!kits[i].equals(actual)) {
                return fail("creative tab slot " + (kitStart + i) + " is " + actual + ", expected " + kits[i]);
            }
        }
        if (!BuiltInRegistries.ITEM.getKey(displayed.get(kitStart + 3).getItem()).getPath()
            .equals("warehouse_station")) {
            return fail("creative tab slot " + (kitStart + 3) + " is not warehouse_station");
        }
        if (!BuiltInRegistries.ITEM.getKey(displayed.get(kitStart + 4).getItem()).getPath()
            .equals("inbound_checkpoint")) {
            return fail("creative tab slot " + (kitStart + 4) + " is not inbound_checkpoint");
        }

        clearRegion(level, base.offset(-4, -2, -2),
            base.offset(VaultVariants.count() * 4 + 4, 4, 4));
        return true;
    }

    /**
     * 竖向保险库：状态只有 large，长轴沿 Y；3×3 截面沿 Y 铺层、拼多方块、
     * 拼完整物品能力，升级工具也必须保持竖向方向。
     */
    private static boolean checkVerticalVaults(ServerLevel level, BlockPos origin) {
        VaultVariant variant = VaultVariants.byId("iron_andesite_vault_vertical").orElseThrow();
        VaultVariant gold = VaultVariants.byId("gold_andesite_vault_vertical").orElseThrow();
        BlockState state = AllVaults.block(variant).defaultBlockState();
        if (state.hasProperty(com.simibubi.create.content.logistics.vault.ItemVaultBlock.HORIZONTAL_AXIS)) {
            return fail("vertical vault state still carries HORIZONTAL_AXIS");
        }
        if (VaultBlock.axisOf(state) != Direction.Axis.Y) {
            return fail("vertical vault does not report axis Y");
        }
        if (AllVaults.blockEntityType(variant)
            .equals(AllVaults.blockEntityType(VaultVariants.IRON_ANDESITE))) {
            return fail("vertical and horizontal vaults share a block entity type");
        }

        BlockPos base = origin.offset(0, 8, 60);
        clearRegion(level, base.offset(-2, -2, -2), base.offset(5, 8, 5));
        List<BlockPos> slab = new java.util.ArrayList<>();
        for (int along = 0; along < 2; along++) {
            for (int a = 0; a < 3; a++) {
                for (int b = 0; b < 3; b++) {
                    BlockPos p = VaultBlock.partPosition(base, Direction.Axis.Y, along, a, b);
                    level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
                    level.setBlockAndUpdate(p, state);
                    slab.add(p);
                }
            }
        }
        VaultMultiblockPartitioner.reform(level, base);
        VaultBlockEntity controller = null;
        for (BlockPos p : slab) {
            if (level.getBlockEntity(p) instanceof VaultBlockEntity be && be.isController()) {
                controller = be;
                break;
            }
        }
        if (controller == null) {
            return fail("3x3x2 vertical slab did not merge");
        }
        if (controller.getWidth() != 3 || controller.getHeight() != 2) {
            return fail("vertical slab is " + controller.getWidth() + "x" + controller.getHeight()
                + ", expected 3x2");
        }
        if (controller.getMaxLength(Direction.Axis.Y, 3) != 24) {
            return fail("vertical andesite max length is "
                + controller.getMaxLength(Direction.Axis.Y, 3) + ", expected 24");
        }

        int perBlock = controller.slots();
        IItemHandler combined = controller.getItemHandlerForSide();
        if (combined == null || combined.getSlots() != perBlock * 18) {
            return fail("vertical combined item handler has "
                + (combined == null ? -1 : combined.getSlots())
                + " slots, expected " + perBlock * 18);
        }
        BlockPos lastPos = VaultBlock.partPosition(base, Direction.Axis.Y, 1, 2, 2);
        combined.insertItem(17 * perBlock, new ItemStack(Items.DIRT, 1), false);
        if (!(level.getBlockEntity(lastPos) instanceof VaultBlockEntity lastBE)
            || !lastBE.getInventoryOfBlock().getStackInSlot(0).is(Items.DIRT)) {
            return fail("vertical combined inventory did not write to the last block");
        }

        // 贴着顶面再铺一层 3×3，和横向的多放规则一致。
        BlockPos extendPos = base.relative(Direction.UP, controller.getHeight());
        List<BlockPos> targets = VaultBlockItem.computeMultiPlaceTargets(
            level, extendPos, Direction.UP, new ItemStack(AllVaults.item(variant)));
        if (targets.size() != 9) {
            return fail("vertical multi-place targets = " + targets.size() + ", expected 9");
        }
        for (BlockPos target : targets) {
            if (target.getY() != extendPos.getY()) {
                return fail("vertical multi-place target " + target + " is not on the top plane");
            }
        }
        level.setBlockAndUpdate(extendPos, state);
        List<BlockPos> afterFirst = VaultBlockItem.computeMultiPlaceTargets(
            level, extendPos, Direction.UP, new ItemStack(AllVaults.item(variant)));
        if (afterFirst.size() != 8) {
            return fail("vertical multi-place after the first block = "
                + afterFirst.size() + ", expected 8");
        }
        level.setBlockAndUpdate(extendPos, Blocks.AIR.defaultBlockState());

        // 升级工具换档时必须保持竖向，而不是把方块变成横向形态。
        controller.ensureContents();
        controller.storage().insertItem(0, new ItemStack(Items.DIAMOND, 4), false);
        io.github.Ling.create_vault_logistics.vault.upgrade.VaultUpgradeKitItem
            .upgradeForTest(level, base);
        if (level.getBlockState(base).getBlock() != AllVaults.block(gold)
            || !(level.getBlockEntity(base) instanceof VaultBlockEntity upgraded)
            || !upgraded.variant().equals(gold)) {
            return fail("upgrade kit did not preserve the vertical orientation");
        }
        int diamonds = 0;
        for (BlockPos p : slab) {
            if (level.getBlockEntity(p) instanceof VaultBlockEntity part) {
                diamonds += countDiamondsIn(part.getInventoryOfBlock());
            }
        }
        if (diamonds != 4) {
            return fail("vertical upgrade lost contents: " + diamonds + " diamonds");
        }

        for (BlockPos p : slab) {
            breakVault(level, p);
        }
        itemsNear(level, base, stack -> true).forEach(ItemEntity::discard);
        clearRegion(level, base.offset(-2, -2, -2), base.offset(5, 8, 5));
        CreateVaultLogistics.LOGGER.info(
            "[selftest] vertical vault: axis Y, 3x3x2 merge, combined handler, multi-place, upgrade keeps orientation");
        return true;
    }

    /**
     * 气密库容量必须跟随维度环境压力：主世界 1 atm、下界 1.6 atm、末地 0.4 atm。
     * 这与 CCB 解包机“只填到环境压力”的语义一致。
     */
    private static boolean checkGasDimensionCapacity(ServerLevel overworld, BlockPos origin) {
        if (!VaultVariants.airEnabled()) {
            return true;
        }
        VaultVariant air = VaultVariants.byId("iron_air_vault").orElseThrow();
        if (!checkGasCapacityAt(overworld, findAir(overworld, origin.offset(0, 8, -60)),
            air, 80_000)) {
            return false;
        }
        ServerLevel nether = overworld.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        if (nether == null) {
            return fail("nether level is missing");
        }
        if (!checkGasCapacityAt(nether, findAir(nether, nether.getSharedSpawnPos()),
            air, 128_000)) {
            return false;
        }
        ServerLevel end = overworld.getServer().getLevel(net.minecraft.world.level.Level.END);
        if (end == null) {
            return fail("end level is missing");
        }
        if (!checkGasCapacityAt(end, findAir(end, end.getSharedSpawnPos()),
            air, 32_000)) {
            return false;
        }
        CreateVaultLogistics.LOGGER.info(
            "[selftest] air vault capacity: overworld=80k nether=128k end=32k GU");
        return true;
    }

    private static boolean checkGasCapacityAt(ServerLevel level, BlockPos pos,
                                              VaultVariant air, long expected) {
        clearRegion(level, pos.offset(-2, -2, -2), pos.offset(2, 2, 2));
        level.setBlockAndUpdate(pos, AllVaults.block(air).defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity be)) {
            return fail("no air vault block entity in " + level.dimension().location());
        }
        long actual = be.storage().capacityUnits();
        clearRegion(level, pos.offset(-2, -2, -2), pos.offset(2, 2, 2));
        if (actual != expected) {
            return fail("air vault capacity in " + level.dimension().location()
                + " is " + actual + ", expected " + expected);
        }
        return true;
    }

    /**
     * Config changes are frozen into the block that was placed with the old value;
     * only a newly placed block picks up the new config.
     */
    private static boolean checkCapacitySnapshot(ServerLevel level, BlockPos origin) {
        if (!VaultVariants.airEnabled()) {
            return true;
        }
        VaultVariant air = VaultVariants.byId("iron_air_vault").orElseThrow();
        BlockPos firstPos = findAir(level, origin.offset(4, 8, -60));
        clearRegion(level, firstPos.offset(-2, -2, -2), firstPos.offset(2, 2, 2));
        level.setBlockAndUpdate(firstPos, AllVaults.block(air).defaultBlockState());
        if (!(level.getBlockEntity(firstPos) instanceof VaultBlockEntity first)) {
            return fail("no first air vault for config snapshot test");
        }
        long before = first.storage().capacityUnits();
        int configured = VaultConfig.AIR_VOLUME_LITERS.get();
        try {
            VaultConfig.AIR_VOLUME_LITERS.set(configured * 2);
            BlockPos secondPos = findAir(level, origin.offset(8, 8, -60));
            clearRegion(level, secondPos.offset(-2, -2, -2), secondPos.offset(2, 2, 2));
            level.setBlockAndUpdate(secondPos, AllVaults.block(air).defaultBlockState());
            if (!(level.getBlockEntity(secondPos) instanceof VaultBlockEntity second)) {
                return fail("no second air vault for config snapshot test");
            }
            long after = second.storage().capacityUnits();
            long stillOld = first.storage().capacityUnits();
            clearRegion(level, secondPos.offset(-2, -2, -2), secondPos.offset(2, 2, 2));
            if (stillOld != before) {
                return fail("config change resized an existing air vault: " + before
                    + " -> " + stillOld);
            }
            if (after <= before) {
                return fail("new air vault did not use the new config: " + after
                    + " vs old " + before);
            }
        } finally {
            VaultConfig.AIR_VOLUME_LITERS.set(configured);
            clearRegion(level, firstPos.offset(-2, -2, -2), firstPos.offset(2, 2, 2));
        }
        return true;
    }

    /**
     * Two connected air vault blocks must accept the same gas twice, including
     * spilling into the second block when the first is full.
     */
    private static boolean checkGasMultiblockFill(ServerLevel level, BlockPos origin) {
        if (!VaultVariants.airEnabled()) {
            return true;
        }
        VaultVariant air = VaultVariants.byId("iron_air_vault").orElseThrow();
        BlockPos pos = findAir(level, origin.offset(12, 8, -60));
        clearRegion(level, pos.offset(-2, -2, -2), pos.offset(2, 4, 2));
        BlockState airState = AllVaults.block(air).defaultBlockState()
            .setValue(com.simibubi.create.content.logistics.vault.ItemVaultBlock.HORIZONTAL_AXIS,
                Direction.Axis.Z);
        level.setBlockAndUpdate(pos, airState);
        level.setBlockAndUpdate(pos.offset(0, 0, 1), airState);
        VaultMultiblockPartitioner.reform(level, pos);
        boolean ok;
        try {
            ok = GasCompatLoader.selfTestMultiblock(level, pos, 10_000);
        } finally {
            clearRegion(level, pos.offset(-2, -2, -2), pos.offset(2, 4, 2));
        }
        if (!ok) {
            return fail("1x1x2 air vault rejected the second 10k GU fill");
        }
        return true;
    }

    private static boolean checkGasSplitFill(ServerLevel level, BlockPos origin) {
        if (!VaultVariants.airEnabled()) {
            return true;
        }
        VaultVariant air = VaultVariants.byId("iron_air_vault").orElseThrow();
        BlockPos pos = findAir(level, origin.offset(16, 8, -60));
        clearRegion(level, pos.offset(-2, -2, -2), pos.offset(2, 5, 2));
        BlockState airState = AllVaults.block(air).defaultBlockState()
            .setValue(com.simibubi.create.content.logistics.vault.ItemVaultBlock.HORIZONTAL_AXIS,
                Direction.Axis.Z);
        level.setBlockAndUpdate(pos, airState);
        level.setBlockAndUpdate(pos.offset(0, 0, 1), airState);
        level.setBlockAndUpdate(pos.offset(0, 0, 2), airState);
        VaultMultiblockPartitioner.reform(level, pos);
        boolean ok;
        try {
            ok = GasCompatLoader.selfTestSplit(level, pos, 10_000);
        } finally {
            clearRegion(level, pos.offset(-2, -2, -2), pos.offset(2, 5, 2));
        }
        if (!ok) {
            return fail("1x1x3 air vault rejected the 71k+10k split fill");
        }
        return true;
    }

    /**
     * 坚固板：**计件额度**（PLAN §4.2，P2 的主验收项）。
     *
     * <p>用钻石档（1200 额度）跑一遍：塞 1100 件 → 再塞 200 只收 100 → 满额拒收 → 比较器按件数 15 →
     * 落盘读回 1200 → 抽走 10 格（640 件）后比较器掉到 7 → 拆方块，剩下的 560 件逐个掉出来、记录删除。
     */
    private static boolean checkSturdy(ServerLevel level, BlockPos origin) {
        // 贴着出生点放（同一区块）：掉落物要能被 itemsNear 查到，见 itemsNear 的注释。
        BlockPos pos = origin.offset(0, 3, 8);
        clearRegion(level, pos.offset(-3, -2, -3), pos.offset(3, 3, 3));

        VaultVariant variant = VaultVariants.byId("diamond_sturdy_vault").orElseThrow();
        level.setBlockAndUpdate(pos, AllVaults.block(variant).defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity be)) {
            return fail("no block entity for the sturdy vault");
        }
        if (!(be.storage() instanceof SturdyStorage sturdy)) {
            return fail("diamond_sturdy_vault is not backed by SturdyStorage");
        }
        if (sturdy.budget() != 1200 || sturdy.capacityUnits() != 1200 || sturdy.getSlots() != 1) {
            return fail("diamond sturdy budget is " + sturdy.budget() + " slots=" + sturdy.getSlots()
                + ", expected 1200/1 empty compact slot");
        }

        insertAcross(sturdy, new ItemStack(Items.COBBLESTONE, 1100));
        if (sturdy.usedUnits() != 1100) {
            return fail("sturdy used " + sturdy.usedUnits() + " items, expected 1100");
        }
        ItemStack leftover = insertAcross(sturdy, new ItemStack(Items.COBBLESTONE, 200));
        if (leftover.getCount() != 100 || sturdy.usedUnits() != 1200) {
            return fail("sturdy budget overrun: leftover=" + leftover.getCount() + " used=" + sturdy.usedUnits());
        }
        if (sturdy.insertItem(0, new ItemStack(Items.DIAMOND, 1), false).getCount() != 1) {
            return fail("sturdy accepted an item after the budget was full");
        }
        if (be.comparatorLevel() != 15) {
            return fail("full sturdy vault comparator is " + be.comparatorLevel() + ", expected 15");
        }

        VaultDataStores.flushAll();
        VaultRecord record = VaultDataStores.of(level).get(be.getVaultId()).orElse(null);
        if (record == null || record.slots() != 1200) {
            return fail("sturdy record is missing or has the wrong capacity");
        }
        if (!record.payload().contains(
                io.github.Ling.create_vault_logistics.vault.data.ItemTemplateTable.TAG_TABLE,
                net.minecraft.nbt.Tag.TAG_INT_ARRAY)
            || !record.payload().contains(
                io.github.Ling.create_vault_logistics.vault.data.ItemTemplateTable.TAG_TEMPLATES,
                net.minecraft.nbt.Tag.TAG_LIST)
            || record.payload().contains("Entries")) {
            return fail("sturdy record was not encoded against a controller template table");
        }
        UUID tableId = record.payload().getUUID(
            io.github.Ling.create_vault_logistics.vault.data.ItemTemplateTable.TAG_TABLE);
        java.nio.file.Path tableFile = io.github.Ling.create_vault_logistics.vault.data.VaultTemplateStores
            .of(level).root().resolve(tableId + ".dat");
        if (!java.nio.file.Files.isRegularFile(tableFile)) {
            return fail("sturdy template table file is missing: " + tableFile);
        }
        SturdyStorage reloaded = new SturdyStorage(1200);
        reloaded.load(io.github.Ling.create_vault_logistics.vault.data.VaultTemplateStores.of(level)
            .decode(record.payload()), level.registryAccess());
        if (reloaded.usedUnits() != 1200) {
            return fail("reloaded sturdy record holds " + reloaded.usedUnits() + " items, expected 1200");
        }

        for (int i = 0; i < 10; i++) {
            sturdy.extractItem(0, 64, false);
        }
        if (sturdy.usedUnits() != 560 || be.comparatorLevel() != 7) {
            return fail("sturdy after extraction: used=" + sturdy.usedUnits()
                + " comparator=" + be.comparatorLevel() + ", expected 560 / 7");
        }

        // 新增一个不同的模板 -> 下次 flush 应把旧表复制成 .bak。
        ItemStack backupProbe = new ItemStack(Items.DIAMOND_SWORD);
        backupProbe.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
            net.minecraft.network.chat.Component.literal("template-backup-probe"));
        int probeSlot = sturdy.getSlots() - 1;
        if (!sturdy.insertItem(probeSlot, backupProbe, false).isEmpty()) {
            return fail("sturdy rejected the template backup probe");
        }
        VaultDataStores.flushAll();
        java.nio.file.Path tableBackup = tableFile.resolveSibling(tableId + ".dat.bak");
        if (!java.nio.file.Files.isRegularFile(tableBackup)) {
            return fail("sturdy template table backup is missing: " + tableBackup);
        }
        sturdy.extractItem(probeSlot, 1, false);
        if (sturdy.usedUnits() != 560) {
            return fail("sturdy backup probe was not removed cleanly");
        }
        CreateVaultLogistics.LOGGER.info("[selftest] sturdy template table + backup written");
        CreateVaultLogistics.LOGGER.info("[selftest] sturdy: budget 1200 exact, comparator 15 -> 7 after 640 extracted");

        breakVault(level, pos);
        if (VaultDataStores.of(level).get(record.uuid()).isPresent()) {
            return fail("sturdy record survived the break");
        }
        List<ItemEntity> sturdyDrops = itemsNear(level, pos, stack -> true);
        int dropped = 0;
        for (ItemEntity drop : sturdyDrops) {
            if (drop.getItem().is(Items.COBBLESTONE)) {
                dropped += drop.getItem().getCount();
            }
        }
        if (dropped != 560) {
            return fail("sturdy break dropped " + dropped + " items, expected 560");
        }
        itemsNear(level, pos, stack -> true).forEach(ItemEntity::discard);
        CreateVaultLogistics.LOGGER.info("[selftest] sturdy: 560 items dropped on break, record deleted");

        clearRegion(level, pos.offset(-3, -2, -3), pos.offset(3, 3, 3));
        return true;
    }

    /**
     * 黄铜：**类型表**（PLAN §4.3，P2 的第二项）。
     *
     * <p>金档 = 2 个类型位：同种合并（100+50=150）→ 异种占第 2 位 → 第三种被拒 →
     * **读取报真实数量、抽取一次最多一组** → 落盘读回 → 比较器按"占用的种类"给 15 → 拆方块按类型掉出来；
     * 最后单独验一次大数量（100,000 个钻石）拆块时只掉一个"超额堆叠"，数量不丢。
     */
    private static boolean checkBrass(ServerLevel level, BlockPos origin) {
        // 同样贴着出生点：金档黄铜（2 个类型位）放在东边 8 格。
        BlockPos pos = origin.offset(8, 3, 8);
        clearRegion(level, pos.offset(-3, -2, -3), pos.offset(9, 3, 3));

        VaultVariant variant = VaultVariants.byId("gold_brass_vault").orElseThrow();
        level.setBlockAndUpdate(pos, AllVaults.block(variant).defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity be)) {
            return fail("no block entity for the brass vault");
        }
        if (!(be.storage() instanceof BrassStorage brass)) {
            return fail("gold_brass_vault is not backed by BrassStorage");
        }
        if (brass.getSlots() != 2 || brass.capacityUnits() != 2) {
            return fail("gold brass has " + brass.getSlots() + " type slots, expected 2");
        }

        brass.insertItem(0, new ItemStack(Items.DIAMOND, 100), false);
        if (brass.amountInSlot(0) != 100 || brass.getStackInSlot(0).getCount() != 100) {
            return fail("brass amount/view mismatch: amount=" + brass.amountInSlot(0)
                + " view=" + brass.getStackInSlot(0).getCount() + " (view must be the real count)");
        }
        brass.insertItem(0, new ItemStack(Items.DIAMOND, 50), false);
        if (brass.amountInSlot(0) != 150 || brass.getStackInSlot(0).getCount() != 150) {
            return fail("same type did not merge: " + brass.amountInSlot(0) + " diamonds");
        }
        brass.insertItem(1, new ItemStack(Items.APPLE, 3), false);
        if (brass.amountInSlot(1) != 3) {
            return fail("second type did not occupy its own slot");
        }
        if (brass.insertItem(0, new ItemStack(Items.BREAD, 1), false).getCount() != 1
            || brass.insertItem(1, new ItemStack(Items.BREAD, 1), false).getCount() != 1) {
            return fail("brass accepted a third type although both type slots are taken");
        }

        // Create 的库存摘要就是这么读的：把每个槽的 getCount() 按物品加起来。这里应当读到 150，而不是 64。
        int summaryDiamonds = 0;
        for (int slot = 0; slot < brass.getSlots(); slot++) {
            ItemStack stack = brass.getStackInSlot(slot);
            if (stack.is(Items.DIAMOND)) {
                summaryDiamonds += stack.getCount();
            }
        }
        if (summaryDiamonds != 150) {
            return fail("inventory summary would read " + summaryDiamonds + " diamonds, expected 150");
        }

        ItemStack extracted = brass.extractItem(0, 500, false);
        if (extracted.getCount() != 64 || brass.amountInSlot(0) != 86) {
            return fail("brass extraction gave " + extracted.getCount() + " items, amount now "
                + brass.amountInSlot(0));
        }
        if (brass.getStackInSlot(0).getCount() != 86) {
            return fail("brass view after extraction is " + brass.getStackInSlot(0).getCount() + ", expected 86");
        }
        if (be.comparatorLevel() != 15) {
            return fail("2/2 brass types should give comparator 15, got " + be.comparatorLevel());
        }

        VaultDataStores.flushAll();
        VaultRecord record = VaultDataStores.of(level).get(be.getVaultId()).orElse(null);
        if (record == null || !record.payload().contains("Types")) {
            return fail("brass record is missing or has no Types payload");
        }
        BrassStorage reloaded = new BrassStorage(2);
        reloaded.load(record.payload(), level.registryAccess());
        if (reloaded.amountInSlot(0) != 86 || reloaded.amountInSlot(1) != 3) {
            return fail("reloaded brass record is " + reloaded.amountInSlot(0) + " / " + reloaded.amountInSlot(1));
        }
        CreateVaultLogistics.LOGGER.info(
            "[selftest] brass: view=150 real count, extract<=64, 2/2 types, comparator 15");

        breakVault(level, pos);
        if (VaultDataStores.of(level).get(record.uuid()).isPresent()) {
            return fail("brass record survived the break");
        }
        int droppedDiamonds = 0;
        int droppedApples = 0;
        for (ItemEntity drop : itemsNear(level, pos, stack -> true)) {
            if (drop.getItem().is(Items.DIAMOND)) {
                droppedDiamonds += drop.getItem().getCount();
            } else if (drop.getItem().is(Items.APPLE)) {
                droppedApples += drop.getItem().getCount();
            }
        }
        if (droppedDiamonds != 86 || droppedApples != 3) {
            return fail("brass break dropped " + droppedDiamonds + " diamonds / " + droppedApples + " apples");
        }
        itemsNear(level, pos, stack -> true).forEach(ItemEntity::discard);

        // 大数量：100,000 个钻石（> 64 组）拆块时只掉一个"超额堆叠"，拾取时原版会自己拆组。
        BlockPos bigPos = pos.offset(4, 0, 0);
        level.setBlockAndUpdate(bigPos, AllVaults.block(variant).defaultBlockState());
        if (!(level.getBlockEntity(bigPos) instanceof VaultBlockEntity bigBE)
            || !(bigBE.storage() instanceof BrassStorage bigBrass)) {
            return fail("no brass block entity for the large-amount check");
        }
        bigBrass.insertItem(0, new ItemStack(Items.DIAMOND, 100_000), false);
        breakVault(level, bigPos);
        List<ItemEntity> bigDrops = itemsNear(level, bigPos, stack -> stack.is(Items.DIAMOND));
        int bigTotal = 0;
        for (ItemEntity drop : bigDrops) {
            bigTotal += drop.getItem().getCount();
        }
        if (bigDrops.size() != 1 || bigTotal != 100_000) {
            return fail("large brass drop is " + bigDrops.size() + " entities holding " + bigTotal
                + " diamonds, expected 1 entity holding 100000");
        }
        bigDrops.forEach(ItemEntity::discard);
        CreateVaultLogistics.LOGGER.info("[selftest] brass: 100,000 diamonds dropped as a single oversized stack");

        clearRegion(level, pos.offset(-3, -2, -3), pos.offset(9, 3, 3));
        return true;
    }

    /**
     * 铜：**每方块一个流体槽**（PLAN §4.4，P3 的主验收项）。
     *
     * <p>铁档 3 方块 = 3 × 20,000 mB：水 25,000 → 两槽（20k + 5k）；岩浆 30,000 → 只进空槽 20,000、
     * 其余拒收（异种不混）；抽水只从同种槽抽；比较器按总填充比例；拆中间那块 → **流体直接消失**、
     * 记录删除、不掉任何流体容器。
     */
    private static boolean checkCopper(ServerLevel level, BlockPos origin) {
        BlockPos base = origin.offset(4, 3, 8);
        clearRegion(level, base.offset(-3, -2, -3), base.offset(3, 3, 5));

        VaultVariant variant = VaultVariants.byId("iron_copper_vault").orElseThrow();
        BlockState state = AllVaults.block(variant).defaultBlockState()
            .setValue(com.simibubi.create.content.logistics.vault.ItemVaultBlock.HORIZONTAL_AXIS, Direction.Axis.Z);
        for (int i = 0; i < 3; i++) {
            level.setBlockAndUpdate(base.offset(0, 0, i), state);
        }
        VaultMultiblockPartitioner.reform(level, base);
        if (!(level.getBlockEntity(base) instanceof VaultBlockEntity controller) || !controller.isController()) {
            return fail("copper 1x1x3 did not merge into a controller");
        }
        IFluidHandler handler = controller.getFluidHandlerForSide();
        if (handler == null || handler.getTanks() != 3
            || !handler.getFluidInTank(0).isEmpty()
            || handler.getTankCapacity(0) != 20_000) {
            return fail("empty copper vault should expose three real 20,000 mB tanks, got tanks="
                + (handler == null ? -1 : handler.getTanks()));
        }
        if (level.getCapability(Capabilities.FluidHandler.BLOCK, base, null) == null) {
            return fail("copper vault does not expose the fluid capability");
        }
        if (level.getCapability(Capabilities.ItemHandler.BLOCK, base, null) != null) {
            return fail("copper vault still exposes an item capability");
        }

        int filledWater = handler.fill(new FluidStack(Fluids.WATER, 25_000), FluidAction.EXECUTE);
        if (filledWater != 25_000) {
            return fail("copper accepted " + filledWater + " mB of water, expected 25000");
        }
        // 物理视图：两个水槽 + 一个空槽
        if (handler.getTanks() != 3
            || handler.getFluidInTank(0).getAmount() != 20_000
            || handler.getFluidInTank(1).getAmount() != 5_000
            || !handler.getFluidInTank(2).isEmpty()) {
            return fail("physical water view is wrong: tanks=" + handler.getTanks()
                + " amounts=" + handler.getFluidInTank(0).getAmount() + "/"
                + handler.getFluidInTank(1).getAmount());
        }

        // 内部仍然是两块各一份：20,000 + 5,000
        VaultStorage part0 = copperPart(controller, 0);
        VaultStorage part1 = copperPart(controller, 1);
        if (!(part0 instanceof CopperStorage first) || !(part1 instanceof CopperStorage second)) {
            return fail("copper blocks are not backed by CopperStorage");
        }
        if (first.fluid().getAmount() != 20_000 || second.fluid().getAmount() != 5_000) {
            return fail("water is not distributed as 20,000 + 5,000: "
                + first.fluid().getAmount() + " / " + second.fluid().getAmount());
        }

        // 抽 5,000：先清空存量最少的那格，而不是从第一格扣
        FluidStack drainedWater = handler.drain(new FluidStack(Fluids.WATER, 5_000), FluidAction.EXECUTE);
        if (drainedWater.getAmount() != 5_000) {
            return fail("draining water gave " + drainedWater.getAmount() + " mB, expected 5000");
        }
        if (first.fluid().getAmount() != 20_000 || !second.fluid().isEmpty()) {
            return fail("drain did not empty the smallest tank first: "
                + first.fluid().getAmount() + " / " + second.fluid().getAmount());
        }

        // 岩浆进入两个真空槽：20k + 10k
        int filledLava = handler.fill(new FluidStack(Fluids.LAVA, 30_000), FluidAction.EXECUTE);
        if (filledLava != 30_000 || handler.getTanks() != 3) {
            return fail("copper lava fill: accepted=" + filledLava + " tanks=" + handler.getTanks());
        }
        if (!FluidStack.isSameFluid(handler.getFluidInTank(0), new FluidStack(Fluids.WATER, 1))
            || handler.getFluidInTank(0).getAmount() != 20_000) {
            return fail("physical water entry is wrong after lava: "
                + handler.getFluidInTank(0).getAmount());
        }
        if (!FluidStack.isSameFluid(handler.getFluidInTank(1), new FluidStack(Fluids.LAVA, 1))
            || handler.getFluidInTank(1).getAmount() != 20_000
            || !FluidStack.isSameFluid(handler.getFluidInTank(2), new FluidStack(Fluids.LAVA, 1))
            || handler.getFluidInTank(2).getAmount() != 10_000) {
            return fail("physical lava entries are wrong: "
                + handler.getFluidInTank(1).getAmount() + "/"
                + handler.getFluidInTank(2).getAmount());
        }

        FluidStack drainedLava = handler.drain(new FluidStack(Fluids.LAVA, 100_000), FluidAction.EXECUTE);
        if (drainedLava.getAmount() != 30_000) {
            return fail("draining lava gave " + drainedLava.getAmount() + " mB, expected 30000");
        }
        if (handler.getTanks() != 3 || handler.getFluidInTank(0).getAmount() != 20_000
            || !handler.getFluidInTank(1).isEmpty() || !handler.getFluidInTank(2).isEmpty()) {
            return fail("physical view after draining lava is wrong: tanks=" + handler.getTanks()
                + " amounts=" + handler.getFluidInTank(0).getAmount() + "/"
                + handler.getFluidInTank(1).getAmount() + "/"
                + handler.getFluidInTank(2).getAmount());
        }

        // 现在只剩 20,000 水 / 60,000 总容量 = 5
        if (controller.comparatorLevel() != 5) {
            return fail("copper comparator is " + controller.comparatorLevel() + ", expected 5");
        }

        VaultDataStores.flushAll();
        VaultRecord record = VaultDataStores.of(level).get(controller.getVaultId()).orElse(null);
        if (record == null || !record.payload().contains("Fluid")) {
            return fail("copper record is missing or has no Fluid payload");
        }
        CopperStorage reloaded = new CopperStorage(variant.fluidCapacityMb());
        reloaded.load(record.payload(), level.registryAccess());
        if (reloaded.usedUnits() != 20_000) {
            return fail("reloaded copper tank holds " + reloaded.usedUnits() + " mB, expected 20000");
        }
        CreateVaultLogistics.LOGGER.info("[selftest] copper: merged view 25k water -> drain 5k empties smallest tank, "
            + "lava 30k -> 30k, comparator 5, break drops no fluid");

        // 拆掉 controller（里面 20,000 水）：流体直接消失、记录删除、不掉任何流体容器
        UUID controllerId = controller.getVaultId();
        breakVault(level, base);
        if (VaultDataStores.of(level).get(controllerId).isPresent()) {
            return fail("copper record survived the break");
        }
        for (ItemEntity drop : itemsNear(level, base, stack -> true)) {
            if (!drop.getItem().is(AllVaults.item(variant))) {
                return fail("copper break dropped " + drop.getItem() + ", fluids should vanish");
            }
        }
        itemsNear(level, base, stack -> true).forEach(ItemEntity::discard);

        if (!(level.getBlockEntity(base.offset(0, 0, 1)) instanceof VaultBlockEntity remaining)) {
            return fail("no block entity for the remaining copper vault");
        }
        IFluidHandler remainingHandler = remaining.getFluidHandlerForSide();
        FluidStack rest = remainingHandler == null
            ? FluidStack.EMPTY
            : remainingHandler.drain(100_000, FluidAction.EXECUTE);
        if (!rest.isEmpty()) {
            return fail("after breaking the controller the copper vault still holds " + rest.getAmount()
                + " mB, fluids should vanish");
        }

        clearRegion(level, base.offset(-3, -2, -3), base.offset(3, 3, 5));
        return true;
    }

    /** 按多方块拼装顺序取某一块的存储（1×1×3 的铜测试用）。 */
    private static VaultStorage copperPart(VaultBlockEntity controller, int index) {
        List<VaultBlockEntity> parts = controller.parts();
        return index >= 0 && index < parts.size() ? parts.get(index).storage() : null;
    }

    /**
     * 配方（P4）：19 条 JSON 配方 + 解锁进度全部由 {@code tools/gen_vault_recipes.py} 生成。
     * 这里做端到端验证：配方数量、功能分支、金升级、下界合金各跑一次真实的合成匹配，
     * 并确认"功能之间相互独立"（铁安山 + 铜板不该有配方）。
     */
    private static boolean checkRecipes(ServerLevel level) {
        long count = level.getRecipeManager().getRecipes().stream()
            .filter(holder -> holder.id().getNamespace().equals(CreateVaultLogistics.MODID))
            .count();
        int expectedRecipes = VaultVariants.airEnabled() ? 76 : 64;
        if (count != expectedRecipes) {
            return fail("expected " + expectedRecipes + " recipes in "
                + CreateVaultLogistics.MODID + ", found " + count);
        }

        ItemStack copperSheet = new ItemStack(BuiltInRegistries.ITEM.get(
            ResourceLocation.fromNamespaceAndPath("create", "copper_sheet")));
        ItemStack vanillaVault = new ItemStack(BuiltInRegistries.ITEM.get(
            ResourceLocation.fromNamespaceAndPath("create", "item_vault")));
        if (copperSheet.isEmpty() || vanillaVault.isEmpty()) {
            return fail("create:copper_sheet or create:item_vault is missing, cannot verify recipes");
        }

        // 方向转换：原版物品保险库 ↔ 竖向铁框物品保险库；自定义变体同样横竖互换
        ItemStack verticalIron = craft(level, CraftingInput.of(1, 1, List.of(vanillaVault.copy())));
        if (!verticalIron.is(AllVaults.item(VaultVariants.IRON_ITEM_VERTICAL))) {
            return fail("item vault -> vertical recipe produced " + verticalIron);
        }
        ItemStack backToHorizontal = craft(level, CraftingInput.of(1, 1, List.of(verticalIron.copy())));
        if (!backToHorizontal.is(vanillaVault.getItem())) {
            return fail("vertical -> item vault recipe produced " + backToHorizontal);
        }
        ItemStack verticalAndesite = craft(level, CraftingInput.of(1, 1, List.of(
            vaultStack("iron_andesite_vault"))));
        if (!verticalAndesite.is(vaultItem("iron_andesite_vault_vertical"))) {
            return fail("horizontal -> vertical andesite recipe produced " + verticalAndesite);
        }
        ItemStack horizontalAndesite = craft(level, CraftingInput.of(1, 1, List.of(verticalAndesite.copy())));
        if (!horizontalAndesite.is(vaultItem("iron_andesite_vault"))) {
            return fail("vertical -> horizontal andesite recipe produced " + horizontalAndesite);
        }

        // 功能分支：铜板 / 普通保险库 / 铜板（竖向）→ 铁档铜保险库
        CraftingInput functionInput = CraftingInput.of(3, 3, List.of(
            ItemStack.EMPTY, copperSheet.copy(), ItemStack.EMPTY,
            ItemStack.EMPTY, vanillaVault, ItemStack.EMPTY,
            ItemStack.EMPTY, copperSheet.copy(), ItemStack.EMPTY
        ));
        ItemStack functionResult = craft(level, functionInput);
        if (!functionResult.is(vaultItem("iron_copper_vault"))) {
            return fail("function recipe produced " + functionResult);
        }

        // 功能之间相互独立：铁安山合金 + 铜板 不应该能换功能
        CraftingInput crossFunction = CraftingInput.of(3, 3, List.of(
            ItemStack.EMPTY, copperSheet.copy(), ItemStack.EMPTY,
            ItemStack.EMPTY, vaultStack("iron_andesite_vault"), ItemStack.EMPTY,
            ItemStack.EMPTY, copperSheet.copy(), ItemStack.EMPTY
        ));
        ItemStack crossResult = craft(level, crossFunction);
        if (!crossResult.isEmpty()) {
            return fail("functions must be independent, but iron_andesite + copper sheets produced " + crossResult);
        }

        // 金升级：8 金锭围住铁坚固板 → 金坚固板
        List<ItemStack> ring = new java.util.ArrayList<>();
        for (int i = 0; i < 9; i++) {
            ring.add(i == 4 ? vaultStack("iron_sturdy_vault") : new ItemStack(Items.GOLD_INGOT));
        }
        ItemStack upgradeResult = craft(level, CraftingInput.of(3, 3, ring));
        if (!upgradeResult.is(vaultItem("gold_sturdy_vault"))) {
            return fail("gold upgrade recipe produced " + upgradeResult);
        }

        // 下界合金：钻石黄铜 + 下界合金锭（无序）
        ItemStack netheriteResult = craft(level, CraftingInput.of(2, 1, List.of(
            vaultStack("diamond_brass_vault"), new ItemStack(Items.NETHERITE_INGOT)
        )));
        if (!netheriteResult.is(vaultItem("netherite_brass_vault"))) {
            return fail("netherite recipe produced " + netheriteResult);
        }

        // 升级工具模板：8 金 + 1 铁 / 8 钻石 + 1 金 / 下界合金 + 钻石
        List<ItemStack> goldKitInput = new java.util.ArrayList<>();
        for (int i = 0; i < 9; i++) {
            goldKitInput.add(i == 4 ? new ItemStack(Items.IRON_INGOT) : new ItemStack(Items.GOLD_INGOT));
        }
        ItemStack goldKit = craft(level, CraftingInput.of(3, 3, goldKitInput));
        if (!goldKit.is(io.github.Ling.create_vault_logistics.vault.registry.VaultUpgradeKits.GOLD.get())) {
            return fail("gold upgrade kit recipe produced " + goldKit);
        }
        List<ItemStack> diamondKitInput = new java.util.ArrayList<>();
        for (int i = 0; i < 9; i++) {
            diamondKitInput.add(i == 4 ? new ItemStack(Items.GOLD_INGOT) : new ItemStack(Items.DIAMOND));
        }
        ItemStack diamondKit = craft(level, CraftingInput.of(3, 3, diamondKitInput));
        if (!diamondKit.is(io.github.Ling.create_vault_logistics.vault.registry.VaultUpgradeKits.DIAMOND.get())) {
            return fail("diamond upgrade kit recipe produced " + diamondKit);
        }
        ItemStack netheriteKit = craft(level, CraftingInput.of(2, 1, List.of(
            new ItemStack(Items.NETHERITE_INGOT), new ItemStack(Items.DIAMOND))));
        if (!netheriteKit.is(io.github.Ling.create_vault_logistics.vault.registry.VaultUpgradeKits.NETHERITE.get())) {
            return fail("netherite upgrade kit recipe produced " + netheriteKit);
        }

        ItemStack andesiteAlloy = new ItemStack(BuiltInRegistries.ITEM.get(
            ResourceLocation.fromNamespaceAndPath("create", "andesite_alloy")));
        ItemStack andesiteCasing = new ItemStack(BuiltInRegistries.ITEM.get(
            ResourceLocation.fromNamespaceAndPath("create", "andesite_casing")));
        ItemStack brassCasing = new ItemStack(BuiltInRegistries.ITEM.get(
            ResourceLocation.fromNamespaceAndPath("create", "brass_casing")));
        ItemStack transmitter = new ItemStack(BuiltInRegistries.ITEM.get(
            ResourceLocation.fromNamespaceAndPath("create", "transmitter")));
        if (andesiteAlloy.isEmpty() || andesiteCasing.isEmpty()
            || brassCasing.isEmpty() || transmitter.isEmpty()) {
            return fail("Create casings/alloy/transmitter missing, cannot verify checkpoint/station recipes");
        }

        ItemStack checkpoint = craft(level, CraftingInput.of(3, 3, List.of(
            ItemStack.EMPTY, andesiteAlloy, ItemStack.EMPTY,
            new ItemStack(Items.IRON_INGOT), andesiteCasing, new ItemStack(Items.IRON_INGOT),
            ItemStack.EMPTY, transmitter, ItemStack.EMPTY)));
        if (!checkpoint.is(AllVaults.INBOUND_CHECKPOINT_ITEM.get())) {
            return fail("inbound checkpoint recipe produced " + checkpoint);
        }

        ItemStack station = craft(level, CraftingInput.of(1, 3, List.of(
            transmitter.copy(), brassCasing.copy(), new ItemStack(Items.COMPARATOR))));
        if (!station.is(AllVaults.WAREHOUSE_STATION_ITEM.get())) {
            return fail("warehouse station recipe produced " + station);
        }

        CreateVaultLogistics.LOGGER.info(
            "[selftest] recipes: {} loaded, function / gold / netherite / upgrade-kits / checkpoint / station all craft correctly",
            expectedRecipes);
        return true;
    }

    private static ItemStack vaultStack(String variantId) {
        return new ItemStack(AllVaults.item(VaultVariants.byId(variantId).orElseThrow()));
    }

    private static net.minecraft.world.item.Item vaultItem(String variantId) {
        return AllVaults.item(VaultVariants.byId(variantId).orElseThrow());
    }

    private static ItemStack craft(ServerLevel level, CraftingInput input) {
        return level.getRecipeManager()
            .getRecipeFor(RecipeType.CRAFTING, input, level)
            .map(holder -> holder.value().assemble(input, level.registryAccess()))
            .orElse(ItemStack.EMPTY);
    }

    /** 模拟玩家用工具拆掉一个保险库：内容物按玩家破坏结算，方块物品走战利品表。 */
    private static void breakVault(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (level.getBlockEntity(pos) instanceof VaultBlockEntity vault) {
            vault.markPlayerBroke();
            // Normal player harvesting rolls the block's loot table through
            // Block.playerDestroy. This helper replaces that call so the block item
            // still comes from the loot table while the contents drop via onRemove.
            Block.getDrops(state, level, pos, vault, null, ItemStack.EMPTY)
                .forEach(stack -> Block.popResource(level, pos, stack));
        }
        level.destroyBlock(pos, false);
    }

    /**
     * 非玩家破坏（装置放置覆盖、活塞、命令等）：记录必须保留；带同一 uuid 的方块随后放回原位时，
     * 必须原样认领（§10.14，用户 2026-12-04 的活塞复现）。
     */
    private static boolean checkNonPlayerReclaim(ServerLevel level, BlockPos origin) {
        BlockPos pos = origin.offset(-24, 3, 12);
        clearRegion(level, pos.offset(-3, -2, -3), pos.offset(3, 3, 3));

        VaultVariant variant = VaultVariants.byId("iron_copper_vault").orElseThrow();
        BlockState state = AllVaults.block(variant).defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity vault)
            || !(vault.storage() instanceof CopperStorage storage)) {
            return fail("no copper block entity for the non-player reclaim check");
        }
        vault.ensureContents();
        storage.fill(new FluidStack(Fluids.WATER, 1_000), FluidAction.EXECUTE);
        UUID id = vault.getVaultId();

        level.destroyBlock(pos, true); // 不是玩家：不允许掉内容 / 删记录
        if (VaultDataStores.of(level).get(id).isEmpty()) {
            return fail("non-player destruction deleted the side-car record");
        }

        // 装置把一块带同一 uuid 的方块放回原位
        level.setBlockAndUpdate(pos, state);
        if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity placed)) {
            return fail("no block entity after the non-player replacement");
        }
        CompoundTag tag = new CompoundTag();
        tag.putUUID(VaultBlockEntity.NBT_VAULT_ID, id);
        placed.loadWithComponents(tag, level.registryAccess());
        if (!(placed.storage() instanceof CopperStorage reclaimed) || reclaimed.usedUnits() != 1_000) {
            return fail("same-uuid block did not reclaim its contents after a non-player replacement");
        }

        CreateVaultLogistics.LOGGER.info(
            "[selftest] non-player destruction keeps the record; same-uuid block reclaims it");
        VaultDrops.process(); // 此时坐标上已经有保险库：不能掉内容
        if (!(placed.storage() instanceof CopperStorage stillThere) || stillThere.usedUnits() != 1_000) {
            return fail("deferred drop processed a vault that had already been replaced");
        }
        itemsNear(level, pos, stack -> true).forEach(ItemEntity::discard);
        clearRegion(level, pos.offset(-3, -2, -3), pos.offset(3, 3, 3));
        return true;
    }

    /**
     * 非玩家真破坏（爆炸 / 命令 / 动态结构被毁）：同一 tick 末必须像普通容器一样掉内容、删记录（§10.15）。
     */
    private static boolean checkNonPlayerDestruction(ServerLevel level, BlockPos origin) {
        BlockPos pos = origin.offset(-8, 3, 12);
        clearRegion(level, pos.offset(-3, -2, -3), pos.offset(3, 3, 3));

        VaultVariant variant = VaultVariants.byId("iron_andesite_vault").orElseThrow();
        level.setBlockAndUpdate(pos, AllVaults.block(variant).defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity vault)) {
            return fail("no vault block entity for the non-player destruction check");
        }
        vault.ensureContents();
        vault.storage().insertItem(0, new ItemStack(Items.DIAMOND, 7), false);
        UUID id = vault.getVaultId();

        level.destroyBlock(pos, true); // 非玩家：延迟到 tick 末结算
        VaultDrops.process();
        if (VaultDataStores.of(level).get(id).isPresent()) {
            return fail("destroyed vault kept its side-car record (should be deleted)");
        }
        int dropped = 0;
        for (ItemEntity drop : itemsNear(level, pos, stack -> stack.is(Items.DIAMOND))) {
            dropped += drop.getItem().getCount();
            drop.discard();
        }
        if (dropped != 7) {
            return fail("destroyed vault dropped " + dropped + " diamonds, expected 7");
        }

        CreateVaultLogistics.LOGGER.info("[selftest] non-player destruction drops contents like a normal container");
        itemsNear(level, pos, stack -> true).forEach(ItemEntity::discard);
        clearRegion(level, pos.offset(-3, -2, -3), pos.offset(3, 3, 3));
        return true;
    }

    /**
     * {@code /vaultlogistics records}（§10.16）：造一条孤儿记录，list 能跑，gc force 能删。
     */
    /**
     * Non-player removal followed by another vault at the same position is not a
     * reclaim. The old UUID's contents must drop and the old record must be deleted,
     * while the replacement vault's own record stays intact.
     */
    private static boolean checkReplacementByDifferentVault(ServerLevel level, BlockPos origin) {
        BlockPos pos = origin.offset(24, 3, 12);
        clearRegion(level, pos.offset(-3, -2, -3), pos.offset(3, 3, 3));

        VaultVariant variant = VaultVariants.byId("iron_andesite_vault").orElseThrow();
        BlockState state = AllVaults.block(variant).defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity vault)) {
            return fail("no vault block entity for the replacement check");
        }
        vault.ensureContents();
        vault.storage().insertItem(0, new ItemStack(Items.DIAMOND, 7), false);
        UUID oldId = vault.getVaultId();

        level.destroyBlock(pos, false);
        level.setBlockAndUpdate(pos, state);
        if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity replacement)) {
            return fail("no replacement vault block entity");
        }
        replacement.ensureContents();
        UUID newId = replacement.getVaultId();
        if (newId == null || newId.equals(oldId)) {
            return fail("replacement vault reused the old vault record");
        }

        VaultDrops.process();
        if (VaultDataStores.of(level).get(oldId).isPresent()) {
            return fail("replacement vault kept the old side-car record");
        }
        if (VaultDataStores.of(level).get(newId).isEmpty()) {
            return fail("replacement vault lost its own record");
        }
        if (replacement.storage().usedUnits() != 0) {
            return fail("replacement vault was filled with the old contents");
        }
        int dropped = itemsNear(level, pos, stack -> stack.is(Items.DIAMOND)).stream()
            .mapToInt(entity -> entity.getItem().getCount()).sum();
        if (dropped != 7) {
            return fail("replacement break dropped " + dropped + " diamonds, expected 7");
        }

        level.destroyBlock(pos, false);
        VaultDrops.process();
        itemsNear(level, pos, stack -> true).forEach(ItemEntity::discard);
        clearRegion(level, pos.offset(-3, -2, -3), pos.offset(3, 3, 3));
        CreateVaultLogistics.LOGGER.info(
            "[selftest] replacement vault: old contents drop, old record deleted, replacement keeps its own record");
        return true;
    }

    /**
     * A record claimed at another position is not destroyed just because the old
     * position's delayed cleanup fires. That cleanup must not drop or delete the
     * moved record.
     */
    private static boolean checkMovedRecordIsNotDroppedAtOldPosition(ServerLevel level, BlockPos origin) {
        BlockPos oldPos = origin.offset(24, 3, 20);
        BlockPos newPos = oldPos.offset(4, 0, 0);
        clearRegion(level, oldPos.offset(-3, -2, -3), newPos.offset(3, 3, 3));

        VaultVariant variant = VaultVariants.byId("iron_andesite_vault").orElseThrow();
        BlockState state = AllVaults.block(variant).defaultBlockState();
        level.setBlockAndUpdate(oldPos, state);
        if (!(level.getBlockEntity(oldPos) instanceof VaultBlockEntity vault)) {
            return fail("no vault block entity for the moved-record check");
        }
        vault.ensureContents();
        vault.storage().insertItem(0, new ItemStack(Items.DIAMOND, 5), false);
        UUID id = vault.getVaultId();

        level.destroyBlock(oldPos, false);
        level.setBlockAndUpdate(newPos, state);
        if (!(level.getBlockEntity(newPos) instanceof VaultBlockEntity moved)) {
            return fail("no vault block entity at the moved position");
        }
        CompoundTag tag = new CompoundTag();
        tag.putUUID(VaultBlockEntity.NBT_VAULT_ID, id);
        moved.loadWithComponents(tag, level.registryAccess());
        moved.ensureContents();
        if (!moved.storage().getStackInSlot(0).is(Items.DIAMOND)
            || moved.storage().getStackInSlot(0).getCount() != 5) {
            return fail("moved vault did not claim the old record");
        }

        VaultDrops.process();
        VaultRecord record = VaultDataStores.of(level).get(id).orElse(null);
        if (record == null) {
            return fail("delayed drop deleted a record claimed at another position");
        }
        if (!moved.storage().getStackInSlot(0).is(Items.DIAMOND)
            || moved.storage().getStackInSlot(0).getCount() != 5) {
            return fail("delayed drop removed contents of a moved vault");
        }
        int misplaced = itemsNear(level, oldPos, stack -> stack.is(Items.DIAMOND)).stream()
            .mapToInt(entity -> entity.getItem().getCount()).sum();
        if (misplaced != 0) {
            return fail("old position dropped " + misplaced + " diamonds from a moved vault");
        }

        level.destroyBlock(newPos, false);
        VaultDrops.process();
        itemsNear(level, oldPos, stack -> true).forEach(ItemEntity::discard);
        itemsNear(level, newPos, stack -> true).forEach(ItemEntity::discard);
        clearRegion(level, oldPos.offset(-3, -2, -3), newPos.offset(3, 3, 3));
        CreateVaultLogistics.LOGGER.info(
            "[selftest] moved record: old-position cleanup keeps contents and does not delete the record");
        return true;
    }

    private static boolean checkRecordsCommand(ServerLevel level, BlockPos origin) {
        BlockPos pos = origin.offset(-16, 3, 16);
        clearRegion(level, pos.offset(-3, -2, -3), pos.offset(3, 3, 3));

        VaultVariant variant = VaultVariants.byId("iron_andesite_vault").orElseThrow();
        level.setBlockAndUpdate(pos, AllVaults.block(variant).defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity vault)) {
            return fail("no vault block entity for the records command check");
        }
        vault.ensureContents();
        vault.storage().insertItem(0, new ItemStack(Items.DIAMOND, 3), false);
        UUID id = vault.getVaultId();

        // 模拟"装置把方块拿走、但没有触发 onRemove"：直接拿掉 BE 再放空气
        level.removeBlockEntity(pos);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        VaultDataStores.flushAll();

        var source = level.getServer().createCommandSourceStack();
        level.getServer().getCommands().performPrefixedCommand(source, "vaultlogistics records list");
        if (VaultDataStores.of(level).get(id).isEmpty()) {
            return fail("/vaultlogistics records list deleted a record");
        }
        level.getServer().getCommands().performPrefixedCommand(source, "vaultlogistics records gc 0 force");
        if (VaultDataStores.of(level).get(id).isPresent()) {
            return fail("gc did not delete the orphan record " + id);
        }

        CreateVaultLogistics.LOGGER.info("[selftest] records command: list ran, gc removed the orphan record");
        clearRegion(level, pos.offset(-3, -2, -3), pos.offset(3, 3, 3));
        return true;
    }

    /**
     * 装置/火车搬运（P4）：**引用式** mounted storage（PLAN §8.2 / §10.13）。
     *
     * <p>模拟 Create 的装配/拆卸顺序：mount（接管方块实体的存储）→ 方块实体被移除（不触发 onRemove）
     * → 直接通过 mounted 存储读写 → 重新放下方块 → unmount 写回。物品和流体各验一次。
     */
    private static boolean checkMountedStorage(ServerLevel level, BlockPos origin) {
        BlockPos pos = origin.offset(-24, 3, 8);
        clearRegion(level, pos.offset(-3, -2, -3), pos.offset(6, 3, 3));

        VaultVariant variant = VaultVariants.byId("iron_andesite_vault").orElseThrow();
        BlockState state = AllVaults.block(variant).defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity vault)) {
            return fail("no vault block entity for the mounted storage check");
        }
        vault.ensureContents();
        vault.storage().insertItem(0, new ItemStack(Items.DIAMOND, 5), false);
        UUID vaultId = vault.getVaultId();
        if (io.github.Ling.create_vault_logistics.vault.compat.VaultSubLevelCompat.isSubLevel(level, pos)) {
            return fail("normal world position was misdetected as a Sable sub-level");
        }

        MountedItemStorage mounted = VaultMountedStorages.ITEM_TYPE.get().mount(level, state, pos, vault);
        if (mounted == null) {
            return fail("mounted item storage did not mount");
        }
        if (MountedItemStorageType.REGISTRY.get(state.getBlock()) != VaultMountedStorages.ITEM_TYPE.get()) {
            return fail("vault block is not associated with the mounted item storage type");
        }
        if (ContraptionMovementSetting.get(state) != ContraptionMovementSetting.MOVABLE) {
            return fail("vault block is not marked movable by contraptions");
        }
        // 模拟 Contraption.removeBlocksFromWorld：先拿走 BE，再放空气，这样 onRemove 不会把内容掉出来
        level.removeBlockEntity(pos);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);

        ItemStack diamonds = mounted.getStackInSlot(0);
        if (!diamonds.is(Items.DIAMOND) || diamonds.getCount() != 5) {
            return fail("mounted storage lost the vault contents: " + diamonds);
        }
        mounted.insertItem(1, new ItemStack(Items.EMERALD, 3), false);
        if (mounted.getStackInSlot(1).getCount() != 3) {
            return fail("mounted storage did not accept items");
        }

        // 装置 NBT 往返：只带引用（几十字节），解码后按 uuid 懒加载
        CompoundTag encoded = (CompoundTag) MountedItemStorage.CODEC.encodeStart(
            level.registryAccess().createSerializationContext(NbtOps.INSTANCE), mounted).getOrThrow();
        // 只允许"引用"字段：内容物一个字都不能进装置 NBT
        if (!encoded.getAllKeys().equals(java.util.Set.of("dimension", "type", "uuid", "variant"))) {
            return fail("mounted storage NBT carries more than a reference: " + encoded.getAllKeys());
        }
        if (encoded.sizeInBytes() > 1_024) {
            return fail("mounted storage NBT is " + encoded.sizeInBytes()
                + " bytes, expected a reference-sized payload");
        }
        MountedItemStorage decoded = MountedItemStorage.CODEC.parse(
            level.registryAccess().createSerializationContext(NbtOps.INSTANCE), encoded).result().orElse(null);
        if (decoded == null || !decoded.getStackInSlot(0).is(Items.DIAMOND)
            || decoded.getStackInSlot(0).getCount() != 5) {
            return fail("mounted storage NBT round-trip did not resolve the record");
        }

        VaultDataStores.flushAll();
        VaultRecord liveRecord = VaultDataStores.of(level).get(vaultId).orElse(null);
        if (liveRecord == null) {
            return fail("mounted storage stopped writing to the side-car record");
        }
        ItemStackHandler live = new ItemStackHandler(0);
        live.deserializeNBT(level.registryAccess(), liveRecord.payload().copy());
        if (live.getSlots() < 2 || !live.getStackInSlot(1).is(Items.EMERALD)) {
            return fail("mounted storage changes were not persisted into the record");
        }

        // 模拟拆卸：放下方块 → BE 认领记录 → unmount 写回
        level.setBlockAndUpdate(pos, state);
        if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity placed)) {
            return fail("no block entity after disassembly placement");
        }
        mounted.unmount(level, state, pos, placed);
        ItemStack placedDiamonds = placed.getInventoryOfBlock().getStackInSlot(0);
        ItemStack placedEmeralds = placed.getInventoryOfBlock().getStackInSlot(1);
        if (!placedDiamonds.is(Items.DIAMOND) || placedDiamonds.getCount() != 5
            || !placedEmeralds.is(Items.EMERALD) || placedEmeralds.getCount() != 3) {
            return fail("disassembled vault contents are wrong: " + placedDiamonds + " / " + placedEmeralds);
        }

        // "装置把方块放到一个还立着旧保险库的位置"：旧壳被 destroyBlock 时不能清掉装置引用的内容
        BlockPos ghostPos = pos.offset(3, 0, -3);
        level.setBlockAndUpdate(ghostPos, state);
        if (!(level.getBlockEntity(ghostPos) instanceof VaultBlockEntity ghostVault)) {
            return fail("no ghost vault block entity");
        }
        ghostVault.ensureContents();
        ghostVault.storage().insertItem(0, new ItemStack(Items.GOLD_INGOT, 4), false);
        MountedItemStorage ghostMounted =
            VaultMountedStorages.ITEM_TYPE.get().mount(level, state, ghostPos, ghostVault);
        if (ghostMounted == null) {
            return fail("ghost mounted storage did not mount");
        }
        level.destroyBlock(ghostPos, true);
        ItemStack ghostGold = ghostMounted.getStackInSlot(0);
        if (!ghostGold.is(Items.GOLD_INGOT) || ghostGold.getCount() != 4) {
            return fail("destroying a mounted vault shell cleared the contraption's contents: " + ghostGold);
        }
        level.setBlockAndUpdate(ghostPos, state);
        if (!(level.getBlockEntity(ghostPos) instanceof VaultBlockEntity ghostPlaced)) {
            return fail("no block entity after replacing the mounted vault shell");
        }
        ghostMounted.unmount(level, state, ghostPos, ghostPlaced);
        if (!ghostPlaced.getInventoryOfBlock().getStackInSlot(0).is(Items.GOLD_INGOT)) {
            return fail("contents did not survive replacing a mounted vault shell");
        }

        // 铜：流体同样走引用式
        BlockPos fluidPos = pos.offset(3, 0, 0);
        VaultVariant copperVariant = VaultVariants.byId("iron_copper_vault").orElseThrow();
        BlockState copperState = AllVaults.block(copperVariant).defaultBlockState();
        level.setBlockAndUpdate(fluidPos, copperState);
        if (!(level.getBlockEntity(fluidPos) instanceof VaultBlockEntity copperVault)
            || !(copperVault.storage() instanceof CopperStorage copperStorage)) {
            return fail("no copper block entity for the mounted storage check");
        }
        copperStorage.fill(new FluidStack(Fluids.WATER, 5_000), FluidAction.EXECUTE);
        MountedFluidStorage mountedFluid =
            VaultMountedStorages.FLUID_TYPE.get().mount(level, copperState, fluidPos, copperVault);
        if (mountedFluid == null) {
            return fail("mounted fluid storage did not mount");
        }
        level.removeBlockEntity(fluidPos);
        level.setBlock(fluidPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        if (mountedFluid.getFluidInTank(0).getAmount() != 5_000) {
            return fail("mounted fluid storage lost its contents");
        }
        mountedFluid.fill(new FluidStack(Fluids.WATER, 3_000), FluidAction.EXECUTE);
        level.setBlockAndUpdate(fluidPos, copperState);
        if (!(level.getBlockEntity(fluidPos) instanceof VaultBlockEntity placedCopper)
            || !(placedCopper.storage() instanceof CopperStorage placedTank)) {
            return fail("no copper block entity after disassembly placement");
        }
        mountedFluid.unmount(level, copperState, fluidPos, placedCopper);
        if (placedTank.usedUnits() != 8_000) {
            return fail("disassembled copper vault holds " + placedTank.usedUnits() + " mB, expected 8000");
        }

        CreateVaultLogistics.LOGGER.info(
            "[selftest] mounted storage: item + fluid contents survive mount/unmount by reference");
        clearRegion(level, pos.offset(-3, -2, -3), pos.offset(6, 3, 3));
        return true;
    }

    /**
     * 升级工具（§7.6）：1×1 铁档 → 金档，内容逐块迁移；原版保险库也能升成我们的金档。
     */
    private static boolean checkUpgradeKit(ServerLevel level, BlockPos origin) {
        BlockPos pos = origin.offset(-8, 3, 20);
        clearRegion(level, pos.offset(-2, -2, -2), pos.offset(2, 2, 2));

        VaultVariant iron = VaultVariants.byId("iron_andesite_vault").orElseThrow();
        VaultVariant gold = VaultVariants.byId("gold_andesite_vault").orElseThrow();
        level.setBlockAndUpdate(pos, AllVaults.block(iron).defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity vault)) {
            return fail("no vault block entity for the upgrade-kit check");
        }
        vault.ensureContents();
        vault.storage().insertItem(0, new ItemStack(Items.DIAMOND, 5), false);
        UUID oldId = vault.getVaultId();

        io.github.Ling.create_vault_logistics.vault.upgrade.VaultUpgradeKitItem.upgradeForTest(level, pos);
        if (level.getBlockState(pos).getBlock() != AllVaults.block(gold)) {
            return fail("upgrade kit did not replace the block with the gold variant");
        }
        if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity upgraded)
            || !upgraded.variant().equals(gold)
            || !upgraded.storage().getStackInSlot(0).is(Items.DIAMOND)
            || upgraded.storage().getStackInSlot(0).getCount() != 5) {
            return fail("upgrade kit lost the vault contents");
        }
        if (VaultDataStores.of(level).get(oldId).isPresent()) {
            return fail("upgrade kit did not delete the old record");
        }
        breakVault(level, pos);
        itemsNear(level, pos, stack -> true).forEach(ItemEntity::discard);

        // 原版 create:item_vault 也能升
        var vanillaBlock = BuiltInRegistries.BLOCK.get(
            ResourceLocation.fromNamespaceAndPath("create", "item_vault"));
        BlockPos vanillaPos = pos.offset(3, 0, 0);
        if (vanillaBlock != net.minecraft.world.level.block.Blocks.AIR) {
            level.setBlockAndUpdate(vanillaPos, vanillaBlock.defaultBlockState());
            if (!(level.getBlockEntity(vanillaPos) instanceof com.simibubi.create.content.logistics.vault.ItemVaultBlockEntity vanilla)) {
                return fail("no vanilla item vault block entity for the upgrade-kit check");
            }
            vanilla.getInventoryOfBlock().insertItem(0, new ItemStack(Items.GOLD_INGOT, 3), false);
            io.github.Ling.create_vault_logistics.vault.upgrade.VaultUpgradeKitItem.upgradeForTest(level, vanillaPos);
            if (level.getBlockState(vanillaPos).getBlock() != AllVaults.block(VaultVariants.byId("gold_item_vault").orElseThrow())
                || !(level.getBlockEntity(vanillaPos) instanceof VaultBlockEntity upgradedVanilla)
                || !upgradedVanilla.storage().getStackInSlot(0).is(Items.GOLD_INGOT)) {
                return fail("upgrade kit did not migrate the vanilla item vault");
            }
            breakVault(level, vanillaPos);
            itemsNear(level, vanillaPos, stack -> true).forEach(ItemEntity::discard);
        }

        // 多方块：2 格长条一次升完
        BlockPos multi = origin.offset(-8, 3, 24);
        BlockPos multi2 = multi.south();
        clearRegion(level, multi.offset(-2, -2, -2), multi2.offset(2, 2, 2));
        level.setBlockAndUpdate(multi, AllVaults.block(iron).defaultBlockState()
            .setValue(com.simibubi.create.content.logistics.vault.ItemVaultBlock.HORIZONTAL_AXIS, Direction.Axis.Z));
        level.setBlockAndUpdate(multi2, AllVaults.block(iron).defaultBlockState()
            .setValue(com.simibubi.create.content.logistics.vault.ItemVaultBlock.HORIZONTAL_AXIS, Direction.Axis.Z));
        io.github.Ling.create_vault_logistics.vault.blockentity.VaultMultiblockPartitioner.reform(level, multi);
        if (level.getBlockEntity(multi) instanceof VaultBlockEntity first
            && level.getBlockEntity(multi2) instanceof VaultBlockEntity second) {
            first.ensureContents();
            second.ensureContents();
            first.storage().insertItem(0, new ItemStack(Items.DIAMOND, 2), false);
            second.storage().insertItem(0, new ItemStack(Items.DIAMOND, 3), false);
            io.github.Ling.create_vault_logistics.vault.upgrade.VaultUpgradeKitItem.upgradeForTest(level, multi);
            boolean ok = level.getBlockState(multi).getBlock() == AllVaults.block(gold)
                && level.getBlockState(multi2).getBlock() == AllVaults.block(gold)
                && level.getBlockEntity(multi) instanceof VaultBlockEntity upFirst
                && level.getBlockEntity(multi2) instanceof VaultBlockEntity upSecond
                && upFirst.storage().getStackInSlot(0).getCount() == 2
                && upSecond.storage().getStackInSlot(0).getCount() == 3;
            if (!ok) {
                return fail("upgrade kit did not upgrade the whole 2-block multiblock");
            }
            breakVault(level, multi);
            breakVault(level, multi2);
            itemsNear(level, multi, stack -> true).forEach(ItemEntity::discard);
        }

        clearRegion(level, pos.offset(-2, -2, -2), pos.offset(6, 2, 2));
        CreateVaultLogistics.LOGGER.info("[selftest] upgrade kit: iron -> gold with contents, vanilla -> gold_item");
        return true;
    }

    /**
     * 主世界复制（蓝图/结构方块/Schematicannon）：把原方块的 BE NBT 原样放到别处，
     * 复制件必须是空的新记录，原记录不动（§10.20）。
     */
    private static boolean checkMainWorldCopy(ServerLevel level, BlockPos origin) {
        BlockPos pos = origin.offset(16, 3, 20);
        BlockPos copiedPos = pos.offset(4, 0, 0);
        clearRegion(level, pos.offset(-2, -2, -2), copiedPos.offset(2, 2, 2));

        VaultVariant variant = VaultVariants.byId("iron_andesite_vault").orElseThrow();
        BlockState state = AllVaults.block(variant).defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity original)) {
            return fail("no vault block entity for the main-world copy check");
        }
        original.ensureContents();
        original.storage().insertItem(0, new ItemStack(Items.DIAMOND, 5), false);
        UUID id = original.getVaultId();

        level.setBlockAndUpdate(copiedPos, state);
        if (!(level.getBlockEntity(copiedPos) instanceof VaultBlockEntity copy)) {
            return fail("no block entity at the copied main-world position");
        }
        CompoundTag tag = new CompoundTag();
        tag.putUUID(VaultBlockEntity.NBT_VAULT_ID, id);
        copy.loadWithComponents(tag, level.registryAccess());
        copy.ensureContents();

        if (!copy.storage().getStackInSlot(0).isEmpty()) {
            return fail("main-world copied vault shared the original contents");
        }
        if (id.equals(copy.getVaultId())) {
            return fail("main-world copied vault kept the original record uuid");
        }
        VaultRecord record = VaultDataStores.of(level).get(id).orElse(null);
        if (record == null || record.payload().isEmpty()) {
            return fail("main-world copy altered the original record");
        }

        for (BlockPos cleanup : List.of(pos, copiedPos)) {
            level.removeBlockEntity(cleanup);
            level.setBlock(cleanup, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        VaultDataStores.of(level).delete(id);
        VaultDataStores.of(level).delete(copy.getVaultId());
        clearRegion(level, pos.offset(-2, -2, -2), copiedPos.offset(2, 2, 2));
        CreateVaultLogistics.LOGGER.info("[selftest] main-world copied vault starts empty");
        return true;
    }

    /**
     * Sable 搬运会用 {@code Clearable.tryClear}（→ {@code clearContent}）清源方块，
     * 然后用 {@code isMoving=true} 把方块拿掉。两者都不能动侧车记录（§10.17）。
     */
    private static boolean checkMovingRemoval(ServerLevel level, BlockPos origin) {
        BlockPos pos = origin.offset(16, 3, 16);
        clearRegion(level, pos.offset(-2, -2, -2), pos.offset(2, 2, 2));

        VaultVariant variant = VaultVariants.byId("iron_andesite_vault").orElseThrow();
        level.setBlockAndUpdate(pos, AllVaults.block(variant).defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity vault)) {
            return fail("no vault block entity for the moving-removal check");
        }
        vault.ensureContents();
        vault.storage().insertItem(0, new ItemStack(Items.DIAMOND, 5), false);
        UUID id = vault.getVaultId();

        // Sable 的 Clearable.tryClear 路径
        vault.clearContent();
        if (!vault.storage().getStackInSlot(0).is(Items.DIAMOND)) {
            return fail("clearContent() wiped a vault that was being moved");
        }

        // 模拟 Sable / 活塞：以 isMoving 标志移除方块，不能触发掉落/记录删除
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_MOVE_BY_PISTON);
        VaultDrops.process();
        VaultRecord record = VaultDataStores.of(level).get(id).orElse(null);
        if (record == null) {
            return fail("moving removal deleted the side-car record");
        }
        VaultStorage probe = VaultStorages.create(variant);
        probe.load(record.payload(), level.registryAccess());
        if (!probe.getStackInSlot(0).is(Items.DIAMOND) || probe.getStackInSlot(0).getCount() != 5) {
            return fail("moving removal lost the vault contents");
        }

        VaultDataStores.of(level).delete(id);
        clearRegion(level, pos.offset(-2, -2, -2), pos.offset(2, 2, 2));
        CreateVaultLogistics.LOGGER.info("[selftest] moving a vault keeps its contents (no clear, no drop)");
        return true;
    }

    /**
     * Sable 子层级（§10.17）：物理结构里的方块（plot 坐标）看到同 uuid 的记录时**不能认领**，
     * 否则会把自己判成"复制品"（EMPTY_DUPLICATE），内容就丢了。用测试探针模拟 plot 坐标。
     */
    private static boolean checkSubLevelClaim(ServerLevel level, BlockPos origin) {
        BlockPos pos = origin.offset(8, 3, 16);
        BlockPos plotLike = pos.offset(4, 0, 0);
        clearRegion(level, pos.offset(-2, -2, -2), plotLike.offset(2, 2, 2));

        VaultVariant variant = VaultVariants.byId("iron_andesite_vault").orElseThrow();
        BlockState state = AllVaults.block(variant).defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity vault)) {
            return fail("no vault block entity for the Sable sub-level check");
        }
        vault.ensureContents();
        vault.storage().insertItem(0, new ItemStack(Items.DIAMOND, 5), false);
        UUID id = vault.getVaultId();

        // 模拟 Sable 在 plot 坐标用同一份 BE NBT 重建方块
        level.setBlockAndUpdate(plotLike, state);
        if (!(level.getBlockEntity(plotLike) instanceof VaultBlockEntity copy)) {
            return fail("no block entity at the simulated plot position");
        }
        CompoundTag tag = new CompoundTag();
        tag.putUUID(VaultBlockEntity.NBT_VAULT_ID, id);
        copy.loadWithComponents(tag, level.registryAccess());

        UUID originalSubLevel = UUID.randomUUID();
        UUID copiedSubLevel = UUID.randomUUID();
        BlockPos copiedPos = plotLike.offset(4, 0, 0);
        level.setBlockAndUpdate(copiedPos, state);
        if (!(level.getBlockEntity(copiedPos) instanceof VaultBlockEntity copiedVault)) {
            return fail("no block entity at the simulated copied sub-level position");
        }
        CompoundTag copiedTag = new CompoundTag();
        copiedTag.putUUID(VaultBlockEntity.NBT_VAULT_ID, id);
        copiedTag.putUUID(VaultBlockEntity.NBT_SUB_LEVEL_ID, originalSubLevel);
        copiedVault.loadWithComponents(copiedTag, level.registryAccess());

        io.github.Ling.create_vault_logistics.vault.compat.VaultSubLevelCompat.setProbeForTesting(
            new io.github.Ling.create_vault_logistics.vault.compat.SubLevelProbe() {
                @Override
                public boolean isSubLevel(ServerLevel probeLevel, BlockPos probePos) {
                    return probePos.equals(plotLike) || probePos.equals(copiedPos);
                }

                @Override
                public boolean isPlotPosition(ServerLevel probeLevel, BlockPos probePos) {
                    return false;
                }

                @Override
                public UUID subLevelId(ServerLevel probeLevel, BlockPos probePos) {
                    if (probePos.equals(plotLike)) {
                        return originalSubLevel;
                    }
                    if (probePos.equals(copiedPos)) {
                        return copiedSubLevel;
                    }
                    return null;
                }

                @Override
                public boolean isSubLevelAlive(ServerLevel probeLevel, UUID probeId) {
                    return false;
                }
            });
        try {
            copy.ensureContents();
            ItemStack stack = copy.storage().getStackInSlot(0);
            if (!stack.is(Items.DIAMOND) || stack.getCount() != 5) {
                return fail("sub-level vault lost its contents: " + stack);
            }
            VaultRecord record = VaultDataStores.of(level).get(id).orElse(null);
            if (record == null || record.owner().x() != pos.getX() || record.owner().z() != pos.getZ()) {
                return fail("sub-level vault rewrote the record owner (should stay at the real block position)");
            }

            // 同一个 SubLevel NBT 复制到新 SubLevel：必须得到空库，不能共享原记录。
            copiedVault.ensureContents();
            if (!copiedVault.storage().getStackInSlot(0).isEmpty()) {
                return fail("copied sub-level vault shared the original contents");
            }
            if (id.equals(copiedVault.getVaultId())) {
                return fail("copied sub-level vault kept the original record uuid");
            }
            VaultRecord originalAfterCopy = VaultDataStores.of(level).get(id).orElse(null);
            if (originalAfterCopy == null || originalAfterCopy.payload().isEmpty()) {
                return fail("copying a sub-level vault altered the original record");
            }
        } finally {
            io.github.Ling.create_vault_logistics.vault.compat.VaultSubLevelCompat.resetProbeForTesting();
        }

        // 不走 onRemove，避免延迟掉落动到共享记录
        for (BlockPos cleanup : List.of(pos, plotLike, copiedPos)) {
            level.removeBlockEntity(cleanup);
            level.setBlock(cleanup, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        VaultDataStores.of(level).delete(id);
        VaultDataStores.of(level).delete(copiedVault.getVaultId());
        clearRegion(level, pos.offset(-2, -2, -2), copiedPos.offset(2, 2, 2));
        CreateVaultLogistics.LOGGER.info("[selftest] Sable sub-level vault keeps its record by reference; copies start empty");
        return true;
    }

    /**
     * 打包机/包裹**卸货**的两个回归（PLAN §10.9）：
     *
     * <ol>
     *   <li>黄铜里已经有 200 个草方块（> 一组），再收一包草方块：Create 默认处理器把这一格算成"满"而拒收，
     *       我们的 handler 必须按"同种还有空间"放行；第二种物品还能占空类型位，第三种要被拒；</li>
     *   <li>坚固板 400 额度、已用 300：一包 9 组（576 件）必须**整包拒绝**、内容一个不变；
     *       一包 64 件要能成功并真插 64 件（旧行为是高估容量后把塞不下的部分丢掉）。</li>
     * </ol>
     */
    private static boolean checkPackagerUnpack(ServerLevel level, BlockPos origin) {
        // 贴着出生点摆（掉落/实体断言的老规矩，见 itemsNear 的注释）。
        BlockPos brassPos = origin.offset(-8, 3, 8);
        clearRegion(level, brassPos.offset(-3, -2, -3), brassPos.offset(3, 3, 3));
        VaultVariant brassVariant = VaultVariants.byId("gold_brass_vault").orElseThrow();
        level.setBlockAndUpdate(brassPos, AllVaults.block(brassVariant).defaultBlockState());
        if (!(level.getBlockEntity(brassPos) instanceof VaultBlockEntity brassBE)
            || !(brassBE.storage() instanceof BrassStorage brass)) {
            return fail("no brass block entity for the unpacking check");
        }
        if (UnpackingHandler.REGISTRY.get(level.getBlockState(brassPos)) != VaultUnpackingHandler.INSTANCE) {
            return fail("brass vault is not registered with VaultUnpackingHandler");
        }
        brass.insertItem(0, new ItemStack(Items.GRASS_BLOCK, 200), false);

        List<ItemStack> grassPackage = List.of(new ItemStack(Items.GRASS_BLOCK, 64));
        if (!VaultUnpackingHandler.INSTANCE.unpack(level, brassPos, level.getBlockState(brassPos), Direction.UP,
            grassPackage, null, true)) {
            return fail("brass refused a grass block package although its type already holds 200 (simulate)");
        }
        if (!VaultUnpackingHandler.INSTANCE.unpack(level, brassPos, level.getBlockState(brassPos), Direction.UP,
            grassPackage, null, false)) {
            return fail("brass unpacking real pass failed");
        }
        if (brass.amountInSlot(0) != 264) {
            return fail("brass after unpacking holds " + brass.amountInSlot(0) + " grass blocks, expected 264");
        }

        List<ItemStack> applePackage = List.of(new ItemStack(Items.APPLE, 10));
        if (!VaultUnpackingHandler.INSTANCE.unpack(level, brassPos, level.getBlockState(brassPos), Direction.UP,
            applePackage, null, false) || brass.amountInSlot(1) != 10) {
            return fail("brass refused a new type although one type slot is free");
        }
        if (VaultUnpackingHandler.INSTANCE.unpack(level, brassPos, level.getBlockState(brassPos), Direction.UP,
            List.of(new ItemStack(Items.BREAD, 1)), null, true)) {
            return fail("brass accepted a third type during unpack simulate");
        }

        BlockPos sturdyPos = origin.offset(-16, 3, 8);
        clearRegion(level, sturdyPos.offset(-3, -2, -3), sturdyPos.offset(3, 3, 3));
        VaultVariant sturdyVariant = VaultVariants.byId("iron_sturdy_vault").orElseThrow();
        level.setBlockAndUpdate(sturdyPos, AllVaults.block(sturdyVariant).defaultBlockState());
        if (!(level.getBlockEntity(sturdyPos) instanceof VaultBlockEntity sturdyBE)
            || !(sturdyBE.storage() instanceof SturdyStorage sturdy)) {
            return fail("no sturdy block entity for the unpacking check");
        }
        if (UnpackingHandler.REGISTRY.get(level.getBlockState(sturdyPos)) != VaultUnpackingHandler.INSTANCE) {
            return fail("sturdy vault is not registered with VaultUnpackingHandler");
        }
        insertAcross(sturdy, new ItemStack(Items.COBBLESTONE, 300));

        List<ItemStack> nineStacks = new java.util.ArrayList<>();
        for (int i = 0; i < 9; i++) {
            nineStacks.add(new ItemStack(Items.GRASS_BLOCK, 64));
        }
        if (VaultUnpackingHandler.INSTANCE.unpack(level, sturdyPos, level.getBlockState(sturdyPos), Direction.UP,
            nineStacks, null, true)) {
            return fail("sturdy accepted a 576-item package with only 100 budget left");
        }
        if (sturdy.usedUnits() != 300) {
            return fail("sturdy contents changed during a rejected unpack: used=" + sturdy.usedUnits());
        }

        List<ItemStack> oneStack = List.of(new ItemStack(Items.GRASS_BLOCK, 64));
        if (!VaultUnpackingHandler.INSTANCE.unpack(level, sturdyPos, level.getBlockState(sturdyPos), Direction.UP,
            oneStack, null, true)
            || !VaultUnpackingHandler.INSTANCE.unpack(level, sturdyPos, level.getBlockState(sturdyPos), Direction.UP,
            oneStack, null, false)
            || sturdy.usedUnits() != 364) {
            return fail("sturdy failed to unpack one stack: used=" + sturdy.usedUnits());
        }
        CreateVaultLogistics.LOGGER.info("[selftest] unpack: brass 200->264 grass (over one stack), "
            + "sturdy 576 rejected / 64 accepted");

        clearRegion(level, brassPos.offset(-3, -2, -3), brassPos.offset(3, 3, 3));
        clearRegion(level, sturdyPos.offset(-3, -2, -3), sturdyPos.offset(3, 3, 3));
        return true;
    }

    /**
     * 仓库账本：站点审计必须读到真实库存，内容变化后版本递增，同种物品合并。
     *
     * <p>这里没有玩家，所以直接写站点的 Freq/Address NBT 并手动注册网络；审计逻辑与正式路径相同。
     */
    private static boolean checkWarehouseLedger(ServerLevel level, BlockPos origin) {
        BlockPos vaultPos = origin.offset(8, 3, 28);
        BlockPos stationPos = vaultPos.above();
        clearRegion(level, vaultPos.offset(-2, -2, -2), stationPos.offset(2, 2, 2));

        VaultVariant variant = VaultVariants.byId("iron_andesite_vault").orElseThrow();
        level.setBlockAndUpdate(vaultPos, AllVaults.block(variant).defaultBlockState());
        if (!(level.getBlockEntity(vaultPos) instanceof VaultBlockEntity vault)) {
            return fail("no vault block entity for the warehouse ledger check");
        }
        vault.ensureContents();
        vault.storage().insertItem(0, new ItemStack(Items.DIAMOND, 5), false);

        var stationBlock = AllVaults.WAREHOUSE_STATION.get();
        level.setBlockAndUpdate(stationPos, stationBlock.defaultBlockState()
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACING,
                Direction.NORTH)
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACE,
                net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        if (!(level.getBlockEntity(stationPos)
            instanceof io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity station)) {
            return fail("no warehouse station block entity for the ledger check");
        }
        if (!station.targetPos().equals(vaultPos)) {
            return fail("warehouse station target is " + station.targetPos() + ", expected " + vaultPos);
        }

        UUID network = UUID.randomUUID();
        CompoundTag stationTag = new CompoundTag();
        stationTag.putUUID("Freq", network);
        stationTag.putString("Address", "ledger_test");
        station.loadWithComponents(stationTag, level.registryAccess());
        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.register(station);

        io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseLedger.auditStation(level, station);
        var first = io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseLedger.snapshot(
            level, network, "ledger_test");
        if (first == null || first.count(new ItemStack(Items.DIAMOND)) != 5) {
            return fail("warehouse ledger did not record 5 diamonds: " + first);
        }
        long firstVersion = first.version();

        vault.storage().insertItem(0, new ItemStack(Items.DIAMOND, 3), false);
        io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseLedger.auditStation(level, station);
        var second = io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseLedger.snapshot(
            level, network, "ledger_test");
        if (second == null || second.count(new ItemStack(Items.DIAMOND)) != 8) {
            return fail("warehouse ledger did not see the 8 diamonds after insertion: " + second);
        }
        if (second.version() <= firstVersion) {
            return fail("warehouse ledger version did not advance after the contents changed");
        }

        BlockPos checkpointPos = vaultPos.offset(2, 0, 0);
        level.setBlockAndUpdate(checkpointPos, AllVaults.INBOUND_CHECKPOINT.get().defaultBlockState()
            .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, Direction.NORTH));
        if (!(level.getBlockEntity(checkpointPos)
            instanceof io.github.Ling.create_vault_logistics.vault.inbound.InboundCheckpointBlockEntity checkpoint)) {
            return fail("no checkpoint block entity for the staging address check");
        }
        CompoundTag checkpointTag = new CompoundTag();
        checkpointTag.putUUID("Freq", network);
        checkpoint.loadWithComponents(checkpointTag, level.registryAccess());
        if (!checkpoint.setStagingAddress("frogport_test")
            || !"frogport_test".equals(checkpoint.stagingAddress())) {
            return fail("checkpoint rejected a package endpoint staging address");
        }
        CompoundTag updateTag = checkpoint.getUpdateTag(level.registryAccess());
        if (!"frogport_test".equals(updateTag.getString("StagingAddress"))) {
            return fail("staging address is missing from the checkpoint update tag");
        }
        CompoundTag savedCheckpoint = checkpoint.saveWithoutMetadata(level.registryAccess());
        checkpoint.setStagingAddress("");
        checkpoint.loadWithComponents(savedCheckpoint, level.registryAccess());
        if (!"frogport_test".equals(checkpoint.stagingAddress())) {
            return fail("staging address did not survive the checkpoint NBT round trip");
        }
        if (!checkpoint.setStagingAddress("missing_warehouse")
            || !"missing_warehouse".equals(checkpoint.stagingAddress())) {
            return fail("checkpoint rejected an arbitrary package endpoint address");
        }
        if (!checkpoint.setStagingAddress("ledger_test")) {
            return fail("checkpoint could not use an existing station as transit");
        }
        if (checkpoint.stagingWarehouses().isEmpty() || !checkpoint.hasStagingWork()) {
            return fail("checkpoint without an attached container did not see the staging station");
        }
        CreateVaultLogistics.LOGGER.info(
            "[selftest] unattached checkpoint uses staging station container");
        if (!checkpoint.setStagingAddress("")) {
            return fail("checkpoint could not clear the staging address");
        }

        level.removeBlockEntity(checkpointPos);
        level.setBlockAndUpdate(checkpointPos, Blocks.AIR.defaultBlockState());
        level.removeBlockEntity(stationPos);
        level.setBlockAndUpdate(stationPos, Blocks.AIR.defaultBlockState());
        breakVault(level, vaultPos);
        itemsNear(level, vaultPos, stack -> true).forEach(ItemEntity::discard);
        clearRegion(level, vaultPos.offset(-2, -2, -2), stationPos.offset(2, 2, 2));
        CreateVaultLogistics.LOGGER.info("[selftest] warehouse ledger: 5 -> 8 diamonds, version {} -> {}",
            firstVersion, second.version());
        CreateVaultLogistics.LOGGER.info(
            "[selftest] staging address: arbitrary endpoint/clear + checkpoint NBT round trip");
        return true;
    }

    /**
     * Stock Keeper orders must only use packagers connected to the same logistics
     * network, and only a packager type that supports the ordered resource. An
     * unlinked fluid packager next to the vault must not be advertised or send.
     */
    private static boolean checkStockOrderPackagerSelection(ServerLevel level, BlockPos origin) {
        if (!FluidPackageCompat.available()) {
            CreateVaultLogistics.LOGGER.info(
                "[selftest] fluidlogistics absent; skipping stock order packager check");
            return true;
        }
        BlockPos vaultPos = origin.offset(-60, 10, 100);
        BlockPos stationPos = vaultPos.above();
        BlockPos checkpointPos = vaultPos.south().east();
        clearRegion(level, vaultPos.offset(-4, -2, -4), vaultPos.offset(4, 4, 4));

        VaultVariant vaultVariant = VaultVariants.byId("iron_copper_vault").orElseThrow();
        level.setBlockAndUpdate(vaultPos, AllVaults.block(vaultVariant).defaultBlockState());
        if (!(level.getBlockEntity(vaultPos) instanceof VaultBlockEntity vault)
            || !(vault.storage() instanceof CopperStorage storage)) {
            return fail("no copper vault for the stock order packager check");
        }
        vault.ensureContents();
        storage.fill(new FluidStack(Fluids.WATER, 20_000), FluidAction.EXECUTE);

        var stationBlock = AllVaults.WAREHOUSE_STATION.get();
        level.setBlockAndUpdate(stationPos, stationBlock.defaultBlockState()
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACING,
                Direction.NORTH)
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACE,
                net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        if (!(level.getBlockEntity(stationPos)
            instanceof io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity station)) {
            return fail("no station for the stock order packager check");
        }
        UUID network = UUID.randomUUID();
        CompoundTag stationTag = new CompoundTag();
        stationTag.putUUID("Freq", network);
        stationTag.putString("Address", "order_test");
        station.loadWithComponents(stationTag, level.registryAccess());
        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.register(station);

        level.setBlockAndUpdate(checkpointPos, AllVaults.INBOUND_CHECKPOINT.get().defaultBlockState()
            .setValue(StockTickerBlock.FACING, Direction.NORTH));
        if (!(level.getBlockEntity(checkpointPos) instanceof InboundCheckpointBlockEntity checkpoint)) {
            return fail("no checkpoint for the stock order packager check");
        }
        CompoundTag checkpointTag = new CompoundTag();
        checkpointTag.putUUID("Freq", network);
        checkpoint.loadWithComponents(checkpointTag, level.registryAccess());

        // Phase 1: a connected normal packager plus an unconnected fluid packager.
        // The fluid stock must not be advertised as sellable.
        PackagerBlockEntity normalPackager = placePackager(level, vaultPos.north(), Direction.NORTH,
            ResourceLocation.fromNamespaceAndPath("create", "packager"));
        PackagerBlockEntity looseFluid = placePackager(level, vaultPos.west(), Direction.WEST,
            ResourceLocation.fromNamespaceAndPath("fluidlogistics", "fluid_packager"));
        if (normalPackager == null || looseFluid == null
            || !connectPackager(level, normalPackager, network)) {
            return fail("could not build the unconnected-fluid phase");
        }
        InventorySummary summary = checkpoint.getAccurateSummary();
        BigItemStack fluidEntry = findFluidSummaryEntry(summary);
        if (fluidEntry == null) {
            return fail("checkpoint summary did not expose the copper fluid");
        }
        if (!WarehouseRef.isUnsellable(fluidEntry.stack)) {
            return fail("fluid was sellable through an unconnected fluid packager");
        }

        // Phase 2: add the connected fluid packager. Fluids must now be sellable,
        // and the order must be packed by this one, not by the normal or loose packager.
        PackagerBlockEntity connectedFluid = placePackager(level, vaultPos.east(), Direction.EAST,
            ResourceLocation.fromNamespaceAndPath("fluidlogistics", "fluid_packager"));
        if (connectedFluid == null || !connectPackager(level, connectedFluid, network)) {
            return fail("could not add the connected fluid packager");
        }
        summary = checkpoint.getAccurateSummary();
        fluidEntry = findFluidSummaryEntry(summary);
        if (fluidEntry == null || WarehouseRef.isUnsellable(fluidEntry.stack)) {
            return fail("fluid remained unsellable after adding a connected fluid packager");
        }

        PackageOrderWithCrafts order = PackageOrderWithCrafts.simple(
            List.of(new BigItemStack(fluidEntry.stack.copy(), 1_000)));
        boolean any = checkpoint.broadcastPackageRequest(RequestType.PLAYER, order, null, "order_test");
        if (!any || !"order_test".equals(SendPorts.address(connectedFluid))) {
            return fail("connected fluid packager did not receive the fluid order");
        }
        if (!normalPackager.heldBox.isEmpty() || !normalPackager.queuedExitingPackages.isEmpty()) {
            return fail("normal packager sent the fluid order");
        }
        if (!looseFluid.heldBox.isEmpty() || !looseFluid.queuedExitingPackages.isEmpty()) {
            return fail("unconnected fluid packager sent the fluid order");
        }

        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.unregister(station);
        level.removeBlockEntity(checkpointPos);
        level.setBlockAndUpdate(checkpointPos, Blocks.AIR.defaultBlockState());
        level.removeBlockEntity(stationPos);
        level.setBlockAndUpdate(stationPos, Blocks.AIR.defaultBlockState());
        breakVault(level, vaultPos);
        itemsNear(level, vaultPos, stack -> true).forEach(ItemEntity::discard);
        clearRegion(level, vaultPos.offset(-4, -2, -4), vaultPos.offset(4, 4, 4));
        CreateVaultLogistics.LOGGER.info(
            "[selftest] stock order packagers: only connected, type-matched packager sends");
        return true;
    }

    private static PackagerBlockEntity placePackager(ServerLevel level, BlockPos pos,
                                                     Direction facing, ResourceLocation blockId) {
        Block block = BuiltInRegistries.BLOCK.get(blockId);
        if (!(block instanceof PackagerBlock)) {
            return null;
        }
        level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(PackagerBlock.FACING, facing));
        return level.getBlockEntity(pos) instanceof PackagerBlockEntity packager ? packager : null;
    }

    private static boolean connectPackager(ServerLevel level, PackagerBlockEntity packager, UUID network) {
        BlockPos linkPos = packager.getBlockPos().above();
        level.setBlockAndUpdate(linkPos, AllBlocks.STOCK_LINK.getDefaultState()
            .setValue(PackagerLinkBlock.FACE,
                net.minecraft.world.level.block.state.properties.AttachFace.FLOOR)
            .setValue(PackagerLinkBlock.FACING, Direction.NORTH));
        if (!(level.getBlockEntity(linkPos) instanceof PackagerLinkBlockEntity link)
            || link.behaviour == null) {
            return false;
        }
        link.behaviour.freqId = network;
        if (packager.getBlockState().hasProperty(PackagerBlock.LINKED)) {
            level.setBlockAndUpdate(packager.getBlockPos(),
                packager.getBlockState().setValue(PackagerBlock.LINKED, true));
        }
        return true;
    }

    private static BigItemStack findFluidSummaryEntry(InventorySummary summary) {
        for (BigItemStack entry : summary.getStacks()) {
            if (FluidPackageCompat.isFluidKey(WarehouseRef.strip(entry.stack))) {
                return entry;
            }
        }
        return null;
    }

    private static BigItemStack findGasSummaryEntry(InventorySummary summary) {
        for (BigItemStack entry : summary.getStacks()) {
            if (GasCompatLoader.isVirtualGas(WarehouseRef.strip(entry.stack))) {
                return entry;
            }
        }
        return null;
    }

    /**
     * Two small water packages for the same target must leave as one package instead
     * of two when the Fluid Logistics per-package cap allows it.
     */
    private static boolean checkFluidPackageConsolidation(ServerLevel level, BlockPos origin) {
        if (!FluidPackageCompat.available()) {
            CreateVaultLogistics.LOGGER.info(
                "[selftest] fluidlogistics absent; skipping fluid consolidation check");
            return true;
        }
        BlockPos inputPos = origin.offset(100, 10, 40);
        BlockPos checkpointPos = inputPos.east();
        BlockPos vaultPos = inputPos.offset(8, 0, 0);
        clearRegion(level, inputPos.offset(-3, -3, -3), inputPos.offset(10, 5, 5));
        level.setBlockAndUpdate(inputPos, Blocks.CHEST.defaultBlockState());
        if (!(level.getBlockEntity(inputPos) instanceof ChestBlockEntity input)) {
            return fail("no input chest for the fluid consolidation check");
        }
        ItemStack first = FluidPackageCompat.createPackage(new FluidStack(Fluids.WATER, 3_000));
        ItemStack second = FluidPackageCompat.createPackage(new FluidStack(Fluids.WATER, 2_000));
        if (first.isEmpty() || second.isEmpty()) {
            return fail("could not create source fluid packages");
        }
        input.setItem(0, first);
        input.setItem(1, second);
        input.setChanged();

        VaultVariant vaultVariant = VaultVariants.byId("iron_copper_vault").orElseThrow();
        level.setBlockAndUpdate(vaultPos, AllVaults.block(vaultVariant).defaultBlockState());
        if (!(level.getBlockEntity(vaultPos) instanceof VaultBlockEntity vault)) {
            return fail("no copper vault for the fluid consolidation check");
        }
        vault.ensureContents();

        level.setBlockAndUpdate(checkpointPos, AllVaults.INBOUND_CHECKPOINT.get().defaultBlockState()
            .setValue(StockTickerBlock.FACING, Direction.EAST));
        if (!(level.getBlockEntity(checkpointPos) instanceof InboundCheckpointBlockEntity checkpoint)) {
            return fail("no checkpoint for the fluid consolidation check");
        }
        UUID network = UUID.randomUUID();
        CompoundTag checkpointTag = new CompoundTag();
        checkpointTag.putUUID("Freq", network);
        checkpoint.loadWithComponents(checkpointTag, level.registryAccess());
        level.setBlockAndUpdate(inputPos.north(), AllBlocks.PACKAGER.getDefaultState()
            .setValue(PackagerBlock.FACING, Direction.NORTH));

        BlockPos stationPos = vaultPos.above();
        level.setBlockAndUpdate(stationPos, AllVaults.WAREHOUSE_STATION.get().defaultBlockState()
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACING,
                Direction.NORTH)
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACE,
                net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        if (!(level.getBlockEntity(stationPos)
            instanceof io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity station)) {
            return fail("no station for the fluid consolidation check");
        }
        CompoundTag stationTag = new CompoundTag();
        stationTag.putUUID("Freq", network);
        stationTag.putString("Address", "fluid_merge_test");
        station.loadWithComponents(stationTag, level.registryAccess());
        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.register(station);

        checkpoint.dispatch(null);

        if (!(level.getBlockEntity(inputPos.north()) instanceof PackagerBlockEntity port)) {
            return fail("no send port for the fluid consolidation check");
        }
        int packages = port.queuedExitingPackages.size() + (port.heldBox.isEmpty() ? 0 : 1);
        long water = 0;
        List<ItemStack> outputs = new ArrayList<>();
        if (!port.heldBox.isEmpty()) {
            outputs.add(port.heldBox);
        }
        port.queuedExitingPackages.forEach(entry -> outputs.add(entry.stack));
        for (ItemStack output : outputs) {
            for (FluidStack fluid : FluidPackageCompat.contents(output)) {
                if (FluidStack.isSameFluidSameComponents(fluid, new FluidStack(Fluids.WATER, 1))) {
                    water += fluid.getAmount();
                }
            }
        }
        if (packages != 1 || water != 5_000) {
            return fail("fluid packages were not consolidated: packages=" + packages
                + " water=" + water + "mB");
        }
        for (int slot = 0; slot < input.getContainerSize(); slot++) {
            if (!input.getItem(slot).isEmpty()) {
                return fail("source fluid package left in staging after consolidation");
            }
        }

        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.unregister(station);
        level.removeBlockEntity(checkpointPos);
        level.setBlockAndUpdate(checkpointPos, Blocks.AIR.defaultBlockState());
        breakVault(level, vaultPos);
        itemsNear(level, vaultPos, stack -> true).forEach(ItemEntity::discard);
        clearRegion(level, inputPos.offset(-3, -3, -3), inputPos.offset(10, 5, 5));
        CreateVaultLogistics.LOGGER.info(
            "[selftest] fluid packages: 3000+2000 mB consolidated into one 5000 mB package");
        return true;
    }

    /**
     * Two small gas balloons for the same target and gas type must leave as one
     * balloon when the local packing limit and the target's full-balloon acceptance
     * allow it.
     */
    private static boolean checkGasBalloonConsolidation(ServerLevel level, BlockPos origin) {
        if (!GasCompatLoader.available()) {
            CreateVaultLogistics.LOGGER.info(
                "[selftest] createcraftedbeginning absent; skipping gas consolidation check");
            return true;
        }
        BlockPos inputPos = origin.offset(100, 10, 60);
        BlockPos checkpointPos = inputPos.east();
        BlockPos targetVaultPos = inputPos.offset(8, 0, 0);
        BlockPos sourceVaultPos = inputPos.offset(0, 0, 8);
        clearRegion(level, inputPos.offset(-3, -3, -3), inputPos.offset(10, 5, 12));

        VaultVariant airVariant = VaultVariants.byId("iron_air_vault").orElseThrow();
        level.setBlockAndUpdate(sourceVaultPos, AllVaults.block(airVariant).defaultBlockState());
        if (!(level.getBlockEntity(sourceVaultPos) instanceof VaultBlockEntity sourceVault)) {
            return fail("no source air vault for the gas consolidation check");
        }
        sourceVault.ensureContents();
        if (!GasCompatLoader.selfTest(level, sourceVaultPos)) {
            return fail("could not fill the source air vault for the gas consolidation check");
        }
        var gasContents = GasCompatLoader.gasVirtualContentsAt(level, sourceVaultPos);
        if (gasContents.isEmpty()) {
            CreateVaultLogistics.LOGGER.info(
                "[selftest] no gas registered; skipping gas consolidation check");
            return true;
        }
        ItemStack virtualGas = gasContents.get(0).stack();
        ItemStack first = GasCompatLoader.createGasBalloon(virtualGas, 3_000, "");
        ItemStack second = GasCompatLoader.createGasBalloon(virtualGas, 2_000, "");
        if (first.isEmpty() || second.isEmpty()) {
            return fail("could not create source gas balloons");
        }
        if (!GasCompatLoader.isMergeableGasBalloon(first)
            || !GasCompatLoader.isMergeableGasBalloon(second)) {
            return fail("created gas balloons were not mergeable");
        }

        level.setBlockAndUpdate(inputPos, Blocks.CHEST.defaultBlockState());
        if (!(level.getBlockEntity(inputPos) instanceof ChestBlockEntity input)) {
            return fail("no input chest for the gas consolidation check");
        }
        input.setItem(0, first);
        input.setItem(1, second);
        input.setChanged();

        level.setBlockAndUpdate(targetVaultPos, AllVaults.block(airVariant).defaultBlockState());
        if (!(level.getBlockEntity(targetVaultPos) instanceof VaultBlockEntity targetVault)) {
            return fail("no target air vault for the gas consolidation check");
        }
        targetVault.ensureContents();

        level.setBlockAndUpdate(checkpointPos, AllVaults.INBOUND_CHECKPOINT.get().defaultBlockState()
            .setValue(StockTickerBlock.FACING, Direction.EAST));
        if (!(level.getBlockEntity(checkpointPos) instanceof InboundCheckpointBlockEntity checkpoint)) {
            return fail("no checkpoint for the gas consolidation check");
        }
        UUID network = UUID.randomUUID();
        CompoundTag checkpointTag = new CompoundTag();
        checkpointTag.putUUID("Freq", network);
        checkpoint.loadWithComponents(checkpointTag, level.registryAccess());
        level.setBlockAndUpdate(inputPos.north(), AllBlocks.PACKAGER.getDefaultState()
            .setValue(PackagerBlock.FACING, Direction.NORTH));

        BlockPos stationPos = targetVaultPos.above();
        level.setBlockAndUpdate(stationPos, AllVaults.WAREHOUSE_STATION.get().defaultBlockState()
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACING,
                Direction.NORTH)
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACE,
                net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        if (!(level.getBlockEntity(stationPos)
            instanceof io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity station)) {
            return fail("no station for the gas consolidation check");
        }
        CompoundTag stationTag = new CompoundTag();
        stationTag.putUUID("Freq", network);
        stationTag.putString("Address", "gas_merge_test");
        station.loadWithComponents(stationTag, level.registryAccess());
        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.register(station);

        checkpoint.dispatch(null);

        if (!(level.getBlockEntity(inputPos.north()) instanceof PackagerBlockEntity port)) {
            return fail("no send port for the gas consolidation check");
        }
        int packages = port.queuedExitingPackages.size() + (port.heldBox.isEmpty() ? 0 : 1);
        long total = 0;
        List<ItemStack> outputs = new ArrayList<>();
        if (!port.heldBox.isEmpty()) {
            outputs.add(port.heldBox);
        }
        port.queuedExitingPackages.forEach(entry -> outputs.add(entry.stack));
        for (ItemStack output : outputs) {
            if (GasCompatLoader.isGasBalloon(output)) {
                total += GasCompatLoader.gasAmount(output);
            }
        }
        if (packages != 1 || total != 5_000) {
            return fail("gas balloons were not consolidated: packages=" + packages
                + " gas=" + total + "GU");
        }
        for (int slot = 0; slot < input.getContainerSize(); slot++) {
            if (!input.getItem(slot).isEmpty()) {
                return fail("source gas balloon left in staging after consolidation");
            }
        }

        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.unregister(station);
        level.removeBlockEntity(checkpointPos);
        level.setBlockAndUpdate(checkpointPos, Blocks.AIR.defaultBlockState());
        breakVault(level, targetVaultPos);
        breakVault(level, sourceVaultPos);
        clearRegion(level, inputPos.offset(-3, -3, -3), inputPos.offset(10, 5, 12));
        CreateVaultLogistics.LOGGER.info(
            "[selftest] gas balloons: 3000+2000 GU consolidated into one 5000 GU balloon");
        return true;
    }

    /**
     * Same rule as fluid orders, for a CCB gas vault: a connected normal packager
     * must not make gas sellable, and an unconnected Gas Packager must never send.
     */
    private static boolean checkGasStockOrderPackagerSelection(ServerLevel level, BlockPos origin) {
        if (!GasCompatLoader.available()) {
            CreateVaultLogistics.LOGGER.info(
                "[selftest] createcraftedbeginning absent; skipping gas order packager check");
            return true;
        }
        BlockPos vaultPos = origin.offset(-20, 10, 100);
        BlockPos stationPos = vaultPos.above();
        BlockPos checkpointPos = vaultPos.south().east();
        clearRegion(level, vaultPos.offset(-4, -2, -4), vaultPos.offset(4, 4, 4));

        VaultVariant vaultVariant = VaultVariants.byId("iron_air_vault").orElseThrow();
        level.setBlockAndUpdate(vaultPos, AllVaults.block(vaultVariant).defaultBlockState());
        if (!(level.getBlockEntity(vaultPos) instanceof VaultBlockEntity vault)) {
            return fail("no air vault for the gas order packager check");
        }
        vault.ensureContents();
        if (!GasCompatLoader.selfTest(level, vaultPos)) {
            return fail("could not fill the air vault for the gas order packager check");
        }

        var stationBlock = AllVaults.WAREHOUSE_STATION.get();
        level.setBlockAndUpdate(stationPos, stationBlock.defaultBlockState()
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACING,
                Direction.NORTH)
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACE,
                net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        if (!(level.getBlockEntity(stationPos)
            instanceof io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity station)) {
            return fail("no station for the gas order packager check");
        }
        UUID network = UUID.randomUUID();
        CompoundTag stationTag = new CompoundTag();
        stationTag.putUUID("Freq", network);
        stationTag.putString("Address", "gas_order_test");
        station.loadWithComponents(stationTag, level.registryAccess());
        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.register(station);

        level.setBlockAndUpdate(checkpointPos, AllVaults.INBOUND_CHECKPOINT.get().defaultBlockState()
            .setValue(StockTickerBlock.FACING, Direction.NORTH));
        if (!(level.getBlockEntity(checkpointPos) instanceof InboundCheckpointBlockEntity checkpoint)) {
            return fail("no checkpoint for the gas order packager check");
        }
        CompoundTag checkpointTag = new CompoundTag();
        checkpointTag.putUUID("Freq", network);
        checkpoint.loadWithComponents(checkpointTag, level.registryAccess());

        PackagerBlockEntity normalPackager = placePackager(level, vaultPos.north(), Direction.NORTH,
            ResourceLocation.fromNamespaceAndPath("create", "packager"));
        PackagerBlockEntity looseGas = placePackager(level, vaultPos.west(), Direction.WEST,
            ResourceLocation.fromNamespaceAndPath("createcraftedbeginning", "gas_packager"));
        if (normalPackager == null || looseGas == null
            || !connectPackager(level, normalPackager, network)) {
            return fail("could not build the unconnected-gas phase");
        }
        InventorySummary summary = checkpoint.getAccurateSummary();
        BigItemStack gasEntry = findGasSummaryEntry(summary);
        if (gasEntry == null) {
            // CCB's gas registry can be empty in a stripped test environment.
            io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.unregister(station);
            clearRegion(level, vaultPos.offset(-4, -2, -4), vaultPos.offset(4, 4, 4));
            CreateVaultLogistics.LOGGER.info(
                "[selftest] no gas registered; skipped gas order packager check");
            return true;
        }
        if (!WarehouseRef.isUnsellable(gasEntry.stack)) {
            return fail("gas was sellable through an unconnected gas packager");
        }

        PackagerBlockEntity connectedGas = placePackager(level, vaultPos.east(), Direction.EAST,
            ResourceLocation.fromNamespaceAndPath("createcraftedbeginning", "gas_packager"));
        if (connectedGas == null || !connectPackager(level, connectedGas, network)) {
            return fail("could not add the connected gas packager");
        }
        // The gas packager discovers its target capability in its first tick; in a
        // live world this happens long before a player can place a Stock Keeper order.
        connectedGas.tick();
        summary = checkpoint.getAccurateSummary();
        gasEntry = findGasSummaryEntry(summary);
        if (gasEntry == null || WarehouseRef.isUnsellable(gasEntry.stack)) {
            return fail("gas remained unsellable after adding a connected gas packager");
        }

        PackageOrderWithCrafts order = PackageOrderWithCrafts.simple(
            List.of(new BigItemStack(gasEntry.stack.copy(), Math.min(gasEntry.count, 1_000))));
        boolean any = checkpoint.broadcastPackageRequest(RequestType.PLAYER, order, null, "gas_order_test");
        if (!any || !"gas_order_test".equals(SendPorts.address(connectedGas))) {
            return fail("connected gas packager did not receive the gas order");
        }
        if (!normalPackager.heldBox.isEmpty() || !normalPackager.queuedExitingPackages.isEmpty()) {
            return fail("normal packager sent the gas order");
        }
        if (!looseGas.heldBox.isEmpty() || !looseGas.queuedExitingPackages.isEmpty()) {
            return fail("unconnected gas packager sent the gas order");
        }

        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.unregister(station);
        level.removeBlockEntity(checkpointPos);
        level.setBlockAndUpdate(checkpointPos, Blocks.AIR.defaultBlockState());
        level.removeBlockEntity(stationPos);
        level.setBlockAndUpdate(stationPos, Blocks.AIR.defaultBlockState());
        breakVault(level, vaultPos);
        itemsNear(level, vaultPos, stack -> true).forEach(ItemEntity::discard);
        clearRegion(level, vaultPos.offset(-4, -2, -4), vaultPos.offset(4, 4, 4));
        CreateVaultLogistics.LOGGER.info(
            "[selftest] gas orders: only a connected gas packager sends");
        return true;
    }

    /**
     * An expired reservation must not make a target with one free slot look full.
     * A has 26/27 stacks, B is empty, and an expired A reservation for one stack is
     * planted directly in the ledger. The plan must still split the two item groups
     * into an A package and a B package (two send ports are present for this check).
     */
    private static boolean checkExpiredItemReservationsDoNotBlockPlan(ServerLevel level, BlockPos origin) {
        BlockPos inputPos = origin.offset(80, 10, 80);
        BlockPos checkpointPos = inputPos.east();
        BlockPos targetAPos = inputPos.offset(8, 0, 0);
        BlockPos targetBPos = inputPos.offset(8, 0, 2);
        clearRegion(level, inputPos.offset(-3, -3, -3), inputPos.offset(11, 6, 5));
        level.setBlockAndUpdate(inputPos, Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(targetAPos, Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(targetBPos, Blocks.CHEST.defaultBlockState());
        if (!(level.getBlockEntity(inputPos) instanceof ChestBlockEntity input)
            || !(level.getBlockEntity(targetAPos) instanceof ChestBlockEntity targetA)
            || !(level.getBlockEntity(targetBPos) instanceof ChestBlockEntity targetB)) {
            return fail("no chests for the expired reservation check");
        }
        input.setItem(0, new ItemStack(Items.IRON_INGOT, 64));
        input.setItem(1, new ItemStack(Items.COPPER_INGOT, 64));
        for (int slot = 0; slot < 26; slot++) {
            targetA.setItem(slot, new ItemStack(Items.IRON_INGOT, 64));
        }
        input.setChanged();
        targetA.setChanged();
        targetB.setChanged();

        level.setBlockAndUpdate(checkpointPos, AllVaults.INBOUND_CHECKPOINT.get().defaultBlockState()
            .setValue(StockTickerBlock.FACING, Direction.EAST));
        if (!(level.getBlockEntity(checkpointPos) instanceof InboundCheckpointBlockEntity checkpoint)) {
            return fail("no checkpoint for the expired reservation check");
        }
        UUID network = UUID.randomUUID();
        CompoundTag checkpointTag = new CompoundTag();
        checkpointTag.putUUID("Freq", network);
        checkpoint.loadWithComponents(checkpointTag, level.registryAccess());

        level.setBlockAndUpdate(inputPos.north(), AllBlocks.PACKAGER.getDefaultState()
            .setValue(PackagerBlock.FACING, Direction.NORTH));
        level.setBlockAndUpdate(inputPos.south(), AllBlocks.PACKAGER.getDefaultState()
            .setValue(PackagerBlock.FACING, Direction.SOUTH));

        var stationBlock = AllVaults.WAREHOUSE_STATION.get();
        var stationState = stationBlock.defaultBlockState()
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACING,
                Direction.NORTH)
            .setValue(net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock.FACE,
                net.minecraft.world.level.block.state.properties.AttachFace.FLOOR);
        BlockPos stationAPos = targetAPos.above();
        BlockPos stationBPos = targetBPos.above();
        level.setBlockAndUpdate(stationAPos, stationState);
        level.setBlockAndUpdate(stationBPos, stationState);
        if (!(level.getBlockEntity(stationAPos)
            instanceof io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity stationA)
            || !(level.getBlockEntity(stationBPos)
                instanceof io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity stationB)) {
            return fail("no stations for the expired reservation check");
        }
        CompoundTag stationATag = new CompoundTag();
        stationATag.putUUID("Freq", network);
        stationATag.putString("Address", "reservation_A");
        stationA.loadWithComponents(stationATag, level.registryAccess());
        CompoundTag stationBTag = new CompoundTag();
        stationBTag.putUUID("Freq", network);
        stationBTag.putString("Address", "reservation_B");
        stationB.loadWithComponents(stationBTag, level.registryAccess());
        if (!io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.register(stationA)
            || !io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.register(stationB)) {
            return fail("could not register the expired-reservation targets");
        }

        ReservationLedger ledger;
        try {
            var field = InboundCheckpointBlockEntity.class.getDeclaredField("reservations");
            field.setAccessible(true);
            ledger = (ReservationLedger) field.get(checkpoint);
        } catch (ReflectiveOperationException failure) {
            return fail("could not access the checkpoint reservation ledger: " + failure);
        }
        ledger.reserve("reservation_A", List.of(new ItemStack(Items.IRON_INGOT, 64)),
            level.getGameTime() - 1_000, ReservationLedger.DEFAULT_TTL_TICKS, stack -> 1_664);

        checkpoint.dispatch(null);

        Set<String> addresses = new HashSet<>();
        int queued = 0;
        for (BlockPos portPos : List.of(inputPos.north(), inputPos.south())) {
            if (!(level.getBlockEntity(portPos) instanceof PackagerBlockEntity port)) {
                return fail("no send ports for the expired reservation check");
            }
            String portAddress = SendPorts.address(port);
            if (portAddress != null) {
                addresses.add(portAddress);
            }
            queued += port.queuedExitingPackages.size();
        }
        if (!addresses.contains("reservation_A") || !addresses.contains("reservation_B") || queued != 2) {
            return fail("expired reservation still blocked a target: addresses=" + addresses
                + " queued=" + queued);
        }

        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.unregister(stationA);
        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.unregister(stationB);
        level.removeBlockEntity(checkpointPos);
        level.setBlockAndUpdate(checkpointPos, Blocks.AIR.defaultBlockState());
        for (int slot = 0; slot < input.getContainerSize(); slot++) {
            input.setItem(slot, ItemStack.EMPTY);
        }
        for (int slot = 0; slot < targetA.getContainerSize(); slot++) {
            targetA.setItem(slot, ItemStack.EMPTY);
            targetB.setItem(slot, ItemStack.EMPTY);
        }
        clearRegion(level, inputPos.offset(-3, -3, -3), inputPos.offset(11, 6, 5));
        itemsNear(level, inputPos, stack -> true).forEach(ItemEntity::discard);
        CreateVaultLogistics.LOGGER.info(
            "[selftest] expired item reservations are released before planning");
        return true;
    }

    /** 一格一格试，返回塞不进去的余量。 */
    private static ItemStack insertAcross(VaultStorage storage, ItemStack stack) {
        ItemStack remaining = stack;
        for (int slot = 0; slot < storage.getSlots() && !remaining.isEmpty(); slot++) {
            remaining = storage.insertItem(slot, remaining, false);
        }
        return remaining;
    }

    /** 把一块区域清成空气（自检自己的世界卫生）。 */
    private static void clearRegion(ServerLevel level, BlockPos from, BlockPos to) {
        BlockPos min = new BlockPos(Math.min(from.getX(), to.getX()), Math.min(from.getY(), to.getY()),
            Math.min(from.getZ(), to.getZ()));
        BlockPos max = new BlockPos(Math.max(from.getX(), to.getX()), Math.max(from.getY(), to.getY()),
            Math.max(from.getZ(), to.getZ()));
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (!level.getBlockState(pos).isAir()) {
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }
        }
    }

    /**
     * 自检用：找某个位置附近的掉落物。
     *
     * <p>⚠️ **只在出生点所在区块（entity-ticking）里查**：无头服务器没有玩家，只有出生点附近的区块
     * 是 entity-ticking；摆到几十格外的结构虽然能放方块，`Block.popResource` 也会把实体加进去
     * （`addFreshEntity` 返回 true），但 AABB / {@code getAll()} 查询都看不到它。
     * 所以需要验证"掉落物真的进了世界"的场景，位置都贴着出生点（见 {@link #checkSturdy}）。
     */
    private static List<ItemEntity> itemsNear(ServerLevel level, BlockPos pos,
                                              java.util.function.Predicate<ItemStack> filter) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(4.0),
            entity -> filter.test(entity.getItem()));
    }

    private static CompoundTag blockEntityTag(ItemStack stack) {
        CustomData data = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        return data == null ? null : data.copyTag();
    }

    private static int countDiamonds(CompoundTag payload, HolderLookup.Provider registries) {
        ItemStackHandler handler = new ItemStackHandler(0);
        CompoundTag copy = payload.copy();
        if (!copy.contains("Size")) {
            copy.putInt("Size", 0);
        }
        handler.deserializeNBT(registries, copy);
        return countDiamondsIn(handler);
    }

    private static int countDiamondsIn(ItemStackHandler handler) {
        int total = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (stack.is(Items.DIAMOND)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static BlockPos findAir(ServerLevel level, BlockPos origin) {
        for (int dy = 2; dy < 40; dy++) {
            BlockPos candidate = origin.above(dy);
            if (level.getBlockState(candidate).isAir() && level.getBlockState(candidate.above()).isAir()) {
                return candidate;
            }
        }
        BlockPos fallback = origin.above(40);
        level.setBlockAndUpdate(fallback.below(), Blocks.STONE.defaultBlockState());
        return fallback;
    }

    private static boolean fail(String message) {
        CreateVaultLogistics.LOGGER.error("[selftest] FAIL: {}", message);
        return false;
    }
}
