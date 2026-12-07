package io.github.Ling.create_vault_logistics.mixin;

import java.util.Optional;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;


import io.github.Ling.create_vault_logistics.vault.inbound.WarehouseRef;
import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;

import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;

/** Keep the warehouse marker when Fluid Logistics canonicalizes a fluid key. */
@Pseudo
@Mixin(targets = "com.yision.fluidlogistics.api.packager.PackageResources")
public class FluidPackageResourcesMixin {

    @Inject(method = "normalizeKey", at = @At("RETURN"), cancellable = true)
    private static void createVaultLogistics$preserveWarehouseRef(ItemStack input,
                                                                 CallbackInfoReturnable<Optional<ItemStack>> cir) {
        String address = WarehouseRef.address(input);
        if (address == null) {
            return;
        }
        Optional<ItemStack> result = cir.getReturnValue();
        if (result == null || result.isEmpty()) {
            return;
        }
        ItemStack normalized = result.get().copy();
        normalized.set(AllVaults.WAREHOUSE_REF.get(), address);
        if (WarehouseRef.isUnsellable(input)) {
            normalized.set(AllVaults.WAREHOUSE_UNSELLABLE.get(), true);
            if (input.has(DataComponents.LORE)) {
                normalized.set(DataComponents.LORE, input.get(DataComponents.LORE));
            }
        }
        cir.setReturnValue(Optional.of(normalized));
    }
}
