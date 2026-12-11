package io.github.Ling.create_vault_logistics.mixin.compat;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Only apply the Deployer compatibility mixin when Deployer is actually installed.
 *
 * <p>Deployer is a soft/optional dependency: the base mod must keep loading (and the
 * mixin config must stay non-fatal) when it is absent.  Detection is lazy because
 * {@code shouldApplyMixin} is called when the target class is first loaded; falling back
 * to a class-loader resource check keeps it safe during the earliest bootstrap phase.
 */
public final class DeployerCompatMixinPlugin implements IMixinConfigPlugin {

    private static boolean detect() {
        try {
            if (net.neoforged.fml.ModList.get().isLoaded("deployer")) {
                return true;
            }
        } catch (Throwable ignored) {
            // ModList is not ready during the earliest mixin bootstrap; fall through.
        }
        try {
            ClassLoader loader = DeployerCompatMixinPlugin.class.getClassLoader();
            return loader != null
                && loader.getResource("net/liukrast/deployer/lib/Deployer.class") != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        // Evaluate lazily: this runs when the target class is actually loaded, by which
        // point ModList is fully initialised.
        return detect();
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
