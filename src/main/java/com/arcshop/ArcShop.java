package com.arcshop;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

public class ArcShop extends JavaPlugin {

    private ShopManager shop;
    private VaultEconomy economy;
    private ShopGui gui;
    private NpcManager npcs;
    private MarketManager market;
    private SellGui sellGui;
    private ZoneManager zones;
    private Lang lang;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        lang = new Lang(this);
        economy = new VaultEconomy();
        shop = new ShopManager(this);
        shop.load();
        zones = new ZoneManager(this);
        zones.load();
        market = new MarketManager(this);
        market.load();
        market.tick(); // догнать «потребление» за время, пока сервер был выключен
        gui = new ShopGui(this);
        Bukkit.getPluginManager().registerEvents(gui, this);
        sellGui = new SellGui(this);
        Bukkit.getPluginManager().registerEvents(sellGui, this);
        npcs = new NpcManager(this);
        Bukkit.getPluginManager().registerEvents(npcs, this);

        Bukkit.getScheduler().runTaskTimer(this, () -> market.tick(), 1200L, 1200L);
        ShopCommand shopCommand = new ShopCommand(this);
        getCommand("shop").setExecutor(shopCommand);
        getCommand("shop").setTabCompleter(shopCommand);
        PricesCommand pricesCommand = new PricesCommand(this);
        getCommand("prices").setExecutor(pricesCommand);
        getCommand("prices").setTabCompleter(pricesCommand);
        getCommand("sell").setExecutor(new SellCommand(this));
        AdminCommand admin = new AdminCommand(this);
        getCommand("shopadmin").setExecutor(admin);
        getCommand("shopadmin").setTabCompleter(admin);

        // Сервисы Vault регистрируются после загрузки всех плагинов
        Bukkit.getScheduler().runTask(this, () -> {
            if (!economy.setup()) {
                getLogger().warning("Vault/EssentialsX economy not found - purchases will not work!");
            } else {
                getLogger().info("Economy connected via Vault.");
            }
        });
    }

    @Override
    public void onDisable() {
        if (sellGui != null) sellGui.closeAll();
        if (market != null) market.save();
    }

    public ShopManager shop() { return shop; }
    public VaultEconomy economy() { return economy; }
    public ShopGui gui() { return gui; }
    public NpcManager npcs() { return npcs; }
    public MarketManager market() { return market; }
    public SellGui sellGui() { return sellGui; }
    public ZoneManager zones() { return zones; }

    public String color(String s) {
        return ChatColor.translateAlternateColorCodes('&', s == null ? "" : s);
    }

    /** Сообщение из lang/*.yml (messages.<key>) с заменой {ключ} -> значение; args попарно: ключ, значение. */
    public String msg(String key, String... args) {
        String s = lang.t("messages." + key, key, args);
        return color(lang.t("messages.prefix", "") + s);
    }

    public String text(String path, String... args) {
        return textd(path, path, args);
    }

    /** Текст из lang/*.yml с запасным значением, если ключа нет. */
    public String textd(String path, String def, String... args) {
        // §r в начале снимает курсив, который Minecraft ставит названиям и описанию предметов по умолчанию
        return ChatColor.RESET + lang.t(path, def, args);
    }

    /** Сообщение с запасным текстом, если ключа нет. */
    public void sendd(CommandSender to, String key, String def, String... args) {
        String s = lang.t("messages." + key, def, args);
        to.sendMessage(color(lang.t("messages.prefix", "") + s));
    }

    public void reloadLang() { lang.reload(); }

    public String langPrefix() { return lang.t("messages.prefix", ""); }

    public String langMessage(String key, String def, String... args) {
        return lang.t("messages." + key, def, args);
    }

    public void send(CommandSender to, String key, String... args) {
        to.sendMessage(msg(key, args));
    }
}
