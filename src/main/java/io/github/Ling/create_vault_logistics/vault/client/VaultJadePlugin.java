package io.github.Ling.create_vault_logistics.vault.client;

import java.util.List;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.block.VaultBlock;
import io.github.Ling.create_vault_logistics.vault.data.VaultKind;
import io.github.Ling.create_vault_logistics.vault.storage.CopperStorage;
import io.github.Ling.create_vault_logistics.vault.storage.VaultStorage;
import io.github.Ling.create_vault_logistics.vault.compat.ccb.GasCompatLoader;
import io.github.Ling.create_vault_logistics.vault.warehouse.GasContent;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.fluids.FluidStack;

import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.JadeIds;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

@WailaPlugin(CreateVaultLogistics.MODID)
public final class VaultJadePlugin implements IWailaPlugin {

    private static final String TAG = "VaultSummary";


    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(new DataProvider(), VaultBlock.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(new ComponentProvider(), VaultBlock.class);
    }

    private static final class DataProvider implements IServerDataProvider<BlockAccessor> {
        @Override
        public void appendServerData(CompoundTag tag, BlockAccessor accessor) {
            if (!(accessor.getBlockEntity() instanceof VaultBlockEntity vault)) {
                return;
            }
            ListTag entries = new ListTag();
            if (vault.variant().kind() == VaultKind.COPPER) {
                appendFluidEntries(vault, entries);
            } else if (vault.variant().kind() == VaultKind.GAS) {
                for (GasContent gas : GasCompatLoader.gasVirtualContentsAt(
                    accessor.getLevel(), accessor.getPosition())) {
                    CompoundTag entry = new CompoundTag();
                    entry.putString("Name", gas.stack().getHoverName().getString());
                    entry.putLong("Amount", gas.amount());
                    entry.putLong("Capacity", gas.capacity());
                    entries.add(entry);
                }
                // Let CCB render its normal gas bars, but from merged one-bar-per-gas data.
                if (accessor.getLevel() instanceof net.minecraft.server.level.ServerLevel serverLevel) {
                    GasCompatLoader.jadeGasData(serverLevel, accessor.getPosition(), tag);
                }
            }
            if (!entries.isEmpty()) {
                tag.put(TAG, entries);
            }
        }

        private static void appendFluidEntries(VaultBlockEntity vault, ListTag entries) {
            VaultBlockEntity controller = vault.getControllerBE() instanceof VaultBlockEntity resolved
                ? resolved : vault;
            long totalCapacity = 0;
            for (VaultBlockEntity part : controller.parts()) {
                if (part.storage() instanceof CopperStorage copper) {
                    totalCapacity += copper.capacityMb();
                }
            }
            List<FluidStack> fluids = new java.util.ArrayList<>();
            List<Long> capacities = new java.util.ArrayList<>();
            for (VaultBlockEntity part : controller.parts()) {
                VaultStorage storage = part.storage();
                if (!(storage instanceof CopperStorage copper) || copper.fluid().isEmpty()) {
                    continue;
                }
                FluidStack fluid = copper.fluid();
                int index = -1;
                for (int i = 0; i < fluids.size(); i++) {
                    if (FluidStack.isSameFluidSameComponents(fluids.get(i), fluid)) {
                        index = i;
                        break;
                    }
                }
                if (index < 0) {
                    fluids.add(fluid.copy());
                    capacities.add((long) copper.capacityMb());
                } else {
                    fluids.set(index, fluids.get(index).copyWithAmount(
                        fluids.get(index).getAmount() + fluid.getAmount()));
                    capacities.set(index, capacities.get(index) + copper.capacityMb());
                }
            }
            for (int i = 0; i < fluids.size(); i++) {
                CompoundTag entry = new CompoundTag();
                entry.putString("Name", fluids.get(i).getHoverName().getString());
                entry.putLong("Amount", fluids.get(i).getAmount());
                entry.putLong("Capacity", totalCapacity);
                entries.add(entry);
            }
        }

        @Override
        public net.minecraft.resources.ResourceLocation getUid() {
            return CreateVaultLogistics.asResource("vault_summary_data");
        }

        @Override
        public int getDefaultPriority() {
            // Run after CCB/vanilla data providers so merged gas data wins.
            return 100;
        }
    }

    private static final class ComponentProvider implements IBlockComponentProvider {
        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            // Suppress Jade's built-in per-tank fluid lines; this provider shows the
            // vault-level summary instead.
            tooltip.remove(JadeIds.UNIVERSAL_FLUID_STORAGE);
            tooltip.remove(JadeIds.UNIVERSAL_FLUID_STORAGE_DEFAULT);
            tooltip.remove(JadeIds.UNIVERSAL_FLUID_STORAGE_DETAILED);

            CompoundTag data = accessor.getServerData();
            if (!data.contains(TAG, net.minecraft.nbt.Tag.TAG_LIST)) {
                return;
            }
            ListTag entries = data.getList(TAG, net.minecraft.nbt.Tag.TAG_COMPOUND);
            for (int i = 0; i < entries.size(); i++) {
                CompoundTag entry = entries.getCompound(i);
                String name = entry.getString("Name");
                long amount = entry.getLong("Amount");
                long capacity = entry.getLong("Capacity");
                if (capacity > 0) {
                    tooltip.add(Component.literal(name + ": " + amount + " / " + capacity));
                } else {
                    tooltip.add(Component.literal(name + ": " + amount));
                }
            }
        }

        @Override
        public net.minecraft.resources.ResourceLocation getUid() {
            return CreateVaultLogistics.asResource("vault_summary");
        }

        @Override
        public int getDefaultPriority() {
            // Run after Jade's universal fluid provider so its per-tank lines can be removed.
            return 100;
        }
    }
}
