package com.arcshop;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

public class ShopCommand implements CommandExecutor, TabCompleter {

    private final ArcShop plugin;

    public ShopCommand(ArcShop plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage(plugin.text("command.player-only"));
            return true;
        }
        // commands.shop: false в config.yml отключает /shop для игроков (для всех; NPC и /sa open продолжают работать)
        if (!plugin.getConfig().getBoolean("commands.shop", true)) {
            plugin.send(p, "command-disabled");
            return true;
        }
        if (!p.hasPermission("arcshop.use")) {
            plugin.send(p, "no-permission");
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("search")) {
            if (args.length < 2) {
                plugin.send(p, "search-usage", "command", "/" + label + " search");
                return true;
            }
            plugin.gui().openSearch(p, String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)), 0, false);
            return true;
        }
        plugin.gui().openMain(p);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return "search".startsWith(prefix) ? List.of("search") : List.of();
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("search")) {
            return plugin.gui().suggestQueries(args[args.length - 1]);
        }
        return List.of();
    }
}
