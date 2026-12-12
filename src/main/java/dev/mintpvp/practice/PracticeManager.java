package dev.mintpvp.practice;

import dev.mintpvp.MintPvP;
import dev.mintpvp.gui.PracticeGui;
import dev.mintpvp.managers.KitManager.Kit;
import dev.mintpvp.util.Theme;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.WeatherType;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** bot practice sessions */
public final class PracticeManager {

    private static final int MAX_PLOTS = 64;

    private final MintPvP plugin;
    private final File file;
    private final Map<UUID, PracticeSession> sessions = new HashMap<>();
    private final Map<Integer, PracticeSession> bySlot = new HashMap<>();
    private final Map<UUID, PracticePrefs> prefs = new HashMap<>();
    private World world;
    private BukkitTask task;
    private long tick;
    private boolean dirty;

    public PracticeManager(MintPvP plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "practice.yml");
    }

    public void start() {
        load();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
        for (PracticeSession s : new ArrayList<>(sessions.values())) leave(s.player, true);
        save();
    }

    public boolean enabled() {
        return plugin.getConfig().getBoolean("practice.enabled", true);
    }

    public World world() {
        if (world == null) world = PracticeWorld.create();
        return world;
    }

    public boolean worldIs(World w) {
        return world != null && w == world;
    }

    // lookups

    public boolean in(Player p) {
        return p != null && sessions.containsKey(p.getUniqueId());
    }

    public boolean in(UUID id) {
        return sessions.containsKey(id);
    }

    public PracticeSession session(Player p) {
        return sessions.get(p.getUniqueId());
    }

    public PracticeSession sessionAt(int x, int z) {
        PracticeSession s = bySlot.get(PracticeWorld.slotOf(x));
        return s != null && s.inPlot(x, z) ? s : null;
    }

    public boolean isBot(Entity e) {
        return botByEntity(e) != null;
    }

    public PracticeBot botByEntity(Entity e) {
        if (!(e instanceof org.bukkit.entity.Mannequin) && !(e instanceof Player)) return null;
        for (PracticeSession s : sessions.values()) {
            for (PracticeBot b : s.bots) if (b.valid() && b.entity().equals(e)) return b;
        }
        return null;
    }

    public PracticePrefs prefsOf(UUID id) {
        return prefs.computeIfAbsent(id, k -> new PracticePrefs());
    }

    public void changed() {
        dirty = true;
    }

    // enter and leave

    /** open the control panel */
    public void open(Player p) {
        if (in(p)) {
            PracticeGui.open(plugin, p);
            return;
        }
        enter(p);
    }

    public boolean enter(Player p) {
        Theme t = plugin.theme();
        if (in(p)) return true;
        if (!enabled()) { p.sendMessage(t.error("bot practice is turned off.")); return false; }
        if (plugin.duels().inDuel(p.getUniqueId()) || plugin.duels().inVeto(p.getUniqueId())) { p.sendMessage(t.error("finish your duel first.")); return false; }
        if (plugin.duels().isSpectating(p.getUniqueId())) { p.sendMessage(t.error("stop spectating first (/leave).")); return false; }
        if (plugin.combat().isTagged(p.getUniqueId())) { p.sendMessage(t.error("you can't start practice while in combat.")); return false; }
        World w = world();
        if (w == null) { p.sendMessage(t.error("the practice world isn't available right now.")); return false; }
        int slot = -1;
        for (int i = 0; i < MAX_PLOTS; i++) {
            if (!bySlot.containsKey(i)) { slot = i; break; }
        }
        if (slot < 0) { p.sendMessage(t.error("all practice plots are busy - try again in a moment.")); return false; }

        plugin.queue().leave(p.getUniqueId());
        plugin.lobby().builderOff(p);
        PracticeSession s = new PracticeSession(p, slot, w, prefsOf(p.getUniqueId()));
        sessions.put(p.getUniqueId(), s);
        bySlot.put(slot, s);
        p.sendMessage(t.info("loading your practice plot..."));
        if (plugin.aboveTags() != null) plugin.aboveTags().forget(p.getUniqueId());
        for (Entity rider : new ArrayList<>(p.getPassengers())) p.removePassenger(rider);
        p.teleportAsync(s.spawn()).thenAccept(ok -> Bukkit.getScheduler().runTask(plugin, () -> setup(s, ok)))
                .exceptionally(ex -> {
                    plugin.getLogger().warning("Practice teleport failed: " + ex);
                    Bukkit.getScheduler().runTask(plugin, () -> setup(s, false));
                    return null;
                });
        return true;
    }

    private void setup(PracticeSession s, boolean ok) {
        Player p = s.player;
        if (sessions.get(p.getUniqueId()) != s) return;
        if (!ok || (!p.isOnline())) {
            if (p.isOnline()) {
                plugin.getLogger().warning("Practice teleport was refused for " + p.getName() + " (another plugin cancelled it?).");
                p.sendMessage(plugin.theme().error("couldn't move you to the practice plot - try again, or tell an admin."));
            }
            leave(p, false, true);
            if (p.isOnline()) plugin.lobby().give(p);
            return;
        }
        Theme t = plugin.theme();
        p.setGameMode(org.bukkit.GameMode.SURVIVAL);
        p.getActivePotionEffects().forEach(e -> p.removePotionEffect(e.getType()));
        p.setFireTicks(0);
        p.setFallDistance(0);
        border(s);
        applyEnv(s);
        giveKit(s);
        spawnBot(s);
        p.sendMessage(t.info(t.text("welcome to bot practice! ", t.accent())
                .append(t.text("sneak + f or /practice opens the control panel.", t.muted()))));
        p.sendMessage(t.info(t.text("you can place blocks but not mine them. /practice reset clears your plot.", t.muted())));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (sessions.get(p.getUniqueId()) == s && p.isOnline()) PracticeGui.open(plugin, p);
        }, 8L);
    }

    /** leave practice */
    public void leave(Player p, boolean teleport) {
        leave(p, teleport, false);
    }

    /** quitting players are cleaned up */
    public void leave(Player p, boolean teleport, boolean quitting) {
        PracticeSession s = sessions.remove(p.getUniqueId());
        if (s == null) return;
        bySlot.remove(s.slot);
        for (PracticeBot b : s.bots) b.remove();
        s.bots.clear();
        clearEntities(s);
        s.restore();
        changed();
        flush();
        if (!p.isOnline() || quitting) return;
        p.setWorldBorder(null);
        p.resetPlayerTime();
        p.resetPlayerWeather();
        p.getActivePotionEffects().forEach(e -> p.removePotionEffect(e.getType()));
        p.setFireTicks(0);
        p.setFallDistance(0);
        p.setGameMode(org.bukkit.GameMode.SURVIVAL);
        p.closeInventory();
        if (teleport) p.teleport(plugin.spawn().get());
        plugin.lobby().give(p);
        double max = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue();
        p.setHealth(max);
        p.setFoodLevel(20);
        plugin.boards().update(p);
        p.sendMessage(plugin.theme().info("you left bot practice."));
    }

    // plot

    private void border(PracticeSession s) {
        WorldBorder wb = Bukkit.createWorldBorder();
        wb.setCenter(s.cx, s.cz);
        wb.setSize(PracticeWorld.SIZE);
        wb.setWarningDistance(4);
        s.player.setWorldBorder(wb);
    }

    public void applyEnv(PracticeSession s) {
        Player p = s.player;
        p.setPlayerTime(PracticePrefs.TIMES[s.prefs.time], false);
        p.setPlayerWeather(s.prefs.rain ? WeatherType.DOWNFALL : WeatherType.CLEAR);
    }

    private void clearEntities(PracticeSession s) {
        int half = PracticeWorld.SIZE / 2;
        BoundingBox box = new BoundingBox(s.cx - half, s.world.getMinHeight(), s.cz - half, s.cx + half, s.world.getMaxHeight(), s.cz + half);
        for (Entity e : s.world.getNearbyEntities(box)) {
            if (e instanceof Player || botByEntity(e) != null) continue;
            e.remove();
        }
    }

    /** wipe the plot */
    public void reset(PracticeSession s) {
        Player p = s.player;
        int n = s.changeCount();
        clearEntities(s);
        s.restore();
        for (PracticeBot b : s.bots) {
            Location at = s.botSpawn(b.number - 1);
            b.setAnchor(at);
            b.teleport(at);
        }
        p.teleport(s.spawn());
        p.setFallDistance(0);
        p.setFireTicks(0);
        p.getActivePotionEffects().forEach(e -> p.removePotionEffect(e.getType()));
        giveKit(s);
        p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.6f, 1.6f);
        p.sendMessage(plugin.theme().info("plot reset" + (n > 0 ? " (" + n + " blocks cleaned up)" : "") + "."));
    }

    public void giveKit(PracticeSession s) {
        Player p = s.player;
        Kit kit = plugin.kits().get(s.prefs.kit);
        if (kit == null || (kit.custom() && !kit.owner.equals(p.getUniqueId()))) kit = plugin.kits().defaultKit();
        plugin.kits().give(p, kit);
        p.setFoodLevel(20);
        p.setSaturation(20f);
    }

    public Kit kitOf(PracticeSession s) {
        Kit kit = plugin.kits().get(s.prefs.kit);
        if (kit == null || (kit.custom() && !kit.owner.equals(s.player.getUniqueId()))) kit = plugin.kits().defaultKit();
        return kit;
    }

    // bots

    public PracticeBot spawnBot(PracticeSession s) {
        if (s.bots.size() >= PracticeSession.MAX_BOTS) return null;
        int number = 1;
        while (true) {
            final int n = number;
            if (s.bots.stream().noneMatch(b -> b.number == n)) break;
            number++;
        }
        PracticeBot b = new PracticeBot(plugin, s, number, s.prefs.template.copy());
        if (!b.spawn(s.botSpawn(number - 1))) return null;
        s.bots.add(b);
        s.bots.sort((a, c) -> Integer.compare(a.number, c.number));
        s.selected = s.bots.indexOf(b);
        return b;
    }

    public void removeBot(PracticeSession s, PracticeBot b) {
        b.remove();
        s.bots.remove(b);
        s.selected = Math.max(0, Math.min(s.selected, s.bots.size() - 1));
    }

    /** bring bot to player */
    public void bringBot(PracticeSession s, PracticeBot b) {
        Player p = s.player;
        Location l = p.getLocation();
        Vector dir = l.getDirection().setY(0);
        if (dir.lengthSquared() < 1e-4) dir = new Vector(0, 0, 1);
        Location at = l.clone().add(dir.normalize().multiply(2.5 + (b.number - 1) * 0.0));
        at.setY(l.getY());
        if (!s.inPlot(at)) at = l.clone();
        b.setAnchor(at);
        b.teleport(at);
    }

    /** move bot to crosshair */
    public boolean moveBot(PracticeSession s, PracticeBot b) {
        Player p = s.player;
        RayTraceResult r = p.rayTraceBlocks(120);
        if (r == null || r.getHitBlock() == null) return false;
        Location at = r.getHitBlock().getLocation().add(0.5, 1, 0.5);
        if (r.getHitBlockFace() != null && r.getHitBlockFace() != org.bukkit.block.BlockFace.UP) {
            at = r.getHitBlock().getRelative(r.getHitBlockFace()).getLocation().add(0.5, 0, 0.5);
        }
        if (!s.inPlot(at)) return false;
        b.setAnchor(at);
        b.teleport(at);
        return true;
    }

    // hits

    /** hit feedback */
    public void onHit(PracticeSession s, PracticeBot bot, double dmg, boolean crit, boolean blocked, boolean shieldBroken) {
        Theme t = plugin.theme();
        Player p = s.player;
        long now = System.currentTimeMillis();
        int combo = s.stats.hit(dmg, crit, blocked, now, comboWindow());
        bot.noteHit(tick);
        PracticePrefs pf = s.prefs;
        if (pf.hitSound) {
            float pitch = 1.0f + Math.min(combo, 12) * 0.05f;
            if (blocked) p.playSound(p.getLocation(), Sound.ITEM_SHIELD_BLOCK, 0.7f, 1.2f);
            else if (crit) p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 0.6f, pitch);
            else p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.35f, pitch);
        }
        if (pf.hitParticles && !blocked && bot.valid()) {
            Location at = bot.entity().getLocation().add(0, 1.2, 0);
            p.spawnParticle(crit ? Particle.CRIT : Particle.DAMAGE_INDICATOR, at, crit ? 12 : Math.max(2, (int) Math.min(8, dmg / 2)), 0.25, 0.3, 0.25, 0.1);
        }
        if (pf.damageText) {
            Component bar;
            if (blocked) {
                bar = t.text("blocked", NamedTextColor.GRAY);
                if (shieldBroken) bar = bar.append(t.text("  ·  shield down " + (bot.cfg.quickShield ? "2s" : "5s"), t.secondary()));
            } else {
                bar = Component.text(String.format(Locale.ROOT, "-%.1f", dmg), crit ? NamedTextColor.GOLD : NamedTextColor.RED)
                        .append(Component.text(" ❤", NamedTextColor.RED));
                if (crit) bar = bar.append(t.text("  crit", NamedTextColor.GOLD));
            }
            bar = bar.append(t.text("  ·  combo ", t.muted())).append(Component.text("x" + combo, t.accent()));
            if (bot.cfg.shield && !shieldBroken && bot.shieldCooldownLeft(now) > 0) {
                bar = bar.append(t.text("  ·  shield " + String.format(Locale.ROOT, "%.1fs", bot.shieldCooldownLeft(now) / 1000.0), t.secondary()));
            }
            p.sendActionBar(bar);
        }
    }

    public long comboWindow() {
        return Math.max(300, plugin.getConfig().getLong("practice.combo-window-ms", 1500));
    }

    // sidebar

    /** match-style sidebar lines */
    public List<Component> sidebar(Player p) {
        PracticeSession s = session(p);
        if (s == null) return null;
        Theme t = plugin.theme();
        long now = System.currentTimeMillis();
        PracticeStats st = s.stats;
        PracticeBot b = s.selectedBot();
        List<Component> out = new ArrayList<>();
        out.add(Component.text(" "));
        out.add(Component.text("⚔ ", t.secondary()).append(t.text("bot practice", t.accent())));
        out.add(t.line("bots", s.bots.size() + " / " + PracticeSession.MAX_BOTS));
        out.add(t.line("armor", b == null ? "none" : b.cfg.armor.label));
        out.add(t.line("mode", b == null ? "-" : b.cfg.move.label));
        if (b != null && b.cfg.shield) {
            long left = b.shieldCooldownLeft(now);
            out.add(t.line("shield", left > 0 ? String.format(Locale.ROOT, "down %.1fs", left / 1000.0) : "up"));
        }
        out.add(t.line("kit", kitOf(s).display));
        out.add(Component.text("  "));
        out.add(Component.text("✦ ", t.secondary()).append(t.text("hits ", t.secondary())).append(Component.text(st.hits + "  combo " + st.combo + " (" + st.bestCombo + ")", t.accent())));
        out.add(t.line("damage", String.format(Locale.ROOT, "%.1f", st.damage)));
        out.add(t.line("dps", String.format(Locale.ROOT, "%.1f", st.dps(now))));
        out.add(t.line("crit", st.critPercent() + "%"));
        out.add(Component.text("   "));
        out.add(Component.text("/practice", t.primary()));
        return out;
    }

    // upkeep

    private void tick() {
        tick++;
        long now = System.currentTimeMillis();
        for (PracticeSession s : new ArrayList<>(sessions.values())) {
            Player p = s.player;
            if (!p.isOnline()) {
                leave(p, false);
                continue;
            }
            for (PracticeBot b : s.bots) {
                try {
                    b.tick(tick, now);
                } catch (RuntimeException e) {
                    plugin.getLogger().warning("Practice bot failed: " + e);
                }
            }
            if (tick % 5 == 0 && p.getWorld() == s.world && !s.inPlot(p.getLocation())) {
                Location l = p.getLocation();
                int half = PracticeWorld.SIZE / 2;
                l.setX(Math.max(s.cx - half + 1, Math.min(s.cx + half - 1, l.getX())));
                l.setZ(Math.max(s.cz - half + 1, Math.min(s.cz + half - 1, l.getZ())));
                p.teleport(l);
            }
            if (tick % 20 == 0) {
                s.stats.expire(now, comboWindow());
                if (p.getFoodLevel() < 20) p.setFoodLevel(20);
                p.setSaturation(20f);
            }
        }
        if (dirty && tick % 100 == 0) flush();
    }

    // storage

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        var sec = y.getConfigurationSection("players");
        if (sec == null) return;
        for (String k : sec.getKeys(false)) {
            try {
                prefs.put(UUID.fromString(k), PracticePrefs.load(sec.getConfigurationSection(k)));
            } catch (IllegalArgumentException ignored) {
                // skip bad key
            }
        }
    }

    private void flush() {
        if (!dirty) return;
        save();
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        prefs.forEach((id, p) -> p.save(y.createSection("players." + id)));
        try {
            plugin.getDataFolder().mkdirs();
            y.save(file);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save practice.yml: " + e.getMessage());
        }
    }
}
