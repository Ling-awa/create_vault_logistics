package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.ArrayList;
import java.util.List;

import com.yision.fluidlogistics.api.packager.PackageInspection;
import com.yision.fluidlogistics.api.packager.PackageResource;
import com.yision.fluidlogistics.api.packager.PackageResources;
import com.yision.fluidlogistics.api.packager.ResourcePackagers;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packager.PackagingRequest;
import com.yision.fluidlogistics.content.logistics.fluidPackage.FluidPackageResourceType;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

/** Optional Create: Fluid Logistics bridge. Only loaded when that mod is present. */
public final class FluidPackageCompat {

    private FluidPackageCompat() {
    }

    public static boolean available() {
        return net.neoforged.fml.ModList.get().isLoaded("fluidlogistics");
    }

    public static List<FluidStack> contents(ItemStack packageStack) {
        if (!available() || packageStack.isEmpty()) {
            return List.of();
        }
        try {
            PackageInspection inspection = PackageResources.inspectPackage(packageStack);
            if (!inspection.hasResources() || inspection.hasOrdinaryItems()) {
                return List.of();
            }
            List<FluidStack> fluids = new ArrayList<>();
            for (PackageResource resource : inspection.resources()) {
                FluidStack fluid = FluidPackageResourceType.getFluid(resource.key());
                if (fluid.isEmpty() || resource.amount() <= 0) {
                    continue;
                }
                fluid = fluid.copy();
                fluid.setAmount(resource.amount());
                fluids.add(fluid);
            }
            return List.copyOf(fluids);
        } catch (RuntimeException ignored) {
            return List.of();
        }
    }

    public static int maxPerPackage(ItemStack key) {
        if (!available() || key.isEmpty()) {
            return 10_000;
        }
        try {
            return FluidPackageResourceType.fluid().maxPerPackage(key);
        } catch (RuntimeException ignored) {
            return 10_000;
        }
    }

    public static ItemStack createPackage(FluidStack fluid) {
        if (!available() || fluid.isEmpty() || fluid.getAmount() <= 0) {
            return ItemStack.EMPTY;
        }
        try {
            ItemStack key = FluidPackageResourceType.createFluidKey(fluid);
            if (key.isEmpty()) {
                return ItemStack.EMPTY;
            }
            return PackageResources.createPackage(key, fluid.getAmount());
        } catch (RuntimeException ignored) {
            return ItemStack.EMPTY;
        }
    }

    public static ItemStack key(FluidStack fluid) {
        return available() && !fluid.isEmpty()
            ? FluidPackageResourceType.createFluidKey(fluid)
            : ItemStack.EMPTY;
    }

    public static boolean isFluidKey(ItemStack stack) {
        if (!available() || stack.isEmpty()) {
            return false;
        }
        try {
            return PackageResources.findType(stack)
                .map(type -> type.id().equals(FluidPackageResourceType.fluid().id()))
                .orElse(false);
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    public static boolean supports(PackagerBlockEntity packager, ItemStack key) {
        if (!available()) {
            return false;
        }
        try {
            return ResourcePackagers.of(packager)
                .map(resourcePackager -> ResourcePackagers.supports(
                    resourcePackager, FluidPackageResourceType.fluid(), key))
                .orElse(false);
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    public static boolean send(PackagerBlockEntity packager, List<PackagingRequest> requests) {
        if (!available()) {
            return false;
        }
        try {
            var resourcePackager = ResourcePackagers.of(packager).orElse(null);
            if (resourcePackager == null) {
                return false;
            }
            ResourcePackagers.attemptToSend(resourcePackager, requests);
            return true;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    public static boolean isFluidPackage(ItemStack packageStack) {
        return !contents(packageStack).isEmpty();
    }
}
