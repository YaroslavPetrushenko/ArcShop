package com.arcshop;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.Method;
import java.util.Locale;

/** Обёртка над Vault Economy через рефлексию (EssentialsX регистрирует свою экономику в Vault). */
public class VaultEconomy {

    private Object provider;
    private Method has, getBalance, withdraw, deposit, format, success;

    public boolean setup() {
        try {
            Class<?> ec = Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration(ec);
            if (rsp == null) return false;
            provider = rsp.getProvider();
            has = ec.getMethod("has", OfflinePlayer.class, double.class);
            getBalance = ec.getMethod("getBalance", OfflinePlayer.class);
            withdraw = ec.getMethod("withdrawPlayer", OfflinePlayer.class, double.class);
            deposit = ec.getMethod("depositPlayer", OfflinePlayer.class, double.class);
            format = ec.getMethod("format", double.class);
            success = withdraw.getReturnType().getMethod("transactionSuccess");
            return true;
        } catch (Throwable t) {
            provider = null;
            return false;
        }
    }

    public boolean ready() {
        return provider != null || setup();
    }

    public boolean has(OfflinePlayer p, double amount) {
        try { return (boolean) has.invoke(provider, p, amount); } catch (Throwable t) { return false; }
    }

    public double balance(OfflinePlayer p) {
        try { return (double) getBalance.invoke(provider, p); } catch (Throwable t) { return 0; }
    }

    public boolean withdraw(OfflinePlayer p, double amount) {
        try { return (boolean) success.invoke(withdraw.invoke(provider, p, amount)); } catch (Throwable t) { return false; }
    }

    public boolean deposit(OfflinePlayer p, double amount) {
        try { return (boolean) success.invoke(deposit.invoke(provider, p, amount)); } catch (Throwable t) { return false; }
    }

    public String format(double amount) {
        if (provider != null) {
            try { return (String) format.invoke(provider, amount); } catch (Throwable ignored) { }
        }
        return String.format(Locale.US, "%.2f", amount);
    }
}
