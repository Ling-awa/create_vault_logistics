package io.github.Ling.create_vault_logistics.vault.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import org.junit.jupiter.api.Test;

/**
 * 铜的**每方块一个流体槽**（PLAN §4.4）：容量、同种续、异种拒、只抽同种、序列化，
 * 以及多方块"同种续槽、异种分槽"的拼装逻辑。
 */
class CopperStorageTest {

    private static final int CAPACITY = 20_000;

    private static FluidStack water(int amount) {
        return new FluidStack(Fluids.WATER, amount);
    }

    private static FluidStack lava(int amount) {
        return new FluidStack(Fluids.LAVA, amount);
    }

    @Test
    void fillsUpToCapacity() {
        CopperStorage tank = new CopperStorage(CAPACITY);
        assertEquals(15_000, tank.fill(water(15_000), FluidAction.EXECUTE));
        assertEquals(5_000, tank.fill(water(10_000), FluidAction.EXECUTE), "只剩 5,000 的空间");
        assertEquals(CAPACITY, tank.usedUnits());
        assertEquals(0, tank.fill(water(1), FluidAction.EXECUTE), "满了就一滴都进不去");
    }

    @Test
    void rejectsDifferentFluid() {
        CopperStorage tank = new CopperStorage(CAPACITY);
        tank.fill(water(1_000), FluidAction.EXECUTE);
        assertEquals(0, tank.fill(lava(1_000), FluidAction.EXECUTE), "一个槽只装一种流体");
        assertTrue(FluidStack.isSameFluid(tank.fluid(), water(1)));
    }

    @Test
    void drainsOnlyMatchingFluid() {
        CopperStorage tank = new CopperStorage(CAPACITY);
        tank.fill(water(1_000), FluidAction.EXECUTE);
        assertTrue(tank.drain(lava(100), FluidAction.EXECUTE).isEmpty(), "抽岩浆抽不到水");
        assertEquals(400, tank.drain(water(400), FluidAction.EXECUTE).getAmount());
        assertEquals(600, tank.usedUnits());
    }

    @Test
    void simulateDoesNotMutate() {
        CopperStorage tank = new CopperStorage(CAPACITY);
        assertEquals(CAPACITY, tank.fill(water(CAPACITY), FluidAction.SIMULATE));
        assertEquals(0, tank.usedUnits());
    }

    @Test
    void survivesSaveAndLoad() {
        HolderLookup.Provider registries = StorageTestSupport.registries();
        CopperStorage tank = new CopperStorage(CAPACITY);
        tank.fill(water(12_345), FluidAction.EXECUTE);
        CompoundTag payload = tank.save(registries);
        assertTrue(payload.contains("Fluid"));

        CopperStorage loaded = new CopperStorage(CAPACITY);
        loaded.load(payload, registries);
        assertEquals(12_345, loaded.usedUnits());
        assertTrue(FluidStack.isSameFluid(loaded.fluid(), water(1)));
    }

    @Test
    void emptyVaultShowsOneMergedTank() {
        CombinedFluidVaultHandler combined = new CombinedFluidVaultHandler(new CopperStorage[]{
            new CopperStorage(CAPACITY), new CopperStorage(CAPACITY), new CopperStorage(CAPACITY)
        });
        assertEquals(1, combined.getTanks(), "空的库只显示一条");
        assertTrue(combined.getFluidInTank(0).isEmpty());
        assertEquals(3 * CAPACITY, combined.getTankCapacity(0));
    }

    @Test
    void mergedViewShowsOneEntryPerFluid() {
        CopperStorage[] tanks = {
            new CopperStorage(CAPACITY), new CopperStorage(CAPACITY), new CopperStorage(CAPACITY)
        };
        CombinedFluidVaultHandler combined = new CombinedFluidVaultHandler(tanks);

        combined.fill(water(25_000), FluidAction.EXECUTE);
        assertEquals(1, combined.getTanks(), "同种合并成一条");
        assertEquals(25_000, combined.getFluidInTank(0).getAmount());
        assertEquals(60_000, combined.getTankCapacity(0), "2 个水槽 + 1 个空槽");

        combined.fill(lava(30_000), FluidAction.EXECUTE);
        assertEquals(2, combined.getTanks());
        assertEquals(25_000, combined.getFluidInTank(0).getAmount());
        assertEquals(40_000, combined.getTankCapacity(0), "2 个水槽（空槽已经被岩浆占了）");
        assertTrue(FluidStack.isSameFluid(combined.getFluidInTank(1), lava(1)));
        assertEquals(20_000, combined.getFluidInTank(1).getAmount());
        assertEquals(20_000, combined.getTankCapacity(1), "1 个岩浆槽，没有空槽可分摊");
    }

    @Test
    void drainEmptiesTheSmallestTankFirst() {
        CopperStorage[] tanks = {
            new CopperStorage(CAPACITY), new CopperStorage(CAPACITY), new CopperStorage(CAPACITY)
        };
        tanks[0].fill(water(20_000), FluidAction.EXECUTE);
        tanks[1].fill(water(5_000), FluidAction.EXECUTE);
        CombinedFluidVaultHandler combined = new CombinedFluidVaultHandler(tanks);

        assertEquals(5_000, combined.drain(water(5_000), FluidAction.EXECUTE).getAmount());
        assertEquals(0, tanks[1].usedUnits(), "先清空存量最少的那格");
        assertEquals(20_000, tanks[0].usedUnits(), "大格不动");

        assertEquals(20_000, combined.drain(water(100_000), FluidAction.EXECUTE).getAmount());
        assertEquals(0, combined.drain(water(1), FluidAction.EXECUTE).getAmount());
    }

    @Test
    void drainAnyPicksTheFirstFluidThenEmptiesSmallestTank() {
        CopperStorage[] tanks = {
            new CopperStorage(CAPACITY), new CopperStorage(CAPACITY), new CopperStorage(CAPACITY)
        };
        tanks[0].fill(water(20_000), FluidAction.EXECUTE);
        tanks[1].fill(water(5_000), FluidAction.EXECUTE);
        tanks[2].fill(lava(20_000), FluidAction.EXECUTE);
        CombinedFluidVaultHandler combined = new CombinedFluidVaultHandler(tanks);

        FluidStack drained = combined.drain(6_000, FluidAction.EXECUTE);
        assertEquals(6_000, drained.getAmount());
        assertTrue(FluidStack.isSameFluid(drained, water(1)), "按槽顺序先抽到水");
        assertEquals(0, tanks[1].usedUnits(), "水的最少那格先被抽空");
        assertEquals(19_000, tanks[0].usedUnits());
    }
}
