package dev.mintpvp.listeners;

import dev.mintpvp.MintPvP;
import dev.mintpvp.util.Theme;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** combat and kills */
public final class CombatListener implements Listener {

    private final MintPvP plugin;

    public CombatListener(MintPvP plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();
        if (plugin.practice().in(victim)) return;
        Player killer = victim.getKiller();
        Theme t = plugin.theme();

        if (plugin.getConfig().getBoolean("gameplay.keep-inventory", true)) {
            e.setKeepInventory(true);
            e.setKeepLevel(true);
            e.getDrops().clear();
            e.setDroppedExp(0);
        }

        if (killer != null && !killer.equals(victim)) {
            int streak = plugin.stats().recordKill(killer.getUniqueId(), victim.getUniqueId());
            e.deathMessage(t.info(
                    t.raw(victim.getName(), t.secondary())
                            .append(t.text(" was slain by ", t.muted()))
                            .append(t.raw(killer.getName(), t.primary()))
                            .append(t.text(" [" + streak + " streak]", t.muted()))));

            double heal = plugin.getConfig().getDouble("gameplay.heal-killer", 4.0);
            if (heal > 0) {
                double max = killer.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue();
                killer.setHealth(Math.min(max, killer.getHealth() + heal));
            }

            int every = plugin.getConfig().getInt("gameplay.streak-announce-every", 5);
            if (every > 0 && streak % every == 0) {
                Bukkit.broadcast(t.info(t.raw(killer.getName(), t.primary())
                        .append(t.text(" is on a " + streak + " kill streak!", t.accent()))));
            }
        } else {
            plugin.stats().recordDeath(victim.getUniqueId());
            e.deathMessage(t.info(t.raw(victim.getName(), t.secondary())
                    .append(t.text(" died", t.muted()))));
        }

        if (plugin.getConfig().getBoolean("gameplay.instant-respawn", true)) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (victim.isDead()) victim.spigot().respawn();
            });
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        if (plugin.practice().in(e.getPlayer())) return;
        if (!plugin.getConfig().getBoolean("kit.give-on-respawn", true)) return;
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> plugin.kits().give(p));
    }
}
