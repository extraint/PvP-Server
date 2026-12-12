package dev.mintpvp.practice;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** one player's practice plot */
public final class PracticeSession {

    public static final int MAX_BOTS = 3;

    public final Player player;
    public final int slot;
    public final int cx;
    public final int cz;
    public final World world;
    public final PracticePrefs prefs;
    public final PracticeStats stats = new PracticeStats();
    public final List<PracticeBot> bots = new ArrayList<>();
    public int selected;
    /** original blocks of changes */
    private final Map<Long, BlockData> changes = new HashMap<>();

    PracticeSession(Player player, int slot, World world, PracticePrefs prefs) {
        this.player = player;
        this.slot = slot;
        this.world = world;
        this.cx = PracticeWorld.centerX(slot);
        this.cz = 0;
        this.prefs = prefs;
    }

    public Location spawn() {
        return new Location(world, cx + 0.5, PracticeWorld.SURFACE + 1, cz + 12.5, 180f, 0f);
    }

    public Location botSpawn(int index) {
        double dx = index == 0 ? 0 : index == 1 ? -3 : 3;
        return new Location(world, cx + 0.5 + dx, PracticeWorld.SURFACE + 1, cz + 5.5, 0f, 0f);
    }

    public boolean inPlot(int x, int z) {
        int half = PracticeWorld.SIZE / 2;
        return x >= cx - half && x < cx + half && z >= cz - half && z < cz + half;
    }

    public boolean inPlot(Location l) {
        return l.getWorld() == world && inPlot(l.getBlockX(), l.getBlockZ());
    }

    public PracticeBot selectedBot() {
        if (bots.isEmpty()) return null;
        selected = Math.max(0, Math.min(selected, bots.size() - 1));
        return bots.get(selected);
    }

    public PracticeBot botAt(int index) {
        return index >= 0 && index < bots.size() ? bots.get(index) : null;
    }

    // block change log

    static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (y & 0xFFF) << 26) | (z & 0x3FFFFFF);
    }

    public void record(int x, int y, int z, BlockData original) {
        changes.putIfAbsent(key(x, y, z), original);
    }

    public void record(org.bukkit.block.Block b) {
        record(b.getX(), b.getY(), b.getZ(), b.getBlockData());
    }

    public boolean placedHere(int x, int y, int z) {
        BlockData o = changes.get(key(x, y, z));
        return o != null && o.getMaterial().isAir();
    }

    public int changeCount() {
        return changes.size();
    }

    /** put every changed block back */
    void restore() {
        for (var e : changes.entrySet()) {
            long k = e.getKey();
            int x = (int) (k >> 38), y = (int) ((k << 26) >> 52), z = (int) ((k << 38) >> 38);
            world.getBlockAt(x, y, z).setBlockData(e.getValue(), false);
        }
        changes.clear();
    }
}
