package com.arcshop;

import com.arcshop.MarketManager.Status;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ShopGui implements Listener {

    private static final int PAGE_SIZE = 45;
    private static final String SPARK = "▁▂▃▄▅▆▇█";

    private final ArcShop plugin;

    public ShopGui(ArcShop plugin) {
        this.plugin = plugin;
    }

    private enum Kind { MAIN, CATEGORY, LIST, SEARCH }

    private static class Holder implements InventoryHolder {
        final Kind kind;
        final boolean view;      // true = только просмотр цен (/prices), без покупок
        final String category;   // для Kind.CATEGORY
        final int page;
        final boolean surplus;   // для Kind.LIST: true = избыток, false = дефицит
        final String query;      // для Kind.SEARCH
        Inventory inv;

        Holder(Kind kind, boolean view, String category, int page, boolean surplus) {
            this(kind, view, category, page, surplus, null);
        }

        Holder(Kind kind, boolean view, String category, int page, boolean surplus, String query) {
            this.kind = kind;
            this.view = view;
            this.category = category;
            this.page = page;
            this.surplus = surplus;
            this.query = query;
        }

        @Override
        public Inventory getInventory() { return inv; }
    }

    private record Entry(Category cat, ShopItem si) { }

    private String L(String s) { return ChatColor.RESET + plugin.color(s); }

    private int mainSize() {
        return Math.max(1, Math.min(6, plugin.getConfig().getInt("gui.main-rows", 6))) * 9;
    }

    /** Раскладка главного меню: ручные слоты + остальные автоматически от центра наружу. */
    private Map<Integer, Category> layout(int size) {
        Map<Integer, Category> map = new HashMap<>();
        List<Category> auto = new ArrayList<>();
        for (Category c : plugin.shop().categories().values()) {
            if (c.slot >= 0 && c.slot < size && !map.containsKey(c.slot)) map.put(c.slot, c);
            else auto.add(c);
        }
        double cr = (size / 9 - 1) / 2.0, cc = 4;
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < size; i++) if (!map.containsKey(i)) order.add(i);
        order.sort(Comparator.comparingDouble(i -> Math.hypot((i / 9 - cr) * 1.5, i % 9 - cc)));
        for (int i = 0; i < auto.size() && i < order.size(); i++) map.put(order.get(i), auto.get(i));
        return map;
    }

    private int shortageSlot(int size) { return size - 9 + 3; }

    private int surplusSlot(int size) { return size - 9 + 5; }

    private int bulkSlot(int size) { return size - 9 + 4; }

    // ---------------- открытие меню ----------------

    public void openMain(Player p) { openMain(p, false); }

    public void openMain(Player p, boolean view) {
        if (plugin.shop().categories().isEmpty()) {
            plugin.send(p, "empty-shop");
            return;
        }
        int size = mainSize();
        Holder h = new Holder(Kind.MAIN, view, null, 0, false);
        String title = view ? plugin.textd("gui.view-title", "&8Prices & market") : plugin.text("gui.main-title");
        h.inv = Bukkit.createInventory(h, size, title);
        if (plugin.getConfig().getBoolean("gui.filler", true)) {
            ItemStack filler = named(Material.GRAY_STAINED_GLASS_PANE, " ");
            for (int i = 0; i < size; i++) h.inv.setItem(i, filler);
        }
        Map<Integer, Category> lay = layout(size);
        lay.forEach((slot, c) -> {
            ItemStack icon = c.icon.clone();
            icon.setAmount(1);
            ItemMeta m = icon.getItemMeta();
            if (m != null) {
                m.setDisplayName(L(c.name));
                icon.setItemMeta(m);
            }
            h.inv.setItem(slot, icon);
        });
        if (!view && plugin.getConfig().getBoolean("gui.bulk-button", true) && !lay.containsKey(bulkSlot(size))) {
            h.inv.setItem(bulkSlot(size), button(Material.HOPPER,
                    plugin.textd("gui.bulk-button-name", "&6Bulk sell"),
                    L(plugin.text("gui.bulk-button-lore-1")), L(plugin.text("gui.bulk-button-lore-2"))));
        }
        if (view) {
            int a = shortageSlot(size), b = surplusSlot(size);
            if (!lay.containsKey(a)) {
                h.inv.setItem(a, button(Material.REDSTONE,
                        plugin.textd("gui.shortage-button", "&cShortage"),
                        L(plugin.text("gui.shortage-lore-1")), L(plugin.text("gui.shortage-lore-2")),
                        L(plugin.text("gui.now", "count", String.valueOf(entries(false).size())))));
            }
            if (!lay.containsKey(b)) {
                h.inv.setItem(b, button(Material.EMERALD,
                        plugin.textd("gui.surplus-button", "&aSurplus"),
                        L(plugin.text("gui.surplus-lore-1")), L(plugin.text("gui.surplus-lore-2")),
                        L(plugin.text("gui.now", "count", String.valueOf(entries(true).size())))));
            }
        }
        p.openInventory(h.inv);
    }

    public void openCategory(Player p, Category c, int page, boolean view) {
        int pages = Math.max(1, (c.items.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.max(0, Math.min(page, pages - 1));
        Holder h = new Holder(Kind.CATEGORY, view, c.id, page, false);
        String title = view
                ? plugin.textd("gui.view-category-title", "&8Prices &7» &r{name}", "name", plugin.color(c.name))
                : plugin.text("gui.category-title", "name", plugin.color(c.name));
        h.inv = Bukkit.createInventory(h, 54, title);
        int from = page * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE && from + i < c.items.size(); i++) {
            h.inv.setItem(i, display(c.items.get(from + i), view, null));
        }
        nav(h.inv, page, pages);
        p.openInventory(h.inv);
    }

    /** Результаты поиска по товарам всех категорий (обычные покупки или режим /prices). */
    public void openSearch(Player p, String query, int page, boolean view) {
        String q = query == null ? "" : query.trim();
        List<Entry> list = searchEntries(q);
        int pages = Math.max(1, (list.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.max(0, Math.min(page, pages - 1));
        Holder h = new Holder(Kind.SEARCH, view, null, page, false, q);
        String shown = q.length() > 22 ? q.substring(0, 21) + "…" : q;
        shown = shown.replace("§", "").replace("&", "");
        String title = plugin.textd("gui.search-title", "&8Search: &f{query}", "query", shown);
        h.inv = Bukkit.createInventory(h, 54, title);
        int from = page * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE && from + i < list.size(); i++) {
            Entry en = list.get(from + i);
            h.inv.setItem(i, display(en.si(), view, en.cat()));
        }
        if (list.isEmpty()) {
            h.inv.setItem(22, button(Material.PAPER, plugin.textd("gui.search-empty", "&cNothing found"),
                    L(plugin.text("gui.search-empty-lore"))));
        }
        nav(h.inv, page, pages);
        p.openInventory(h.inv);
    }

    /** Поиск по названию предмета, ID (в т.ч. модовому), названию категории. */
    private List<Entry> searchEntries(String q) {
        List<Entry> out = new ArrayList<>();
        String needle = q.toLowerCase(Locale.ROOT).trim();
        if (needle.isEmpty()) return out;
        String needleSpaced = needle.replace('_', ' ');
        for (Category c : plugin.shop().categories().values()) {
            String cat = (c.id + " " + ChatColor.stripColor(plugin.color(c.name))).toLowerCase(Locale.ROOT);
            for (ShopItem si : c.items) {
                String type = si.item.getType().name().toLowerCase(Locale.ROOT);
                String key;
                try { key = si.item.getType().getKey().toString().toLowerCase(Locale.ROOT); }
                catch (Exception e) { key = type; }
                String name = ChatColor.stripColor(itemName(si)).toLowerCase(Locale.ROOT);
                String hay = type + " " + key + " " + name + " " + cat;
                if (hay.contains(needle) || hay.replace('_', ' ').contains(needleSpaced)) out.add(new Entry(c, si));
            }
        }
        return out;
    }

    /** Подсказки для аргумента /shop search: категории и ID/имена предметов. */
    public List<String> suggestQueries(String prefix) {
        String p = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT).trim();
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String id : plugin.shop().categories().keySet()) {
            if (p.isEmpty() || id.toLowerCase(Locale.ROOT).startsWith(p)) out.add(id);
        }
        if (p.isEmpty()) return out.stream().limit(50).toList();
        for (Category c : plugin.shop().categories().values()) {
            for (ShopItem si : c.items) {
                String type = si.item.getType().name().toLowerCase(Locale.ROOT);
                String key;
                try { key = si.item.getType().getKey().toString().toLowerCase(Locale.ROOT); }
                catch (Exception e) { key = type; }
                if (key.startsWith(p)) out.add(key);
                else if (type.startsWith(p)) out.add(type);
                if (out.size() >= 50) return out.stream().toList();
            }
        }
        return out.stream().toList();
    }

    private void openList(Player p, boolean surplus, int page) {
        List<Entry> list = entries(surplus);
        int pages = Math.max(1, (list.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.max(0, Math.min(page, pages - 1));
        Holder h = new Holder(Kind.LIST, true, null, page, surplus);
        String title = surplus
                ? plugin.textd("gui.surplus-title", "&8Surplus · prices below normal")
                : plugin.textd("gui.shortage-title", "&8Shortage · prices above normal");
        h.inv = Bukkit.createInventory(h, 54, title);
        int from = page * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE && from + i < list.size(); i++) {
            Entry en = list.get(from + i);
            h.inv.setItem(i, display(en.si(), true, en.cat()));
        }
        if (list.isEmpty()) {
            h.inv.setItem(22, button(Material.PAPER, plugin.textd("gui.all-normal", "&eAll prices are normal")));
        }
        nav(h.inv, page, pages);
        p.openInventory(h.inv);
    }

    private void nav(Inventory inv, int page, int pages) {
        if (page > 0) inv.setItem(45, named(Material.ARROW, plugin.text("gui.prev-page")));
        inv.setItem(49, named(Material.BARRIER, plugin.text("gui.back")));
        if (page < pages - 1) inv.setItem(53, named(Material.ARROW, plugin.text("gui.next-page")));
    }

    private ItemStack named(Material m, String name) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.setDisplayName(name);
        it.setItemMeta(meta);
        return it;
    }

    private ItemStack button(Material m, String name, String... lore) {
        ItemStack it = named(m, name);
        if (lore.length > 0) {
            ItemMeta meta = it.getItemMeta();
            meta.setLore(List.of(lore));
            it.setItemMeta(meta);
        }
        return it;
    }

    /** Товары в дефиците (surplus=false) или избытке (true), самые «перекошенные» первыми. */
    private List<Entry> entries(boolean surplus) {
        MarketManager mk = plugin.market();
        List<Entry> out = new ArrayList<>();
        for (Category c : plugin.shop().categories().values()) {
            for (ShopItem si : c.items) {
                if (!mk.isDynamic(si)) continue;
                Status st = mk.status(si);
                boolean ok = surplus
                        ? (st == Status.SURPLUS || st == Status.HIGH_SURPLUS)
                        : (st == Status.SHORTAGE || st == Status.HIGH_SHORTAGE);
                if (ok) out.add(new Entry(c, si));
            }
        }
        out.sort(Comparator.comparingDouble(en -> surplus ? mk.multiplier(en.si()) : -mk.multiplier(en.si())));
        return out;
    }

    // ---------------- отображение товара ----------------

    private ItemStack display(ShopItem si, boolean view, Category from) {
        ItemStack it = si.item.clone();
        it.setAmount(1);
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return it;
        List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        lore.add("");
        if (view) addViewLore(lore, si); else addShopLore(lore, si);
        if (from != null) lore.add(L(plugin.text("gui.category-label", "name", plugin.color(from.name))));
        meta.setLore(lore);
        it.setItemMeta(meta);
        return it;
    }

    private void addShopLore(List<String> lore, ShopItem si) {
        var eco = plugin.economy();
        MarketManager mk = plugin.market();
        int stack = Math.max(1, si.item.getMaxStackSize());
        if (si.buy >= 0) {
            lore.add(plugin.text("lore.buy", "price", eco.format(mk.buyPrice(si))));
            if (stack > 1) {
                lore.add(plugin.text("lore.buy-stack", "amount", String.valueOf(stack), "price", eco.format(mk.quoteBuy(si, stack))));
            }
        } else {
            lore.add(plugin.text("lore.not-for-sale"));
        }
        if (si.sell >= 0) {
            lore.add(plugin.text("lore.sell", "price", eco.format(mk.quoteSell(si, 1))));
            lore.add(plugin.text("lore.sell-all", "price", eco.format(mk.quoteSell(si, 1))));
        } else {
            lore.add(plugin.text("lore.not-buying"));
        }
        if (mk.isDynamic(si)) {
            lore.add(plugin.textd("lore.market", "&7Market: {status} &8({change}&8)",
                    "status", statusLabel(mk.status(si)), "change", change(mk.multiplier(si))));
        }
    }

    /** Режим /prices: цены, статус, запас и график цены. */
    private void addViewLore(List<String> lore, ShopItem si) {
        var eco = plugin.economy();
        MarketManager mk = plugin.market();
        if (!mk.isDynamic(si)) {
            if (si.buy >= 0) lore.add(L(plugin.text("gui.view-buy", "price", eco.format(si.buy))));
            if (si.sell >= 0) lore.add(L(plugin.text("gui.view-sell", "price", eco.format(si.sell))));
            lore.add(L(plugin.text("gui.view-fixed")));
            return;
        }
        double m = mk.multiplier(si);
        if (si.buy >= 0) lore.add(L(plugin.text("gui.view-buy-change", "price", eco.format(mk.buyPrice(si)), "change", change(m))));
        if (si.sell >= 0) lore.add(L(plugin.text("gui.view-sell", "price", eco.format(mk.quoteSell(si, 1)))));
        lore.add(L(plugin.text("gui.view-status", "status", statusLabel(mk.status(si)))));
        lore.add(L(plugin.text("gui.view-stock", "bar", bar(si))));
        lore.add(L(plugin.text("gui.view-chart", "chart", spark(si))));
        if (si.buy >= 0 || si.sell >= 0) {
            lore.add(L(plugin.text("gui.view-average",
                    "buy", si.buy >= 0 ? eco.format(si.buy) : "-",
                    "sell", si.sell >= 0 ? eco.format(si.sell) : "-")));
        }
    }

    private String statusLabel(Status st) {
        return switch (st) {
            case HIGH_SHORTAGE -> plugin.textd("market.status.high-shortage", "&4▲ SEVERE SHORTAGE");
            case SHORTAGE -> plugin.textd("market.status.shortage", "&c▲ Shortage");
            case NORMAL -> plugin.textd("market.status.normal", "&e● Normal");
            case SURPLUS -> plugin.textd("market.status.surplus", "&a▼ Surplus");
            case HIGH_SURPLUS -> plugin.textd("market.status.high-surplus", "&2▼ SEVERE SURPLUS");
        };
    }

    private String change(double m) {
        long pct = Math.round(Math.abs(m - 1.0) * 100.0);
        if (pct == 0) return "&e● 0%";
        return m > 1.0 ? "&c▲ +" + pct + "%" : "&a▼ -" + pct + "%";
    }

    /** Шкала запаса: 5 из 10 блоков = норма. */
    private String bar(ShopItem si) {
        MarketManager mk = plugin.market();
        double ratio = mk.stock(si) / mk.target(si);
        int filled = (int) Math.round(Math.min(2.0, Math.max(0, ratio)) * 5);
        StringBuilder sb = new StringBuilder("&b");
        for (int i = 0; i < 10; i++) {
            if (i == filled) sb.append("&8");
            sb.append('█');
        }
        return sb + plugin.text("gui.stock-suffix", "percent", String.valueOf(Math.round(ratio * 100)));
    }

    /** Мини-график цены (значки ▁..█), последняя точка = сейчас; красный = дорого, зелёный = дёшево. */
    private String spark(ShopItem si) {
        MarketManager mk = plugin.market();
        List<Double> h = mk.history(si);
        h.add(mk.multiplier(si));
        int max = mk.historyPoints();
        while (h.size() > max) h.remove(0);
        double lo = mk.minMult(), hi = mk.maxMult(), band = mk.band();
        StringBuilder sb = new StringBuilder();
        for (double v : h) {
            double pos = (Math.log(Math.max(v, lo)) - Math.log(lo)) / (Math.log(hi) - Math.log(lo));
            int idx = (int) Math.round(pos * (SPARK.length() - 1));
            idx = Math.max(0, Math.min(SPARK.length() - 1, idx));
            String color = v >= 1 + band ? "&c" : v <= 1 - band ? "&a" : "&e";
            sb.append(color).append(SPARK.charAt(idx));
        }
        return sb.toString();
    }

    // ---------------- клики ----------------

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() != e.getInventory()) return;
        int slot = e.getRawSlot();
        switch (h.kind) {
            case MAIN -> clickMain(p, h, slot);
            case LIST -> clickList(p, h, slot);
            case CATEGORY -> clickCategory(p, h, slot, e);
            case SEARCH -> clickSearch(p, h, slot, e);
        }
    }

    private void clickMain(Player p, Holder h, int slot) {
        int size = h.inv.getSize();
        Map<Integer, Category> lay = layout(size);
        Category c = lay.get(slot);
        if (c != null) { openCategory(p, c, 0, h.view); return; }
        if (!h.view && slot == bulkSlot(size) && !lay.containsKey(slot)
                && plugin.getConfig().getBoolean("gui.bulk-button", true)) {
            plugin.sellGui().open(p);
            return;
        }
        if (h.view && !lay.containsKey(slot)) {
            if (slot == shortageSlot(size)) openList(p, false, 0);
            else if (slot == surplusSlot(size)) openList(p, true, 0);
        }
    }

    private void clickList(Player p, Holder h, int slot) {
        if (slot == 45 && h.page > 0) openList(p, h.surplus, h.page - 1);
        else if (slot == 53) openList(p, h.surplus, h.page + 1);
        else if (slot == 49) openMain(p, true);
    }

    private void clickCategory(Player p, Holder h, int slot, InventoryClickEvent e) {
        Category c = plugin.shop().get(h.category);
        if (c == null) { p.closeInventory(); return; }
        if (slot == 45 && h.page > 0) { openCategory(p, c, h.page - 1, h.view); return; }
        if (slot == 53) { openCategory(p, c, h.page + 1, h.view); return; }
        if (slot == 49) { openMain(p, h.view); return; }
        if (h.view) return;
        if (slot < 0 || slot >= PAGE_SIZE) return;

        int idx = h.page * PAGE_SIZE + slot;
        if (idx >= c.items.size()) return;
        ShopItem si = c.items.get(idx);
        if (!trade(p, si, e.getClick())) return;
        // обновить цену и график на месте, без переоткрытия меню
        e.getInventory().setItem(slot, display(si, false, null));
    }

    private void clickSearch(Player p, Holder h, int slot, InventoryClickEvent e) {
        if (slot == 45 && h.page > 0) { openSearch(p, h.query, h.page - 1, h.view); return; }
        if (slot == 53) { openSearch(p, h.query, h.page + 1, h.view); return; }
        if (slot == 49) { openMain(p, h.view); return; }
        if (h.view) return;
        if (slot < 0 || slot >= PAGE_SIZE) return;
        List<Entry> list = searchEntries(h.query);
        int idx = h.page * PAGE_SIZE + slot;
        if (idx >= list.size()) return;
        Entry en = list.get(idx);
        if (!trade(p, en.si(), e.getClick())) return;
        e.getInventory().setItem(slot, display(en.si(), false, en.cat()));
    }

    private boolean trade(Player p, ShopItem si, ClickType t) {
        int stack = Math.max(1, si.item.getMaxStackSize());
        switch (t) {
            case LEFT -> buy(p, si, 1);
            case SHIFT_LEFT -> buy(p, si, stack);
            case RIGHT -> sell(p, si, 1);
            case SHIFT_RIGHT -> sell(p, si, Integer.MAX_VALUE);
            default -> { return false; }
        }
        return true;
    }

    // ---------------- покупка и продажа ----------------

    private String itemName(ShopItem si) {
        ItemMeta m = si.item.getItemMeta();
        if (m != null && m.hasDisplayName()) return m.getDisplayName();
        return si.item.getType().name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    private void buy(Player p, ShopItem si, int amount) {
        if (si.buy < 0) { plugin.send(p, "not-for-sale"); return; }
        var eco = plugin.economy();
        MarketManager mk = plugin.market();
        if (!eco.ready()) { plugin.send(p, "no-economy"); return; }
        boolean box = plugin.sellGui().isBox(si.item);
        if (!hasSpace(p.getInventory(), si.item, amount)) { plugin.send(p, "no-space"); return; }
        double cost = mk.quoteBuy(si, amount);
        if (!eco.has(p, cost)) { plugin.send(p, "no-money", "price", eco.format(cost)); return; }
        if (!eco.withdraw(p, cost)) { plugin.send(p, "no-money", "price", eco.format(cost)); return; }
        int left = amount;
        int max = Math.max(1, si.item.getMaxStackSize());
        while (left > 0) {
            ItemStack give = si.item.clone();
            if (box) plugin.sellGui().bind(give, p);
            give.setAmount(Math.min(max, left));
            left -= give.getAmount();
            p.getInventory().addItem(give).values()
                    .forEach(rest -> p.getWorld().dropItemNaturally(p.getLocation(), rest));
        }
        mk.applyBuy(si, amount);
        plugin.send(p, "bought", "amount", String.valueOf(amount), "item", itemName(si), "price", eco.format(cost));
    }

    private void sell(Player p, ShopItem si, int amount) {
        if (si.sell < 0) { plugin.send(p, "not-buying"); return; }
        var eco = plugin.economy();
        MarketManager mk = plugin.market();
        if (!eco.ready()) { plugin.send(p, "no-economy"); return; }
        PlayerInventory inv = p.getInventory();
        ItemStack[] contents = inv.getStorageContents();
        int have = 0;
        for (ItemStack s : contents) if (s != null && s.isSimilar(si.item)) have += s.getAmount();
        int n = Math.min(have, amount);
        if (n <= 0) { plugin.send(p, "nothing-to-sell"); return; }
        double total = mk.quoteSell(si, n);
        if (!eco.deposit(p, total)) { plugin.send(p, "no-economy"); return; }
        int left = n;
        for (int i = 0; i < contents.length && left > 0; i++) {
            ItemStack s = contents[i];
            if (s == null || !s.isSimilar(si.item)) continue;
            int take = Math.min(left, s.getAmount());
            left -= take;
            if (take == s.getAmount()) contents[i] = null;
            else s.setAmount(s.getAmount() - take);
        }
        inv.setStorageContents(contents);
        mk.applySell(si, n);
        plugin.send(p, "sold", "amount", String.valueOf(n), "item", itemName(si), "price", eco.format(total));
    }

    private boolean hasSpace(PlayerInventory inv, ItemStack item, int amount) {
        int max = Math.max(1, item.getMaxStackSize());
        int room = 0;
        for (ItemStack s : inv.getStorageContents()) {
            if (s == null || s.getType().isAir()) room += max;
            else if (s.isSimilar(item)) room += Math.max(0, max - s.getAmount());
            if (room >= amount) return true;
        }
        return room >= amount;
    }
}
