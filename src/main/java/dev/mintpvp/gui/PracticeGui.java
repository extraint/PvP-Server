package dev.mintpvp.gui;

import dev.mintpvp.MintPvP;
import dev.mintpvp.managers.KitManager.Kit;
import dev.mintpvp.practice.ArmorPreset;
import dev.mintpvp.practice.BotConfig;
import dev.mintpvp.practice.PracticeBot;
import dev.mintpvp.practice.PracticeManager;
import dev.mintpvp.practice.PracticePrefs;
import dev.mintpvp.practice.PracticeSession;
import dev.mintpvp.practice.PracticeStats;
import dev.mintpvp.util.Items;
import dev.mintpvp.util.Theme;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** bot practice control panel */
public final class PracticeGui extends Gui {

    private enum View { MAIN, ARMOR, SETTINGS, ENV }

    private static final int[] BOT_SLOTS = {10, 11, 12};

    private final Player p;
    private final PracticeSession s;
    private final PracticeManager mgr;
    private View view = View.MAIN;
    private boolean confirmReset;

    public static void open(MintPvP plugin, Player p) {
        PracticeSession s = plugin.practice().session(p);
        if (s == null) return;
        new PracticeGui(plugin, p, s).open(p);
    }

    private PracticeGui(MintPvP plugin, Player p, PracticeSession s) {
        super(plugin, 6, plugin.theme().title("bot practice"));
        this.p = p;
        this.s = s;
        this.mgr = plugin.practice();
        frame(true);
        render();
    }

    private Theme t() {
        return plugin.theme();
    }

    // layout

    private void render() {
        for (int r = 1; r <= 4; r++) for (int c = 1; c <= 7; c++) clearSlot(r * 9 + c);
        set(45, Items.of(view == View.MAIN ? Material.OAK_DOOR : Material.SPECTRAL_ARROW)
                .name(t().text(view == View.MAIN ? "leave practice" : "« back", t().secondary()))
                .lore(t().text(view == View.MAIN ? "back to the lobby" : "to the main panel", t().muted())).build(), e -> {
            if (view == View.MAIN) {
                p.closeInventory();
                mgr.leave(p, true);
            } else {
                view = View.MAIN;
                confirmReset = false;
                render();
            }
        });
        set(49, Items.of(Material.BARRIER).name(t().text("close", t().secondary())).build(), e -> p.closeInventory());
        switch (view) {
            case MAIN -> main();
            case ARMOR -> armor();
            case SETTINGS -> settings();
            case ENV -> env();
        }
    }

    private void click(int slot, ItemStack item, Consumer<InventoryClickEvent> action) {
        set(slot, item, e -> {
            action.accept(e);
        });
    }

    private PracticeBot bot() {
        return s.selectedBot();
    }

    private static String onOff(boolean b) {
        return b ? "on" : "off";
    }

    private Component state(boolean on) {
        return on ? t().text("✔ on", t().primary()) : t().text("✘ off", t().muted());
    }

    private void saved() {
        mgr.changed();
        render();
    }

    private void tick(float pitch) {
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, pitch);
    }

    // main view

    private ItemStack head(String skin, boolean glow, String name, List<Component> lore) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        meta.setPlayerProfile(skin == null || skin.isBlank() ? p.getPlayerProfile() : Bukkit.createProfile(skin));
        meta.displayName(t().text(name, t().primary()).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        List<Component> l = new ArrayList<>();
        for (Component c : lore) l.add(c.decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        meta.lore(l);
        if (glow) meta.setEnchantmentGlintOverride(true);
        item.setItemMeta(meta);
        return item;
    }

    private void main() {
        Theme t = t();
        PracticeStats st = s.stats;
        PracticeBot sel = bot();

        // header
        set(4, head(sel == null ? null : sel.cfg.skin, true, "bot practice", List.of(
                t.line("plot", "150 x 150, place blocks only"),
                t.line("bots", s.bots.size() + " / " + PracticeSession.MAX_BOTS),
                t.line("kit", mgr.kitOf(s).display),
                Component.empty(),
                t.text("sneak + f opens this anywhere", t.muted()))));

        // bots
        for (int i = 0; i < BOT_SLOTS.length; i++) {
            PracticeBot b = s.botAt(i);
            int idx = i;
            if (b != null) {
                boolean on = i == s.selected;
                click(BOT_SLOTS[i], head(b.cfg.skin, on, "bot " + b.number + (on ? "  ◂ selected" : ""), List.of(
                        t.text(b.summary(), t.accent()),
                        Component.empty(),
                        t.text("click to select", t.secondary()),
                        t.text("shift-click to remove", t.muted()))), e -> {
                    if (e.isShiftClick()) {
                        mgr.removeBot(s, b);
                        tick(0.8f);
                    } else {
                        s.selected = idx;
                        tick(1.4f);
                    }
                    render();
                });
            } else {
                click(BOT_SLOTS[i], Items.of(Material.LIME_DYE).name(t.text("✦ spawn bot", t.primary()))
                        .lore(t.text("add a practice dummy", t.accent()), t.text("uses your saved bot settings", t.muted()),
                                Component.empty(), t.text("click to spawn", t.secondary())).build(), e -> {
                    if (mgr.spawnBot(s) == null) p.sendMessage(t.error("couldn't spawn a bot."));
                    p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.2f);
                    render();
                });
            }
        }
        click(14, Items.of(Material.ENDER_PEARL).name(t.text("✦ bring bot to me", t.primary()))
                .lore(t.text("teleports the selected bot", t.accent()), t.text("2.5 blocks in front of you", t.accent()),
                        t.text("shift-click: all bots", t.muted())).build(), e -> {
            if (sel == null) { p.sendMessage(t.error("spawn a bot first.")); return; }
            if (e.isShiftClick()) for (PracticeBot b : s.bots) mgr.bringBot(s, b);
            else mgr.bringBot(s, sel);
            p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.5f, 1.4f);
            p.closeInventory();
        });
        click(15, Items.of(Material.SPYGLASS).name(t.text("✦ move bot", t.primary()))
                .lore(t.text("look at a spot, then click:", t.accent()), t.text("the bot goes to that block", t.accent()),
                        t.text("(it keeps that spot as its home)", t.muted())).build(), e -> {
            if (sel == null) { p.sendMessage(t.error("spawn a bot first.")); return; }
            p.closeInventory();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (mgr.moveBot(s, sel)) {
                    p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.5f, 1.8f);
                    p.sendActionBar(t.text("bot " + sel.number + " moved", t.accent()));
                } else {
                    p.sendMessage(t.error("look at a block inside your plot first - the menu closes so you can aim. /practice bot move does it too."));
                }
            });
        });
        click(16, Items.of(Material.BARRIER).name(t.text("remove selected bot", t.secondary()))
                .lore(t.text("shift-click: remove all", t.muted())).build(), e -> {
            if (sel == null) return;
            if (e.isShiftClick()) for (PracticeBot b : new ArrayList<>(s.bots)) mgr.removeBot(s, b);
            else mgr.removeBot(s, sel);
            tick(0.8f);
            render();
        });

        if (sel != null) botSettings(sel);
        else {
            set(22, Items.of(Material.GRAY_STAINED_GLASS_PANE).name(t.text("no bots yet", t.muted()))
                    .lore(t.text("spawn one above to change its", t.muted()), t.text("armor, movement and shield", t.muted())).build());
        }

        // session row
        click(28, Items.of(mgr.kitOf(s).icon).name(t.text("✦ kit", t.primary()))
                .lore(t.line("current", mgr.kitOf(s).display), Component.empty(), t.text("click to pick a kit", t.secondary()),
                        t.text("official kits and your custom kits", t.muted())).build(), e -> kitPicker());
        click(29, Items.of(Material.GOLDEN_APPLE).name(t.text("✦ refill kit", t.primary()))
                .lore(t.text("gives your kit back and heals you", t.accent())).build(), e -> {
            mgr.giveKit(s);
            p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 0.8f, 1f);
            p.sendActionBar(t.text("kit refilled", t.accent()));
        });
        click(30, Items.of(confirmReset ? Material.LAVA_BUCKET : Material.TNT)
                .name(t.text(confirmReset ? "✦ click again to reset" : "✦ reset map", confirmReset ? t.secondary() : t.primary()))
                .lore(t.text("removes every block you placed,", t.accent()), t.text("clears items and projectiles,", t.accent()),
                        t.text("and puts you and the bots back", t.accent()), t.line("blocks to clean", String.valueOf(s.changeCount()))).build(), e -> {
            if (!confirmReset) {
                confirmReset = true;
                tick(1.2f);
                render();
                return;
            }
            confirmReset = false;
            p.closeInventory();
            mgr.reset(s);
        });
        click(31, Items.of(Material.WRITABLE_BOOK).name(t.text("✦ stats", t.primary()))
                .lore(t.line("hits", String.valueOf(st.hits)),
                        t.line("combo", st.combo + "  (best " + st.bestCombo + ")"),
                        t.line("damage", String.format(Locale.ROOT, "%.1f  (avg %.1f)", st.damage, st.average())),
                        t.line("dps", String.format(Locale.ROOT, "%.1f", st.dps(System.currentTimeMillis()))),
                        t.line("crits", st.crits + "  (" + st.critPercent() + "%)"),
                        t.line("blocked", String.valueOf(st.blocked)),
                        Component.empty(), t.text("shift-click to reset", t.muted())).build(), e -> {
            if (e.isShiftClick()) {
                st.reset();
                tick(0.8f);
                render();
            }
        });
        click(32, Items.of(Material.DAYLIGHT_DETECTOR).name(t.text("✦ environment", t.primary()))
                .lore(t.line("time", PracticePrefs.TIME_NAMES[s.prefs.time]), t.line("weather", s.prefs.rain ? "rain" : "clear"),
                        Component.empty(), t.text("click to change", t.secondary())).build(), e -> {
            view = View.ENV;
            render();
        });
        click(33, Items.of(Material.COMPARATOR).name(t.text("✦ settings", t.primary()))
                .lore(t.text("hit sounds, damage text, hotkeys", t.accent()), t.text("and more", t.accent()),
                        Component.empty(), t.text("click to open", t.secondary())).build(), e -> {
            view = View.SETTINGS;
            render();
        });
        set(34, Items.of(Material.PAPER).name(t.text("tips", t.primary()))
                .lore(t.text("you can place blocks, not mine", t.accent()), t.text("sneak + f opens this panel", t.accent()),
                        t.text("axes knock a shield down", t.accent()), t.text("/practice help lists commands", t.muted())).build());

        // quick setups
        set(37, Items.of(Material.NETHER_STAR).name(t.text("quick setups", t.primary()))
                .lore(t.text("one click sets the selected bot", t.accent())).build());
        quick(38, Material.IRON_SWORD, "warm-up", "max diamond, standing still, no shield", ArmorPreset.DIAMOND, BotConfig.Move.STAND, false, false);
        quick(39, Material.SHIELD, "shield wall", "netherite, blast leggings, shield (5s down)", ArmorPreset.NETHERITE_BLAST_LEGS, BotConfig.Move.FOLLOW, true, false);
        quick(40, Material.NETHERITE_AXE, "axe drill", "netherite, shield with quick 2s recovery", ArmorPreset.NETHERITE, BotConfig.Move.STAND, true, true);
        quick(41, Material.NETHERITE_SWORD, "duelist", "full blast gear, strafing, quick shield", ArmorPreset.NETHERITE_BLAST_LEGS_BOOTS, BotConfig.Move.STRAFE, true, true);
    }

    private void quick(int slot, Material icon, String name, String desc, ArmorPreset armor, BotConfig.Move move, boolean shield, boolean fast) {
        Theme t = t();
        click(slot, Items.of(icon).name(t.text(name, t.primary())).lore(t.text(desc, t.accent()), Component.empty(), t.text("click to apply", t.secondary())).build(), e -> {
            PracticeBot b = bot();
            if (b == null) { p.sendMessage(t.error("spawn a bot first.")); return; }
            b.cfg.armor = armor;
            b.cfg.move = move;
            b.cfg.shield = shield;
            b.cfg.quickShield = fast;
            remember(b);
            b.appearance();
            tick(1.5f);
            saved();
        });
    }

    private void botSettings(PracticeBot b) {
        Theme t = t();
        BotConfig c = b.cfg;
        click(19, Items.of(c.armor.icon).name(t.text("✦ armor", t.primary()))
                .lore(t.line("preset", c.armor.label), Component.empty(), t.text("click to choose", t.secondary())).build(), e -> {
            view = View.ARMOR;
            render();
        });
        List<Component> modes = new ArrayList<>();
        for (BotConfig.Move m : BotConfig.Move.values()) {
            modes.add((m == c.move ? t.text("▸ " + m.label, t.primary()) : t.text("  " + m.label, t.muted())));
        }
        modes.add(Component.empty());
        modes.add(t.text(c.move.note, t.accent()));
        modes.add(Component.empty());
        modes.add(t.text("left: next · right: previous", t.secondary()));
        click(20, Items.of(Material.COMPASS).name(t.text("✦ movement", t.primary())).lore(modes).build(), e -> {
            c.move = c.move.next(e.isRightClick() ? -1 : 1);
            if (c.move == BotConfig.Move.STAND && b.valid()) b.setAnchor(b.location());
            remember(b);
            tick(1.3f);
            saved();
        });
        click(21, Items.of(Material.SHIELD).name(t.text("✦ shield", t.primary()))
                .lore(state(c.shield), Component.empty(), t.text("the bot holds a shield up and blocks", t.accent()),
                        t.text("hits from the front. axes knock", t.accent()), t.text("it down for 5 seconds.", t.accent()),
                        Component.empty(), t.text("click to toggle", t.secondary())).glow(c.shield).build(), e -> {
            c.shield = !c.shield;
            remember(b);
            b.appearance();
            tick(c.shield ? 1.4f : 0.9f);
            saved();
        });
        click(22, Items.of(Material.CLOCK).name(t.text("✦ quick shield cooldown", t.primary()))
                .lore(state(c.quickShield), t.line("after an axe hit", c.quickShield ? "2 seconds" : "5 seconds"), Component.empty(),
                        t.text("the shield comes back faster so", t.accent()), t.text("you can drill axe timing", t.accent()),
                        Component.empty(), t.text("click to toggle", t.secondary())).glow(c.quickShield).build(), e -> {
            c.quickShield = !c.quickShield;
            remember(b);
            tick(c.quickShield ? 1.4f : 0.9f);
            saved();
        });
        click(23, Items.of(Material.SLIME_BALL).name(t.text("✦ distance", t.primary()))
                .lore(t.line("keeps", String.format(Locale.ROOT, "%.1f blocks away", c.distance)), Component.empty(),
                        t.text("used by follow and strafe", t.accent()), t.text("left: +0.5 · right: -0.5", t.secondary())).build(), e -> {
            c.distance = Math.max(2.0, Math.min(8.0, c.distance + (e.isRightClick() ? -0.5 : 0.5)));
            remember(b);
            tick(1.2f);
            saved();
        });
        click(25, Items.of(Material.NETHERITE_SWORD).name(t.text("✦ hits back", t.primary()))
                .lore(t.line("sword reach", c.reach > 0 ? String.format(Locale.ROOT, "%.1f blocks", c.reach) : "off"), Component.empty(),
                        t.text("the bot swings a netherite sword", t.accent()), t.text("at you inside its reach", t.accent()),
                        Component.empty(), t.text("left: next · right: previous", t.secondary())).glow(c.reach > 0).build(), e -> {
            double[] r = BotConfig.REACHES;
            int at = 0;
            for (int i = 0; i < r.length; i++) if (r[i] == c.reach) at = i;
            c.reach = r[(at + (e.isRightClick() ? r.length - 1 : 1)) % r.length];
            remember(b);
            b.appearance();
            tick(1.2f);
            saved();
        });
        click(24, head(c.skin, false, "✦ skin", List.of(
                t.line("current", c.skin == null ? "yours" : c.skin), Component.empty(),
                t.text("left-click: use another player's skin", t.accent()), t.text("right-click: back to your own", t.accent()))), e -> {
            if (e.isRightClick()) {
                c.skin = null;
                remember(b);
                b.appearance();
                saved();
                return;
            }
            plugin.chatPrompt().ask(p, "type the name of the player whose skin the bot should wear.", name -> {
                if (name != null && name.matches("[A-Za-z0-9_]{1,16}")) {
                    c.skin = name;
                    remember(b);
                    b.appearance();
                } else if (name != null) {
                    p.sendMessage(t.error("that isn't a valid player name."));
                }
                PracticeGui.open(plugin, p);
            });
        });
        click(31, Items.of(Material.ENDER_EYE).name(t.text("✦ copy to all bots", t.primary()))
                .lore(t.text("gives every bot these settings", t.accent())).build(), e -> {
            for (PracticeBot o : s.bots) {
                if (o == b) continue;
                BotConfig copy = b.cfg.copy();
                o.cfg = copy;
                o.appearance();
            }
            tick(1.5f);
            saved();
        });
    }

    /** template for new bots */
    private void remember(PracticeBot b) {
        s.prefs.template = b.cfg.copy();
        mgr.changed();
    }

    // armor view

    private void armor() {
        Theme t = t();
        PracticeBot b = bot();
        if (b == null) {
            view = View.MAIN;
            render();
            return;
        }
        set(4, Items.of(Material.NETHERITE_CHESTPLATE).name(t.text("bot " + b.number + " armor", t.primary()))
                .lore(t.text("every piece is protection iv or", t.accent()), t.text("blast protection iv, unbreaking iii,", t.accent()),
                        t.text("mending - and never thorns", t.accent())).build());
        ArmorPreset[] all = ArmorPreset.values();
        int[] slots = {19, 20, 21, 22, 23};
        for (int i = 0; i < all.length; i++) {
            ArmorPreset a = all[i];
            boolean on = b.cfg.armor == a;
            List<Component> lore = new ArrayList<>();
            for (String n : a.notes) lore.add(t.text(n, t.accent()));
            lore.add(Component.empty());
            lore.add(on ? t.text("✔ equipped", t.primary()) : t.text("click to equip", t.secondary()));
            click(slots[i], Items.of(a.icon).name(t.text(a.label, t.primary())).lore(lore).glow(on).build(), e -> {
                b.cfg.armor = a;
                remember(b);
                b.appearance();
                p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 0.7f, 1f);
                saved();
            });
        }
        set(30, Items.of(Material.PAPER).name(t.text("preview", t.primary())).lore(t.text("hover the pieces for the", t.accent()), t.text("exact enchantments", t.accent())).build());
        ItemStack[] pieces = b.cfg.armor.build();
        int[] pslots = {38, 39, 40, 41};
        for (int i = 0; i < 4; i++) {
            if (pieces[i] == null) set(pslots[i], Items.of(Material.GRAY_STAINED_GLASS_PANE).name(t.text("empty", t.muted())).build());
            else {
                ItemStack show = pieces[i].clone();
                var meta = show.getItemMeta();
                meta.setUnbreakable(false);
                show.setItemMeta(meta);
                set(pslots[i], show);
            }
        }
    }

    // settings view

    private void toggle(int slot, String name, boolean value, Consumer<Boolean> setter, String... desc) {
        Theme t = t();
        List<Component> lore = new ArrayList<>();
        lore.add(state(value));
        lore.add(Component.empty());
        for (String d : desc) lore.add(t.text(d, t.accent()));
        lore.add(Component.empty());
        lore.add(t.text("click to toggle", t.secondary()));
        click(slot, Items.of(value ? Material.LIME_DYE : Material.GRAY_DYE).name(t.text(name, t.primary())).lore(lore).glow(value).build(), e -> {
            setter.accept(!value);
            tick(!value ? 1.4f : 0.9f);
            saved();
        });
    }

    private void settings() {
        PracticePrefs pf = s.prefs;
        set(4, Items.of(Material.COMPARATOR).name(t().text("practice settings", t().primary()))
                .lore(t().text("saved for next time", t().muted())).build());
        toggle(19, "hit sound", pf.hitSound, v -> pf.hitSound = v, "a click on every hit, higher pitch", "as your combo grows");
        toggle(20, "damage text", pf.damageText, v -> pf.damageText = v, "damage, crit and combo on the", "action bar");
        toggle(21, "hit particles", pf.hitParticles, v -> pf.hitParticles = v, "particles where you land a hit");
        toggle(22, "bot swings", pf.botSwing, v -> pf.botSwing = v, "the bot swings its arm when you", "get close (looks only)");
        toggle(23, "auto refill", pf.autoRefill, v -> pf.autoRefill = v, "you get your kit back after", "dying in practice");
        toggle(24, "break own blocks", pf.breakOwn, v -> pf.breakOwn = v, "lets you break blocks you placed", "(map terrain still can't be mined)");
        toggle(25, "sneak + f menu", pf.menuHotkey, v -> pf.menuHotkey = v, "opens this panel while sneaking", "(plain f still swaps hands)");
        toggle(28, "bot name tags", pf.botNames, v -> {
            pf.botNames = v;
            for (PracticeBot b : s.bots) b.appearance();
        }, "shows the bot's name and gear", "above its head");
    }

    // environment view

    private void env() {
        Theme t = t();
        PracticePrefs pf = s.prefs;
        set(4, Items.of(Material.DAYLIGHT_DETECTOR).name(t.text("environment", t.primary()))
                .lore(t.text("only you see these changes", t.muted())).build());
        Material[] icons = {Material.SUNFLOWER, Material.YELLOW_DYE, Material.ORANGE_DYE, Material.BLACK_DYE};
        int[] slots = {20, 21, 22, 23};
        for (int i = 0; i < slots.length; i++) {
            int idx = i;
            boolean on = pf.time == i;
            click(slots[i], Items.of(icons[i]).name(t.text(PracticePrefs.TIME_NAMES[i], t.primary()))
                    .lore(on ? t.text("✔ selected", t.primary()) : t.text("click to set", t.secondary())).glow(on).build(), e -> {
                pf.time = idx;
                mgr.applyEnv(s);
                tick(1.3f);
                saved();
            });
        }
        click(31, Items.of(pf.rain ? Material.WATER_BUCKET : Material.BUCKET).name(t.text("weather", t.primary()))
                .lore(t.line("now", pf.rain ? "rain" : "clear"), Component.empty(), t.text("click to toggle", t.secondary())).build(), e -> {
            pf.rain = !pf.rain;
            mgr.applyEnv(s);
            tick(1.2f);
            saved();
        });
    }

    // kit picker

    private void kitPicker() {
        Theme t = t();
        Runnable back = () -> PracticeGui.open(plugin, p);
        Guis.pickKitWithMine(plugin, p, "practice kit", back,
                kit -> List.of(t.text(kit.id.equals(mgr.kitOf(s).id) ? "✔ current kit" : "click to practice with it", t.secondary())),
                (Kit kit) -> {
                    s.prefs.kit = kit.id;
                    mgr.changed();
                    mgr.giveKit(s);
                    p.sendMessage(t.info("practicing with " + kit.display + "."));
                    PracticeGui.open(plugin, p);
                });
    }
}
