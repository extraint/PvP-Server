package dev.mintpvp.practice;

import dev.mintpvp.MintPvP;
import dev.mintpvp.gui.PracticeGui;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

/** rules for the practice world */
public final class PracticeListener implements Listener {

    private final MintPvP plugin;
    private final java.util.Map<java.util.UUID, Long> warned = new java.util.HashMap<>();

    public PracticeListener(MintPvP plugin) {
        this.plugin = plugin;
    }

    private PracticeManager mgr() {
        return plugin.practice();
    }

    private boolean mine(Block b) {
        return mgr().worldIs(b.getWorld());
    }

    private PracticeSession plot(Block b) {
        return mgr().sessionAt(b.getX(), b.getZ());
    }

    private void tell(Player p, String msg) {
        long now = System.currentTimeMillis();
        if (now - warned.getOrDefault(p.getUniqueId(), 0L) < 1500) return;
        warned.put(p.getUniqueId(), now);
        p.sendActionBar(plugin.theme().text(msg, plugin.theme().secondary()));
    }

    // hits on the bots

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBotHit(EntityDamageByEntityEvent e) {
        PracticeBot bot = mgr().botByEntity(e.getEntity());
        if (bot == null) return;
        PracticeSession s = bot.session();
        Entity damager = e.getDamager();
        Player attacker = damager instanceof Player p ? p : damager instanceof Projectile pr && pr.getShooter() instanceof Player p ? p : null;
        if (attacker != null && !attacker.equals(s.player)) {
            e.setCancelled(true);
            return;
        }
        long now = System.currentTimeMillis();
        if (bot.isReal()) {
            realHit(e, bot, s, damager);
            return;
        }
        boolean blocked = bot.blocks(damager.getLocation(), now);
        boolean broke = false;
        if (blocked) {
            if (damager instanceof Player p && PracticeBot.isAxe(p.getInventory().getItemInMainHand())) {
                bot.disableShield(now);
                broke = true;
            } else {
                bot.blockSound();
            }
            e.setCancelled(true);
        }
        mgr().onHit(s, bot, blocked ? 0 : e.getFinalDamage(), e.isCritical(), blocked, broke);
    }

    /** a real player body blocks with its shield by itself */
    @SuppressWarnings("deprecation")
    private void realHit(EntityDamageByEntityEvent e, PracticeBot bot, PracticeSession s, Entity damager) {
        boolean blocked = e.getDamage(EntityDamageEvent.DamageModifier.BLOCKING) < 0;
        boolean broke = blocked && damager instanceof Player p && PracticeBot.isAxe(p.getInventory().getItemInMainHand());
        mgr().onHit(s, bot, blocked ? 0 : e.getFinalDamage(), e.isCritical(), blocked, broke);
        if (blocked || bot.cfg.move == BotConfig.Move.STAND) return;
        org.bukkit.Location from = damager.getLocation();
        double extra = 0;
        if (damager instanceof Player p) {
            if (p.isSprinting() && p.getAttackCooldown() > 0.9f) extra += 0.5;
            extra += 0.5 * p.getInventory().getItemInMainHand().getEnchantmentLevel(org.bukkit.enchantments.Enchantment.KNOCKBACK);
        }
        double bonus = extra;
        Bukkit.getScheduler().runTask(plugin, () -> kick(bot, from, bonus));
    }

    /** vanilla knockback: halve old motion, add push */
    private void kick(PracticeBot bot, org.bukkit.Location from, double bonus) {
        org.bukkit.entity.LivingEntity le = bot.entity();
        if (le == null || le.isDead()) return;
        org.bukkit.util.Vector away = le.getLocation().toVector().subtract(from.toVector()).setY(0);
        if (away.lengthSquared() < 1.0E-4) away = from.getDirection().setY(0);
        if (away.lengthSquared() < 1.0E-4) return;
        away.normalize();
        org.bukkit.attribute.AttributeInstance ri = le.getAttribute(org.bukkit.attribute.Attribute.KNOCKBACK_RESISTANCE);
        double keep = 1 - (ri == null ? 0 : Math.min(1, ri.getValue()));
        boolean ground = le.isOnGround();
        org.bukkit.util.Vector v = le.getVelocity();
        push(v, away, 0.4 * keep, ground);
        if (bonus > 0) {
            org.bukkit.util.Vector fwd = from.getDirection().setY(0);
            if (fwd.lengthSquared() > 1.0E-4) push(v, fwd.normalize(), bonus * keep, ground);
        }
        le.setVelocity(v);
    }

    private static void push(org.bukkit.util.Vector v, org.bukkit.util.Vector dir, double strength, boolean ground) {
        if (strength <= 0) return;
        v.setX(v.getX() / 2 + dir.getX() * strength);
        v.setZ(v.getZ() / 2 + dir.getZ() * strength);
        if (ground) v.setY(Math.min(0.4, v.getY() / 2 + strength));
    }

    /** bots never pick things up */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBotPickup(org.bukkit.event.entity.EntityPickupItemEvent e) {
        if (mgr().isBot(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBotArrow(org.bukkit.event.player.PlayerPickupArrowEvent e) {
        if (mgr().isBot(e.getPlayer())) e.setCancelled(true);
    }

    /** bots ignore non-entity damage */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBotHurt(EntityDamageEvent e) {
        if (e instanceof EntityDamageByEntityEvent) return;
        if (mgr().botByEntity(e.getEntity()) != null) e.setCancelled(true);
    }

    // blocks

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (!mine(e.getBlock())) return;
        Player p = e.getPlayer();
        PracticeSession s = mgr().session(p);
        Block b = e.getBlock();
        if (s != null && s.prefs.breakOwn && s.inPlot(b.getX(), b.getZ()) && s.placedHere(b.getX(), b.getY(), b.getZ())) {
            e.setDropItems(false);
            return;
        }
        e.setCancelled(true);
        tell(p, "you can't mine here - /practice reset clears placed blocks");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (!mine(e.getBlock())) return;
        Player p = e.getPlayer();
        PracticeSession s = mgr().session(p);
        Block b = e.getBlock();
        if (s == null || !s.inPlot(b.getX(), b.getZ())) {
            e.setCancelled(true);
            return;
        }
        BlockState was = e.getBlockReplacedState();
        s.record(was.getX(), was.getY(), was.getZ(), was.getBlockData());
        if (e instanceof BlockMultiPlaceEvent multi) {
            for (BlockState st : multi.getReplacedBlockStates()) s.record(st.getX(), st.getY(), st.getZ(), st.getBlockData());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        if (!mine(e.getBlock())) return;
        PracticeSession s = mgr().session(e.getPlayer());
        Block b = e.getBlock();
        if (s == null || !s.inPlot(b.getX(), b.getZ())) {
            e.setCancelled(true);
            return;
        }
        s.record(b);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (!mine(e.getBlock())) return;
        PracticeSession s = mgr().session(e.getPlayer());
        Block b = e.getBlock();
        if (s == null || !s.inPlot(b.getX(), b.getZ()) || !s.placedHere(b.getX(), b.getY(), b.getZ())) {
            e.setCancelled(true);
            tell(e.getPlayer(), "you can only pick up liquid you placed");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        if (!mine(e.getBlock())) return;
        Block to = e.getToBlock();
        PracticeSession s = plot(to);
        if (s == null) {
            e.setCancelled(true);
            return;
        }
        s.record(to);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onForm(BlockFormEvent e) {
        if (!mine(e.getBlock())) return;
        PracticeSession s = plot(e.getBlock());
        if (s == null) {
            e.setCancelled(true);
            return;
        }
        s.record(e.getBlock());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        if (!mine(e.getBlock())) return;
        PracticeSession s = plot(e.getBlock());
        boolean byPlayer = e.getPlayer() != null && s != null && e.getPlayer().equals(s.player);
        if (!byPlayer) {
            e.setCancelled(true);
            return;
        }
        s.record(e.getBlock());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFade(BlockFadeEvent e) {
        if (mine(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent e) {
        if (mine(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        if (mine(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLeaves(LeavesDecayEvent e) {
        if (mine(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFertilize(BlockFertilizeEvent e) {
        if (mine(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonOut(BlockPistonExtendEvent e) {
        if (mine(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonIn(BlockPistonRetractEvent e) {
        if (mine(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityBlock(EntityChangeBlockEvent e) {
        if (!mine(e.getBlock())) return;
        PracticeSession s = plot(e.getBlock());
        if (e.getEntity() instanceof FallingBlock && s != null) {
            s.record(e.getBlock());
            return;
        }
        e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        if (mgr().worldIs(e.getLocation().getWorld())) e.blockList().clear();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (mine(e.getBlock())) e.blockList().clear();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPhysical(PlayerInteractEvent e) {
        if (e.getAction() != Action.PHYSICAL || e.getClickedBlock() == null || !mine(e.getClickedBlock())) return;
        Material m = e.getClickedBlock().getType();
        if (m == Material.FARMLAND || m == Material.TURTLE_EGG) e.setCancelled(true);
    }

    // player

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p && mgr().in(p)) {
            e.setCancelled(true);
            p.setFoodLevel(20);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        if (mgr().in(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        PracticeSession s = mgr().session(p);
        if (s == null || !s.prefs.menuHotkey || !p.isSneaking()) return;
        e.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () -> PracticeGui.open(plugin, p));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        PracticeSession s = mgr().session(e.getPlayer());
        if (s == null || e.getTo() == null) return;
        if (e.getCause() == PlayerTeleportEvent.TeleportCause.ENDER_PEARL || e.getCause() == PlayerTeleportEvent.TeleportCause.CHORUS_FRUIT) {
            if (!s.inPlot(e.getTo())) e.setCancelled(true);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        if (!mgr().in(p)) return;
        e.setKeepInventory(true);
        e.setKeepLevel(true);
        e.getDrops().clear();
        e.setDroppedExp(0);
        e.deathMessage(null);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isDead()) p.spigot().respawn();
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        PracticeSession s = mgr().session(p);
        if (s == null) return;
        e.setRespawnLocation(s.spawn());
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (mgr().session(p) != s || !p.isOnline()) return;
            mgr().applyEnv(s);
            if (s.prefs.autoRefill) mgr().giveKit(s);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        warned.remove(e.getPlayer().getUniqueId());
        mgr().leave(e.getPlayer(), false, true);
    }

    /** left by other means */
    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        if (mgr().in(p) && mgr().worldIs(e.getFrom()) && !mgr().worldIs(p.getWorld())) mgr().leave(p, false);
    }
}
