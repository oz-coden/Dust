package com.ozcoden.dust.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.CommandSource;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.PermissionSet;

public final class ObserverTest {
    private static final class Sink implements CommandSource {
        private String reply = "";

        @Override public void sendSystemMessage(Component message) { reply = message.getString(); }
        @Override public boolean acceptsSuccess() { return true; }
        @Override public boolean acceptsFailure() { return true; }
        @Override public boolean shouldInformAdmins() { return false; }
    }

    private static String run(GameTestHelper test, String command, PermissionSet permissions) {
        var server = test.getLevel().getServer();
        Sink sink = new Sink();
        var source = server.createCommandSourceStack().withSource(sink).withPermission(permissions);
        server.getCommands().performPrefixedCommand(source, "dust " + command);
        return sink.reply;
    }

    @GameTest
    public void observe(GameTestHelper test) {
        var admin = PermissionSet.ALL_PERMISSIONS;
        test.assertTrue(run(test, "status", admin).startsWith("Dust | observe"), "Missing Dust status");
        test.assertTrue(run(test, "reset", admin).contains("samples cleared"), "Reset failed");
        test.assertTrue(run(test, "stats", admin).contains("no completed ticks"), "Reset left samples");
        test.runAfterDelay(6, () -> {
            for (String cmd : new String[]{"status", "stats", "reset"}) {
                test.assertTrue(!run(test, cmd, PermissionSet.NO_PERMISSIONS).startsWith("Dust |"),
                        "Unprivileged access to " + cmd);
            }
            String stats = run(test, "stats", admin);
            test.assertTrue(stats.matches("Dust .+samples=[1-9][0-9]* .+p95=.+estimated slack=.+"), stats);
            test.succeed();
        });
    }
}
