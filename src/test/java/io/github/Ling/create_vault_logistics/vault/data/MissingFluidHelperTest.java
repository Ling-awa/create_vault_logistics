package io.github.Ling.create_vault_logistics.vault.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.Ling.create_vault_logistics.vault.storage.CopperStorage;
import io.github.Ling.create_vault_logistics.vault.storage.StorageTestSupport;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import org.junit.jupiter.api.Test;

class MissingFluidHelperTest {

    private static final HolderLookup.Provider REGISTRIES = StorageTestSupport.registries();

    @Test
    void unknownFluidBecomesPlaceholderAndKeepsAmount() {
        CompoundTag unknown = new CompoundTag();
        unknown.putString("id", "removed_mod:strange_fluid");
        unknown.putInt("amount", 1234);

        FluidStack stack = MissingFluidHelper.parseOrPlaceholder(REGISTRIES, unknown);
        assertTrue(MissingFluidHelper.isPlaceholder(stack));
        assertEquals(1234, stack.getAmount());
        assertEquals("removed_mod:strange_fluid", MissingFluidHelper.originalId(stack));

        // 模组仍然不在：不会变空。
        assertTrue(MissingFluidHelper.resolve(stack, REGISTRIES).getAmount() == 1234);
    }

    @Test
    void placeholderResolvesBackToKnownFluid() {
        FluidStack water = new FluidStack(Fluids.WATER, 50);
        CompoundTag tag = (CompoundTag) water.save(REGISTRIES);
        FluidStack placeholder = MissingFluidHelper.placeholder(tag);
        assertEquals(50, placeholder.getAmount());

        FluidStack restored = MissingFluidHelper.resolve(placeholder, REGISTRIES);
        assertEquals(Fluids.WATER, restored.getFluid());
        assertEquals(50, restored.getAmount());
    }

    @Test
    void copperStorageKeepsMissingFluidOnLoad() {
        CompoundTag payload = new CompoundTag();
        CompoundTag fluid = new CompoundTag();
        fluid.putString("id", "removed_mod:strange_fluid");
        fluid.putInt("amount", 4321);
        payload.put("Fluid", fluid);

        CopperStorage storage = new CopperStorage(20000);
        storage.load(payload, REGISTRIES);
        assertEquals(4321, storage.usedUnits());
        assertTrue(MissingFluidHelper.isPlaceholder(storage.fluid()));
        assertEquals("removed_mod:strange_fluid", MissingFluidHelper.originalId(storage.fluid()));

        CompoundTag saved = storage.save(REGISTRIES);
        CopperStorage reloaded = new CopperStorage(20000);
        reloaded.load(saved, REGISTRIES);
        assertEquals(4321, reloaded.usedUnits());
        assertTrue(MissingFluidHelper.isPlaceholder(reloaded.fluid()));
    }

    @Test
    void knownFluidStillLoadsNormally() {
        CopperStorage source = new CopperStorage(20000);
        source.fill(new FluidStack(Fluids.WATER, 500), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        CompoundTag payload = source.save(REGISTRIES);

        CopperStorage loaded = new CopperStorage(20000);
        loaded.load(payload, REGISTRIES);
        assertEquals(Fluids.WATER, loaded.fluid().getFluid());
        assertEquals(500, loaded.fluid().getAmount());
        assertTrue(!MissingFluidHelper.isPlaceholder(loaded.fluid()));
    }
}
