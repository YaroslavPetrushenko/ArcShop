package com.arcshop;

import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.entity.WanderingTrader;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;

/** NPC-скупщики: житель или странствующий торговец без ИИ, помеченные в PDC. Сохраняются самим миром. */
public class NpcManager implements Listener {

    private final ArcShop plugin;
    private final NamespacedKey key;

    public NpcManager(ArcShop plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "npc");
    }

    public boolean isNpc(Entity e) {
        return e.getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    /** trader=true — странствующий торговец, иначе житель. */
    public LivingEntity create(Location loc, String name, boolean trader) {
        Class<? extends LivingEntity> type = trader ? WanderingTrader.class : Villager.class;
        return loc.getWorld().spawn(loc, type, npc -> {
            npc.setAI(false);
            npc.setInvulnerable(true);
            npc.setSilent(true);
            npc.setCollidable(false);
            npc.setPersistent(true);
            npc.setRemoveWhenFarAway(false);
            npc.setCustomName(plugin.color(name));
            npc.setCustomNameVisible(true);
            if (npc instanceof Villager v) v.setVillagerLevel(5);
            npc.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        });
    }

    /** Ближайший NPC в радиусе range блоков или null. */
    public LivingEntity nearest(Player p, double range) {
        LivingEntity best = null;
        double bestDist = range * range;
        for (Entity e : p.getNearbyEntities(range, range, range)) {
            if (!(e instanceof LivingEntity le) || !isNpc(e)) continue;
            double d = e.getLocation().distanceSquared(p.getLocation());
            if (d <= bestDist) { bestDist = d; best = le; }
        }
        return best;
    }

    public boolean setProfession(Villager v, String name) {
        String id = name.toLowerCase(java.util.Locale.ROOT);
        if (!id.matches("[a-z_]+")) return false;
        Villager.Profession prof = Registry.VILLAGER_PROFESSION.get(NamespacedKey.minecraft(id));
        if (prof == null) return false;
        v.setProfession(prof);
        return true;
    }

    /** Биом жителя: desert, plains, jungle, savanna, snow, swamp, taiga. */
    public boolean setBiome(Villager v, String name) {
        String id = name.toLowerCase(java.util.Locale.ROOT);
        if (!id.matches("[a-z_]+")) return false;
        Villager.Type t = Registry.VILLAGER_TYPE.get(NamespacedKey.minecraft(id));
        if (t == null) return false;
        v.setVillagerType(t);
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEntityEvent e) {
        if (!isNpc(e.getRightClicked())) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        if (!p.hasPermission("arcshop.use")) { plugin.send(p, "no-permission"); return; }
        plugin.gui().openMain(p);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent e) {
        if (isNpc(e.getEntity())) e.setCancelled(true);
    }
}
