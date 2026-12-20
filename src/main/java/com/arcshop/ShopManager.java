package com.arcshop;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

public class ShopManager {

    private final ArcShop plugin;
    private final File file;
    private final Map<String, Category> categories = new LinkedHashMap<>();

    public ShopManager(ArcShop plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "shop.yml");
    }

    public Map<String, Category> categories() { return categories; }

    public Category get(String id) { return categories.get(id.toLowerCase()); }

    public java.util.List<ShopItem> allItems() {
        java.util.List<ShopItem> out = new java.util.ArrayList<>();
        for (Category c : categories.values()) out.addAll(c.items);
        return out;
    }

    public void load() {
        boolean needSave = false;
        categories.clear();
        if (!file.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection cats = yml.getConfigurationSection("categories");
        if (cats == null) {
            if (file.length() > 0 && !yml.contains("categories")) backup("file could not be read or has no categories");
            return;
        }
        int skipped = 0;
        for (String id : cats.getKeys(false)) {
            ConfigurationSection cs = cats.getConfigurationSection(id);
            if (cs == null) continue;
            ItemStack icon = cs.getItemStack("icon");
            if (icon == null) icon = new ItemStack(Material.CHEST);
            Category c = new Category(id, cs.getString("name", id), icon);
            c.slot = cs.getInt("slot", -1);
            ConfigurationSection items = cs.getConfigurationSection("items");
            if (items != null) {
                for (String key : items.getKeys(false)) {
                    ConfigurationSection is = items.getConfigurationSection(key);
                    if (is == null) continue;
                    ItemStack it = is.getItemStack("item");
                    if (it == null || it.getType().isAir()) {
                        plugin.getLogger().warning("Skipped item " + id + "/" + key + " (mod removed?)");
                        skipped++;
                        continue;
                    }
                    ShopItem si = new ShopItem(it, price(is.getDouble("buy", -1)), price(is.getDouble("sell", -1)));
                    String sid = is.getString("id");
                    if (sid != null && !sid.isBlank()) si.id = sid; else needSave = true;
                    si.dynamic = is.getBoolean("dynamic", true);
                    si.target = is.getInt("target", -1);
                    c.items.add(si);
                }
            }
            categories.put(id.toLowerCase(), c);
        }
        if (skipped > 0) backup("items not loaded: " + skipped);
        if (needSave) save();
    }

    /** Копия shop.yml: следующее сохранение запишет только то, что удалось прочитать. */
    private void backup(String reason) {
        File copy = new File(plugin.getDataFolder(), "shop.yml.bak-" + System.currentTimeMillis());
        try {
            java.nio.file.Files.copy(file.toPath(), copy.toPath());
            plugin.getLogger().warning("Backup created: " + copy.getName() + " (" + reason + ")");
        } catch (IOException e) {
            plugin.getLogger().severe("Could not create shop.yml backup: " + e.getMessage());
        }
    }

    private static double price(double v) { return Double.isFinite(v) ? v : -1; }

    public void save() {
        YamlConfiguration yml = new YamlConfiguration();
        for (Category c : categories.values()) {
            String base = "categories." + c.id;
            yml.set(base + ".name", c.name);
            yml.set(base + ".icon", c.icon);
            yml.set(base + ".slot", c.slot);
            int i = 0;
            for (ShopItem si : c.items) {
                String p = base + ".items." + (i++);
                yml.set(p + ".item", si.item);
                yml.set(p + ".buy", si.buy);
                yml.set(p + ".sell", si.sell);
                yml.set(p + ".id", si.id);
                yml.set(p + ".dynamic", si.dynamic);
                yml.set(p + ".target", si.target);
            }
        }
        try {
            plugin.getDataFolder().mkdirs();
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save shop.yml: " + e.getMessage());
        }
    }
}
