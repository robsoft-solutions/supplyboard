package com.robsoft.orders.core.economy;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.UUID;

/** Thin wrapper around the server's Vault-compatible economy (EssentialsX, CMI, XConomy, ...). */
public final class VaultEconomyBridge implements EconomyBridge {

    private final Economy economy;

    private VaultEconomyBridge(Economy economy) {
        this.economy = economy;
    }

    /** Returns null if Vault/VaultUnlocked or an economy plugin is missing. */
    public static VaultEconomyBridge hook() {
        if (Bukkit.getPluginManager().getPlugin("Vault") == null
                && Bukkit.getPluginManager().getPlugin("VaultUnlocked") == null) {
            return null;
        }
        RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
        return rsp == null ? null : new VaultEconomyBridge(rsp.getProvider());
    }

    private static OfflinePlayer player(UUID id) { return Bukkit.getOfflinePlayer(id); }

    @Override
    public String providerName() { return economy.getName(); }

    @Override
    public boolean has(UUID playerId, double amount) { return economy.has(player(playerId), amount); }

    @Override
    public boolean withdraw(UUID playerId, double amount) {
        if (amount <= 0) {
            return true;
        }
        EconomyResponse r = economy.withdrawPlayer(player(playerId), amount);
        return r.transactionSuccess();
    }

    @Override
    public boolean deposit(UUID playerId, double amount) {
        if (amount <= 0) {
            return true;
        }
        EconomyResponse r = economy.depositPlayer(player(playerId), amount);
        return r.transactionSuccess();
    }

    @Override
    public String format(double amount) { return economy.format(amount); }
}
