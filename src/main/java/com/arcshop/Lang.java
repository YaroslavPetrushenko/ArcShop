package com.arcshop;

import org.bukkit.ChatColor;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Language bundles: bundled lang/en.yml and lang/ru.yml, optional override plugins/ArcShop/lang/<id>.yml. */
public final class Lang {

    private final ArcShop plugin;
    private String id = "en";
    private YamlConfiguration yml = new YamlConfiguration();

    public Lang(ArcShop plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        String s = plugin.getConfig().getString("language", "en");
        s = s == null ? "en" : s.trim().toLowerCase(Locale.ROOT);
        id = s.equals("ru") ? "ru" : "en";
        yml = new YamlConfiguration();
        loadResource("en");
        if (id.equals("ru")) loadResource("ru");
        File ext = new File(plugin.getDataFolder(), "lang/" + id + ".yml");
        if (ext.isFile()) {
            try {
                YamlConfiguration y = YamlConfiguration.loadConfiguration(ext);
                for (String k : y.getKeys(true)) {
                    if (y.isString(k)) yml.set(k, y.getString(k));
                }
            } catch (Exception e) {
                plugin.getLogger().warning("Could not load lang/" + id + ".yml: " + e.getMessage());
            }
        }
    }

    private void loadResource(String name) {
        try (InputStream in = plugin.getResource("lang/" + name + ".yml")) {
            if (in == null) return;
            YamlConfiguration y = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String k : y.getKeys(true)) {
                if (y.isString(k)) yml.set(k, y.getString(k));
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Could not read lang/" + name + ".yml: " + e.getMessage());
        }
    }

    public String t(String key, String def, String... args) {
        String s = yml.getString(key, def);
        for (int i = 0; i + 1 < args.length; i += 2) s = s.replace("{" + args[i] + "}", args[i + 1]);
        return ChatColor.translateAlternateColorCodes('&', s);
    }
}
