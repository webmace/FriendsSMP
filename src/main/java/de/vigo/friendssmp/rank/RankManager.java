package de.vigo.friendssmp.rank;

import de.vigo.friendssmp.economy.EconomyManager;
import de.vigo.friendssmp.perk.Ability;
import de.vigo.friendssmp.util.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * Kaufbare Raenge und ihre Vorteile (Homes, Claims). Die Raenge selbst
 * (Prefix, Permissions) verwaltet das Ranks-Plugin; hier stehen nur Preis
 * und Vorteile, verknuepft ueber die Rang-ID.
 */
public class RankManager {

    public static final String DEFAULT_ID = "default";

    public record RankOffer(String id, long price, int claims, int homes, Material icon, boolean secret,
                            java.util.Set<Ability> abilities) {
        public boolean buyable() {
            return price > 0;
        }

        public boolean visibleInShop() {
            return buyable() && !secret;
        }
    }

    private final RanksBridge bridge;
    private final EconomyManager economy;
    private final Map<String, RankOffer> offers = new LinkedHashMap<>();
    private final RankOffer fallback;

    public RankManager(RanksBridge bridge, EconomyManager economy, ConfigurationSection section,
                       int fallbackHomes, Logger logger) {
        this.bridge = bridge;
        this.economy = economy;
        if (section != null) {
            for (String key : section.getKeys(false)) {
                String id = key.toLowerCase(Locale.ROOT);
                Material icon = Material.matchMaterial(section.getString(key + ".icon", "GOLD_INGOT"));
                if (icon == null || !icon.isItem()) {
                    logger.warning("Rang '" + key + "': unbekanntes Icon, nutze GOLD_INGOT.");
                    icon = Material.GOLD_INGOT;
                }
                offers.put(id, new RankOffer(id,
                        Math.max(0, section.getLong(key + ".price", 0)),
                        Math.max(0, section.getInt(key + ".claims", 0)),
                        Math.max(0, section.getInt(key + ".homes", fallbackHomes)),
                        icon,
                        section.getBoolean(key + ".secret", false),
                        parseAbilities(section.getStringList(key + ".abilities"), key, logger)));
            }
        }
        RankOffer def = offers.get(DEFAULT_ID);
        this.fallback = def != null ? def
                : new RankOffer(DEFAULT_ID, 0, 0, fallbackHomes, Material.STONE, false, java.util.EnumSet.noneOf(Ability.class));
    }

    private static java.util.Set<Ability> parseAbilities(List<String> ids, String rank, Logger logger) {
        java.util.Set<Ability> set = java.util.EnumSet.noneOf(Ability.class);
        for (String id : ids) {
            if (id.equalsIgnoreCase("alle") || id.equalsIgnoreCase("all")) {
                set.addAll(java.util.EnumSet.allOf(Ability.class));
                continue;
            }
            Ability a = Ability.byId(id);
            if (a == null) {
                logger.warning("Rang '" + rank + "': unbekannte Faehigkeit '" + id + "'.");
            } else {
                set.add(a);
            }
        }
        return set;
    }

    public RanksBridge bridge() {
        return bridge;
    }

    /** Alle in der config.yml bekannten Rang-IDs. */
    public List<String> rankIds() {
        return new ArrayList<>(offers.keySet());
    }

    /** Faehigkeiten des aktuellen Rangs. */
    public java.util.Set<Ability> abilities(Player player) {
        return perks(player).abilities();
    }

    /** Rang setzen (auch offline). */
    public boolean giveRank(UUID player, String name, String rankId) {
        return bridge.setRank(player, name, rankId.toLowerCase(Locale.ROOT));
    }

    // ------------------------------------------------------------ Vorteile

    /** Vorteile des aktuellen Rangs. Raenge ohne eigenen Eintrag nutzen "default". */
    public RankOffer perks(Player player) {
        return perks(player.getUniqueId(), player.isOp());
    }

    /** Vorteile auch fuer Offline-Spieler. */
    public RankOffer perks(UUID player, boolean op) {
        String id = bridge.currentRankId(player, op);
        RankOffer offer = id == null ? null : offers.get(id.toLowerCase(Locale.ROOT));
        return offer != null ? offer : fallback;
    }

    public int maxHomes(Player player) {
        return perks(player).homes();
    }

    public int maxClaims(Player player) {
        return perks(player).claims();
    }

    public int maxClaims(UUID player, boolean op) {
        return perks(player, op).claims();
    }

    public List<RankOffer> buyableOffers() {
        List<RankOffer> out = new ArrayList<>();
        for (RankOffer offer : offers.values()) {
            if (offer.visibleInShop()) {
                out.add(offer);
            }
        }
        out.sort(Comparator.comparingLong(RankOffer::price));
        return out;
    }

    // ------------------------------------------------------------ Kauf

    public void purchase(Player player, String rankId) {
        RankOffer offer = rankId == null ? null : offers.get(rankId.toLowerCase(Locale.ROOT));
        if (offer == null || !offer.buyable()) {
            Msg.send(player, "<red>Dieser Rang ist nicht kaufbar.");
            return;
        }
        if (!bridge.isAvailable()) {
            Msg.send(player, "<red>Das Rang-System ist gerade nicht verfuegbar.");
            return;
        }
        int targetWeight = bridge.weight(offer.id());
        if (targetWeight < 0) {
            Msg.send(player, "<red>Der Rang <white>" + offer.id() + "<red> existiert im Ranks-Plugin nicht.");
            return;
        }
        if (bridge.isRankFromOp(player)) {
            Msg.send(player, "<red>Als OP hast du automatisch den hoechsten Rang.");
            return;
        }
        String current = bridge.currentRankId(player);
        if (bridge.weight(current) >= targetWeight) {
            Msg.send(player, "<red>Du hast bereits diesen oder einen hoeheren Rang.");
            return;
        }
        if (!economy.withdraw(player.getUniqueId(), offer.price())) {
            Msg.send(player, "<red>Dir fehlen <white>"
                    + economy.format(offer.price() - economy.getBalance(player.getUniqueId()))
                    + "<red> (Preis: <gold>" + economy.format(offer.price()) + "<red>).");
            return;
        }
        boolean ok = bridge.setRank(player, offer.id()) && offer.id().equals(bridge.currentRankId(player));
        if (!ok) {
            economy.deposit(player.getUniqueId(), offer.price());
            Msg.send(player, "<red>Der Rang konnte nicht gesetzt werden. Dein Geld wurde zurueckerstattet.");
            return;
        }
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        Bukkit.broadcast(Msg.pre("<white>" + player.getName() + "<gray> hat den Rang "
                + rankLabel(offer.id()) + "<gray> gekauft!"));
    }

    // ------------------------------------------------------------ GUI

    public void openMenu(Player player) {
        List<RankOffer> list = buyableOffers();
        int rows = Math.min(6, Math.max(1, (list.size() + 8) / 9));
        RankHolder holder = new RankHolder();
        Inventory inv = Bukkit.createInventory(holder, rows * 9, Msg.mm("<dark_gray>Raenge kaufen"));
        holder.setInventory(inv);

        boolean available = bridge.isAvailable();
        String current = available ? bridge.currentRankId(player) : null;
        int currentWeight = bridge.weight(current);
        boolean opRank = available && bridge.isRankFromOp(player);
        long balance = economy.getBalance(player.getUniqueId());

        int slot = 0;
        for (RankOffer offer : list) {
            if (slot >= inv.getSize()) {
                break;
            }
            int weight = available ? bridge.weight(offer.id()) : -1;
            List<Component> lore = new ArrayList<>();
            lore.add(Msg.mm("<!italic><gray>Preis: <gold>" + economy.format(offer.price())));
            lore.add(Msg.mm("<!italic><gray>Homes: <white>" + offer.homes()));
            lore.add(Msg.mm("<!italic><gray>Chunk-Claims: <white>" + offer.claims()));
            for (Ability a : offer.abilities()) {
                lore.add(Msg.mm("<!italic><gray>Faehigkeit: <aqua>" + a.label() + " <dark_gray>(" + a.command() + ")"));
            }
            lore.add(Msg.mm("<!italic><dark_gray>---------------"));
            if (weight < 0) {
                lore.add(Msg.mm("<!italic><red>Nicht verfuegbar"));
            } else if (offer.id().equals(current)) {
                lore.add(Msg.mm("<!italic><green>Dein aktueller Rang"));
            } else if (opRank || currentWeight >= weight) {
                lore.add(Msg.mm("<!italic><gray>Du hast bereits einen hoeheren Rang"));
            } else if (balance < offer.price()) {
                lore.add(Msg.mm("<!italic><red>Dir fehlen " + economy.format(offer.price() - balance)));
            } else {
                lore.add(Msg.mm("<!italic><yellow>Klicken zum Kaufen"));
            }

            ItemStack icon = new ItemStack(offer.icon());
            ItemMeta meta = icon.getItemMeta();
            meta.displayName(Msg.mm("<!italic>" + rankLabel(offer.id())));
            meta.lore(lore);
            icon.setItemMeta(meta);
            inv.setItem(slot, icon);
            holder.mapSlot(slot, offer.id());
            slot++;
        }
        player.openInventory(inv);
    }

    /** Prefix bzw. Anzeigename aus Ranks, sonst die ID. */
    private String rankLabel(String id) {
        String prefix = bridge.prefix(id);
        if (prefix != null && !prefix.isBlank()) {
            return prefix.strip();
        }
        String name = bridge.displayName(id);
        return "<white>" + (name != null ? name : id);
    }
}
