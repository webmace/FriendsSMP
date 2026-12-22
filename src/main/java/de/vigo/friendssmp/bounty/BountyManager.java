package de.vigo.friendssmp.bounty;

import de.vigo.friendssmp.economy.EconomyManager;
import de.vigo.friendssmp.stats.StatsManager;
import de.vigo.friendssmp.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * Kopfgeld auf Spielerkoepfe. Die Werte sind ein gespeicherter Schnappschuss
 * (bounty.yml) und werden neu berechnet, sobald ein neuer Spieler zum ersten
 * Mal joint (oder ein Admin /kopfgeld neuberechnen nutzt).
 */
public class BountyManager {

    private final Plugin plugin;
    private final StatsManager stats;
    private final EconomyManager economy;
    private final BountyCalculator.Settings settings;
    private final BooleanSupplier doubleBountyActive;
    private final File file;

    /** Absteigend nach Wert sortiert. */
    private final Map<UUID, Long> values = new LinkedHashMap<>();
    private final Map<UUID, String> names = new HashMap<>();

    public BountyManager(Plugin plugin, StatsManager stats, EconomyManager economy,
                         BountyCalculator.Settings settings, BooleanSupplier doubleBountyActive) {
        this.plugin = plugin;
        this.stats = stats;
        this.economy = economy;
        this.settings = settings;
        this.doubleBountyActive = doubleBountyActive != null ? doubleBountyActive : () -> false;
        this.file = new File(plugin.getDataFolder(), "bounty.yml");
        load();
        if (values.isEmpty()) {
            recalculate();
        }
    }

    public boolean isDoubleBountyActive() {
        return doubleBountyActive.getAsBoolean();
    }

    public long multiplier() {
        return isDoubleBountyActive() ? 2L : 1L;
    }

    public boolean isKnown(UUID id) {
        return values.containsKey(id);
    }

    public Long valueOf(UUID id) {
        return values.get(id);
    }

    public String nameOf(UUID id) {
        return names.getOrDefault(id, "?");
    }

    /** Alle Koepfe, wertvollster zuerst. */
    public Map<UUID, Long> values() {
        return values;
    }

    // ------------------------------------------------------------ Berechnung

    public void recalculate() {
        Map<UUID, BountyCalculator.Entry> players = new LinkedHashMap<>();
        for (OfflinePlayer off : Bukkit.getOfflinePlayers()) {
            add(players, off.getUniqueId(), off.getName());
        }
        // Ein gerade zum ersten Mal gejointer Spieler steht evtl. noch nicht in getOfflinePlayers().
        for (Player online : Bukkit.getOnlinePlayers()) {
            add(players, online.getUniqueId(), online.getName());
        }

        Map<UUID, Long> fresh = BountyCalculator.calculate(new ArrayList<>(players.values()), settings);
        values.clear();
        values.putAll(fresh);
        names.clear();
        for (BountyCalculator.Entry e : players.values()) {
            names.put(e.id(), e.name());
        }
        save();
        plugin.getLogger().info("Kopfgeld neu berechnet (" + values.size() + " Koepfe).");
    }

    private void add(Map<UUID, BountyCalculator.Entry> players, UUID id, String name) {
        if (id == null || players.containsKey(id)) {
            return;
        }
        if (name == null) {
            name = stats.name(id);
        }
        if (name == null) {
            name = economy.hasAccount(id) ? economy.getName(id) : "?";
        }
        players.put(id, new BountyCalculator.Entry(id, name, stats.kills(id), stats.playtime(id)));
    }

    // ------------------------------------------------------------ Verkauf

    /** Kopfgeld fuer EINEN Kopf (inkl. 2x-Bonus) oder -1, wenn kein Kopfgeld-Kopf. */
    public long headValue(ItemStack item) {
        if (item == null || item.getType() != Material.PLAYER_HEAD || !(item.getItemMeta() instanceof SkullMeta meta)) {
            return -1;
        }
        OfflinePlayer owner = meta.getOwningPlayer();
        Long value = owner == null ? null : values.get(owner.getUniqueId());
        return value == null ? -1 : value * multiplier();
    }

    /** Verkauft den Kopf-Stapel in der Haupthand. */
    public void sell(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType() != Material.PLAYER_HEAD || !(hand.getItemMeta() instanceof SkullMeta meta)) {
            Msg.send(player, "<red>Nimm einen Spielerkopf in die Hand.");
            return;
        }
        OfflinePlayer owner = meta.getOwningPlayer();
        Long value = owner == null ? null : values.get(owner.getUniqueId());
        if (value == null) {
            Msg.send(player, "<red>Auf diesen Kopf gibt es kein Kopfgeld.");
            return;
        }
        int amount = hand.getAmount();
        long mult = multiplier();
        long total = value * amount * mult;
        player.getInventory().setItemInMainHand(null);
        economy.deposit(player.getUniqueId(), total);

        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
        String bonus = mult > 1 ? " <yellow>(2x Kopfgeld!)" : "";
        Msg.send(player, "<green>Du hast " + (amount > 1 ? amount + " Koepfe" : "den Kopf")
                + " von <white>" + nameOf(owner.getUniqueId()) + "<green> fuer <gold>"
                + economy.format(total) + "<green> verkauft." + bonus);
    }

    // ------------------------------------------------------------ Persistierung

    private void load() {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = cfg.getConfigurationSection("heads");
        if (sec == null) {
            return;
        }
        List<Map.Entry<UUID, Long>> list = new ArrayList<>();
        for (String key : sec.getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                list.add(Map.entry(id, sec.getLong(key + ".value")));
                names.put(id, sec.getString(key + ".name", "?"));
            } catch (IllegalArgumentException ignored) {
            }
        }
        list.sort(Map.Entry.<UUID, Long>comparingByValue().reversed());
        for (Map.Entry<UUID, Long> e : list) {
            values.put(e.getKey(), e.getValue());
        }
    }

    private void save() {
        YamlConfiguration cfg = new YamlConfiguration();
        for (Map.Entry<UUID, Long> e : values.entrySet()) {
            String base = "heads." + e.getKey();
            cfg.set(base + ".name", nameOf(e.getKey()));
            cfg.set(base + ".value", e.getValue());
        }
        try {
            if (!file.getParentFile().exists()) {
                file.getParentFile().mkdirs();
            }
            cfg.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("Konnte bounty.yml nicht speichern: " + ex.getMessage());
        }
    }
}
