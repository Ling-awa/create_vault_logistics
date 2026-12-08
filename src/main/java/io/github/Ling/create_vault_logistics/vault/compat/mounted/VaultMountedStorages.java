package io.github.Ling.create_vault_logistics.vault.compat.mounted;

import com.simibubi.create.api.contraption.storage.fluid.MountedFluidStorageType;
import com.simibubi.create.api.contraption.storage.item.MountedItemStorageType;
import com.simibubi.create.foundation.data.CreateRegistrate;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.VaultVariant;
import io.github.Ling.create_vault_logistics.vault.VaultVariants;
import io.github.Ling.create_vault_logistics.vault.block.VaultBlock;
import io.github.Ling.create_vault_logistics.vault.data.VaultKind;
import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 注册装置搬运所需的两种 "mounted storage type"（PLAN §8.2）。
 *
 * <p>Create 的类型注册入口是 {@code CreateRegistrate.mountedItemStorage(...)} / {@code mountedFluidStorage(...)}
 * —— 它把类型登记进 Create 自己的 built-in registry（{@code byNameCodec} 需要名字），
 * 这一步**必须有 Registrate**。我们把 Create 内嵌的 Registrate jar 放进 {@code libs/} 当 compileOnly，
 * 运行时由 Create 提供，和我们自己的 jar 无关（PLAN §10.3 的"不可达 maven"记录仍然成立）。
 *
 * <p>方块关联（哪个方块用哪个类型）用公开的 {@code MountedItemStorageType.REGISTRY} 在 common setup 里登记，
 * 因为我们的方块是 DeferredRegister 注册的，没有 Registrate 的 block builder 可以挂 transform。
 */
public final class VaultMountedStorages {

    public static final CreateRegistrate REGISTRATE = CreateRegistrate.create(CreateVaultLogistics.MODID)
        .defaultCreativeTab((ResourceKey<CreativeModeTab>) null);

    public static final DeferredHolder<MountedItemStorageType<?>, VaultMountedItemStorageType> ITEM_TYPE =
        REGISTRATE.mountedItemStorage("vault", VaultMountedItemStorageType::new).register();

    public static final DeferredHolder<MountedFluidStorageType<?>, VaultMountedFluidStorageType> FLUID_TYPE =
        REGISTRATE.mountedFluidStorage("vault_fluid", VaultMountedFluidStorageType::new).register();

    private VaultMountedStorages() {
    }

    public static void register(IEventBus modEventBus) {
        REGISTRATE.registerEventListeners(modEventBus);
    }

    /** 在 common setup 里调用（此时方块已经注册完成）。 */
    public static void associateBlocks() {
        for (VaultVariant variant : VaultVariants.ALL) {
            VaultBlock block = AllVaults.block(variant);
            if (variant.kind() == VaultKind.COPPER) {
                MountedFluidStorageType.REGISTRY.register(block, FLUID_TYPE.get());
            } else if (variant.kind() != VaultKind.GAS) {
                // Gas vaults currently have no Create contraption mounted-storage adapter.
                MountedItemStorageType.REGISTRY.register(block, ITEM_TYPE.get());
            }
        }
    }
}
