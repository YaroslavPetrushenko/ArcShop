package com.arcshop;

import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class Category {
    public final String id;
    public String name;
    public ItemStack icon;
    /** Слот в главном меню (0-based); -1 = автоматически от центра. */
    public int slot = -1;
    public final List<ShopItem> items = new ArrayList<>();

    public Category(String id, String name, ItemStack icon) {
        this.id = id;
        this.name = name;
        this.icon = icon;
    }
}
