package dev.mintpvp.practice;

import org.bukkit.configuration.ConfigurationSection;

/** one player's remembered practice settings */
public final class PracticePrefs {

    public static final long[] TIMES = {1000, 6000, 12500, 18000};
    public static final String[] TIME_NAMES = {"morning", "noon", "sunset", "night"};

    public String kit;
    public BotConfig template = new BotConfig();
    public int time = 1;
    public boolean rain;
    public boolean hitSound = true;
    public boolean damageText = true;
    public boolean hitParticles = true;
    public boolean botSwing;
    public boolean autoRefill = true;
    public boolean breakOwn;
    public boolean menuHotkey = true;
    public boolean botNames = true;

    public void save(ConfigurationSection s) {
        s.set("kit", kit);
        template.save(s.createSection("bot"));
        s.set("time", time);
        s.set("rain", rain);
        s.set("hit-sound", hitSound);
        s.set("damage-text", damageText);
        s.set("hit-particles", hitParticles);
        s.set("bot-swing", botSwing);
        s.set("auto-refill", autoRefill);
        s.set("break-own", breakOwn);
        s.set("menu-hotkey", menuHotkey);
        s.set("bot-names", botNames);
    }

    public static PracticePrefs load(ConfigurationSection s) {
        PracticePrefs p = new PracticePrefs();
        if (s == null) return p;
        p.kit = s.getString("kit");
        p.template = BotConfig.load(s.getConfigurationSection("bot"));
        p.time = Math.max(0, Math.min(TIMES.length - 1, s.getInt("time", 1)));
        p.rain = s.getBoolean("rain", false);
        p.hitSound = s.getBoolean("hit-sound", true);
        p.damageText = s.getBoolean("damage-text", true);
        p.hitParticles = s.getBoolean("hit-particles", true);
        p.botSwing = s.getBoolean("bot-swing", false);
        p.autoRefill = s.getBoolean("auto-refill", true);
        p.breakOwn = s.getBoolean("break-own", false);
        p.menuHotkey = s.getBoolean("menu-hotkey", true);
        p.botNames = s.getBoolean("bot-names", true);
        return p;
    }
}
