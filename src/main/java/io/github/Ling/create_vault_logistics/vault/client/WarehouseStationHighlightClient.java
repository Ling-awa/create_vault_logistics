package io.github.Ling.create_vault_logistics.vault.client;

import java.util.HashSet;
import java.util.Set;

import org.apache.commons.lang3.tuple.Pair;

import com.simibubi.create.content.equipment.goggles.GogglesItem;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBlockItem;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity;
import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;

import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.outliner.Outliner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** 手持同频率 Stock Link 时，像原版一样高亮附近的仓库站点。 */
@EventBusSubscriber(modid = CreateVaultLogistics.MODID, value = Dist.CLIENT)
public final class WarehouseStationHighlightClient {

    private static final Set<BlockPos> LOADED = new HashSet<>();

    private WarehouseStationHighlightClient() {
    }

    public static void track(BlockPos pos) {
        LOADED.add(pos);
    }

    public static void untrack(BlockPos pos) {
        LOADED.remove(pos);
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null) {
            return;
        }
        ItemStack held = player.getMainHandItem();
        var frequency = held.getItem() instanceof LogisticallyLinkedBlockItem
            && LogisticallyLinkedBlockItem.isTuned(held)
            ? LogisticallyLinkedBlockItem.networkFromStack(held) : null;
        boolean wearingGoggles = GogglesItem.isWearingGoggles(player);
        if (!wearingGoggles && frequency == null) {
            return;
        }
        for (BlockPos pos : Set.copyOf(LOADED)) {
            if (!(minecraft.level.getBlockEntity(pos) instanceof WarehouseStationBlockEntity station)) {
                LOADED.remove(pos);
                continue;
            }
            if (station.conflictReasons().isEmpty()
                && (frequency == null || !frequency.equals(station.frequency()))) {
                continue;
            }
            if (!player.canInteractWithBlock(pos, 64)) {
                continue;
            }
            boolean conflicting = station.hasConflict();
            int color = conflicting && wearingGoggles
                ? 0xFF7171
                : (AnimationTickHolder.getTicks() % 16 < 8 ? 0x708DAD : 0x90ADCD);
            if (conflicting && !wearingGoggles) {
                continue;
            }
            VoxelShape shape = minecraft.level.getBlockState(pos).getShape(minecraft.level, pos);
            for (int i = 0; i < shape.toAabbs().size(); i++) {
                AABB box = shape.toAabbs().get(i);
                Outliner.getInstance()
                    .showAABB(Pair.of(station, i), box.inflate(-1 / 128f).move(pos), 2)
                    .lineWidth(1 / 32f)
                    .disableLineNormals()
                    .colored(color);
            }
        }
    }
}
