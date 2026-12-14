package io.github.Ling.create_vault_logistics.vault.client;

import java.util.List;
import java.util.Map;

import com.simibubi.create.foundation.block.connected.CTModel;
import com.simibubi.create.foundation.model.ModelSwapper;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.VaultVariant;
import io.github.Ling.create_vault_logistics.vault.VaultVariants;
import io.github.Ling.create_vault_logistics.vault.client.ponder.VaultPonderPlugin;
import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;

import net.createmod.ponder.foundation.PonderIndex;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.level.block.Block;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/**
 * 客户端：给每个变体的**所有方块状态模型**套上连接纹理包装器。
 *
 * <p>⚠️ 关键点（P1 踩过）：{@link ModelEvent.ModifyBakingResult} 的 key 是
 * {@code BlockModelShaper.stateToModelLocation(方块id, state)}，形如
 * {@code create_vault_logistics:iron_andesite_vault#axis=z,large=false}，
 * **不是**模型文件路径 {@code block/iron_andesite_vault}。按模型路径匹配会一个都命中不了，
 * 表现就是"多方块能连、但纹理不连"。
 *
 * <p>这里直接复用 Create 的 {@link ModelSwapper#getAllBlockStateModelLocations(Block)} /
 * {@link ModelSwapper#swapModels}，保证和本体走同一套映射。
 */
@EventBusSubscriber(modid = CreateVaultLogistics.MODID, value = Dist.CLIENT)
public final class VaultClientSetup {

    private VaultClientSetup() {
    }

    /**
     * Model JSON 的 render_type 只是模型层；方块还需要注册 chunk render layer。
     * Create 的 Packager / Stock Ticker 都在 Registrate 里做了 addLayer(cutoutMipped)。
     * 不注册的话透明像素会被 solid 渲染成黑色。
     */
    @SubscribeEvent
    static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(AllVaults.INBOUND_CHECKPOINT_MENU.get(), InboundCheckpointScreen::new);
        event.register(AllVaults.SORTING_CONFIG_MENU.get(), SortingConfigScreen::new);
        event.register(AllVaults.WAREHOUSE_STATION_MENU.get(), InboundStationScreen::new);
        event.register(AllVaults.WAREHOUSE_TASK_MENU.get(), WarehouseTaskScreen::new);
    }

    @SubscribeEvent
    static void registerBlockRenderLayers(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ItemBlockRenderTypes.setRenderLayer(AllVaults.INBOUND_CHECKPOINT.get(), RenderType.cutoutMipped());
        });
    }

    /**
     * Register early: Ponder's own client setup calls PonderIndex.registerAll(), so a
     * plugin added at the default priority may miss the first registration pass.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void registerPonderPlugin(FMLClientSetupEvent event) {
        event.enqueueWork(() -> PonderIndex.addPlugin(new VaultPonderPlugin()));
    }

    /**
     * If another mod's client setup already ran PonderIndex.registerAll(), adding our
     * plugin afterwards is not enough; re-register once all mods are loaded.
     */
    @SubscribeEvent
    static void ensurePonderScene(FMLLoadCompleteEvent event) {
        if (!PonderIndex.getSceneAccess().doScenesExistForId(
            CreateVaultLogistics.asResource("inbound_checkpoint"))) {
            CreateVaultLogistics.LOGGER.warn(
                "[ponder] inbound_checkpoint was not registered during client setup; reloading Ponder");
            PonderIndex.reload();
        }
    }

    @SubscribeEvent
    static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
        Map<ModelResourceLocation, BakedModel> models = event.getModels();
        for (VaultVariant variant : VaultVariants.ALL) {
            Block block = AllVaults.block(variant);
            List<ModelResourceLocation> locations = ModelSwapper.getAllBlockStateModelLocations(block);
            VaultCTBehaviour behaviour = new VaultCTBehaviour(variant);

            int wrapped = 0;
            for (ModelResourceLocation location : locations) {
                BakedModel model = models.get(location);
                if (model != null) {
                    models.put(location, new CTModel(model, behaviour));
                    wrapped++;
                }
            }
            if (wrapped == 0) {
                CreateVaultLogistics.LOGGER.warn(
                    "[client] no baked models matched for {} — connected textures will not render. "
                        + "Expected locations: {}", variant.id(), locations
                );
            } else {
                CreateVaultLogistics.LOGGER.info(
                    "[client] connected textures applied to {} block model(s) for {}", wrapped, variant.id()
                );
            }
        }
    }
}
