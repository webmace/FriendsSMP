package de.vigo.friendssmp.economy;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Eigene Server-Waehrung. Kontostaende sind ganze Zahlen und werden in
 * economy.yml gespeichert (nach jeder Aenderung, damit nichts verloren geht).
 */
public class EconomyManager {

    private static final class Account {
        String name = "?";
        long balance;
    }

    private final Plugin plugin;
    private final File file;
    private final String currencyName;
    private final long startingBalance;

    private final Map<UUID, Account> accounts = new HashMap<>();

    public EconomyManager(Plugin plugin, String currencyName, long startingBalance) {
        this.plugin = plugin;
        this.currencyName = currencyName;
        this.startingBalance = Math.max(0, startingBalance);
        this.file = new File(plugin.getDataFolder(), "economy.yml");
        load();
    }

    // --------------------------------------------------------------- Konten

    /** Legt beim Join ein Konto an (mit Startguthaben) bzw. aktualisiert den Namen. */
    public void ensureAccount(Player player) {
        Account acc = accounts.get(player.getUniqueId());
        if (acc == null) {
            acc = new Account();
            acc.balance = startingBalance;
            accounts.put(player.getUniqueId(), acc);
        } else if (acc.name.equals(player.getName())) {
            return;
        }
        acc.name = player.getName();
        save();
    }

    public boolean hasAccount(UUID id) {
        return accounts.containsKey(id);
    }

    public long getBalance(UUID id) {
        Account acc = accounts.get(id);
        return acc == null ? 0 : acc.balance;
    }

    public boolean has(UUID id, long amount) {
        return getBalance(id) >= amount;
    }

    /** Zahlt einen Betrag ein. Gibt false zurueck, wenn der Betrag ungueltig ist. */
    public boolean deposit(UUID id, long amount) {
        if (amount <= 0) {
            return false;
        }
        Account acc = accounts.computeIfAbsent(id, k -> new Account());
        acc.balance = saturatedAdd(acc.balance, amount);
        save();
        return true;
    }

    /** Hebt einen Betrag ab. Gibt false zurueck, wenn das Guthaben nicht reicht. */
    public boolean withdraw(UUID id, long amount) {
        if (amount <= 0) {
            return false;
        }
        Account acc = accounts.get(id);
        if (acc == null || acc.balance < amount) {
            return false;
        }
        acc.balance -= amount;
        save();
        return true;
    }

    public void setBalance(UUID id, long amount) {
        Account acc = accounts.computeIfAbsent(id, k -> new Account());
        acc.balance = Math.max(0, amount);
        save();
    }

    /** Sucht die UUID eines bekannten Spielers (auch offline) ueber den Namen. */
    public UUID findByName(String name) {
        for (Map.Entry<UUID, Account> entry : accounts.entrySet()) {
            if (entry.getValue().name.equalsIgnoreCase(name)) {
                return entry.getKey();
            }
        }
        return null;
    }

    public String getName(UUID id) {
        Account acc = accounts.get(id);
        return acc == null ? "?" : acc.name;
    }

    public List<String> knownNames() {
        List<String> out = new ArrayList<>();
        for (Account acc : accounts.values()) {
            out.add(acc.name);
        }
        return out;
    }

    public String format(long amount) {
        return String.format("%,d", amount).replace(',', '.') + " " + currencyName;
    }

    private static long saturatedAdd(long a, long b) {
        long r = a + b;
        return ((a ^ r) & (b ^ r)) < 0 ? Long.MAX_VALUE : r;
    }

    // --------------------------------------------------------- Persistierung

    private void load() {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection players = cfg.getConfigurationSection("players");
        if (players == null) {
            return;
        }
        for (String key : players.getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                Account acc = new Account();
                acc.name = players.getString(key + ".name", "?");
                acc.balance = Math.max(0, players.getLong(key + ".balance", 0));
                accounts.put(id, acc);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public void save() {
        YamlConfiguration cfg = new YamlConfiguration();
        for (Map.Entry<UUID, Account> entry : accounts.entrySet()) {
            String base = "players." + entry.getKey();
            cfg.set(base + ".name", entry.getValue().name);
            cfg.set(base + ".balance", entry.getValue().balance);
        }
        try {
            if (!file.getParentFile().exists()) {
                file.getParentFile().mkdirs();
            }
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Konnte economy.yml nicht speichern: " + e.getMessage());
        }
    }
}
