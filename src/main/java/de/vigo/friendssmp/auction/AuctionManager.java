package de.vigo.friendssmp.auction;

import de.vigo.friendssmp.util.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Verwaltet alle Tauschangebote, Abholungen und das zugehoerige GUI.
 */
public class AuctionManager {

    private static final int OFFERS_PER_PAGE = 45;

    private final Plugin plugin;
    private final File offersFile;
    private final File pickupsFile;

    private final Map<UUID, AuctionOffer> offers = new LinkedHashMap<>();
    private final Map<UUID, List<ItemStack>> pickups = new LinkedHashMap<>();

    public AuctionManager(Plugin plugin) {
        this.plugin = plugin;
        this.offersFile = new File(plugin.getDataFolder(), "offers.yml");
        this.pickupsFile = new File(plugin.getDataFolder(), "pickups.yml");
        load();
    }

    // ---------------------------------------------------------------- Offers

    public AuctionOffer getOffer(UUID id) {
        return offers.get(id);
    }

    public List<AuctionOffer> list() {
        List<AuctionOffer> all = new ArrayList<>(offers.values());
        all.sort(Comparator.comparingLong(AuctionOffer::getCreatedAt));
        return all;
    }

    public boolean createOffer(Player seller, Material wantMaterial, int wantAmount) {
        ItemStack inHand = seller.getInventory().getItemInMainHand();
        if (inHand == null || inHand.getType().isAir()) {
            Msg.send(seller, "<red>Du musst das abzugebende Item in der Hand halten.");
            return false;
        }
        if (wantMaterial == null || wantMaterial.isAir()) {
            Msg.send(seller, "<red>Unbekanntes Wunsch-Material.");
            return false;
        }
        if (wantAmount < 1 || wantAmount > 64 * 9 * 4) {
            Msg.send(seller, "<red>Ungueltige Anzahl.");
            return false;
        }

        ItemStack offered = inHand.clone();
        seller.getInventory().setItemInMainHand(null);

        AuctionOffer offer = new AuctionOffer(UUID.randomUUID(), seller.getUniqueId(),
                seller.getName(), offered, wantMaterial, wantAmount, System.currentTimeMillis());
        offers.put(offer.getId(), offer);
        saveOffers();

        Msg.send(seller, "<green>Angebot erstellt: <white>" + offered.getAmount() + "x " + pretty(offered.getType())
                + " <gray>fuer <white>" + wantAmount + "x " + pretty(wantMaterial) + "<gray>.");
        return true;
    }

    public void cancelOffer(Player seller, UUID offerId) {
        AuctionOffer offer = offers.get(offerId);
        if (offer == null) {
            return;
        }
        if (!offer.getSeller().equals(seller.getUniqueId())) {
            Msg.send(seller, "<red>Das ist nicht dein Angebot.");
            return;
        }
        offers.remove(offerId);
        saveOffers();
        giveOrStore(seller, offer.getOffered());
        Msg.send(seller, "<yellow>Angebot abgebrochen, Item zurueckgegeben.");
    }

    public void buy(Player buyer, UUID offerId) {
        AuctionOffer offer = offers.get(offerId);
        if (offer == null) {
            Msg.send(buyer, "<red>Dieses Angebot gibt es nicht mehr.");
            return;
        }
        if (offer.getSeller().equals(buyer.getUniqueId())) {
            cancelOffer(buyer, offerId);
            return;
        }

        ItemStack price = new ItemStack(offer.getWantMaterial(), offer.getWantAmount());
        if (!buyer.getInventory().containsAtLeast(price, offer.getWantAmount())) {
            Msg.send(buyer, "<red>Du hast nicht genug: <white>" + offer.getWantAmount() + "x "
                    + pretty(offer.getWantMaterial()) + "<red> benoetigt.");
            return;
        }

        // Preis abziehen
        buyer.getInventory().removeItem(price);
        // Ware an Kaeufer
        giveOrStore(buyer, offer.getOffered());
        // Bezahlung an Verkaeufer (oder in Abholung)
        deliverToSeller(offer.getSeller(), new ItemStack(offer.getWantMaterial(), offer.getWantAmount()));

        offers.remove(offerId);
        saveOffers();

        Msg.send(buyer, "<green>Getauscht! Du erhaeltst <white>" + offer.getOffered().getAmount() + "x "
                + pretty(offer.getOffered().getType()) + "<green>.");
        Player seller = Bukkit.getPlayer(offer.getSeller());
        if (seller != null && seller.isOnline()) {
            Msg.send(seller, "<green>" + buyer.getName() + " hat dein Angebot angenommen (<white>"
                    + offer.getWantAmount() + "x " + pretty(offer.getWantMaterial()) + "<green>).");
        }
    }

    // --------------------------------------------------------------- Pickups

    public void addPickup(UUID sellerId, ItemStack item) {
        pickups.computeIfAbsent(sellerId, k -> new ArrayList<>()).add(item);
        savePickups();
    }

    private void deliverToSeller(UUID sellerId, ItemStack items) {
        Player seller = Bukkit.getPlayer(sellerId);
        if (seller != null && seller.isOnline()) {
            Map<Integer, ItemStack> leftover = seller.getInventory().addItem(items);
            for (ItemStack left : leftover.values()) {
                addPickup(sellerId, left);
            }
        } else {
            addPickup(sellerId, items);
        }
    }

    public void givePickups(Player player) {
        List<ItemStack> items = pickups.remove(player.getUniqueId());
        if (items == null || items.isEmpty()) {
            Msg.send(player, "<gray>Du hast keine Abholungen.");
            return;
        }
        for (ItemStack item : items) {
            giveOrStore(player, item);
        }
        savePickups();
        Msg.send(player, "<green>Alle Abholungen erhalten.");
    }

    private void giveOrStore(Player player, ItemStack item) {
        Map<Integer, ItemStack> leftover = player.getInventory().addItem(item);
        for (ItemStack left : leftover.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), left);
        }
    }

    // ------------------------------------------------------------------- GUI

    public void openMenu(Player player, int page) {
        List<AuctionOffer> all = list();
        int maxPage = Math.max(0, (all.size() - 1) / OFFERS_PER_PAGE);
        if (page < 0) {
            page = 0;
        }
        if (page > maxPage) {
            page = maxPage;
        }

        AuctionHolder holder = new AuctionHolder(page);
        Inventory inv = Bukkit.createInventory(holder, 54,
                Msg.mm("<dark_purple>Tauschboerse <gray>(Seite " + (page + 1) + "/" + (maxPage + 1) + ")"));
        holder.setInventory(inv);

        int start = page * OFFERS_PER_PAGE;
        for (int i = 0; i < OFFERS_PER_PAGE && start + i < all.size(); i++) {
            AuctionOffer offer = all.get(start + i);
            inv.setItem(i, buildOfferIcon(offer, player));
            holder.mapSlot(i, offer.getId());
        }

        if (page > 0) {
            inv.setItem(45, control(Material.ARROW, "<yellow>Vorherige Seite"));
        }
        if (page < maxPage) {
            inv.setItem(53, control(Material.ARROW, "<yellow>Naechste Seite"));
        }
        inv.setItem(48, control(Material.ANVIL, "<green>Angebot erstellen",
                "<gray>Item in die Hand nehmen und",
                "<gray>/tauschen erstellen <Material> <Anzahl>"));
        inv.setItem(49, control(Material.CHEST, "<aqua>Meine Abholungen",
                "<gray>Klick: alle erhaltenen Items abholen."));

        player.openInventory(inv);
    }

    private ItemStack buildOfferIcon(AuctionOffer offer, Player viewer) {
        ItemStack icon = offer.getOffered();
        ItemMeta meta = icon.getItemMeta();
        List<Component> lore = new ArrayList<>();
        if (meta.hasLore() && meta.lore() != null) {
            lore.addAll(meta.lore());
        }
        lore.add(Msg.mm("<!italic><dark_gray>---------------"));
        lore.add(Msg.mm("<!italic><gray>Verkaeufer: <white>" + offer.getSellerName()));
        lore.add(Msg.mm("<!italic><gray>Angebot: <white>" + offer.getOffered().getAmount() + "x "
                + pretty(offer.getOffered().getType())));
        lore.add(Msg.mm("<!italic><gold>Preis: <yellow>" + offer.getWantAmount() + "x "
                + pretty(offer.getWantMaterial())));
        lore.add(Msg.mm("<!italic><dark_gray>---------------"));
        if (offer.getSeller().equals(viewer.getUniqueId())) {
            lore.add(Msg.mm("<!italic><red>Klick: Angebot abbrechen"));
        } else {
            lore.add(Msg.mm("<!italic><green>Klick: kaufen"));
        }
        meta.lore(lore);
        icon.setItemMeta(meta);
        return icon;
    }

    private ItemStack control(Material material, String name, String... loreLines) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Msg.mm("<!italic>" + name));
        if (loreLines.length > 0) {
            List<Component> lore = new ArrayList<>();
            for (String line : loreLines) {
                lore.add(Msg.mm("<!italic>" + line));
            }
            meta.lore(lore);
        }
        item.setItemMeta(meta);
        return item;
    }

    private String pretty(Material material) {
        String s = material.getKey().getKey().replace('_', ' ');
        return s.substring(0, 1).toUpperCase() + s.substring(1);
    }

    // --------------------------------------------------------- Persistierung

    @SuppressWarnings("unchecked")
    private void load() {
        if (offersFile.exists()) {
            YamlConfiguration cfg = YamlConfiguration.loadConfiguration(offersFile);
            ConfigurationSection sec = cfg.getConfigurationSection("offers");
            if (sec != null) {
                for (String key : sec.getKeys(false)) {
                    try {
                        UUID id = UUID.fromString(key);
                        UUID seller = UUID.fromString(sec.getString(key + ".seller"));
                        String sellerName = sec.getString(key + ".sellerName", "?");
                        ItemStack item = sec.getItemStack(key + ".item");
                        Material want = Material.matchMaterial(sec.getString(key + ".want-material", ""));
                        int wantAmount = sec.getInt(key + ".want-amount", 1);
                        long created = sec.getLong(key + ".created", System.currentTimeMillis());
                        if (item != null && want != null) {
                            offers.put(id, new AuctionOffer(id, seller, sellerName, item, want, wantAmount, created));
                        }
                    } catch (IllegalArgumentException ignored) {
                        // defekter Eintrag wird uebersprungen
                    }
                }
            }
        }
        if (pickupsFile.exists()) {
            YamlConfiguration cfg = YamlConfiguration.loadConfiguration(pickupsFile);
            ConfigurationSection sec = cfg.getConfigurationSection("pickups");
            if (sec != null) {
                for (String key : sec.getKeys(false)) {
                    try {
                        UUID id = UUID.fromString(key);
                        List<ItemStack> items = new ArrayList<>();
                        for (Object obj : sec.getList(key, new ArrayList<>())) {
                            if (obj instanceof ItemStack stack) {
                                items.add(stack);
                            }
                        }
                        if (!items.isEmpty()) {
                            pickups.put(id, items);
                        }
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
        }
    }

    public void saveOffers() {
        YamlConfiguration cfg = new YamlConfiguration();
        for (AuctionOffer offer : offers.values()) {
            String base = "offers." + offer.getId();
            cfg.set(base + ".seller", offer.getSeller().toString());
            cfg.set(base + ".sellerName", offer.getSellerName());
            cfg.set(base + ".item", offer.getOffered());
            cfg.set(base + ".want-material", offer.getWantMaterial().name());
            cfg.set(base + ".want-amount", offer.getWantAmount());
            cfg.set(base + ".created", offer.getCreatedAt());
        }
        write(cfg, offersFile);
    }

    public void savePickups() {
        YamlConfiguration cfg = new YamlConfiguration();
        for (Map.Entry<UUID, List<ItemStack>> entry : pickups.entrySet()) {
            cfg.set("pickups." + entry.getKey(), entry.getValue());
        }
        write(cfg, pickupsFile);
    }

    private void write(YamlConfiguration cfg, File file) {
        try {
            if (!file.getParentFile().exists()) {
                file.getParentFile().mkdirs();
            }
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Konnte " + file.getName() + " nicht speichern: " + e.getMessage());
        }
    }

    public void saveAll() {
        saveOffers();
        savePickups();
    }
}
