package com.arcshop;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryType;
import java.util.HashMap;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Продажа без NPC: «Переносной скупщик» (предмет, ПКМ в любом месте) и опционально команда /sell.
 * Игрок кладёт предметы в окно и жмёт «Продать»; всё, что магазин не принимает, возвращается.
 * Работает на любых постройках (в т.ч. Sable), так как не привязано к блоку.
 */
public class SellGui implements Listener {

    private static final int CONTENT = 45;       // слоты 0..44 под предметы
    private static final int INV_SELL_SLOT = 48; // продать всё подходящее из инвентаря
    private static final int SELL_SLOT = 49;
    private static final int CLOSE_SLOT = 53;

    private final ArcShop plugin;
    private final NamespacedKey boxKey;
    private final NamespacedKey ownerKey;

    public SellGui(ArcShop plugin) {
        this.plugin = plugin;
        this.boxKey = new NamespacedKey(plugin, "sellbox");
        this.ownerKey = new NamespacedKey(plugin, "sellbox-owner");
    }

    public static class Holder implements InventoryHolder {
        Inventory inv;

        @Override
        public Inventory getInventory() { return inv; }
    }

    public static boolean isSellWindow(Inventory inv) {
        return inv != null && inv.getHolder() instanceof Holder;
    }

    // ---------------- предмет «Переносной скупщик» ----------------

    public ItemStack createBox() {
        Material mat = Material.matchMaterial(plugin.getConfig().getString("sell.box-material", "RECOVERY_COMPASS"));
        if (mat == null || mat.isAir() || !mat.isItem()) mat = Material.ENDER_CHEST;
        ItemStack it = new ItemStack(mat);
        ItemMeta meta = it.getItemMeta();
        meta.setDisplayName(plugin.textd("sell.box-name", "&6Portable Buyer"));
        meta.setLore(List.of(
                ChatColor.RESET + plugin.color(plugin.text("sell.box-lore-1")),
                ChatColor.RESET + plugin.color(plugin.text("sell.box-lore-2")),
                ChatColor.RESET + plugin.color(plugin.text("sell.box-lore-3")),
                ChatColor.RESET + plugin.color(plugin.text("sell.box-lore-4")),
                ChatColor.RESET + plugin.color(plugin.text("sell.box-lore-5")),
                ChatColor.RESET + plugin.color(plugin.text("sell.box-lore-6"))));
        meta.getPersistentDataContainer().set(boxKey, PersistentDataType.BYTE, (byte) 1);
        meta.setMaxStackSize(1);
        it.setItemMeta(meta);
        return it;
    }

    /** Привязать скупщика к игроку: пользоваться может только владелец. */
    public void bind(ItemStack it, Player owner) {
        ItemMeta meta = it.getItemMeta();
        meta.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, owner.getUniqueId().toString());
        List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        String ownerLabel = ChatColor.stripColor(plugin.color(plugin.text("sell.owner-label")));
        lore.removeIf(l -> isOwnerLine(ChatColor.stripColor(l), ownerLabel));
        lore.add(ChatColor.RESET + plugin.color(plugin.text("sell.owner-label") + owner.getName()));
        meta.setLore(lore);
        it.setItemMeta(meta);
    }

    /** Строка владельца на предмете (поддерживает старые и новые подписи). */
    private static boolean isOwnerLine(String plain, String ownerLabel) {
        return plain.startsWith(ownerLabel) || plain.startsWith("Владелец:") || plain.startsWith("Owner:");
    }

    /** Снять привязку (для шаблона в магазине: имя владельца не должно светиться у товара). */
    public void unbind(ItemStack it) {
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return;
        meta.getPersistentDataContainer().remove(ownerKey);
        if (meta.hasLore()) {
            List<String> lore = new ArrayList<>(meta.getLore());
            String ownerLabel = ChatColor.stripColor(plugin.color(plugin.text("sell.owner-label")));
            lore.removeIf(l -> isOwnerLine(ChatColor.stripColor(l), ownerLabel));
            meta.setLore(lore);
        }
        it.setItemMeta(meta);
    }

    public UUID ownerOf(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return null;
        String v = it.getItemMeta().getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
        try { return v == null ? null : UUID.fromString(v); } catch (IllegalArgumentException e) { return null; }
    }

    public boolean hasBox(Player p) {
        for (ItemStack it : p.getInventory().getContents()) if (isBox(it)) return true;
        return false;
    }

    public boolean isBox(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return false;
        return it.getItemMeta().getPersistentDataContainer().has(boxKey, PersistentDataType.BYTE);
    }

    // HIGHEST: плагины защиты и замков успевают запретить доступ к блоку раньше нас
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (!isBox(e.getItem())) return;
        if (!plugin.getConfig().getBoolean("sell.enabled", false)) return; // удалённая продажа выключена
        UUID owner = ownerOf(e.getItem());
        if (owner != null && !owner.equals(e.getPlayer().getUniqueId())) {
            e.setCancelled(true);
            plugin.sendd(e.getPlayer(), "box-not-yours", "&cThis is someone else's portable buyer: only its owner can use it.");
            return;
        }
        if (owner == null) { // выданный админом скупщик закрепляется за первым, кто им воспользуется
            ItemStack bound = e.getItem().clone();
            bind(bound, e.getPlayer());
            e.getPlayer().getInventory().setItemInMainHand(bound);
        }
        boolean blockDenied = e.getAction() == Action.RIGHT_CLICK_BLOCK && e.useInteractedBlock() == Event.Result.DENY;
        e.setUseInteractedBlock(Event.Result.DENY);
        e.setUseItemInHand(Event.Result.DENY);
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (!p.hasPermission("arcshop.sellbox")) {
            plugin.send(p, "no-permission");
            return;
        }
        if (!inSellZone(p)) return;
        Block clicked = e.getClickedBlock();
        if (clicked != null && e.getAction() == Action.RIGHT_CLICK_BLOCK && holderOf(clicked) != null) {
            if (blockDenied) { // чужой приват или замок: содержимое продавать нельзя
                plugin.sendd(p, "container-protected", "&cYou don't have access to this container.");
                return;
            }
            openContainerPreview(p, clicked);
            return;
        }
        open(p);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlace(BlockPlaceEvent e) {
        if (isBox(e.getItemInHand())) e.setCancelled(true);
    }

    /** Можно ли продавать здесь: либо везде (sell.zones-only: false), либо только в зоне продажи. */
    public boolean inSellZone(Player p) {
        if (!plugin.getConfig().getBoolean("sell.zones-only", true)) return true;
        if (plugin.zones().zones().isEmpty()) {
            plugin.sendd(p, "sell-no-zone", "&cNo sell zone is configured. You can only sell at an NPC.");
            return false;
        }
        if (!plugin.zones().contains(p.getLocation())) {
            plugin.sendd(p, "sell-zone-only", "&cYou can only sell this way in a sell zone (near spawn or the airfield). Everything else: at an NPC.");
            return false;
        }
        return true;
    }

    // ---------------- окно продажи ----------------

    public void open(Player p) {
        Holder h = new Holder();
        h.inv = Bukkit.createInventory(h, 54, plugin.textd("gui.sell-title", "&8Buyer · put items in"));
        ItemStack filler = named(Material.GRAY_STAINED_GLASS_PANE, " ", null);
        for (int i = CONTENT; i < 54; i++) h.inv.setItem(i, filler);
        h.inv.setItem(INV_SELL_SLOT, named(Material.HOPPER, plugin.textd("gui.inv-sell-button", "&aSell from inventory"),
                List.of(L(plugin.text("gui.inv-sell-lore1")), L(plugin.text("gui.inv-sell-lore2")))));
        h.inv.setItem(CLOSE_SLOT, named(Material.BARRIER, plugin.textd("gui.sell-close", "&cClose"),
                List.of(L(plugin.text("gui.sell-close-lore")))));
        refresh(h.inv);
        p.openInventory(h.inv);
    }

    private String L(String s) { return ChatColor.RESET + plugin.color(s); }

    private ItemStack named(Material m, String name, List<String> lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.setDisplayName(name);
        if (lore != null) meta.setLore(lore);
        it.setItemMeta(meta);
        return it;
    }

    /** Предметы окна, которые магазин принимает: предмет магазина -> количество. */
    private Map<ShopItem, Integer> tally(Inventory inv, int slots) {
        ItemStack[] items = new ItemStack[slots];
        for (int i = 0; i < slots; i++) items[i] = inv.getItem(i);
        return tally(items);
    }

    /** Подходящие предметы из массива слотов: предмет магазина -> количество. Скупщик не продаётся. */
    private Map<ShopItem, Integer> tally(ItemStack[] items) {
        Map<ShopItem, Integer> out = new LinkedHashMap<>();
        List<ShopItem> all = plugin.shop().allItems();
        for (ItemStack s : items) {
            if (s == null || s.getType().isAir() || isBox(s)) continue;
            for (ShopItem si : all) {
                if (si.sell >= 0 && s.isSimilar(si.item)) {
                    out.merge(si, s.getAmount(), Integer::sum);
                    break;
                }
            }
        }
        return out;
    }

    private double multiplier() {
        return Math.max(0, plugin.getConfig().getDouble("sell.price-multiplier", 1.0));
    }

    private double quote(ShopItem si, int n) {
        return Math.round(plugin.market().quoteSell(si, n) * multiplier() * 100.0) / 100.0;
    }

    private String itemName(ShopItem si) {
        ItemMeta m = si.item.getItemMeta();
        if (m != null && m.hasDisplayName()) return m.getDisplayName();
        return si.item.getType().name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    /** Обновляет кнопку «Продать» с расчётом суммы. */
    private void refresh(Inventory inv) {
        var eco = plugin.economy();
        Map<ShopItem, Integer> t = tally(inv, CONTENT);
        List<String> lore = new ArrayList<>();
        double total = 0;
        int shown = 0;
        for (Map.Entry<ShopItem, Integer> en : t.entrySet()) {
            double q = quote(en.getKey(), en.getValue());
            total += q;
            if (shown++ < 8) lore.add(L(plugin.text("gui.sell-line", "item", itemName(en.getKey()),
                    "amount", String.valueOf(en.getValue()), "price", eco.format(q))));
        }
        if (t.size() > 8) lore.add(L(plugin.text("gui.sell-more", "count", String.valueOf(t.size() - 8))));
        if (t.isEmpty()) {
            lore.add(L(plugin.text("gui.sell-empty-1")));
            lore.add(L(plugin.text("gui.sell-empty-2")));
        } else {
            lore.add("");
            lore.add(L(plugin.text("gui.sell-total", "price", eco.format(Math.round(total * 100.0) / 100.0))));
            if (multiplier() < 1.0) lore.add(L(plugin.text("gui.sell-multiplier", "percent", String.valueOf(Math.round(multiplier() * 100)))));
        }
        inv.setItem(SELL_SLOT, named(t.isEmpty() ? Material.RED_STAINED_GLASS_PANE : Material.LIME_STAINED_GLASS_PANE,
                plugin.textd("gui.sell-button", "&aSell"), lore));
    }

    private void sellAll(Player p, Inventory inv) {
        var eco = plugin.economy();
        if (!eco.ready()) { plugin.send(p, "no-economy"); return; }
        Map<ShopItem, Integer> t = tally(inv, CONTENT);
        if (t.isEmpty()) {
            p.sendMessage(plugin.color(plugin.langPrefix() + plugin.langMessage("nothing-to-sell-box", "&cThere are no items in the window that the shop accepts.")));
            return;
        }
        double total = 0;
        int count = 0;
        Map<ShopItem, Double> prices = new LinkedHashMap<>();
        for (Map.Entry<ShopItem, Integer> en : t.entrySet()) {
            double q = quote(en.getKey(), en.getValue());
            prices.put(en.getKey(), q);
            total += q;
            count += en.getValue();
        }
        total = Math.round(total * 100.0) / 100.0;
        if (!eco.deposit(p, total)) { plugin.send(p, "no-economy"); return; }
        List<ShopItem> sold = new ArrayList<>(t.keySet());
        for (int i = 0; i < CONTENT; i++) {
            ItemStack s = inv.getItem(i);
            if (s == null || s.getType().isAir()) continue;
            for (ShopItem si : sold) {
                if (s.isSimilar(si.item)) { inv.setItem(i, null); break; }
            }
        }
        for (Map.Entry<ShopItem, Integer> en : t.entrySet()) plugin.market().applySell(en.getKey(), en.getValue());
        String msg = plugin.langMessage("sold-box", "&aSold &f{count} &aitems for &f{price}")
                .replace("{count}", String.valueOf(count)).replace("{price}", eco.format(total));
        p.sendMessage(plugin.color(plugin.langPrefix() + msg));
        refresh(inv);
    }

    /** Продать всё, что магазин принимает, прямо из инвентаря игрока (окно не затрагивается). */
    private void sellInventory(Player p, Inventory inv) {
        var eco = plugin.economy();
        if (!eco.ready()) { plugin.send(p, "no-economy"); return; }
        ItemStack[] contents = p.getInventory().getStorageContents();
        Map<ShopItem, Integer> t = tally(contents);
        if (t.isEmpty()) {
            p.sendMessage(plugin.color(plugin.langPrefix() + plugin.langMessage("nothing-to-sell-inv",
                    "&cYou have no items in your inventory that the shop accepts.")));
            return;
        }
        double total = 0;
        int count = 0;
        for (Map.Entry<ShopItem, Integer> en : t.entrySet()) {
            total += quote(en.getKey(), en.getValue());
            count += en.getValue();
        }
        total = Math.round(total * 100.0) / 100.0;
        if (!eco.deposit(p, total)) { plugin.send(p, "no-economy"); return; }
        List<ShopItem> sold = new ArrayList<>(t.keySet());
        for (int i = 0; i < contents.length; i++) {
            ItemStack s = contents[i];
            if (s == null || s.getType().isAir() || isBox(s)) continue;
            for (ShopItem si : sold) {
                if (s.isSimilar(si.item)) { contents[i] = null; break; }
            }
        }
        p.getInventory().setStorageContents(contents);
        for (Map.Entry<ShopItem, Integer> en : t.entrySet()) plugin.market().applySell(en.getKey(), en.getValue());
        String msg = plugin.langMessage("sold-box", "&aSold &f{count} &aitems for &f{price}")
                .replace("{count}", String.valueOf(count)).replace("{price}", eco.format(total));
        p.sendMessage(plugin.color(plugin.langPrefix() + msg));
        refresh(inv);
    }

    // ---------------- события окна ----------------

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!isSellWindow(top)) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() == top && e.getRawSlot() >= CONTENT) {
            e.setCancelled(true);
            if (e.getRawSlot() == SELL_SLOT) sellAll(p, top);
            else if (e.getRawSlot() == INV_SELL_SLOT) sellInventory(p, top);
            else if (e.getRawSlot() == CLOSE_SLOT) p.closeInventory();
            return;
        }
        // клавиши 1-9 и т.п. не должны подставлять предметы в служебные слоты
        if (e.getClickedInventory() == top && e.getRawSlot() < 0) return;
        Bukkit.getScheduler().runTask(plugin, () -> refresh(top));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!isSellWindow(top)) return;
        for (int slot : e.getRawSlots()) {
            if (slot >= CONTENT && slot < 54) { e.setCancelled(true); return; }
        }
        Bukkit.getScheduler().runTask(plugin, () -> refresh(top));
    }

    /** Всё, что осталось в окне, возвращается игроку. */
    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        Inventory inv = e.getInventory();
        if (!isSellWindow(inv)) return;
        HumanEntity he = e.getPlayer();
        for (int i = 0; i < CONTENT; i++) {
            ItemStack s = inv.getItem(i);
            if (s == null || s.getType().isAir()) continue;
            inv.setItem(i, null);
            he.getInventory().addItem(s).values()
                    .forEach(rest -> he.getWorld().dropItemNaturally(he.getLocation(), rest));
        }
    }


    // ---------------- продажа содержимого сундука (без переноса предметов) ----------------

    public static class ContainerHolder implements InventoryHolder {
        Inventory inv;
        Location loc;

        @Override
        public Inventory getInventory() { return inv; }
    }

    private InventoryHolder holderOf(Block b) {
        try {
            var st = b.getState();
            if (st instanceof InventoryHolder ih && ih.getInventory() != null) return ih;
        } catch (Exception ignored) { }
        return null;
    }

    private void openContainerPreview(Player p, Block block) {
        InventoryHolder ih = holderOf(block);
        if (ih == null) return;
        ContainerHolder h = new ContainerHolder();
        h.loc = block.getLocation();
        h.inv = Bukkit.createInventory(h, 27, plugin.textd("gui.container-title", "&8Sell from chest"));
        ItemStack filler = named(Material.GRAY_STAINED_GLASS_PANE, " ", null);
        for (int i = 0; i < 27; i++) h.inv.setItem(i, filler);
        fillContainerPreview(h, ih.getInventory());
        h.inv.setItem(15, named(Material.BARRIER, plugin.textd("gui.sell-close", "&cClose"),
                List.of(L(plugin.text("gui.sell-close-container-lore")))));
        p.openInventory(h.inv);
    }

    private void fillContainerPreview(ContainerHolder h, Inventory src) {
        var eco = plugin.economy();
        Map<ShopItem, Integer> t = tally(src, src.getSize());
        List<String> lore = new ArrayList<>();
        double total = 0;
        int shown = 0;
        for (Map.Entry<ShopItem, Integer> en : t.entrySet()) {
            double q = quote(en.getKey(), en.getValue());
            total += q;
            if (shown++ < 12) lore.add(L(plugin.text("gui.sell-line", "item", itemName(en.getKey()),
                    "amount", String.valueOf(en.getValue()), "price", eco.format(q))));
        }
        if (t.size() > 12) lore.add(L(plugin.text("gui.sell-more", "count", String.valueOf(t.size() - 12))));
        if (t.isEmpty()) {
            lore.add(L(plugin.text("gui.container-empty-lore")));
            h.inv.setItem(13, named(Material.RED_STAINED_GLASS_PANE, plugin.textd("gui.container-empty", "&cNothing to sell"), lore));
            return;
        }
        lore.add("");
        lore.add(L(plugin.text("gui.sell-total", "price", eco.format(Math.round(total * 100.0) / 100.0))));
        lore.add(L(plugin.text("gui.container-rest")));
        h.inv.setItem(13, named(Material.LIME_STAINED_GLASS_PANE, plugin.textd("gui.container-sell", "&aSell everything from chest"), lore));
    }

    private void sellContainer(Player p, ContainerHolder h) {
        if (!inSellZone(p)) { p.closeInventory(); return; }
        var eco = plugin.economy();
        if (!eco.ready()) { plugin.send(p, "no-economy"); return; }
        InventoryHolder ih = holderOf(h.loc.getBlock());
        if (ih == null) {
            plugin.sendd(p, "container-gone", "&cThe chest is no longer available.");
            p.closeInventory();
            return;
        }
        Inventory src = ih.getInventory();
        Map<ShopItem, Integer> t = tally(src, src.getSize());
        if (t.isEmpty()) { fillContainerPreview(h, src); return; }
        double total = 0;
        int count = 0;
        for (Map.Entry<ShopItem, Integer> en : t.entrySet()) {
            total += quote(en.getKey(), en.getValue());
            count += en.getValue();
        }
        total = Math.round(total * 100.0) / 100.0;
        if (!eco.deposit(p, total)) { plugin.send(p, "no-economy"); return; }
        List<ShopItem> sold = new ArrayList<>(t.keySet());
        for (int i = 0; i < src.getSize(); i++) {
            ItemStack s = src.getItem(i);
            if (s == null || s.getType().isAir()) continue;
            for (ShopItem si : sold) {
                if (s.isSimilar(si.item)) { src.setItem(i, null); break; }
            }
        }
        for (Map.Entry<ShopItem, Integer> en : t.entrySet()) plugin.market().applySell(en.getKey(), en.getValue());
        String msg = plugin.langMessage("sold-box", "&aSold &f{count} &aitems for &f{price}")
                .replace("{count}", String.valueOf(count)).replace("{price}", eco.format(total));
        p.sendMessage(plugin.color(plugin.langPrefix() + msg));
        fillContainerPreview(h, src);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onContainerClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof ContainerHolder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        if (e.getRawSlot() == 13) sellContainer(p, h);
        else if (e.getRawSlot() == 15) p.closeInventory();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onContainerDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof ContainerHolder) e.setCancelled(true);
    }


    // ---------------- исчезновение скупщика (только у владельца) ----------------

    private void notifyVanish(Player p, String reasonKey) {
        plugin.sendd(p, "box-returned", "&eYou cannot {reason} the portable buyer. It was returned to your inventory.",
                "reason", plugin.text("sell." + reasonKey));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        if (!isBox(e.getItemDrop().getItemStack())) return;
        e.setCancelled(true);
        notifyVanish(e.getPlayer(), "reason-drop");
    }

    private boolean isRealContainer(Inventory inv) {
        if (inv == null) return false;
        InventoryType t = inv.getType();
        if (t != InventoryType.CHEST && t != InventoryType.ENDER_CHEST && t != InventoryType.SHULKER_BOX
                && t != InventoryType.BARREL && t != InventoryType.HOPPER && t != InventoryType.DISPENSER
                && t != InventoryType.DROPPER) return false;
        InventoryHolder h = inv.getHolder();
        return h == null || !h.getClass().getName().startsWith("com.arcshop");
    }

    private void scan(Inventory top, Player p) {
        if (!isRealContainer(top)) return;
        int moved = 0;
        for (int i = 0; i < top.getSize(); i++) {
            ItemStack it = top.getItem(i);
            if (!isBox(it)) continue;
            top.setItem(i, null);
            for (ItemStack left : p.getInventory().addItem(it).values())
                p.getWorld().dropItem(p.getLocation(), left);
            moved++;
        }
        if (moved > 0) notifyVanish(p, "reason-store");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onScanClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        Inventory top = e.getView().getTopInventory();
        if (!isRealContainer(top)) return;
        Bukkit.getScheduler().runTask(plugin, () -> scan(top, p));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onScanDrag(InventoryDragEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        Inventory top = e.getView().getTopInventory();
        if (!isRealContainer(top)) return;
        Bukkit.getScheduler().runTask(plugin, () -> scan(top, p));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onScanClose(InventoryCloseEvent e) {
        if (e.getPlayer() instanceof Player p) scan(e.getInventory(), p);
    }

    /** Закрыть открытые окна (при выключении плагина), чтобы предметы вернулись игрокам. */
    public void closeAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            InventoryHolder h = p.getOpenInventory().getTopInventory().getHolder();
            if (h != null && h.getClass().getName().startsWith("com.arcshop.")) p.closeInventory();
        }
    }
}
