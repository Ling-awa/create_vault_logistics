package io.github.Ling.create_vault_logistics.vault.client;

import java.util.ArrayList;
import java.util.List;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.block.VaultBlock;
import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.compat.ccb.GasCompatLoader;
import io.github.Ling.create_vault_logistics.vault.data.VaultKind;
import io.github.Ling.create_vault_logistics.vault.storage.CopperStorage;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.fluid.JadeFluidObject;
import snownee.jade.api.view.ClientViewGroup;
import snownee.jade.api.view.FluidView;
import snownee.jade.api.view.IClientExtensionProvider;
import snownee.jade.api.view.IServerExtensionProvider;
import snownee.jade.api.view.ViewGroup;

/**
 * Jade-only display layer. Capabilities expose physical tanks; this plugin merges
 * same-fluid/same-gas entries for the overlay without touching storage semantics.
 */
@WailaPlugin(CreateVaultLogistics.MODID)
public final class VaultJadePlugin implements IWailaPlugin {

    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(new GasDataProvider(), VaultBlock.class);
        registration.registerFluidStorage(new FluidStorageProvider(), VaultBlock.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerFluidStorageClient(new FluidClientProvider());
    }

    /** Merge CCB's per-block gas bars into one bar per gas type. */
    private static final class GasDataProvider implements IServerDataProvider<BlockAccessor> {
        @Override
        public void appendServerData(CompoundTag tag, BlockAccessor accessor) {
            if (!(accessor.getBlockEntity() instanceof VaultBlockEntity vault)
                || vault.variant().kind() != VaultKind.GAS
                || !(accessor.getLevel() instanceof net.minecraft.server.level.ServerLevel level)) {
                return;
            }
            GasCompatLoader.jadeGasData(level, accessor.getPosition(), tag);
        }

        @Override
        public net.minecraft.resources.ResourceLocation getUid() {
            return CreateVaultLogistics.asResource("vault_gas_summary_data");
        }

        @Override
        public int getDefaultPriority() {
            // Run after CCB so the merged JadeGasStorage replaces its per-block data.
            return 100;
        }
    }

    /** Merge same-fluid copper tanks using only the capacity of the tanks holding that fluid. */
    private static final class FluidStorageProvider
        implements IServerExtensionProvider<CompoundTag> {

        @Override
        public List<ViewGroup<CompoundTag>> getGroups(snownee.jade.api.Accessor<?> accessor) {
            if (!(accessor instanceof BlockAccessor block)
                || !(block.getBlockEntity() instanceof VaultBlockEntity vault)
                || vault.variant().kind() != VaultKind.COPPER) {
                return List.of();
            }
            VaultBlockEntity controller = vault.getControllerBE() instanceof VaultBlockEntity resolved
                ? resolved : vault;
            List<CopperStorage> tanks = new ArrayList<>();
            for (VaultBlockEntity part : controller.parts()) {
                if (part.storage() instanceof CopperStorage copper) {
                    tanks.add(copper);
                }
            }
            FluidBarSummary.Summary summary = FluidBarSummary.summarize(tanks);
            List<CompoundTag> views = new ArrayList<>();
            for (FluidBarSummary.Bar bar : summary.bars()) {
                FluidStack fluid = bar.fluid();
                Fluid type = fluid.getFluid();
                JadeFluidObject object = JadeFluidObject.of(
                    type, fluid.getAmount(), fluid.getComponentsPatch());
                views.add(FluidView.writeDefault(object, bar.capacity()));
            }
            if (summary.emptyCapacity() > 0) {
                // Jade renders this as the gray "Empty 40B" line.
                views.add(FluidView.writeDefault(
                    JadeFluidObject.empty(), summary.emptyCapacity()));
            }
            return views.isEmpty() ? List.of() : List.of(new ViewGroup<>(views));
        }

        @Override
        public net.minecraft.resources.ResourceLocation getUid() {
            return CreateVaultLogistics.asResource("vault_fluid_summary");
        }
    }

    private static final class FluidClientProvider
        implements IClientExtensionProvider<CompoundTag, FluidView> {

        @Override
        public List<ClientViewGroup<FluidView>> getClientGroups(
            snownee.jade.api.Accessor<?> accessor, List<ViewGroup<CompoundTag>> groups) {
            List<ClientViewGroup<FluidView>> result = new ArrayList<>();
            for (ViewGroup<CompoundTag> group : groups) {
                List<FluidView> views = new ArrayList<>();
                for (CompoundTag view : group.views) {
                    FluidView parsed = FluidView.readDefault(view);
                    if (parsed != null) {
                        views.add(parsed);
                    }
                }
                if (!views.isEmpty()) {
                    result.add(new ClientViewGroup<>(views));
                }
            }
            return result;
        }

        @Override
        public net.minecraft.resources.ResourceLocation getUid() {
            return CreateVaultLogistics.asResource("vault_fluid_summary");
        }
    }
}
