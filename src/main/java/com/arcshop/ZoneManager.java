package com.arcshop;

import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Зоны продажи (спавн, аэродром): внутри них работает окно продажи (предмет «Переносной скупщик» и /sell). Расстояние считается по горизонтали. */
public class ZoneManager {

    public static class Zone {
        public final String world;
        public final double x, z;
        public final int radius;

        Zone(String world, double x, double z, int radius) {
            this.world = world;
            this.x = x;
            this.z = z;
            this.radius = radius;
        }
    }

    private final ArcShop plugin;
    private final File file;
    private final List<Zone> zones = new ArrayList<>();

    public ZoneManager(ArcShop plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "zones.yml");
    }

    public List<Zone> zones() { return zones; }

    public void add(Location loc, int radius) {
        zones.add(new Zone(loc.getWorld().getName(), loc.getX(), loc.getZ(), radius));
        save();
    }

    public boolean remove(int index) {
        if (index < 0 || index >= zones.size()) return false;
        zones.remove(index);
        save();
        return true;
    }

    public boolean contains(Location loc) {
        if (loc.getWorld() == null) return false;
        for (Zone z : zones) {
            if (!z.world.equals(loc.getWorld().getName())) continue;
            double dx = loc.getX() - z.x, dz = loc.getZ() - z.z;
            if (dx * dx + dz * dz <= (double) z.radius * z.radius) return true;
        }
        return false;
    }

    public void load() {
        zones.clear();
        if (!file.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = yml.getConfigurationSection("zones");
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            ConfigurationSection z = sec.getConfigurationSection(key);
            if (z == null) continue;
            zones.add(new Zone(z.getString("world", "world"), z.getDouble("x"), z.getDouble("z"), z.getInt("radius", 100)));
        }
    }

    private void save() {
        YamlConfiguration yml = new YamlConfiguration();
        int i = 0;
        for (Zone z : zones) {
            String p = "zones." + (i++);
            yml.set(p + ".world", z.world);
            yml.set(p + ".x", z.x);
            yml.set(p + ".z", z.z);
            yml.set(p + ".radius", z.radius);
        }
        try {
            plugin.getDataFolder().mkdirs();
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save zones.yml: " + e.getMessage());
        }
    }
}
