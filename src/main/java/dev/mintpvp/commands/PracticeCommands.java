package dev.mintpvp.commands;

import dev.mintpvp.MintPvP;
import dev.mintpvp.gui.Guis;
import dev.mintpvp.managers.KitManager.Kit;
import dev.mintpvp.practice.ArmorPreset;
import dev.mintpvp.practice.BotConfig;
import dev.mintpvp.practice.PracticeBot;
import dev.mintpvp.practice.PracticeSession;
import dev.mintpvp.util.Theme;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** /practice */
public final class PracticeCommands implements CommandExecutor, TabCompleter {

    private static final List<String> SUBS = List.of("menu", "leave", "reset", "kit", "bot", "armor", "mode", "shield", "quick", "stats", "refill", "help");

    private final MintPvP plugin;

    public PracticeCommands(MintPvP plugin) {
        this.plugin = plugin;
    }

    private static String armorId(ArmorPreset a) {
        return switch (a) {
            case NONE -> "none";
            case DIAMOND -> "diamond";
            case NETHERITE -> "netherite";
            case NETHERITE_BLAST_LEGS -> "blast-legs";
            case NETHERITE_BLAST_LEGS_BOOTS -> "blast-legs-boots";
        };
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        Theme t = plugin.theme();
        if (!(sender instanceof Player p)) {
            sender.sendMessage(t.error("players only."));
            return true;
        }
        var mgr = plugin.practice();
        String sub = args.length == 0 ? "menu" : args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("menu") || sub.equals("open") || sub.equals("start")) {
            mgr.open(p);
            return true;
        }
        if (sub.equals("leave") || sub.equals("exit") || sub.equals("quit")) {
            if (!mgr.in(p)) p.sendMessage(t.error("you're not in bot practice."));
            else mgr.leave(p, true);
            return true;
        }
        if (sub.equals("help")) {
            help(p);
            return true;
        }
        PracticeSession s = mgr.session(p);
        if (s == null) {
            p.sendMessage(t.error("you're not in bot practice - /practice starts it."));
            return true;
        }
        PracticeBot b = s.selectedBot();
        switch (sub) {
            case "reset" -> mgr.reset(s);
            case "refill" -> {
                mgr.giveKit(s);
                p.sendMessage(t.info("kit refilled."));
            }
            case "stats" -> {
                var st = s.stats;
                p.sendMessage(t.info(String.format(Locale.ROOT, "hits %d · combo %d (best %d) · damage %.1f · avg %.1f · crit %d%%",
                        st.hits, st.combo, st.bestCombo, st.damage, st.average(), st.critPercent())));
                if (args.length > 1 && args[1].equalsIgnoreCase("reset")) {
                    st.reset();
                    p.sendMessage(t.info("stats reset."));
                }
            }
            case "kit" -> {
                if (args.length < 2) {
                    Guis.pickKitWithMine(plugin, p, "practice kit", null, k -> List.of(t.text("click to practice with it", t.secondary())), k -> {
                        s.prefs.kit = k.id;
                        mgr.changed();
                        mgr.giveKit(s);
                        p.closeInventory();
                        p.sendMessage(t.info("practicing with " + k.display + "."));
                    });
                    return true;
                }
                Kit k = plugin.kits().resolve(p, args[1]);
                if (k == null) {
                    p.sendMessage(t.error("that kit doesn't exist."));
                    return true;
                }
                s.prefs.kit = k.id;
                mgr.changed();
                mgr.giveKit(s);
                p.sendMessage(t.info("practicing with " + k.display + "."));
            }
            case "bot" -> bot(p, s, b, args);
            case "armor", "mode", "shield", "quick" -> {
                if (b == null) {
                    p.sendMessage(t.error("spawn a bot first (/practice bot spawn)."));
                    return true;
                }
                setting(p, s, b, sub, args);
            }
            default -> help(p);
        }
        return true;
    }

    private void bot(Player p, PracticeSession s, PracticeBot b, String[] args) {
        Theme t = plugin.theme();
        var mgr = plugin.practice();
        String what = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "spawn";
        switch (what) {
            case "spawn", "add" -> p.sendMessage(mgr.spawnBot(s) != null ? t.info("bot spawned.") : t.error("you already have " + PracticeSession.MAX_BOTS + " bots."));
            case "remove", "delete" -> {
                if (b == null) { p.sendMessage(t.error("no bot to remove.")); return; }
                mgr.removeBot(s, b);
                p.sendMessage(t.info("bot removed."));
            }
            case "here", "bring", "tp" -> {
                if (b == null) { p.sendMessage(t.error("spawn a bot first.")); return; }
                mgr.bringBot(s, b);
                p.sendMessage(t.info("bot brought to you."));
            }
            case "move" -> {
                if (b == null) { p.sendMessage(t.error("spawn a bot first.")); return; }
                p.sendMessage(mgr.moveBot(s, b) ? t.info("bot moved.") : t.error("look at a block inside your plot."));
            }
            case "select" -> {
                int n = args.length > 2 ? parse(args[2]) : 0;
                if (n < 1 || n > s.bots.size()) { p.sendMessage(t.error("pick a bot number between 1 and " + s.bots.size() + ".")); return; }
                s.selected = n - 1;
                p.sendMessage(t.info("bot " + s.bots.get(n - 1).number + " selected."));
            }
            default -> p.sendMessage(t.usage("/practice bot <spawn|remove|here|move|select n>", "manage your bots"));
        }
    }

    private static int parse(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void setting(Player p, PracticeSession s, PracticeBot b, String sub, String[] args) {
        Theme t = plugin.theme();
        BotConfig c = b.cfg;
        switch (sub) {
            case "armor" -> {
                if (args.length < 2) {
                    p.sendMessage(t.usage("/practice armor <none|diamond|netherite|blast-legs|blast-legs-boots>", "current: " + armorId(c.armor)));
                    return;
                }
                ArmorPreset found = null;
                for (ArmorPreset a : ArmorPreset.values()) if (armorId(a).equalsIgnoreCase(args[1])) found = a;
                if (found == null) { p.sendMessage(t.error("unknown armor set.")); return; }
                c.armor = found;
            }
            case "mode" -> {
                if (args.length < 2) {
                    p.sendMessage(t.usage("/practice mode <stand|free|follow|strafe>", "current: " + c.move.name().toLowerCase(Locale.ROOT)));
                    return;
                }
                try {
                    c.move = BotConfig.Move.valueOf(args[1].toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException e) {
                    p.sendMessage(t.error("unknown mode."));
                    return;
                }
                if (c.move == BotConfig.Move.STAND && b.valid()) b.setAnchor(b.location());
            }
            case "shield" -> c.shield = args.length > 1 ? args[1].equalsIgnoreCase("on") : !c.shield;
            default -> c.quickShield = args.length > 1 ? args[1].equalsIgnoreCase("on") : !c.quickShield;
        }
        s.prefs.template = c.copy();
        plugin.practice().changed();
        b.appearance();
        p.sendMessage(t.info("bot " + b.number + ": " + b.summary()));
    }

    private void help(Player p) {
        Theme t = plugin.theme();
        p.sendMessage(t.info("bot practice"));
        p.sendMessage(t.usage("/practice", "start practice or open the panel"));
        p.sendMessage(t.usage("/practice leave", "back to the lobby"));
        p.sendMessage(t.usage("/practice reset", "clean your plot and start over"));
        p.sendMessage(t.usage("/practice bot <spawn|remove|here|move>", "manage bots"));
        p.sendMessage(t.usage("/practice armor <set>", "none, diamond, netherite, blast-legs, blast-legs-boots"));
        p.sendMessage(t.usage("/practice mode <stand|free|follow|strafe>", "how the bot moves"));
        p.sendMessage(t.usage("/practice shield [on|off]", "give the bot a shield"));
        p.sendMessage(t.usage("/practice quick [on|off]", "2 second shield cooldown after an axe hit"));
        p.sendMessage(t.usage("/practice kit [name]", "pick your practice kit"));
        p.sendMessage(t.usage("/practice stats [reset]", "your hit numbers"));
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) out.addAll(SUBS);
        else if (args.length == 2) {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "bot" -> out.addAll(List.of("spawn", "remove", "here", "move", "select"));
                case "armor" -> { for (ArmorPreset a : ArmorPreset.values()) out.add(armorId(a)); }
                case "mode" -> { for (BotConfig.Move m : BotConfig.Move.values()) out.add(m.name().toLowerCase(Locale.ROOT)); }
                case "shield", "quick" -> out.addAll(List.of("on", "off"));
                case "stats" -> out.add("reset");
                case "kit" -> {
                    plugin.kits().all().forEach(k -> out.add(k.id));
                    if (s instanceof Player pl) plugin.kits().customOf(pl.getUniqueId()).forEach(k -> out.add(k.display.replace(' ', '_')));
                }
                default -> { }
            }
        }
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        return out.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(last)).toList();
    }
}
