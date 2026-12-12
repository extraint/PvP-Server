package dev.mintpvp.listeners;

import dev.mintpvp.MintPvP;
import org.bukkit.Difficulty;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldLoadEvent;

import java.util.Locale;

/** keeps every world on the same difficulty */
public final class WorldListener implements Listener {

    private final MintPvP plugin;

    public WorldListener(MintPvP plugin) {
        this.plugin = plugin;
    }

    public Difficulty wanted() {
        try {
            return Difficulty.valueOf(plugin.getConfig().getString("difficulty", "HARD").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return Difficulty.HARD;
        }
    }

    public void apply() {
        Difficulty d = wanted();
        for (World w : plugin.getServer().getWorlds()) if (w.getDifficulty() != d) w.setDifficulty(d);
    }

    @EventHandler
    public void onLoad(WorldLoadEvent e) {
        e.getWorld().setDifficulty(wanted());
    }
}
