package dev.mintpvp.practice;

import com.destroystokyo.paper.profile.PlayerProfile;
import dev.mintpvp.MintPvP;
import dev.mintpvp.util.Theme;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.Random;
import java.util.UUID;

/** a player-model practice dummy */
public final class PracticeBot {

    private static final double HEALTH = 1024;

    private final MintPvP plugin;
    private final PracticeSession session;
    public final int number;
    public BotConfig cfg;
    private Mannequin entity;
    private Location anchor;
    private long shieldReadyAt;
    private long lastHitTick = -100;
    private int strafeDir = 1;
    private long strafeUntil;
    private final Random rnd = new Random();

    PracticeBot(MintPvP plugin, PracticeSession session, int number, BotConfig cfg) {
        this.plugin = plugin;
        this.session = session;
        this.number = number;
        this.cfg = cfg;
    }

    public PracticeSession session() {
        return session;
    }

    public boolean valid() {
        return entity != null && entity.isValid();
    }

    public Mannequin entity() {
        return entity;
    }

    public UUID id() {
        return entity == null ? null : entity.getUniqueId();
    }

    public Location anchor() {
        return anchor == null ? null : anchor.clone();
    }

    public Location location() {
        return entity != null ? entity.getLocation() : anchor;
    }

    /** spawn the bot */
    boolean spawn(Location at) {
        anchor = at.clone();
        at.getChunk(); // make sure it is loaded
        try {
            entity = at.getWorld().spawn(at, Mannequin.class, e -> {
                e.setPersistent(false);
                e.setRemoveWhenFarAway(false);
                e.setCanPickupItems(false);
                e.setImmovable(false);
                e.setCollidable(true);
                e.getAttribute(Attribute.MAX_HEALTH).setBaseValue(HEALTH);
                e.setHealth(HEALTH);
            });
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Could not spawn a practice bot: " + ex);
            return false;
        }
        appearance();
        return true;
    }

    void remove() {
        if (entity != null && entity.isValid()) entity.remove();
        entity = null;
    }

    /** gear, name and skin */
    public void appearance() {
        if (entity == null || entity.isDead()) return;
        skin();
        equip();
        names();
    }

    private void equip() {
        EntityEquipment eq = entity.getEquipment();
        ItemStack[] armor = cfg.armor.build();
        eq.setHelmet(armor[0]);
        eq.setChestplate(armor[1]);
        eq.setLeggings(armor[2]);
        eq.setBoots(armor[3]);
        eq.setItemInMainHand(null);
        eq.setItemInOffHand(cfg.shield ? ArmorPreset.shield() : null);
        if (!cfg.shield && entity.hasActiveItem()) entity.clearActiveItem();
    }

    private void names() {
        Theme t = plugin.theme();
        if (session.prefs.botNames) {
            entity.customName(t.text("bot " + number, t.secondary()).append(t.raw(" · " + session.player.getName(), t.accent())));
            entity.setCustomNameVisible(true);
            entity.setDescription(t.text(cfg.armor.label + (cfg.shield ? " · shield" : ""), t.muted()));
        } else {
            entity.customName(null);
            entity.setCustomNameVisible(false);
            entity.setDescription(null);
        }
    }

    private void skin() {
        Player owner = session.player;
        if (cfg.skin == null || cfg.skin.isBlank()) {
            entity.setProfile(ResolvableProfile.resolvableProfile(owner.getPlayerProfile()));
            return;
        }
        PlayerProfile profile = Bukkit.createProfile(cfg.skin);
        String wanted = cfg.skin;
        profile.update().thenAccept(done -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (valid() && wanted.equals(cfg.skin)) {
                entity.setProfile(ResolvableProfile.resolvableProfile(done));
                equip();
                names();
            }
        })).exceptionally(ex -> null);
    }

    // shield

    public long shieldCooldownLeft(long now) {
        return Math.max(0, shieldReadyAt - now);
    }

    public boolean shieldUp() {
        return valid() && cfg.shield && entity.hasActiveItem();
    }

    /** shield blocks this attack */
    public boolean blocks(Location source, long now) {
        if (!valid() || !cfg.shield || now < shieldReadyAt || !entity.hasActiveItem() || entity.getActiveItemUsedTime() < 5) return false;
        Vector look = entity.getEyeLocation().getDirection().setY(0);
        Vector to = source.toVector().subtract(entity.getLocation().toVector()).setY(0);
        if (look.lengthSquared() < 1e-6 || to.lengthSquared() < 1e-6) return false;
        return look.normalize().dot(to.normalize()) > 0;
    }

    /** axe disables the shield */
    public void disableShield(long now) {
        shieldReadyAt = now + (cfg.quickShield ? 2000 : 5000);
        if (valid()) {
            entity.clearActiveItem();
            entity.getWorld().playSound(entity.getLocation(), Sound.ITEM_SHIELD_BREAK, 1f, 1f);
        }
    }

    public void blockSound() {
        if (valid()) entity.getWorld().playSound(entity.getLocation(), Sound.ITEM_SHIELD_BLOCK, 1f, 1f);
    }

    public void noteHit(long tick) {
        lastHitTick = tick;
    }

    // movement

    public void teleport(Location to) {
        if (!valid()) return;
        entity.teleport(to);
        entity.setVelocity(new Vector(0, 0, 0));
    }

    public void setAnchor(Location l) {
        anchor = l.clone();
    }

    private void face(Player p) {
        Location eye = p.getEyeLocation(), me = entity.getEyeLocation();
        double dx = eye.getX() - me.getX(), dy = eye.getY() - me.getY(), dz = eye.getZ() - me.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        entity.setRotation(yaw, pitch);
        entity.setBodyYaw(yaw);
    }

    private void walk(Vector dir, double speed) {
        Location l = entity.getLocation();
        Vector step = dir.clone().multiply(speed * 4);
        if (!session.inPlot(l.getBlockX() + (int) Math.signum(step.getX()) * 2, l.getBlockZ() + (int) Math.signum(step.getZ()) * 2)) return;
        Vector v = entity.getVelocity();
        v.setX(dir.getX() * speed);
        v.setZ(dir.getZ() * speed);
        if (entity.isOnGround()) {
            Block ahead = l.clone().add(dir.clone().multiply(0.8)).getBlock();
            if (!ahead.isPassable() && ahead.getRelative(0, 1, 0).isPassable() && ahead.getRelative(0, 2, 0).isPassable()) v.setY(0.42);
        }
        entity.setVelocity(v);
    }

    /** one server tick of behaviour */
    void tick(long tick, long now) {
        if (!valid()) {
            if ((entity == null || entity.isDead()) && anchor != null && anchor.getWorld().isChunkLoaded(anchor.getBlockX() >> 4, anchor.getBlockZ() >> 4)) spawn(anchor);
            return;
        }
        if (entity.getHealth() < HEALTH) entity.setHealth(HEALTH);
        Player p = session.player;

        boolean want = cfg.shield && now >= shieldReadyAt;
        if (want && !entity.hasActiveItem()) entity.startUsingItem(EquipmentSlot.OFF_HAND);
        else if (!want && entity.hasActiveItem()) entity.clearActiveItem();

        face(p);
        Location me = entity.getLocation();
        if (me.getY() < PracticeWorld.SURFACE - 3) {
            teleport(anchor);
            return;
        }
        if (session.prefs.botSwing && me.distanceSquared(p.getLocation()) < 16 && tick % 14 == number) entity.swingMainHand();
        if (tick - lastHitTick < 8) return;

        Location pl = p.getLocation();
        double dx = pl.getX() - me.getX(), dz = pl.getZ() - me.getZ();
        double dist = Math.hypot(dx, dz);
        Vector toPlayer = dist < 1e-4 ? new Vector(0, 0, 0) : new Vector(dx / dist, 0, dz / dist);
        switch (cfg.move) {
            case STAND -> {
                if (tick - lastHitTick < 16) return;
                double ax = anchor.getX() - me.getX(), az = anchor.getZ() - me.getZ();
                double ad = Math.hypot(ax, az);
                if (ad > 6) teleport(anchor);
                else if (ad > 0.3) walk(new Vector(ax / ad, 0, az / ad), Math.min(0.2, ad * 0.4 + 0.05));
            }
            case FOLLOW -> {
                if (dist > cfg.distance + 0.25) walk(toPlayer, Math.min(0.215, (dist - cfg.distance) * 0.35 + 0.06));
                else if (dist < cfg.distance - 1.0) walk(toPlayer.clone().multiply(-1), 0.12);
            }
            case STRAFE -> {
                if (now >= strafeUntil) {
                    strafeDir = rnd.nextBoolean() ? 1 : -1;
                    strafeUntil = now + 700 + rnd.nextInt(1400);
                }
                Vector tangent = new Vector(-toPlayer.getZ(), 0, toPlayer.getX()).multiply(strafeDir);
                double radial = Math.max(-0.2, Math.min(0.2, (dist - cfg.distance) * 0.3));
                Vector dir = tangent.multiply(0.2).add(toPlayer.clone().multiply(radial));
                double len = dir.length();
                if (len > 1e-4) walk(dir.multiply(1 / len), Math.min(0.22, len));
                if (entity.isOnGround() && rnd.nextInt(45) == 0) entity.setVelocity(entity.getVelocity().setY(0.42));
            }
            default -> { }
        }
    }

    /** one-line summary for menus */
    public String summary() {
        return cfg.armor.label + " · " + cfg.move.label + (cfg.shield ? " · shield" + (cfg.quickShield ? " (quick)" : "") : "");
    }

    public static boolean isAxe(ItemStack i) {
        return i != null && i.getType() != Material.AIR && i.getType().name().endsWith("_AXE");
    }

    public Component label(Theme t) {
        return t.text("bot " + number, t.primary());
    }
}
