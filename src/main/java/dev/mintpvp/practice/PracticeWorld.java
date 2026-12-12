package dev.mintpvp.practice;

import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;

import java.util.List;
import java.util.Random;

/** flat world with real depth */
public final class PracticeWorld extends ChunkGenerator {

    public static final String NAME = "mint_practice";
    /** grass height */
    public static final int SURFACE = 35;
    public static final int SIZE = 150;
    public static final int SPACING = 512;
    public static final int BASE_X = 20000;

    public static int centerX(int slot) {
        return BASE_X + slot * SPACING;
    }

    public static int slotOf(int x) {
        int s = Math.floorDiv(x - BASE_X + SPACING / 2, SPACING);
        return s;
    }

    /** create the world */
    public static World create() {
        World w = new WorldCreator(NAME).generator(new PracticeWorld()).environment(World.Environment.NORMAL)
                .generateStructures(false).createWorld();
        if (w == null) return null;
        w.setAutoSave(false);
        w.setGameRule(GameRules.SPAWN_MOBS, false);
        w.setGameRule(GameRules.ADVANCE_TIME, false);
        w.setGameRule(GameRules.ADVANCE_WEATHER, false);
        w.setGameRule(GameRules.KEEP_INVENTORY, true);
        w.setGameRule(GameRules.IMMEDIATE_RESPAWN, true);
        w.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        w.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
        w.setGameRule(GameRules.SHOW_DEATH_MESSAGES, false);
        w.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        w.setGameRule(GameRules.MOB_GRIEFING, false);
        w.setTime(6000);
        w.setStorm(false);
        w.setThundering(false);
        w.setSpawnFlags(false, false);
        return w;
    }

    @Override
    public void generateNoise(WorldInfo info, Random random, int chunkX, int chunkZ, ChunkData data) {
        int minY = data.getMinHeight();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int wx = (chunkX << 4) + lx, wz = (chunkZ << 4) + lz;
                for (int y = minY; y < SURFACE; y++) {
                    data.setBlock(lx, y, lz, layer(wx, y, wz, minY));
                }
                data.setBlock(lx, SURFACE, lz, Material.GRASS_BLOCK);
            }
        }
    }

    /** natural layering */
    private static Material layer(int x, int y, int z, int minY) {
        int rel = y - minY; // 0 at the bottom
        if (rel < 5) {
            double keep = 1.0 - rel * 0.22; // bedrock thins out going up
            return hash(x, y, z, 11) < keep ? Material.BEDROCK : Material.DEEPSLATE;
        }
        if (y < 0) return Material.DEEPSLATE;
        if (y < 8) return hash(x, y, z, 17) < (8 - y) / 8.0 ? Material.DEEPSLATE : Material.STONE;
        if (y < SURFACE - 3) {
            double r = hash(x, y, z, 23);
            return r < 0.012 ? Material.ANDESITE : r < 0.022 ? Material.DIORITE : Material.STONE;
        }
        return Material.DIRT;
    }

    private static double hash(int x, int y, int z, int s) {
        int h = x * 374761393 + y * 668265263 + z * 2147483647 + s * 982451653;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (double) 0x1000000;
    }

    @Override
    public BiomeProvider getDefaultBiomeProvider(WorldInfo info) {
        return new BiomeProvider() {
            @Override
            public Biome getBiome(WorldInfo w, int x, int y, int z) {
                return Biome.PLAINS;
            }

            @Override
            public List<Biome> getBiomes(WorldInfo w) {
                return List.of(Biome.PLAINS);
            }
        };
    }

    @Override
    public Location getFixedSpawnLocation(World world, Random random) {
        return new Location(world, BASE_X + 0.5, SURFACE + 1, 0.5);
    }
}
