package com.arcshop;

import org.bukkit.inventory.ItemStack;

public class ShopItem {
    /** Шаблон предмета (количество всегда 1). Для модовых предметов хранится как есть. */
    public final ItemStack item;
    /** Базовая (средняя) цена покупки за 1 шт.; &lt;0 — не продаётся игрокам. Динамическая цена считается от неё. */
    public double buy;
    /** Базовая (средняя) цена выкупа за 1 шт.; &lt;0 — магазин не покупает. */
    public double sell;

    /** Стабильный id (не меняется при удалении других предметов), к нему привязан рынок. */
    public String id = java.util.UUID.randomUUID().toString().substring(0, 8);
    /** true — цена зависит от спроса и предложения; false — фиксированная. */
    public boolean dynamic = true;
    /** Норма запаса в штуках; &lt;=0 — считать автоматически. */
    public int target = -1;

    public ShopItem(ItemStack item, double buy, double sell) {
        this.item = item;
        this.buy = buy;
        this.sell = sell;
    }
}
