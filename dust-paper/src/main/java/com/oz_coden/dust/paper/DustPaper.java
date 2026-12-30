package com.oz_coden.dust.paper;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import com.destroystokyo.paper.event.server.ServerTickStartEvent;
import com.oz_coden.dust.monitor.ServerMonitor;
import java.util.Locale;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class DustPaper extends JavaPlugin implements Listener {
    private final ServerMonitor monitor = new ServerMonitor();

    @Override public void onEnable() {
        monitor.reset();
        getServer().getPluginManager().registerEvents(this, this);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void start(ServerTickStartEvent event) {
        monitor.begin(System.nanoTime());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void end(ServerTickEndEvent event) {
        long now = System.nanoTime();
        float rate = getServer().getServerTickManager().getTickRate();
        monitor.end(now, rate > 0 ? Math.round(1e9 / rate) : 0);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void load(ChunkLoadEvent event) {
        monitor.activity().loaded(event.isNewChunk());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unload(ChunkUnloadEvent event) {
        monitor.activity().unloaded();
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("dust.admin") || args.length != 1) return false;
        String result = switch (args[0].toLowerCase(Locale.ROOT)) {
            case "status" -> monitor.status() + " | Paper | monitoring only";
            case "stats" -> monitor.stats();
            case "chunks" -> monitor.chunks();
            case "reset" -> monitor.reset();
            default -> null;
        };
        if (result == null) return false;
        sender.sendPlainMessage(result);
        return true;
    }
}
