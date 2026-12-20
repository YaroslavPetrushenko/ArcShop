package com.arcshop;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Динамические цены. У каждого товара есть виртуальный «запас» (stock) и «норма» (target).
 * Игроки продают -> запас растёт (избыток, цена падает), покупают -> запас падает (дефицит, цена растёт).
 * Со временем запас «потребляется» (drift-per-day), поэтому если товар не трогают, он дорожает.
 * Множитель цены ограничен min/max, а базовые цены (shop.yml) задаёт админ: это средняя цена.
 */
public class MarketManager {

    public enum Status { HIGH_SHORTAGE, SHORTAGE, NORMAL, SURPLUS, HIGH_SURPLUS }

    private static final class State {
        double stock;
        final List<Double> history = new ArrayList<>();
    }

    private final ArcShop plugin;
    private final File file;
    private final Map<String, State> states = new HashMap<>();
    private long lastTick = System.currentTimeMillis();
    private long lastSample = System.currentTimeMillis();
    private long lastSave = System.currentTimeMillis();
    private boolean dirty;

    public MarketManager(ArcShop plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "market.yml");
    }

    // ---- настройки ----

    private double cfg(String key, double def) { return plugin.getConfig().getDouble("market." + key, def); }

    public boolean enabled() { return plugin.getConfig().getBoolean("market.enabled", true); }

    public double minMult() { return Math.max(0.01, cfg("min-multiplier", 0.5)); }

    public double maxMult() { return Math.max(minMult() + 0.01, cfg("max-multiplier", 2.0)); }

    public double band() { return Math.max(0.01, cfg("neutral-band", 0.10)); }

    private double elasticity() { return cfg("elasticity", 1.0); }

    private boolean exponential() {
        return !"linear".equalsIgnoreCase(plugin.getConfig().getString("market.curve", "exponential"));
    }

    private double stockCap() { return Math.max(1.5, cfg("max-stock-multiplier", 3.0)); }

    public int historyPoints() { return Math.max(2, (int) cfg("history-points", 24)); }

    public boolean isDynamic(ShopItem si) { return enabled() && si.dynamic; }

    // ---- состояние товара ----

    /**
     * Норма запаса: задаётся командой /sa settarget, иначе считается сама.
     * По умолчанию (market.percent-per-10-stacks > 0): норма подобрана так, что покупка или продажа
     * 10 стаков двигает цену ровно на этот процент, а один стак почти не влияет.
     */
    public double target(ShopItem si) {
        if (si.target > 0) return si.target;
        double pct = cfg("percent-per-10-stacks", 10);
        if (pct > 0) {
            int stack = Math.max(1, si.item.getMaxStackSize());
            return Math.max(cfg("min-target", 16), 10.0 * stack * Math.max(0.01, elasticity()) / (pct / 100.0));
        }
        double ref = si.buy > 0 ? si.buy : (si.sell > 0 ? si.sell : 1);
        double t = cfg("default-target-value", 20000) / ref;
        return Math.max(cfg("min-target", 16), Math.min(cfg("max-target", 4096), t));
    }

    private State state(ShopItem si) {
        return states.computeIfAbsent(si.id, k -> {
            State s = new State();
            s.stock = target(si);
            return s;
        });
    }

    public double stock(ShopItem si) { return state(si).stock; }

    private double multiplierAt(ShopItem si, double stock) {
        if (!isDynamic(si)) return 1.0;
        double t = target(si);
        double x = elasticity() * (t - stock) / t;
        // exponential: цена падает в разы при большом избытке и никогда не упирается в «потолок» падения;
        // linear: старая линейная кривая (с жёстким минимумом)
        double m = exponential() ? Math.exp(x) : 1.0 + x;
        return Math.max(minMult(), Math.min(maxMult(), m));
    }

    public double multiplier(ShopItem si) { return multiplierAt(si, state(si).stock); }

    public double buyPrice(ShopItem si) { return si.buy < 0 ? -1 : si.buy * multiplier(si); }

    public double sellPrice(ShopItem si) { return si.sell < 0 ? -1 : si.sell * multiplier(si); }

    public Status status(ShopItem si) {
        if (!isDynamic(si)) return Status.NORMAL;
        double d = multiplier(si) - 1.0;
        if (d >= 0.5) return Status.HIGH_SHORTAGE;
        if (d >= band()) return Status.SHORTAGE;
        if (d <= -0.33) return Status.HIGH_SURPLUS;
        if (d <= -band()) return Status.SURPLUS;
        return Status.NORMAL;
    }

    // ---- котировки: цена растёт с каждой купленной штукой (и падает с каждой проданной) ----

    private static double round2(double v) { return Math.round(v * 100.0) / 100.0; }

    public double quoteBuy(ShopItem si, int amount) {
        if (!isDynamic(si)) return round2(si.buy * amount);
        double s = state(si).stock, total = 0;
        for (int i = 0; i < amount; i++) {
            total += si.buy * multiplierAt(si, s);
            s = Math.max(0, s - 1);
        }
        return round2(total);
    }

    public double quoteSell(ShopItem si, int amount) {
        if (!isDynamic(si)) return round2(si.sell * amount);
        double cap = target(si) * stockCap();
        double s = state(si).stock, total = 0;
        for (int i = 0; i < amount; i++) {
            // цена считается по запасу ПОСЛЕ продажи штуки: так обратная продажа только что купленного
            // идёт по тем же точкам кривой и не приносит прибыль (если базовая продажа <= покупки)
            s = Math.min(cap, s + 1);
            total += si.sell * multiplierAt(si, s);
        }
        return round2(total);
    }

    public void applyBuy(ShopItem si, int amount) {
        State st = state(si);
        st.stock = Math.max(0, st.stock - amount);
        dirty = true;
    }

    public void applySell(ShopItem si, int amount) {
        State st = state(si);
        st.stock = Math.min(target(si) * stockCap(), st.stock + amount);
        dirty = true;
    }

    // ---- история для графика ----

    public List<Double> history(ShopItem si) { return new ArrayList<>(state(si).history); }

    // ---- служебное ----

    public void forget(String itemId) {
        states.remove(itemId);
        dirty = true;
    }

    public void resetAll() {
        states.clear();
        dirty = true;
    }

    public void reset(Category c) {
        for (ShopItem si : c.items) states.remove(si.id);
        dirty = true;
    }

    /** Раз в минуту: «потребление» запаса со временем и запись точек графика. */
    public void tick() {
        long now = System.currentTimeMillis();
        double days = Math.max(0, (now - lastTick) / 86_400_000.0);
        lastTick = now;
        double rate = cfg("drift-per-day", 0.02);
        double decay = cfg("surplus-decay-per-day", 0.1);
        List<ShopItem> items = plugin.shop().allItems();
        if (enabled() && days > 0 && (rate > 0 || decay > 0)) {
            for (ShopItem si : items) {
                if (!si.dynamic) continue;
                State st = state(si);
                double t = target(si);
                // избыток (после массовых продаж) постепенно рассасывается к норме
                if (decay > 0 && st.stock > t) st.stock = t + (st.stock - t) * Math.exp(-decay * days);
                // и ничем не тронутый товар понемногу дорожает
                if (rate > 0) st.stock = Math.max(0, st.stock - t * rate * days);
            }
            dirty = true;
        }
        long interval = (long) (Math.max(1, cfg("history-interval-minutes", 60)) * 60_000L);
        if (now - lastSample >= interval) {
            lastSample = now;
            int max = historyPoints();
            for (ShopItem si : items) {
                State st = state(si);
                st.history.add(round3(multiplier(si)));
                while (st.history.size() > max) st.history.remove(0);
            }
            dirty = true;
        }
        if (dirty && now - lastSave >= 300_000L) save();
    }

    private static double round3(double v) { return Math.round(v * 1000.0) / 1000.0; }

    public void load() {
        states.clear();
        long now = System.currentTimeMillis();
        lastTick = now;
        lastSample = now;
        if (!file.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        lastTick = yml.getLong("updated", now);
        lastSample = yml.getLong("sampled", now);
        ConfigurationSection items = yml.getConfigurationSection("items");
        if (items == null) return;
        for (String id : items.getKeys(false)) {
            State st = new State();
            st.stock = items.getDouble(id + ".stock", 0);
            st.history.addAll(items.getDoubleList(id + ".history"));
            states.put(id, st);
        }
    }

    public void saveIfDirty() {
        if (dirty) save();
    }

    public void save() {
        YamlConfiguration yml = new YamlConfiguration();
        yml.set("updated", lastTick);
        yml.set("sampled", lastSample);
        Set<String> alive = new HashSet<>();
        for (ShopItem si : plugin.shop().allItems()) alive.add(si.id);
        states.forEach((id, st) -> {
            if (!alive.contains(id)) return;
            yml.set("items." + id + ".stock", round3(st.stock));
            yml.set("items." + id + ".history", st.history);
        });
        try {
            plugin.getDataFolder().mkdirs();
            yml.save(file);
            dirty = false;
            lastSave = System.currentTimeMillis();
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save market.yml: " + e.getMessage());
        }
    }
}
