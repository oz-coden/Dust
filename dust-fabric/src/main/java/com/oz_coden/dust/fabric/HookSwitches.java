package com.oz_coden.dust.fabric;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Startup compatibility switches. Keep dependent hooks together, never disable accessors alone. */
public final class HookSwitches implements IMixinConfigPlugin {
    private static final class Startup {
        static final HookPlan PLAN = read();
    }

    private static HookPlan read() {
        var file = FabricLoader.getInstance().getConfigDir().resolve("dust-hooks.yml");
        try {
            var plan = HookPlan.parse(Files.notExists(file) ? List.of() : Files.readAllLines(file));
            if (!plan.excluded().isEmpty()) {
                System.getLogger("Dust").log(System.Logger.Level.INFO, "Disabled hooks " + plan.excluded());
            }
            return plan;
        } catch (IOException | IllegalArgumentException error) {
            throw new IllegalStateException("Check " + file + ": " + error.getMessage(), error);
        }
    }

    static HookPlan plan() { return Startup.PLAN; }

    @Override public void onLoad(String pkg) { plan(); }
    @Override public boolean shouldApplyMixin(String target, String name) { return plan().allows(name); }

    @Override public String getRefMapperConfig() { return null; }
    @Override public List<String> getMixins() { return null; }
    @Override public void acceptTargets(Set<String> targets, Set<String> others) {}
    @Override public void preApply(String target, ClassNode node, String name, IMixinInfo info) {}
    @Override public void postApply(String target, ClassNode node, String name, IMixinInfo info) {}
}
