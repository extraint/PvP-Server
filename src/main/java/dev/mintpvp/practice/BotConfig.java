package dev.mintpvp.practice;

import org.bukkit.configuration.ConfigurationSection;

import java.util.Locale;

/** settings of one practice bot */
public final class BotConfig {

    public enum Move {
        STAND("stand still", "holds its spot and walks back after a hit"),
        FREE("free", "stays wherever it ends up - move it yourself"),
        FOLLOW("follow", "walks up to you and keeps its distance"),
        STRAFE("strafe", "circles around you and changes direction");

        public final String label;
        public final String note;

        Move(String label, String note) {
            this.label = label;
            this.note = note;
        }

        public Move next(int step) {
            Move[] all = values();
            return all[Math.floorMod(ordinal() + step, all.length)];
        }
    }

    public ArmorPreset armor = ArmorPreset.NETHERITE;
    public Move move = Move.STAND;
    public boolean shield;
    /** quick shield recovery */
    public boolean quickShield;
    /** skin owner, null = own */
    public String skin;
    public double distance = 3.0;
    /** sword reach, 0 = never hits */
    public double reach;

    public static final double[] REACHES = {0, 3.0, 2.8, 2.5};

    public BotConfig copy() {
        BotConfig c = new BotConfig();
        c.armor = armor;
        c.move = move;
        c.shield = shield;
        c.quickShield = quickShield;
        c.skin = skin;
        c.distance = distance;
        c.reach = reach;
        return c;
    }

    public void save(ConfigurationSection s) {
        s.set("armor", armor.name());
        s.set("move", move.name());
        s.set("shield", shield);
        s.set("quick-shield", quickShield);
        s.set("skin", skin);
        s.set("distance", distance);
        s.set("reach", reach);
    }

    public static BotConfig load(ConfigurationSection s) {
        BotConfig c = new BotConfig();
        if (s == null) return c;
        c.armor = pick(ArmorPreset.class, s.getString("armor"), c.armor);
        c.move = pick(Move.class, s.getString("move"), c.move);
        c.shield = s.getBoolean("shield", false);
        c.quickShield = s.getBoolean("quick-shield", false);
        c.skin = s.getString("skin");
        c.distance = Math.max(2.0, Math.min(8.0, s.getDouble("distance", 3.0)));
        c.reach = s.getDouble("reach", 0);
        return c;
    }

    static <E extends Enum<E>> E pick(Class<E> type, String name, E fallback) {
        if (name == null) return fallback;
        try {
            return Enum.valueOf(type, name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }
}
