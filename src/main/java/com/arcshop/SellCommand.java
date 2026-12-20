package com.arcshop;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** /sell: окно продажи из любого места. Выключено по умолчанию (commands.sell: false), вместо него есть предмет «Переносной скупщик». */
public class SellCommand implements CommandExecutor {

    private final ArcShop plugin;

    public SellCommand(ArcShop plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage(plugin.text("command.player-only"));
            return true;
        }
        if (!plugin.getConfig().getBoolean("sell.enabled", false) || !plugin.getConfig().getBoolean("commands.sell", false)) {
            plugin.send(p, "command-disabled");
            return true;
        }
        if (!p.hasPermission("arcshop.sell")) {
            plugin.send(p, "no-permission");
            return true;
        }
        if (!plugin.sellGui().inSellZone(p)) return true;
        plugin.sellGui().open(p);
        return true;
    }
}
