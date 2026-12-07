package io.github.Ling.create_vault_logistics.vault.registry;

import com.simibubi.create.api.contraption.ContraptionMovementSetting;
import com.simibubi.create.api.packager.InventoryIdentifier;
import com.simibubi.create.api.packager.unpacking.UnpackingHandler;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.VaultFunction;
import io.github.Ling.create_vault_logistics.vault.VaultVariant;
import io.github.Ling.create_vault_logistics.vault.VaultVariants;
import io.github.Ling.create_vault_logistics.vault.block.VaultBlock;
import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.compat.VaultUnpackingHandler;
import io.github.Ling.create_vault_logistics.vault.compat.mounted.VaultMountedStorages;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * Create 侧的集成注册（都是公开 API，不需要 mixin），对 19 个变体逐个注册。
 *
 * <p>P1 范围：
 * <ul>
 *   <li>{@link InventoryIdentifier}：打包机/工厂仪表/机械臂能"看见"这些保险库（PLAN §8.1）；</li>
 *   <li>{@link UnpackingHandler}：黄铜/坚固板的容量语义默认处理器读不懂（会把"一格超过一组"当成满、
 *       或把跨格额度当成每格独立），需要自己的 unpack 模拟（PLAN §10.9）；物品槽沿用默认；</li>
 *   <li>装置/火车搬运：**可以搬了**（v1.24）。每个变体都注册了引用式 mounted storage：装配时直接接管方块实体的
 *       存储（只带 uuid 上装置），拆卸时写回；装载/运输/拆卸全链路都在服务端，装置 NBT 里每个方块只有几十字节
 *       （PLAN §8.2 / §10.13）。</li>
 * </ul>
 */
@EventBusSubscriber(modid = CreateVaultLogistics.MODID)
public final class VaultCompat {

    private VaultCompat() {
    }

    @SubscribeEvent
    static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            for (VaultVariant variant : VaultVariants.ALL) {
                VaultBlock block = AllVaults.block(variant);

                // 铜是流体仓库：没有物品库存，打包机的库存标识对它没有意义（§10.10）。
                if (variant.function() != VaultFunction.COPPER) {
                    InventoryIdentifier.REGISTRY.register(block, (level, state, face) -> {
                        BlockEntity be = level.getBlockEntity(face.getPos());
                        return be instanceof VaultBlockEntity vault ? vault.getInvId() : null;
                    });
                }

                ContraptionMovementSetting.REGISTRY.register(block, () -> ContraptionMovementSetting.MOVABLE);

                // 黄铜/坚固板：默认 unpack 处理器读不懂"一格超过一组"和"跨格额度"，会拒收或丢东西（§10.9）。
                if (variant.function() == VaultFunction.BRASS || variant.function() == VaultFunction.STURDY) {
                    UnpackingHandler.REGISTRY.register(block, VaultUnpackingHandler.INSTANCE);
                }
            }

            // 装置/火车的引用式搬运：每方块只带 uuid，内容留在侧车记录里（§10.13）。
            VaultMountedStorages.associateBlocks();
        });
    }

    /** 只在调试时用：确认变体表与注册表没走偏。 */
    public static String describe() {
        return VaultVariants.count() + " vault variants registered ("
            + AllVaults.count() + " blocks, items and block entity types)";
    }
}
