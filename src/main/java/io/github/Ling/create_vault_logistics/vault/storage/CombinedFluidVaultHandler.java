package io.github.Ling.create_vault_logistics.vault.storage;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * 多方块的流体视图：每方块一个槽（PLAN §4.4）。
 *
 * <p><b>写入</b>（{@link #fill}）：先找"同种且还有空间"的槽，再找第一个空槽；都没有就返回 0。
 * 这是"一个铜保险库可以同时装多种流体、每种各占自己的方块"的来源。
 *
 * <p><b>读出</b>（{@link #getTanks()} / {@link #getFluidInTank} / {@link #getTankCapacity}）：
 * **同种流体合并成一条**（用户 2026-12-04 要求，方便 Jade 等工具看总量）。每条的数量 = 该种总量，
 * 容量 = "装着该种的槽 + 空槽"的容量之和——所以 {@code 容量 - 数量} 正好是"现在还能再装多少这种流体"。
 * 整座库是空的时候返回一条 0 容量的"空罐"条目，总数就是整库容量。
 *
 * <p><b>抽出</b>（{@link #drain}）：同种流体里**先抽存量最少的槽**（用户 2026-12-04 要求）——
 * 20 B + 6 B 的库抽 16 B 会先清空 6 B 那格、再从 20 B 那格拿 10 B，剩下 10 B 集中在一格，
 * 而不是碎成 4 B + 6 B。{@link #drain(int)} 先按槽顺序挑第一种非空流体，再按同样规则抽。
 */
public final class CombinedFluidVaultHandler implements IFluidHandler {

    private final IFluidHandler[] tanks;

    public CombinedFluidVaultHandler(IFluidHandler[] tanks) {
        this.tanks = tanks;
    }

    private IFluidHandler tankAt(int tank) {
        return tank >= 0 && tank < tanks.length ? tanks[tank] : null;
    }

    // ------------------------------------------------------------------ 合并后的读出视图

    /** 一条合并条目：流体 + 它现在能占用的容量（自己占的槽 + 空槽）。 */
    private record TankView(FluidStack fluid, int capacity) {
    }

    private List<TankView> views() {
        List<FluidStack> fluids = new ArrayList<>();
        List<Integer> amounts = new ArrayList<>();
        List<Integer> ownCapacities = new ArrayList<>();
        int emptyCapacity = 0;

        for (IFluidHandler tank : tanks) {
            FluidStack inside = tank.getFluidInTank(0);
            int tankCapacity = tank.getTankCapacity(0);
            if (inside.isEmpty()) {
                emptyCapacity += tankCapacity;
                continue;
            }
            int index = -1;
            for (int i = 0; i < fluids.size(); i++) {
                if (FluidStack.isSameFluidSameComponents(fluids.get(i), inside)) {
                    index = i;
                    break;
                }
            }
            if (index < 0) {
                fluids.add(inside.copyWithAmount(1));
                amounts.add(inside.getAmount());
                ownCapacities.add(tankCapacity);
            } else {
                amounts.set(index, amounts.get(index) + inside.getAmount());
                ownCapacities.set(index, ownCapacities.get(index) + tankCapacity);
            }
        }

        List<TankView> views = new ArrayList<>(Math.max(1, fluids.size()));
        for (int i = 0; i < fluids.size(); i++) {
            views.add(new TankView(
                fluids.get(i).copyWithAmount(amounts.get(i)),
                ownCapacities.get(i) + emptyCapacity
            ));
        }
        if (views.isEmpty()) {
            views.add(new TankView(FluidStack.EMPTY, emptyCapacity));
        }
        return views;
    }

    @Override
    public int getTanks() {
        return views().size();
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        List<TankView> views = views();
        return tank >= 0 && tank < views.size() ? views.get(tank).fluid() : FluidStack.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        List<TankView> views = views();
        return tank >= 0 && tank < views.size() ? views.get(tank).capacity() : 0;
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        List<TankView> views = views();
        if (tank < 0 || tank >= views.size()) {
            return false;
        }
        FluidStack inside = views.get(tank).fluid();
        return inside.isEmpty() || stack.isEmpty() || FluidStack.isSameFluidSameComponents(inside, stack);
    }

    // ------------------------------------------------------------------ 写入

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        if (resource.isEmpty()) {
            return 0;
        }
        int filled = 0;

        // 1) 同种续槽
        for (IFluidHandler tank : tanks) {
            int remaining = resource.getAmount() - filled;
            if (remaining <= 0) {
                break;
            }
            FluidStack inside = tank.getFluidInTank(0);
            if (inside.isEmpty() || !FluidStack.isSameFluidSameComponents(inside, resource)) {
                continue;
            }
            filled += tank.fill(resource.copyWithAmount(remaining), action);
        }

        // 2) 空槽
        for (IFluidHandler tank : tanks) {
            int remaining = resource.getAmount() - filled;
            if (remaining <= 0) {
                break;
            }
            if (!tank.getFluidInTank(0).isEmpty()) {
                continue;
            }
            filled += tank.fill(resource.copyWithAmount(remaining), action);
        }

        return filled;
    }

    // ------------------------------------------------------------------ 抽出

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        if (resource.isEmpty()) {
            return FluidStack.EMPTY;
        }
        return drainMatching(resource, Math.max(0, resource.getAmount()), action);
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        if (maxDrain <= 0) {
            return FluidStack.EMPTY;
        }
        for (IFluidHandler tank : tanks) {
            FluidStack inside = tank.getFluidInTank(0);
            if (!inside.isEmpty()) {
                return drainMatching(inside, maxDrain, action);
            }
        }
        return FluidStack.EMPTY;
    }

    /** 只从同种槽抽，且**存量最少的先抽**，让余量尽量集中在一格里。 */
    private FluidStack drainMatching(FluidStack resource, int maxAmount, FluidAction action) {
        List<IFluidHandler> matching = new ArrayList<>();
        for (IFluidHandler tank : tanks) {
            FluidStack inside = tank.getFluidInTank(0);
            if (!inside.isEmpty() && FluidStack.isSameFluidSameComponents(inside, resource)) {
                matching.add(tank);
            }
        }
        matching.sort(Comparator.comparingInt(tank -> tank.getFluidInTank(0).getAmount()));

        int remaining = maxAmount;
        FluidStack result = FluidStack.EMPTY;
        for (IFluidHandler tank : matching) {
            if (remaining <= 0) {
                break;
            }
            FluidStack drained = tank.drain(remaining, action);
            if (drained.isEmpty()) {
                continue;
            }
            remaining -= drained.getAmount();
            result = result.isEmpty()
                ? drained.copy()
                : result.copyWithAmount(result.getAmount() + drained.getAmount());
        }
        return result;
    }
}
