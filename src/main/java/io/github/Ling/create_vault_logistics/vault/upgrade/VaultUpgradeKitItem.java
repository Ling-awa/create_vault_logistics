package io.github.Ling.create_vault_logistics.vault.upgrade;

import com.simibubi.create.content.logistics.vault.ItemVaultBlock;
import com.simibubi.create.content.logistics.vault.ItemVaultBlockEntity;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.VaultVariant;
import io.github.Ling.create_vault_logistics.vault.VaultVariants;
import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.blockentity.VaultMultiblockPartitioner;
import io.github.Ling.create_vault_logistics.vault.data.VaultDataStore;
import io.github.Ling.create_vault_logistics.vault.data.VaultDataStores;
import io.github.Ling.create_vault_logistics.vault.data.VaultKind;
import io.github.Ling.create_vault_logistics.vault.data.VaultOwner;
import io.github.Ling.create_vault_logistics.vault.data.VaultRecord;
import io.github.Ling.create_vault_logistics.vault.data.VaultTemplateStores;
import io.github.Ling.create_vault_logistics.vault.data.VaultTier;
import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;
import io.github.Ling.create_vault_logistics.vault.storage.VaultStorage;
import io.github.Ling.create_vault_logistics.vault.storage.VaultStorages;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 容量升级工具（PLAN §7.6）。金/钻石/下界合金三件，右键任意保险库方块，
 * **整个多方块一次升级**：预检不过一个方块不动、一个套件不扣；成功后逐块换档、内容逐块迁移。
 */
public class VaultUpgradeKitItem extends Item {

    private final VaultTier targetTier;

    public VaultUpgradeKitItem(Properties properties, VaultTier targetTier) {
        super(properties);
        this.targetTier = targetTier;
    }

    public VaultTier targetTier() {
        return targetTier;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }
        if (!(context.getPlayer() instanceof ServerPlayer player)) {
            return InteractionResult.PASS;
        }
        BlockPos clicked = context.getClickedPos();
        Shape shape = shapeAt(level, clicked);
        if (shape == null) {
            return InteractionResult.PASS;
        }

        Optional<VaultTier> required = previousTier(targetTier);
        if (shape.tier() == VaultTier.NETHERITE) {
            message(player, "create_vault_logistics.upgrade.highest");
            return InteractionResult.FAIL;
        }
        if (required.isEmpty() || shape.tier() != required.get()) {
            message(player, "create_vault_logistics.upgrade.wrong_tier", targetTier.id());
            return InteractionResult.FAIL;
        }

        List<BlockPos> positions = shape.positions();
        if (positions.isEmpty()) {
            return InteractionResult.FAIL;
        }
        for (BlockPos pos : positions) {
            if (!level.isLoaded(pos)) {
                message(player, "create_vault_logistics.upgrade.unloaded");
                return InteractionResult.FAIL;
            }
            BlockEntity be = level.getBlockEntity(pos);
            if (shape.vanilla()) {
                if (!(be instanceof ItemVaultBlockEntity) || be instanceof VaultBlockEntity) {
                    message(player, "create_vault_logistics.upgrade.wrong_tier", targetTier.id());
                    return InteractionResult.FAIL;
                }
            } else {
                if (!(be instanceof VaultBlockEntity vault) || !vault.variant().equals(shape.variant())) {
                    message(player, "create_vault_logistics.upgrade.wrong_tier", targetTier.id());
                    return InteractionResult.FAIL;
                }
            }
        }

        int needed = positions.size();
        int available = countKits(player);
        if (available < needed) {
            message(player, "create_vault_logistics.upgrade.need", needed, available);
            return InteractionResult.FAIL;
        }

        try {
            upgrade(level, shape, positions, needed);
            consumeKits(player, needed);
            level.playSound(null, shape.controller(), SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.9f, 1.1f);
            message(player, "create_vault_logistics.upgrade.done", needed, needed);
            return InteractionResult.SUCCESS;
        } catch (Throwable failure) {
            CreateVaultLogistics.LOGGER.error("[vv] vault upgrade failed at {}: {}", clicked, failure.toString(), failure);
            message(player, "create_vault_logistics.upgrade.failed");
            return InteractionResult.FAIL;
        }
    }

    /** 自检用：不经过玩家背包/套件扣除，直接走"整单升级"的核心路径。 */
    public static void upgradeForTest(ServerLevel level, BlockPos clicked) {
        Shape shape = shapeAt(level, clicked);
        if (shape == null) {
            throw new IllegalStateException("not a vault at " + clicked);
        }
        List<BlockPos> positions = shape.positions();
        upgrade(level, shape, positions, positions.size());
    }

    // ------------------------------------------------------------------ 升级

    private static void upgrade(ServerLevel level, Shape shape, List<BlockPos> positions, int needed) {
        VaultTier targetTier = shape.tier().next().orElseThrow(
            () -> new IllegalStateException("vault is already at the highest tier"));
        VaultVariant target = targetVariant(shape, targetTier);
        if (target == null) {
            throw new IllegalStateException("no target variant for " + shape.tier() + " " + shape.variant());
        }
        VaultDataStore store = VaultDataStores.of(level);
        var registries = level.registryAccess();

        List<Plan> plans = new ArrayList<>(needed);
        try {
            for (BlockPos pos : positions) {
                BlockEntity be = level.getBlockEntity(pos);
                UUID oldId = null;
                CompoundTag oldPayload = null;
                boolean vanilla = shape.vanilla();
                CompoundTag newPayload;

                if (vanilla) {
                    ItemStackHandler old = ((ItemVaultBlockEntity) be).getInventoryOfBlock();
                    oldPayload = old.serializeNBT(registries);
                    newPayload = copyTo(target, old, registries, level, pos);
                } else {
                    VaultBlockEntity vault = (VaultBlockEntity) be;
                    vault.ensureContents();
                    oldId = vault.getVaultId();
                    oldPayload = vault.storage().save(registries);
                    newPayload = copyTo(target, vault.storage(), registries, level, pos);
                }

                VaultRecord record = store.createEmpty(target.kind(), target.tier(), target.slotsPerBlock(),
                    new VaultOwner(level.dimension().location(), pos.getX(), pos.getY(), pos.getZ()))
                    .withPayload(newPayload);
                store.put(record);
                plans.add(new Plan(pos, be.getBlockState(), oldId, oldPayload, vanilla, record.uuid()));
            }
            // 新记录先落盘，再换方块；进程在换块中途被杀时最多多几条孤儿记录，不会丢内容。
            VaultTemplateStores.of(level).flush();
            store.flush();

            VaultUpgradeGuard.begin(positions);
            try {
                for (Plan plan : plans) {
                    replaceBlock(level, plan, target);
                }
                VaultMultiblockPartitioner.reform(level, shape.controller());
                // Every part was replaced individually. Drop stale capability
                // caches after the final controller/shape is known so Jade and
                // Packagers see the complete vault from any clicked part.
                for (BlockPos pos : positions) {
                    if (level.getBlockEntity(pos) instanceof VaultBlockEntity vault) {
                        vault.refreshCapabilities();
                    }
                    level.invalidateCapabilities(pos);
                }
            } finally {
                VaultUpgradeGuard.end();
            }

            for (Plan plan : plans) {
                if (plan.oldRecordId() != null) {
                    store.delete(plan.oldRecordId());
                }
            }
            VaultTemplateStores.of(level).flush();
            store.flush();
        } catch (Throwable failure) {
            rollback(level, store, plans, registries);
            throw failure;
        }
    }

    private static void replaceBlock(ServerLevel level, Plan plan, VaultVariant target) {
        if (plan.oldState().getBlock() instanceof ItemVaultBlock block) {
            // Create 的 onRemove 会掉 inventory；先清空再拿掉 BE，避免复制旧内容。
            if (level.getBlockEntity(plan.pos()) instanceof ItemVaultBlockEntity vault) {
                vault.clearContent();
            }
        }
        level.removeBlockEntity(plan.pos());
        BlockState state = AllVaults.block(target).defaultBlockState();
        if (state.hasProperty(ItemVaultBlock.HORIZONTAL_AXIS) && plan.oldState().hasProperty(ItemVaultBlock.HORIZONTAL_AXIS)) {
            state = state.setValue(ItemVaultBlock.HORIZONTAL_AXIS,
                plan.oldState().getValue(ItemVaultBlock.HORIZONTAL_AXIS));
        }
        level.setBlock(plan.pos(), state, net.minecraft.world.level.block.Block.UPDATE_ALL);
        if (level.getBlockEntity(plan.pos()) instanceof VaultBlockEntity vault) {
            CompoundTag tag = new CompoundTag();
            tag.putUUID(VaultBlockEntity.NBT_VAULT_ID, plan.newRecordId());
            vault.loadWithComponents(tag, level.registryAccess());
            vault.ensureContents();
        }
    }

    private static void rollback(ServerLevel level, VaultDataStore store, List<Plan> plans, net.minecraft.core.HolderLookup.Provider registries) {
        for (int i = plans.size() - 1; i >= 0; i--) {
            Plan plan = plans.get(i);
            try {
                level.removeBlockEntity(plan.pos());
                level.setBlock(plan.pos(), plan.oldState(), net.minecraft.world.level.block.Block.UPDATE_ALL);
                if (plan.vanilla()) {
                    if (level.getBlockEntity(plan.pos()) instanceof ItemVaultBlockEntity vault && plan.oldPayload() != null) {
                        ItemStackHandler handler = new ItemStackHandler(0);
                        handler.deserializeNBT(registries, plan.oldPayload());
                        vault.applyInventoryToBlock(handler);
                    }
                } else if (plan.oldRecordId() != null
                    && level.getBlockEntity(plan.pos()) instanceof VaultBlockEntity vault) {
                    CompoundTag tag = new CompoundTag();
                    tag.putUUID(VaultBlockEntity.NBT_VAULT_ID, plan.oldRecordId());
                    vault.loadWithComponents(tag, registries);
                    vault.ensureContents();
                }
            } catch (Throwable rollbackFailure) {
                CreateVaultLogistics.LOGGER.error("[vv] rollback failed at {}", plan.pos(), rollbackFailure);
            }
            store.delete(plan.newRecordId());
        }
        VaultTemplateStores.of(level).flush();
        store.flush();
        CreateVaultLogistics.LOGGER.warn("[vv] upgrade rolled back; old records were kept");
    }

    // ------------------------------------------------------------------ helpers

    private record Plan(BlockPos pos, BlockState oldState, UUID oldRecordId, CompoundTag oldPayload,
                        boolean vanilla, UUID newRecordId) {
    }

    private record Shape(BlockPos controller, Direction.Axis axis, int radius, int length,
                         VaultTier tier, VaultVariant variant, boolean vanilla) {

        List<BlockPos> positions() {
            List<BlockPos> positions = new ArrayList<>(length * radius * radius);
            for (int l = 0; l < length; l++) {
                for (int a = 0; a < radius; a++) {
                    for (int b = 0; b < radius; b++) {
                        BlockPos pos = switch (axis) {
                            case X -> controller.offset(l, a, b);
                            case Y -> controller.offset(a, l, b);
                            case Z -> controller.offset(a, b, l);
                        };
                        positions.add(pos);
                    }
                }
            }
            return positions;
        }
    }

    private static Shape shapeAt(ServerLevel level, BlockPos clicked) {
        BlockEntity be = level.getBlockEntity(clicked);
        if (be instanceof VaultBlockEntity vault) {
            VaultBlockEntity controller = (VaultBlockEntity) vault.getControllerBE();
            if (controller == null) {
                controller = vault;
            }
            return new Shape(controller.getBlockPos(), controller.getMainConnectionAxis(),
                controller.getWidth(), controller.getHeight(), controller.variant().tier(),
                controller.variant(), false);
        }
        if (be instanceof ItemVaultBlockEntity vault) {
            ItemVaultBlockEntity controller = vault.getControllerBE();
            if (controller == null) {
                controller = vault;
            }
            return new Shape(controller.getBlockPos(), controller.getMainConnectionAxis(),
                controller.getWidth(), controller.getHeight(), VaultTier.IRON,
                new VaultVariant(io.github.Ling.create_vault_logistics.vault.VaultFunction.ITEM, VaultTier.IRON), true);
        }
        return null;
    }

    private static Optional<VaultTier> previousTier(VaultTier tier) {
        VaultTier[] all = VaultTier.values();
        int index = tier.ordinal() - 1;
        return index < 0 ? Optional.empty() : Optional.of(all[index]);
    }

    private static VaultVariant targetVariant(Shape shape, VaultTier targetTier) {
        if (shape.vanilla()) {
            return VaultVariants.byId(targetTier.id() + "_item_vault").orElse(null);
        }
        return VaultVariants.ofTier(targetTier).stream()
            .filter(variant -> variant.function() == shape.variant().function())
            .findFirst()
            .orElse(null);
    }

    private static CompoundTag copyTo(VaultVariant target, IItemHandler source,
                                      net.minecraft.core.HolderLookup.Provider registries,
                                      net.minecraft.server.level.ServerLevel level, BlockPos pos) {
        VaultStorage next = VaultStorages.create(target, level, pos);
        if (target.kind() == VaultKind.COPPER && source instanceof VaultStorage old) {
            IFluidHandler handler = old.asFluidHandler();
            if (handler != null) {
                FluidStack fluid = handler.getFluidInTank(0);
                IFluidHandler targetHandler = next.asFluidHandler();
                if (!fluid.isEmpty() && targetHandler != null) {
                    targetHandler.fill(fluid.copy(), IFluidHandler.FluidAction.EXECUTE);
                }
            }
        } else if (target.kind() == VaultKind.GAS) {
            io.github.Ling.create_vault_logistics.vault.compat.ccb.GasCompatLoader
                .copyGasContents(source, next, registries);
        } else {
            for (int slot = 0; slot < source.getSlots(); slot++) {
                ItemStack stack = source.getStackInSlot(slot);
                if (!stack.isEmpty()) {
                    next.insertStacked(stack.copy());
                }
            }
        }
        return next.save(registries);
    }

    private int countKits(ServerPlayer player) {
        int count = 0;
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(this)) {
                count += stack.getCount();
            }
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (stack.is(this)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private void consumeKits(ServerPlayer player, int amount) {
        int remaining = amount;
        for (int i = 0; i < player.getInventory().items.size() && remaining > 0; i++) {
            ItemStack stack = player.getInventory().items.get(i);
            if (stack.is(this)) {
                int take = Math.min(remaining, stack.getCount());
                stack.shrink(take);
                remaining -= take;
            }
        }
        for (int i = 0; i < player.getInventory().offhand.size() && remaining > 0; i++) {
            ItemStack stack = player.getInventory().offhand.get(i);
            if (stack.is(this)) {
                int take = Math.min(remaining, stack.getCount());
                stack.shrink(take);
                remaining -= take;
            }
        }
        player.containerMenu.broadcastChanges();
    }

    private static void message(ServerPlayer player, String key, Object... args) {
        player.displayClientMessage(Component.translatable(key, args), true);
    }
}
