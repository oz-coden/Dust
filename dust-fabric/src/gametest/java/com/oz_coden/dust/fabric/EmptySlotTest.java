package com.oz_coden.dust.fabric;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.HashedStack;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.inventory.ContainerSynchronizer;
import net.minecraft.world.inventory.RemoteSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

final class EmptySlotTest implements ContainerListener, ContainerSynchronizer {
    private final List<String> events = new ArrayList<>();

    @Override public void slotChanged(AbstractContainerMenu menu, int index, ItemStack stack) {
        record("listener", index, stack);
    }

    @Override public void sendSlotChange(AbstractContainerMenu menu, int index, ItemStack stack) {
        record("remote", index, stack);
    }

    @Override public void sendCarriedChange(AbstractContainerMenu menu, ItemStack stack) {
        record("cursor", -1, stack);
    }

    private void record(String kind, int index, ItemStack stack) {
        events.add(kind + " " + index + " " + stack + " " + (stack == ItemStack.EMPTY));
    }

    @Override public RemoteSlot createSlot() {
        return new RemoteSlot() {
            private ItemStack current = ItemStack.EMPTY;
            @Override public void force(ItemStack stack) { current = stack.copy(); }
            @Override public boolean matches(ItemStack stack) { return ItemStack.matches(current, stack); }
            @Override public void receive(HashedStack stack) { throw new AssertionError("Unexpected client update"); }
        };
    }

    @Override public void dataChanged(AbstractContainerMenu menu, int index, int value) {}
    @Override public void sendDataChange(AbstractContainerMenu menu, int index, int value) {}
    @Override public void sendInitialData(AbstractContainerMenu menu, List<ItemStack> stacks,
                                         ItemStack cursor, int[] data) {}

    private List<String> exercise(Inventory inventory) {
        var menu = ChestMenu.sixRows(1, inventory);
        menu.addSlotListener(this);
        menu.setSynchronizer(this);
        menu.broadcastChanges();
        var items = new ItemStack(Items.APPLE, 12);
        menu.getSlot(0).set(items);
        menu.getSlot(53).set(new ItemStack(Items.FILLED_MAP));
        menu.broadcastChanges();
        items.shrink(1);
        menu.setCarried(new ItemStack(Items.STONE));
        menu.broadcastChanges();
        menu.suppressRemoteUpdates();
        menu.getSlot(53).set(ItemStack.EMPTY);
        menu.broadcastChanges();
        menu.resumeRemoteUpdates();
        menu.getSlot(0).set(ItemStack.EMPTY);
        menu.setCarried(ItemStack.EMPTY);
        menu.broadcastChanges();
        menu.broadcastChanges();
        return events;
    }

    static void check(GameTestHelper test, Function<String, String> command) {
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        try {
            var inventory = player.getInventory();
            command.apply("slots off");
            var expected = new EmptySlotTest().exercise(inventory);
            test.assertTrue(expected.stream().anyMatch(e -> e.startsWith("remote 53 ") && e.endsWith("true")),
                    "No remote empty-slot notification");
            for (String mode : List.of("verify", "on", "off")) {
                command.apply("slots " + mode);
                var actual = new EmptySlotTest().exercise(inventory);
                test.assertTrue(expected.equals(actual), "Slot callback sequence changed " + actual);
                String report = command.apply("slots");
                test.assertTrue(report.startsWith("Dust | slots " + mode + " | ")
                        && report.endsWith("fallback=0 mismatches=0"), report);
                if (mode.equals("verify")) {
                    test.assertTrue(!report.contains("checked=0 ") && !report.contains("empty=0 "), report);
                    command.apply("reset");
                    test.assertTrue(command.apply("slots").endsWith(
                            "verify | checked=0 empty=0 fallback=0 mismatches=0"), "Slot reset");
                }
            }
            if (Boolean.getBoolean("dust.measureSlots")) measure(inventory);
        } finally {
            command.apply("slots off");
        }
    }

    private static void measure(Inventory inventory) {
        if (!(ManagementFactory.getThreadMXBean() instanceof com.sun.management.ThreadMXBean bean)
                || !bean.isThreadAllocatedMemoryEnabled() || !bean.isThreadCpuTimeEnabled()) return;
        for (int filled : new int[]{0, 27, 54, 90}) {
            var menu = ChestMenu.sixRows(1, inventory);
            menu.setSynchronizer(new EmptySlotTest());
            for (int n = 0; n < filled; n++) menu.getSlot(n).set(new ItemStack(Items.STONE));
            menu.broadcastChanges();
            for (int pair = -12; pair < 10; pair++) {
                for (int a = 0; a < 2; a++) {
                    int mode = (pair + a) & 1;
                    FeatureTrial.SLOTS.start(mode == 1 ? FeatureTrial.Mode.ON : FeatureTrial.Mode.OFF);
                    long bytes = bean.getCurrentThreadAllocatedBytes();
                    long cpu = bean.getCurrentThreadCpuTime();
                    for (int n = 0; n < 2048; n++) menu.broadcastChanges();
                    cpu = bean.getCurrentThreadCpuTime() - cpu;
                    bytes = bean.getCurrentThreadAllocatedBytes() - bytes;
                    if (pair >= 0) System.out.println("BENCH menu" + filled + " " + pair + " " + mode
                            + " " + cpu / 2048.0 + " " + bytes / 2048.0);
                }
            }
        }
    }
}
