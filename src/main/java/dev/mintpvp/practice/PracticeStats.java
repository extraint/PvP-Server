package dev.mintpvp.practice;

import java.util.ArrayDeque;

/** practice hit numbers */
public final class PracticeStats {

    public int hits;
    public int combo;
    public int bestCombo;
    public int crits;
    public int blocked;
    public double damage;
    public double lastDamage;
    public long lastHit;
    private final ArrayDeque<double[]> window = new ArrayDeque<>();

    /** a hit lands */
    public int hit(double dmg, boolean crit, boolean wasBlocked, long now, long comboWindowMs) {
        combo = (lastHit != 0 && now - lastHit <= comboWindowMs) ? combo + 1 : 1;
        bestCombo = Math.max(bestCombo, combo);
        hits++;
        if (crit) crits++;
        if (wasBlocked) blocked++;
        damage += dmg;
        lastDamage = dmg;
        lastHit = now;
        window.addLast(new double[] {now, dmg});
        return combo;
    }

    /** combo expiry */
    public void expire(long now, long comboWindowMs) {
        if (combo > 0 && lastHit != 0 && now - lastHit > comboWindowMs) combo = 0;
        while (!window.isEmpty() && now - window.peekFirst()[0] > 5000) window.removeFirst();
    }

    /** damage per second */
    public double dps(long now) {
        double sum = 0;
        for (double[] w : window) if (now - w[0] <= 5000) sum += w[1];
        return sum / 5.0;
    }

    public double average() {
        return hits == 0 ? 0 : damage / hits;
    }

    public int critPercent() {
        return hits == 0 ? 0 : (int) Math.round(100.0 * crits / hits);
    }

    public void reset() {
        hits = combo = bestCombo = crits = blocked = 0;
        damage = lastDamage = 0;
        lastHit = 0;
        window.clear();
    }
}
