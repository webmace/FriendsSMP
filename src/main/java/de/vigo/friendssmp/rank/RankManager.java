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
                            java.util.Set<Ability> abilities, boolean team) {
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
    /** Rang-Besitz (wird nach dem Erstellen gesetzt). */
    private de.vigo.friendssmp.perk.PerkManager perks;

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
                        parseAbilities(section.getStringList(key + ".abilities"), key, logger),
                        section.getBoolean(key + ".team", false)));
            }
        }
        RankOffer def = offers.get(DEFAULT_ID);
        this.fallback = def != null ? def
                : new RankOffer(DEFAULT_ID, 0, 0, fallbackHomes, Material.STONE, false, java.util.EnumSet.noneOf(Ability.class), false);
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

    public void setPerks(de.vigo.friendssmp.perk.PerkManager perks) {
        this.perks = perks;
    }

    public RankOffer offer(String id) {
        return id == null ? null : offers.get(id.toLowerCase(Locale.ROOT));
    }

    public java.util.Set<Ability> abilitiesOf(String rankId) {
        RankOffer o = offer(rankId);
        return o == null ? java.util.EnumSet.noneOf(Ability.class) : o.abilities();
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

    /** Homes/Claims: der beste aller besessenen Raenge (Wechseln kostet keine Homes/Claims). */
    public int maxHomes(Player player) {
        int best = perks(player).homes();
        for (RankOffer o : ownedOffers(player.getUniqueId())) {
            best = Math.max(best, o.homes());
        }
        return best;
    }

    public int maxClaims(Player player) {
        return maxClaims(player.getUniqueId(), player.isOp());
    }

    public int maxClaims(UUID player, boolean op) {
        int best = perks(player, op).claims();
        for (RankOffer o : ownedOffers(player)) {
            best = Math.max(best, o.claims());
        }
        return best;
    }

    private List<RankOffer> ownedOffers(UUID player) {
        List<RankOffer> out = new ArrayList<>();
        if (perks != null) {
            for (String id : perks.owned(player)) {
                RankOffer o = offers.get(id);
                if (o != null) {
                    out.add(o);
                }
            }
        }
        return out;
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

    /** Klick im Menue: besessene Raenge ausruesten, sonst kaufen. */
    public void click(Player player, String rankId) {
        if (perks != null && perks.owns(player.getUniqueId(), rankId)) {
            equip(player, rankId);
        } else {
            purchase(player, rankId);
        }
    }

    public void equip(Player player, String rankId) {
        String key = rankId.toLowerCase(Locale.ROOT);
        if (perks == null || !perks.owns(player.getUniqueId(), key)) {
            Msg.send(player, "<red>Diesen Rang besitzt du nicht.");
            return;
        }
        if (key.equals(perks.equipped(player.getUniqueId()))) {
            Msg.send(player, "<gray>Der Rang ist schon ausgeruestet.");
            return;
        }
        if (perks.wouldReplaceAssignedRank(player.getUniqueId(), key)) {
            Msg.send(player, "<red>Du hast einen Team-Rang. Ein Wechsel wuerde ihn loeschen - frag einen Owner.");
            return;
        }
        if (!perks.equip(player.getUniqueId(), player.getName(), key)) {
            Msg.send(player, "<red>Der Rang konnte nicht ausgeruestet werden.");
            return;
        }
        player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_DIAMOND, 1f, 1f);
        Msg.send(player, "<green>Ausgeruestet: " + label(key) + "<green>. Deine Faehigkeiten: <white>/faehigkeiten");
        if (bridge.isRankFromOp(player)) {
            Msg.send(player, "<gray>(Als OP bleibt dein Prefix Owner und du hast alle Faehigkeiten.)");
        }
    }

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
        if (bridge.weight(offer.id()) < 0) {
            Msg.send(player, "<red>Der Rang <white>" + offer.id() + "<red> existiert im Ranks-Plugin nicht.");
            return;
        }
        if (perks != null && perks.owns(player.getUniqueId(), offer.id())) {
            Msg.send(player, "<gray>Den Rang hast du schon. Im <white>/rang<gray>-Menue anklicken zum Ausruesten.");
            return;
        }
        if (perks.hasAssignedRank(player.getUniqueId()) && !offer.id().equals(bridge.currentRankId(player.getUniqueId(), false))) {
            Msg.send(player, "<red>Du hast einen Team-Rang. Ein Wechsel wuerde ihn loeschen - frag einen Owner.");
            return;
        }
        if (!economy.withdraw(player.getUniqueId(), offer.price())) {
            Msg.send(player, "<red>Dir fehlen <white>"
                    + economy.format(offer.price() - economy.getBalance(player.getUniqueId()))
                    + "<red> (Preis: <gold>" + economy.format(offer.price()) + "<red>).");
            return;
        }
        perks.grant(player.getUniqueId(), player.getName(), offer.id());
        if (!offer.id().equals(perks.equipped(player.getUniqueId()))) {
            perks.revoke(player.getUniqueId(), player.getName(), offer.id());
            economy.deposit(player.getUniqueId(), offer.price());
            Msg.send(player, "<red>Der Rang konnte nicht gesetzt werden. Dein Geld wurde zurueckerstattet.");
            return;
        }
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        Bukkit.broadcast(Msg.pre("<white>" + player.getName() + "<gray> hat den Rang "
                + rankLabel(offer.id()) + "<gray> gekauft!"));
        Msg.send(player, "<green>Der Rang ist jetzt ausgeruestet. Deine anderen Raenge behaeltst du - wechseln im <white>/rang<green>-Menue.");
    }

    /** Anzeigename fuer normale Raenge und Premium. */
    public String label(String id) {
        de.vigo.friendssmp.perk.PerkManager.PremiumTier tier = perks == null ? null : perks.tier(id);
        if (tier != null) {
            return tier.tag() + "<white>" + tier.name();
        }
        return rankLabel(id);
    }

    // ------------------------------------------------------------ GUI

    public void openMenu(Player player) {
        UUID uuid = player.getUniqueId();
        // Reihenfolge: besessene zuerst nicht noetig - kaufbare Raenge nach Preis, dazu besessene geheime und Premium
        List<String> ids = new ArrayList<>();
        for (RankOffer o : buyableOffers()) {
            ids.add(o.id());
        }
        if (perks != null) {
            for (String id : perks.owned(uuid)) {
                if (!ids.contains(id)) {
                    ids.add(id);
                }
            }
        }
        int rows = Math.min(6, Math.max(1, (ids.size() + 8) / 9));
        RankHolder holder = new RankHolder();
        Inventory inv = Bukkit.createInventory(holder, rows * 9, Msg.mm("<dark_gray>Raenge <gray>- kaufen & ausruesten"));
        holder.setInventory(inv);

        String active = perks == null ? null : perks.equipped(uuid);
        long balance = economy.getBalance(uuid);

        int slot = 0;
        for (String id : ids) {
            if (slot >= inv.getSize()) {
                break;
            }
            RankOffer offer = offers.get(id);
            de.vigo.friendssmp.perk.PerkManager.PremiumTier tier = perks == null ? null : perks.tier(id);
            boolean owned = perks != null && perks.owns(uuid, id);
            boolean equippedNow = id.equals(active);

            List<Component> lore = new ArrayList<>();
            java.util.Set<Ability> abil = tier != null ? tier.abilities() : abilitiesOf(id);
            if (offer != null) {
                if (!owned) {
                    lore.add(Msg.mm("<!italic><gray>Preis: <gold>" + economy.format(offer.price())));
                }
                lore.add(Msg.mm("<!italic><gray>Homes: <white>" + offer.homes() + "<gray>, Claims: <white>" + offer.claims()));
            }
            for (Ability a : abil) {
                lore.add(Msg.mm("<!italic><gray>Faehigkeit: <aqua>" + a.label() + " <dark_gray>(" + a.command() + ")"));
            }
            lore.add(Msg.mm("<!italic><dark_gray>---------------"));
            if (offer != null && offer.team()) {
                lore.add(Msg.mm("<!italic><red>Team-Rang: <gray>Team-Chat (/tc), Kick/Ban,"));
                lore.add(Msg.mm("<!italic><gray>Prefix + [TEAM] bleiben immer aktiv."));
            }
            if (equippedNow) {
                lore.add(Msg.mm("<!italic><green><bold>✔ Ausgeruestet"));
            } else if (owned) {
                lore.add(Msg.mm("<!italic><yellow>Besessen - klicken zum Ausruesten"));
            } else if (offer == null || !offer.buyable()) {
                lore.add(Msg.mm("<!italic><red>Nicht kaufbar"));
            } else if (balance < offer.price()) {
                lore.add(Msg.mm("<!italic><red>Dir fehlen " + economy.format(offer.price() - balance)));
            } else {
                lore.add(Msg.mm("<!italic><yellow>Klicken zum Kaufen"));
            }

            Material iconMat = tier != null ? tier.icon() : (offer != null ? offer.icon() : Material.GOLD_INGOT);
            ItemStack icon = new ItemStack(iconMat);
            ItemMeta meta = icon.getItemMeta();
            meta.displayName(Msg.mm("<!italic>" + label(id)));
            meta.lore(lore);
            if (equippedNow) {
                meta.setEnchantmentGlintOverride(true);
            }
            icon.setItemMeta(meta);
            inv.setItem(slot, icon);
            holder.mapSlot(slot, id);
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
