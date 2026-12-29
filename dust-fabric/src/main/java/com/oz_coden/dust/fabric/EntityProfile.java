package com.oz_coden.dust.fabric;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;

/** Server-thread counters. The last lookup is forgotten at every tick boundary. */
public final class EntityProfile {
    static final int LIMIT = 1200;
    private static volatile EntityProfile active;
    private static String last;

    private final Thread owner = Thread.currentThread();
    private int ticks;
    private long scans, checks, matches, aiSteps, mobReads, repeats, values, clean;
    private Mob previousMob;
    private Holder<Attribute> previousKey;

    private EntityProfile() {}

    private static EntityProfile current() {
        var p = active;
        return p != null && p.owner == Thread.currentThread() ? p : null;
    }

    public static void scan() {
        var p = current();
        if (p != null) p.scans++;
    }

    public static void checked(boolean match) {
        var p = current();
        if (p == null) return;
        p.checks++;
        if (match) p.matches++;
    }

    public static void aiStep() {
        var p = current();
        if (p != null) p.aiSteps++;
    }

    public static void lookup(LivingEntity entity, Holder<Attribute> key) {
        var p = current();
        if (p == null || !(entity instanceof Mob mob)) return;
        p.mobReads++;
        if (mob == p.previousMob && key == p.previousKey) p.repeats++;
        p.previousMob = mob;
        p.previousKey = key;
    }

    public static void value(boolean dirty) {
        var p = current();
        if (p == null) return;
        p.values++;
        if (!dirty) p.clean++;
    }

    static void tick() {
        var p = current();
        if (p == null) return;
        p.previousMob = null;
        p.previousKey = null;
        if (++p.ticks >= LIMIT) stop();
    }

    static void clear() {
        active = null;
        last = null;
    }

    private static void stop() {
        var p = active;
        if (p != null) last = p.report("stopped");
        active = null;
    }

    private String report(String state) {
        return "Dust | entities " + state + " | ticks=" + ticks + "/" + LIMIT
                + " scans=" + scans + " checks=" + checks + " matches=" + matches
                + " aiSteps=" + aiSteps + " mobReads=" + mobReads + " repeats=" + repeats
                + " values=" + values + " clean=" + clean;
    }

    private static int show(CommandSourceStack source) {
        var p = active;
        String message = p != null ? p.report("running")
                : last != null ? last : "Dust | entities stopped";
        source.sendSuccess(() -> Component.literal(message), false);
        return 1;
    }

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("entities")
                .executes(ctx -> show(ctx.getSource()))
                .then(Commands.literal("start").executes(ctx -> {
                    if (active == null) {
                        last = null;
                        active = new EntityProfile();
                    }
                    return show(ctx.getSource());
                }))
                .then(Commands.literal("stop").executes(ctx -> {
                    stop();
                    return show(ctx.getSource());
                }));
    }
}
