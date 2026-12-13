package dev.mintpvp.managers;

import dev.mintpvp.MintPvP;
import dev.mintpvp.util.Theme;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.UUID;

/** sidebar */
public final class ScoreboardManager {

    private final MintPvP plugin;
    private BukkitTask task;
    private final java.util.Map<UUID, Scoreboard> boards = new java.util.HashMap<>();
    private final java.util.Map<UUID, Integer> lineCount = new java.util.HashMap<>();

    private final Map<UUID, List<Component>> sent = new HashMap<>();
    private final Map<UUID, Component> titles = new HashMap<>();

    public ScoreboardManager(MintPvP plugin) {
        this.plugin = plugin;
    }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            boards.keySet().removeIf(id -> Bukkit.getPlayer(id) == null);
            sent.keySet().removeIf(id -> !boards.containsKey(id));
            titles.keySet().removeIf(id -> !boards.containsKey(id));
            lineCount.keySet().removeIf(id -> !boards.containsKey(id));
            for (Player p : Bukkit.getOnlinePlayers()) {
                try {
                    update(p);
                } catch (RuntimeException e) {
                    plugin.getLogger().warning("Scoreboard update failed: " + e);
                }
                actionBar(p);
            }
        }, 20L, 20L);
    }

    public void stop() {
        if (task != null) task.cancel();
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        }
        boards.clear();
        lineCount.clear();
        sent.clear();
        titles.clear();
    }

    /** a player left */
    public void forget(UUID id) {
        boards.remove(id);
        lineCount.remove(id);
        sent.remove(id);
        titles.remove(id);
    }

    private void actionBar(Player p) {
        Theme t = plugin.theme();
        UUID id = p.getUniqueId();
        var q = plugin.queue().entryOf(id);
        if (q != null) {
            long sec = (System.currentTimeMillis() - q.since()) / 1000;
            Component bar = t.text((q.type() == dev.mintpvp.managers.QueueManager.Type.HOST ? "hosting · " : "queued · ") + (q.type() == dev.mintpvp.managers.QueueManager.Type.RANKED ? "ranked · " : q.type() == dev.mintpvp.managers.QueueManager.Type.TEST ? "tier test · " : "")
                    + q.kit().display + " · ", t.secondary())
                    .append(Component.text(String.format("%d:%02d", sec / 60, sec % 60), t.accent()));
            if (q.type() == dev.mintpvp.managers.QueueManager.Type.RANKED) {
                bar = bar.append(t.text(" · ±" + plugin.queue().window(q) + " tiers", t.muted()));
            }
            p.sendActionBar(bar);
        }
    }

    /**
     * Tier tags in front of every name (nametags and tab list) through scoreboard teams: in a match it is each
     * player's tier in that kit, elsewhere their best tier. In a party team match names are also red or blue.
     * The board is kept between updates and only the players whose team changed are moved.
     */
    private void tagPlayers(Scoreboard board, DuelManager.Duel match) {
        boolean teams = match != null && match.mode == DuelManager.Mode.PARTY;
        String kitId = match != null ? match.statKitId() : null;
        int crown = dev.mintpvp.util.Tier.values().length - 1;
        java.util.Set<String> online = new java.util.HashSet<>();
        for (Player o : Bukkit.getOnlinePlayers()) {
            var st = plugin.stats().get(o.getUniqueId());
            boolean floating = plugin.aboveTags() != null && plugin.aboveTags().above();
            int idx = floating ? -2 : kitId != null ? st.tierIndex(kitId) : st.bestTier();
            NamedTextColor color = null;
            String ck = "n";
            if (teams && match.players.contains(o)) {
                boolean blue = match.teamOf(o) == 1;
                color = blue ? NamedTextColor.BLUE : NamedTextColor.RED;
                ck = blue ? "b" : "r";
            }
            String name = "m" + ck + idx;
            var want = board.getTeam(name);
            if (want == null) {
                want = board.registerNewTeam(name);
                if (idx == -2) {
                    // floating tag, no prefix
                } else if (idx < 0) {
                    want.prefix(Component.text(dev.mintpvp.util.SmallCaps.of("unranked") + " ", NamedTextColor.GRAY)
                            .decoration(net.kyori.adventure.text.format.TextDecoration.BOLD, true)
                            .decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
                } else {
                    String label = (idx == crown ? "★" : "") + dev.mintpvp.util.SmallCaps.of(dev.mintpvp.util.Tier.name(idx));
                    want.prefix(Component.text(label + " ", dev.mintpvp.util.Tier.at(idx).color)
                            .decoration(net.kyori.adventure.text.format.TextDecoration.BOLD, true)
                            .decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
                }
                if (color != null) want.color(color);
            }
            var cur = board.getEntryTeam(o.getName());
            if (cur != want) {
                if (cur != null) cur.removeEntry(o.getName());
                want.addEntry(o.getName());
            }
            online.add(o.getName());
        }
        for (var tm : new ArrayList<>(board.getTeams())) {
            if (!tm.getName().startsWith("m")) continue;
            for (String e : new java.util.HashSet<>(tm.getEntries())) if (!online.contains(e)) tm.removeEntry(e);
            if (tm.getSize() == 0) tm.unregister();
        }
    }

    private static final java.time.format.DateTimeFormatter DATE = java.time.format.DateTimeFormatter.ofPattern("MM/dd/yyyy");

    /** match sidebar */
    private List<Component> duelLines(Player p, DuelManager.Duel d, Theme t) {
        var cfg = plugin.getConfig();
        var icon = t.secondary();
        var txt = t.accent();
        Player focus = d.players.contains(p) ? p : d.first();
        List<Component> out = new ArrayList<>();
        out.add(Component.text(" "));
        if (d.mode == DuelManager.Mode.DUEL) {
            Player foe = d.opponentOf(focus);
            out.add(Component.text("\u2694 ", icon).append(Component.text(foe.getName(), txt)));
        } else if (d.mode == DuelManager.Mode.PARTY) {
            boolean blue = d.teamOf(focus) == 1;
            long alive = d.players.stream().filter(x -> d.isAlive(x) && d.teamOf(x) == d.teamOf(focus)).count();
            long total = d.players.stream().filter(x -> d.teamOf(x) == d.teamOf(focus)).count();
            out.add(Component.text("\u2694 ", icon).append(t.text(blue ? "blue team" : "red team", blue ? NamedTextColor.BLUE : NamedTextColor.RED))
                    .append(Component.text(" " + alive + "/" + total, txt)));
        } else {
            out.add(Component.text("\u2694 ", icon).append(t.text(d.alive.size() + " alive", txt)));
        }
        int ping = focus.getPing();
        NamedTextColor pc = ping < 80 ? NamedTextColor.GREEN : ping < 150 ? NamedTextColor.YELLOW : NamedTextColor.RED;
        int me = Math.max(0, d.teamOf(focus)), them = 1 - me;
        Component score = d.mode == DuelManager.Mode.FFA ? t.text("round " + d.round, txt)
                : Component.text(d.score[me] + " - " + d.score[them], txt);
        out.add(Component.text("\u2726 ", icon).append(score).append(Component.text("  " + ping + "ms", pc)));
        out.add(Component.text("  "));
        out.add(Component.text("\u25c6 ", icon).append(t.text(d.arena.name, txt)));
        out.add(Component.text("\u2691 ", icon).append(t.text(cfg.getString("sidebar.location", "Salt Lake City"), txt)));
        out.add(Component.text("\u231a ", icon).append(Component.text(java.time.LocalDate.now().format(DATE), txt)));
        out.add(Component.text("   "));
        out.add(Component.text(cfg.getString("sidebar.ip", "mintpvp.playfps.nl"), t.primary()));
        return out;
    }

    public void update(Player p) {
        Theme t = plugin.theme();
        StatsManager.Stats s = plugin.stats().get(p.getUniqueId());

        Scoreboard board = boards.computeIfAbsent(p.getUniqueId(), k -> {
            Scoreboard nb = Bukkit.getScoreboardManager().getNewScoreboard();
            Objective o = nb.registerNewObjective("mint", Criteria.DUMMY, t.text(t.serverName(), t.primary()).decorate(net.kyori.adventure.text.format.TextDecoration.BOLD));
            o.setDisplaySlot(DisplaySlot.SIDEBAR);
            o.numberFormat(NumberFormat.blank());
            return nb;
        });
        Objective obj = board.getObjective("mint");
        Component title = t.text(t.serverName(), t.primary()).decorate(net.kyori.adventure.text.format.TextDecoration.BOLD);
        if (!title.equals(titles.get(p.getUniqueId()))) {
            titles.put(p.getUniqueId(), title);
            obj.displayName(title);
        }

        var match = plugin.duels().duelOf(p.getUniqueId());
        if (match == null) match = plugin.duels().spectatedDuel(p.getUniqueId());
        boolean floating = plugin.aboveTags() != null && plugin.aboveTags().above();
        boolean needTeams = !floating || (match != null && match.mode == DuelManager.Mode.PARTY);
        if (needTeams && plugin.getConfig().getBoolean("tags.teams", true)) { // also with TAB
            try {
                tagPlayers(board, match);
            } catch (RuntimeException e) {
                plugin.getLogger().warning("Tier tags failed: " + e);
            }
        }

        List<Component> practiceLines = match == null ? plugin.practice().sidebar(p) : null;
        List<Component> lines = practiceLines != null ? new ArrayList<>(practiceLines) : match != null ? duelLines(p, match, t) : new ArrayList<>(List.of(
                Component.text(" "),
                t.line("tier", dev.mintpvp.util.Tier.overallLabel(s.score())),
                t.line("kills", String.valueOf(s.kills)),
                t.line("deaths", String.valueOf(s.deaths)),
                t.line("k/d", String.format(Locale.ROOT, "%.2f", s.kd())),
                t.line("streak", String.valueOf(s.streak)),
                t.line("best", String.valueOf(s.bestStreak)),
                Component.text("  "),
                t.text("online: ", t.secondary())
                        .append(Component.text(String.valueOf(Bukkit.getOnlinePlayers().size()), t.accent()))
        ));
        int score = lines.size();
        List<Component> shown = sent.computeIfAbsent(p.getUniqueId(), k -> new ArrayList<>());
        boolean resized = shown.size() != lines.size();
        for (int i = 0; i < lines.size(); i++, score--) {
            if (!resized && lines.get(i).equals(shown.get(i))) continue;
            var line = obj.getScore("§" + Integer.toHexString(i));
            line.customName(lines.get(i));
            line.setScore(score);
        }
        shown.clear();
        shown.addAll(lines);
        int prev = lineCount.getOrDefault(p.getUniqueId(), 0);
        for (int i = lines.size(); i < prev; i++) board.resetScores("§" + Integer.toHexString(i));
        lineCount.put(p.getUniqueId(), lines.size());
        if (p.getScoreboard() != board) p.setScoreboard(board);
    }
}
