package com.arcshop;

import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class AdminCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBS = List.of(
            "createcategory", "deletecategory", "renamecategory", "seticon", "seticonid", "setslot", "npc", "settarget", "setdynamic", "resetmarket", "open", "prices", "givesell", "zone", "inspect",
            "additem", "additemid", "removeitem", "setprice", "list", "reload", "help");
    private final ArcShop plugin;

    public AdminCommand(ArcShop plugin) {
        this.plugin = plugin;
    }

    private void say(CommandSender s, String text) {
        s.sendMessage(plugin.color("&8[&bShop&8] &r" + text));
    }

    private void msg(CommandSender s, String key, String... args) {
        say(s, plugin.textd("admin." + key, key, args));
    }

    private void help(CommandSender s) {
        for (String line : plugin.textd("admin.help", "&e/shopadmin help").split("\n")) say(s, line);
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!s.hasPermission("arcshop.admin")) {
            plugin.send(s, "no-permission");
            return true;
        }
        if (a.length == 0 || a[0].equalsIgnoreCase("help")) { help(s); return true; }
        ShopManager shop = plugin.shop();
        String sub = a[0].toLowerCase(Locale.ROOT);

        switch (sub) {
            case "reload" -> {
                plugin.reloadConfig();
                plugin.reloadLang();
                shop.load();
                plugin.zones().load();
                msg(s, "reloaded", "count", String.valueOf(shop.categories().size()));
            }
            case "list" -> {
                if (a.length < 2) {
                    if (shop.categories().isEmpty()) msg(s, "no-categories");
                    for (Category c : shop.categories().values())
                        msg(s, "category-line", "id", c.id, "name", plugin.color(c.name),
                                "items", String.valueOf(c.items.size()), "slot", c.slot < 0 ? "auto" : String.valueOf(c.slot + 1));
                } else {
                    Category c = cat(s, a[1]);
                    if (c == null) return true;
                    int i = 1;
                    for (ShopItem si : c.items) {
                        String dyn = plugin.market().isDynamic(si)
                                ? plugin.textd("admin.item-dynamic", " &8(x{mult}, target {target})",
                                "mult", String.format(Locale.US, "%.2f", plugin.market().multiplier(si)),
                                "target", String.valueOf((int) plugin.market().target(si)))
                                : plugin.textd("admin.item-fixed", " &8(fixed)");
                        msg(s, "item-line", "num", String.valueOf(i++), "material", si.item.getType().name(),
                                "buy", fmt(si.buy), "sell", fmt(si.sell), "dynamic", dyn);
                    }
                    if (c.items.isEmpty()) msg(s, "empty");
                }
            }
            case "createcategory" -> {
                if (a.length < 3) { msg(s, "usage-createcategory"); return true; }
                String id = a[1].toLowerCase(Locale.ROOT);
                if (!id.matches("[a-z0-9_\\\\-]+")) { msg(s, "invalid-id"); return true; }
                if (shop.get(id) != null) { msg(s, "category-exists"); return true; }
                ItemStack icon = new ItemStack(Material.CHEST);
                if (s instanceof Player p && !p.getInventory().getItemInMainHand().getType().isAir()) {
                    icon = p.getInventory().getItemInMainHand().clone();
                    icon.setAmount(1);
                }
                shop.categories().put(id, new Category(id, join(a, 2), icon));
                shop.save();
                msg(s, "category-created", "id", id);
            }
            case "deletecategory" -> {
                if (a.length < 2) { msg(s, "usage-deletecategory"); return true; }
                Category c = cat(s, a[1]);
                if (c == null) return true;
                shop.categories().remove(c.id.toLowerCase(Locale.ROOT));
                shop.save();
                msg(s, "deleted");
            }
            case "renamecategory" -> {
                if (a.length < 3) { msg(s, "usage-renamecategory"); return true; }
                Category c = cat(s, a[1]);
                if (c == null) return true;
                c.name = join(a, 2);
                shop.save();
                msg(s, "renamed");
            }
            case "seticon" -> {
                if (a.length < 2) { msg(s, "usage-seticon"); return true; }
                Category c = cat(s, a[1]);
                if (c == null) return true;
                ItemStack hand = held(s);
                if (hand == null) return true;
                c.icon = hand;
                shop.save();
                msg(s, "icon-updated");
            }
            case "seticonid" -> {
                if (a.length < 3) { msg(s, "usage-seticonid"); return true; }
                Category c = cat(s, a[1]);
                if (c == null) return true;
                Material m = Material.matchMaterial(a[2]);
                if (m == null) m = Material.matchMaterial(a[2].replace(':', '_').toUpperCase(Locale.ROOT));
                if (m == null || m.isAir()) { msg(s, "item-not-found", "value", a[2]); return true; }
                c.icon = new ItemStack(m);
                shop.save();
                msg(s, "icon-updated");
            }
            case "setslot" -> {
                if (a.length < 3) { msg(s, "usage-setslot"); return true; }
                Category c = cat(s, a[1]);
                if (c == null) return true;
                int rows = Math.max(1, Math.min(6, plugin.getConfig().getInt("gui.main-rows", 6)));
                int slot;
                try {
                    if (a[2].equalsIgnoreCase("auto")) slot = -1;
                    else if (a.length >= 4) slot = (Integer.parseInt(a[2]) - 1) * 9 + (Integer.parseInt(a[3]) - 1);
                    else slot = Integer.parseInt(a[2]) - 1;
                } catch (NumberFormatException e) { msg(s, "numbers-required"); return true; }
                if (slot < -1 || slot >= rows * 9 || (a.length >= 4 && Integer.parseInt(a[3]) > 9)) {
                    msg(s, "outside-menu", "rows", String.valueOf(rows), "slots", String.valueOf(rows * 9));
                    return true;
                }
                for (Category o : shop.categories().values()) {
                    if (o != c && slot >= 0 && o.slot == slot) { msg(s, "slot-occupied", "id", o.id); return true; }
                }
                c.slot = slot;
                shop.save();
                if (slot < 0) msg(s, "slot-auto");
                else msg(s, "slot-set", "slot", String.valueOf(slot + 1), "row", String.valueOf(slot / 9 + 1), "col", String.valueOf(slot % 9 + 1));
            }
            case "npc" -> {
                if (!(s instanceof Player p)) { msg(s, "player-only"); return true; }
                NpcManager npcs = plugin.npcs();
                String act = a.length > 1 ? a[1].toLowerCase(Locale.ROOT) : "";
                switch (act) {
                    case "create" -> {
                        String kind = a.length > 2 ? a[2].toLowerCase(Locale.ROOT) : "villager";
                        if (!kind.equals("villager") && !kind.equals("trader")) { msg(s, "usage-npc-create"); return true; }
                        String name = a.length > 3 ? join(a, 3) : plugin.textd("npc.default-name", "&aBuyer");
                        org.bukkit.Location loc = p.getLocation();
                        loc.setPitch(0);
                        loc.setYaw(loc.getYaw() + 180f);
                        npcs.create(loc, name, kind.equals("trader"));
                        msg(s, "npc-created");
                    }
                    case "move" -> {
                        Entity looked = p.getTargetEntity(30);
                        var v = looked instanceof org.bukkit.entity.LivingEntity le && npcs.isNpc(le) ? le : npcs.nearest(p, 5);
                        if (v == null) { msg(s, "npc-look-or-come"); return true; }
                        org.bukkit.Location loc = p.getLocation();
                        loc.setPitch(0);
                        loc.setYaw(loc.getYaw() + 180f);
                        v.teleport(loc);
                        msg(s, "npc-moved");
                    }
                    case "remove" -> {
                        var v = npcs.nearest(p, 5);
                        if (v == null) { msg(s, "npc-not-found-5"); return true; }
                        v.remove();
                        msg(s, "npc-removed");
                    }
                    case "rename" -> {
                        if (a.length < 3) { msg(s, "usage-npc-rename"); return true; }
                        var v = npcs.nearest(p, 5);
                        if (v == null) { msg(s, "npc-not-found"); return true; }
                        v.setCustomName(plugin.color(join(a, 2)));
                        msg(s, "npc-renamed");
                    }
                    case "profession", "biome" -> {
                        if (a.length < 3) { msg(s, "usage-npc-value", "action", act); return true; }
                        var v = npcs.nearest(p, 5);
                        if (v == null) { msg(s, "npc-not-found"); return true; }
                        if (!(v instanceof org.bukkit.entity.Villager vil)) { msg(s, "npc-not-villager"); return true; }
                        boolean ok = act.equals("profession") ? npcs.setProfession(vil, a[2]) : npcs.setBiome(vil, a[2]);
                        if (ok) msg(s, "done"); else msg(s, "no-such-value");
                    }
                    default -> msg(s, "usage-npc");
                }
            }
            case "additem" -> {
                if (a.length < 3) { msg(s, "usage-additem"); return true; }
                Category c = cat(s, a[1]);
                if (c == null) return true;
                ItemStack hand = held(s);
                if (hand == null) return true;
                Double buy = num(s, a[2]);
                Double sell = a.length > 3 ? num(s, a[3]) : Double.valueOf(-1);
                if (buy == null || sell == null) return true;
                c.items.add(new ShopItem(hand, buy, sell));
                shop.save();
                msg(s, "added-to", "id", c.id, "count", String.valueOf(c.items.size()));
                warnPrices(s, buy, sell);
            }
            case "additemid" -> {
                if (a.length < 4) { msg(s, "usage-additemid"); return true; }
                Category c = cat(s, a[1]);
                if (c == null) return true;
                Material m = Material.matchMaterial(a[2]);
                if (m == null) m = Material.matchMaterial(a[2].replace(':', '_').toUpperCase(Locale.ROOT));
                if (m == null || m.isAir()) {
                    msg(s, "item-not-found-nbt", "value", a[2]);
                    return true;
                }
                Double buy = num(s, a[3]);
                Double sell = a.length > 4 ? num(s, a[4]) : Double.valueOf(-1);
                if (buy == null || sell == null) return true;
                c.items.add(new ShopItem(new ItemStack(m), buy, sell));
                shop.save();
                msg(s, "added", "item", m.name(), "count", String.valueOf(c.items.size()));
                warnPrices(s, buy, sell);
            }
            case "setprice" -> {
                if (a.length < 4) { msg(s, "usage-setprice"); return true; }
                ShopItem si = item(s, a[1], a[2]);
                if (si == null) return true;
                Double buy = num(s, a[3]);
                Double sell = a.length > 4 ? num(s, a[4]) : Double.valueOf(si.sell);
                if (buy == null || sell == null) return true;
                si.buy = buy;
                si.sell = sell;
                shop.save();
                msg(s, "prices-updated");
                warnPrices(s, buy, sell);
            }
            case "setdynamic" -> {
                if (a.length < 4) { msg(s, "usage-setdynamic"); return true; }
                ShopItem si = item(s, a[1], a[2]);
                if (si == null) return true;
                si.dynamic = a[3].equalsIgnoreCase("true") || a[3].equalsIgnoreCase("on") || a[3].equalsIgnoreCase("да");
                shop.save();
                msg(s, si.dynamic ? "dynamic-enabled" : "price-fixed");
            }
            case "settarget" -> {
                if (a.length < 4) { msg(s, "usage-settarget"); return true; }
                ShopItem si = item(s, a[1], a[2]);
                if (si == null) return true;
                if (a[3].equalsIgnoreCase("auto")) {
                    si.target = -1;
                } else {
                    try { si.target = Math.max(1, Integer.parseInt(a[3])); }
                    catch (NumberFormatException e) { msg(s, "int-or-auto"); return true; }
                }
                plugin.market().forget(si.id);
                shop.save();
                msg(s, "target-set", "target", String.valueOf((int) plugin.market().target(si)));
            }
            case "resetmarket" -> {
                if (a.length < 2) {
                    plugin.market().resetAll();
                    msg(s, "all-reset");
                } else {
                    Category c = cat(s, a[1]);
                    if (c == null) return true;
                    plugin.market().reset(c);
                    msg(s, "category-reset", "id", c.id);
                }
                plugin.market().save();
            }
            case "inspect" -> {
                if (!(s instanceof Player p)) { msg(s, "player-only"); return true; }
                var b = p.getTargetBlockExact(6);
                if (b == null) { msg(s, "inspect-target"); return true; }
                var st = b.getState();
                msg(s, "inspect-block", "value", b.getType().name());
                msg(s, "inspect-state", "value", st.getClass().getName());
                boolean holder = st instanceof org.bukkit.inventory.InventoryHolder;
                msg(s, "inspect-container", "value", plugin.text(holder ? "admin.value-yes" : "admin.value-no"));
                if (holder) {
                    var inv = ((org.bukkit.inventory.InventoryHolder) st).getInventory();
                    int items = 0;
                    for (var it : inv.getContents()) if (it != null && !it.getType().isAir()) items++;
                    msg(s, "inspect-slots", "slots", String.valueOf(inv.getSize()), "items", String.valueOf(items));
                }
            }
            case "zone" -> {
                String act = a.length > 1 ? a[1].toLowerCase(Locale.ROOT) : "";
                switch (act) {
                    case "add" -> {
                        if (!(s instanceof Player p)) { msg(s, "player-only"); return true; }
                        int radius;
                        try { radius = a.length > 2 ? Integer.parseInt(a[2]) : 150; }
                        catch (NumberFormatException e) { msg(s, "zone-radius-int"); return true; }
                        if (radius < 5 || radius > 5000) { msg(s, "zone-radius-range"); return true; }
                        plugin.zones().add(p.getLocation(), radius);
                        msg(s, "zone-created", "radius", String.valueOf(radius), "number", String.valueOf(plugin.zones().zones().size()));
                    }
                    case "list" -> {
                        if (plugin.zones().zones().isEmpty()) msg(s, "zones-none");
                        int i = 1;
                        for (var z : plugin.zones().zones()) {
                            msg(s, "zone-line", "num", String.valueOf(i++), "world", z.world,
                                    "x", String.valueOf((int) z.x), "z", String.valueOf((int) z.z), "radius", String.valueOf(z.radius));
                        }
                    }
                    case "remove" -> {
                        try {
                            if (!plugin.zones().remove(Integer.parseInt(a[2]) - 1)) { msg(s, "zone-not-found"); return true; }
                            msg(s, "zone-removed");
                        } catch (RuntimeException e) { msg(s, "usage-zone-remove"); }
                    }
                    default -> msg(s, "usage-zone");
                }
            }
            case "givesell" -> {
                Player target = a.length > 1 ? org.bukkit.Bukkit.getPlayerExact(a[1]) : (s instanceof Player pl ? pl : null);
                if (target == null) { msg(s, "give-need-player"); return true; }
                target.getInventory().addItem(plugin.sellGui().createBox()).values()
                        .forEach(rest -> target.getWorld().dropItemNaturally(target.getLocation(), rest));
                if (!plugin.getConfig().getBoolean("sell.enabled", false)) msg(s, "sell-disabled-warning");
                msg(s, "givesell-done", "player", target.getName());
            }
            case "open" -> {
                if (!(s instanceof Player p)) { msg(s, "player-only"); return true; }
                plugin.gui().openMain(p);
            }
            case "prices" -> {
                if (!(s instanceof Player p)) { msg(s, "player-only"); return true; }
                plugin.gui().openMain(p, true);
            }
            case "removeitem" -> {
                if (a.length < 3) { msg(s, "usage-removeitem"); return true; }
                ShopItem si = item(s, a[1], a[2]);
                if (si == null) return true;
                cat(s, a[1]).items.remove(si);
                plugin.market().forget(si.id);
                shop.save();
                msg(s, "deleted");
            }
            default -> help(s);
        }
        return true;
    }

    private Category cat(CommandSender s, String id) {
        Category c = plugin.shop().get(id);
        if (c == null) msg(s, "category-not-found", "id", id);
        return c;
    }

    private ShopItem item(CommandSender s, String catId, String num) {
        Category c = cat(s, catId);
        if (c == null) return null;
        try {
            int i = Integer.parseInt(num);
            if (i >= 1 && i <= c.items.size()) return c.items.get(i - 1);
        } catch (NumberFormatException ignored) { }
        msg(s, "item-number-invalid", "id", c.id);
        return null;
    }

    private ItemStack held(CommandSender s) {
        if (!(s instanceof Player p)) { msg(s, "player-only"); return null; }
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) { msg(s, "take-item-in-hand"); return null; }
        ItemStack c = hand.clone();
        c.setAmount(1);
        if (plugin.sellGui().isBox(c)) plugin.sellGui().unbind(c); // в магазин идёт чистый скупщик без владельца
        return c;
    }

    private Double num(CommandSender s, String str) {
        try {
            double v = Double.parseDouble(str);
            if (Double.isFinite(v)) return v;
        } catch (NumberFormatException ignored) { }
        msg(s, "not-number", "value", str);
        return null;
    }

    private void warnPrices(CommandSender s, double buy, double sell) {
        if (buy >= 0 && sell > buy) msg(s, "warn-prices");
    }

    private String fmt(double d) { return d < 0 ? "-" : String.valueOf(d); }

    private String join(String[] a, int from) {
        return String.join(" ", Arrays.copyOfRange(a, from, a.length));
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String alias, String[] a) {
        if (!s.hasPermission("arcshop.admin")) return List.of();
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            out.addAll(SUBS);
        } else {
            String sub = a[0].toLowerCase(Locale.ROOT);
            switch (sub) {
                case "npc" -> {
                    if (a.length == 2) out.addAll(List.of("create", "move", "remove", "rename", "profession", "biome"));
                    else if (a.length == 3) {
                        String act = a[1].toLowerCase(Locale.ROOT);
                        if (act.equals("create")) out.addAll(List.of("villager", "trader"));
                        else if (act.equals("profession")) out.addAll(List.of("none", "nitwit", "farmer", "librarian", "cleric", "armorer", "butcher", "cartographer", "fisherman", "fletcher", "leatherworker", "mason", "shepherd", "toolsmith", "weaponsmith"));
                        else if (act.equals("biome")) out.addAll(List.of("plains", "desert", "jungle", "savanna", "snow", "swamp", "taiga"));
                    }
                }
                case "zone" -> {
                    if (a.length == 2) out.addAll(List.of("add", "list", "remove"));
                    else if (a.length == 3 && a[1].equalsIgnoreCase("remove")) {
                        for (int i = 1; i <= plugin.zones().zones().size(); i++) out.add(String.valueOf(i));
                    } else if (a.length == 3 && a[1].equalsIgnoreCase("add")) {
                        out.addAll(List.of("100", "150", "200", "500"));
                    }
                }
                case "givesell" -> {
                    if (a.length == 2) for (Player p : org.bukkit.Bukkit.getOnlinePlayers()) out.add(p.getName());
                }
                case "setdynamic" -> {
                    if (a.length == 2) out.addAll(categories());
                    else if (a.length == 3) out.addAll(itemNumbers(a[1]));
                    else if (a.length == 4) out.addAll(List.of("true", "false"));
                }
                case "settarget" -> {
                    if (a.length == 2) out.addAll(categories());
                    else if (a.length == 3) out.addAll(itemNumbers(a[1]));
                    else if (a.length == 4) out.add("auto");
                }
                case "setprice", "removeitem" -> {
                    if (a.length == 2) out.addAll(categories());
                    else if (a.length == 3) out.addAll(itemNumbers(a[1]));
                }
                case "additemid" -> {
                    if (a.length == 2) out.addAll(categories());
                    else if (a.length == 3) {
                        for (Material m : Material.values()) if (!m.isLegacy() && m.isItem()) out.add(m.name().toLowerCase(Locale.ROOT));
                    }
                }
                case "resetmarket", "additem", "list", "deletecategory", "renamecategory", "seticon", "seticonid", "setslot" -> {
                    if (a.length == 2) out.addAll(categories());
                }
                default -> { }
            }
        }
        String last = a[a.length - 1].toLowerCase(Locale.ROOT);
        return out.stream().filter(x -> x.toLowerCase(Locale.ROOT).startsWith(last)).distinct().toList();
    }

    private List<String> categories() {
        return new ArrayList<>(plugin.shop().categories().keySet());
    }

    private List<String> itemNumbers(String categoryId) {
        Category c = plugin.shop().get(categoryId);
        if (c == null) return List.of();
        List<String> out = new ArrayList<>();
        for (int i = 1; i <= c.items.size(); i++) out.add(String.valueOf(i));
        return out;
    }
}
