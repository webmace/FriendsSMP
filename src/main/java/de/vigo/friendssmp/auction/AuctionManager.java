package de.vigo.friendssmp.auction;

import de.vigo.friendssmp.bounty.BountyManager;
import de.vigo.friendssmp.economy.EconomyManager;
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
    /** Vorschlagspreis im Verkaufen-Menue. */
    public static final long DEFAULT_PRICE = 100;
    public static final long MAX_PRICE = 1_000_000_000L;

    // Slots im Verkaufen-Menue
    public static final int SELL_MINUS_1000 = 9;
    public static final int SELL_MINUS_100 = 10;
    public static final int SELL_MINUS_10 = 11;
    public static final int SELL_ITEM = 13;
    public static final int SELL_PLUS_10 = 15;
    public static final int SELL_PLUS_100 = 16;
    public static final int SELL_PLUS_1000 = 17;
    public static final int SELL_CANCEL = 21;
    public static final int SELL_CONFIRM = 23;

    // Slots in der Boerse
    public static final int SLOT_PREV = 45;
    public static final int SLOT_BALANCE = 46;
    public static final int SLOT_HELP = 47;
    public static final int SLOT_SELL = 49;
    public static final int SLOT_PICKUP = 51;
    public static final int SLOT_NEXT = 53;

    private final Plugin plugin;
    private final EconomyManager economy;
    private BountyManager bounty;
    private final File offersFile;
    private final File pickupsFile;

    private final Map<UUID, AuctionOffer> offers = new LinkedHashMap<>();
    private final Map<UUID, List<ItemStack>> pickups = new LinkedHashMap<>();

    public AuctionManager(Plugin plugin, EconomyManager economy) {
        this.plugin = plugin;
        this.economy = economy;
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
                seller.getName(), offered, wantMaterial, wantAmount, 0, System.currentTimeMillis());
        offers.put(offer.getId(), offer);
        saveOffers();

        Msg.send(seller, "<green>Angebot erstellt: <white>" + offered.getAmount() + "x " + pretty(offered.getType())
                + " <gray>fuer <white>" + wantAmount + "x " + pretty(wantMaterial) + "<gray>.");
        return true;
    }

    /** Einfacher Verkauf: Item in der Hand fuer Taler anbieten. */
    public boolean createSale(Player seller, long price) {
        ItemStack inHand = seller.getInventory().getItemInMainHand();
        if (inHand == null || inHand.getType().isAir()) {
            Msg.send(seller, "<red>Nimm das Item, das du verkaufen willst, in die Hand.");
            return false;
        }
        if (price < 1 || price > MAX_PRICE) {
            Msg.send(seller, "<red>Der Preis muss zwischen 1 und " + economy.format(MAX_PRICE) + " liegen.");
            return false;
        }
        ItemStack offered = inHand.clone();
        seller.getInventory().setItemInMainHand(null);

        AuctionOffer offer = new AuctionOffer(UUID.randomUUID(), seller.getUniqueId(),
                seller.getName(), offered, null, 0, price, System.currentTimeMillis());
        offers.put(offer.getId(), offer);
        saveOffers();
        Msg.send(seller, "<green>Du verkaufst jetzt <white>" + offered.getAmount() + "x " + pretty(offered.getType())
                + " <green>fuer <gold>" + economy.format(price) + "<green>. Das Geld kommt automatisch auf dein Konto.");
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

        if (offer.isForMoney()) {
            buyForMoney(buyer, offer);
            return;
        }

        if (countPlain(buyer, offer.getWantMaterial()) < offer.getWantAmount()) {
            Msg.send(buyer, "<red>Du hast nicht genug: <white>" + offer.getWantAmount() + "x "
                    + pretty(offer.getWantMaterial()) + "<red> benoetigt.");
            return;
        }

        // Preis abziehen
        takePlain(buyer, offer.getWantMaterial(), offer.getWantAmount());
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

    private void buyForMoney(Player buyer, AuctionOffer offer) {
        long price = offer.getPrice();
        if (!economy.withdraw(buyer.getUniqueId(), price)) {
            Msg.send(buyer, "<red>Zu wenig Geld: du brauchst <gold>" + economy.format(price)
                    + "<red>, hast aber nur <gold>" + economy.format(economy.getBalance(buyer.getUniqueId())) + "<red>.");
            return;
        }
        offers.remove(offer.getId());
        saveOffers();
        economy.deposit(offer.getSeller(), price);
        giveOrStore(buyer, offer.getOffered());

        Msg.send(buyer, "<green>Gekauft: <white>" + offer.getOffered().getAmount() + "x "
                + pretty(offer.getOffered().getType()) + " <green>fuer <gold>" + economy.format(price) + "<green>.");
        Player seller = Bukkit.getPlayer(offer.getSeller());
        if (seller != null && seller.isOnline()) {
            Msg.send(seller, "<green>" + buyer.getName() + " hat dein <white>" + pretty(offer.getOffered().getType())
                    + " <green>gekauft: <gold>+" + economy.format(price) + "<green>.");
        }
    }

    public void setBounty(BountyManager bounty) {
        this.bounty = bounty;
    }

    /**
     * Mit Kopfgeld bezahlen: Spielerkoepfe aus dem Inventar werden zu ihrem Kopfgeld-Wert
     * eingesetzt (guenstigste zuerst). Zu viel Bezahltes kommt als Taler aufs Konto.
     */
    public void buyWithHeads(Player buyer, UUID offerId) {
        AuctionOffer offer = offers.get(offerId);
        if (offer == null) {
            Msg.send(buyer, "<red>Dieses Angebot gibt es nicht mehr.");
            return;
        }
        if (offer.getSeller().equals(buyer.getUniqueId())) {
            cancelOffer(buyer, offerId);
            return;
        }
        if (!offer.isForMoney() || bounty == null) {
            Msg.send(buyer, "<red>Mit Kopfgeld kann man nur Taler-Angebote bezahlen.");
            return;
        }
        long price = offer.getPrice();
        ItemStack[] contents = buyer.getInventory().getStorageContents();
        List<Integer> headSlots = new ArrayList<>();
        long totalAvailable = 0;
        for (int i = 0; i < contents.length; i++) {
            long v = bounty.headValue(contents[i]);
            if (v > 0) {
                headSlots.add(i);
                totalAvailable += v * contents[i].getAmount();
            }
        }
        if (totalAvailable < price) {
            Msg.send(buyer, "<red>Deine Koepfe sind nur <gold>" + economy.format(totalAvailable)
                    + "<red> wert, du brauchst <gold>" + economy.format(price) + "<red>.");
            return;
        }
        headSlots.sort(Comparator.comparingLong(i -> bounty.headValue(contents[i])));
        long paid = 0;
        int used = 0;
        for (int slot : headSlots) {
            if (paid >= price) {
                break;
            }
            ItemStack stack = contents[slot];
            long v = bounty.headValue(stack);
            long need = (price - paid + v - 1) / v;
            int take = (int) Math.min(stack.getAmount(), need);
            paid += v * take;
            used += take;
            stack.setAmount(stack.getAmount() - take);
            buyer.getInventory().setItem(slot, stack.getAmount() <= 0 ? null : stack);
        }

        offers.remove(offer.getId());
        saveOffers();
        economy.deposit(offer.getSeller(), price);
        long change = paid - price;
        if (change > 0) {
            economy.deposit(buyer.getUniqueId(), change);
        }
        giveOrStore(buyer, offer.getOffered());

        Msg.send(buyer, "<green>Gekauft mit <white>" + used + (used == 1 ? " Kopf" : " Koepfen")
                + "<green> (Kopfgeld <gold>" + economy.format(paid) + "<green>)"
                + (change > 0 ? ", Wechselgeld <gold>+" + economy.format(change) + "<green>." : "."));
        Player seller = Bukkit.getPlayer(offer.getSeller());
        if (seller != null && seller.isOnline()) {
            Msg.send(seller, "<green>" + buyer.getName() + " hat dein <white>" + pretty(offer.getOffered().getType())
                    + " <green>gekauft: <gold>+" + economy.format(price) + "<green>.");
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

    /** Normales Item ohne Extras; eine geaenderte Stapelgroesse (stack-sizes) zaehlt nicht als Extra. */
    private static boolean isPlain(ItemStack item, Material type) {
        if (item == null || item.getType() != type) {
            return false;
        }
        ItemStack plain = new ItemStack(type);
        if (item.isSimilar(plain)) {
            return true;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasMaxStackSize()) {
            return false;
        }
        meta.setMaxStackSize(null);
        ItemStack copy = item.clone();
        copy.setItemMeta(meta);
        return copy.isSimilar(plain);
    }

    private static int countPlain(Player player, Material type) {
        int sum = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (isPlain(item, type)) {
                sum += item.getAmount();
            }
        }
        return sum;
    }

    private static void takePlain(Player player, Material type, int amount) {
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int i = 0; i < contents.length && amount > 0; i++) {
            ItemStack item = contents[i];
            if (!isPlain(item, type)) {
                continue;
            }
            int take = Math.min(amount, item.getAmount());
            amount -= take;
            if (take == item.getAmount()) {
                contents[i] = null;
            } else {
                item.setAmount(item.getAmount() - take);
            }
        }
        player.getInventory().setStorageContents(contents);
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

        ItemStack bar = control(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int i = 45; i < 54; i++) {
            inv.setItem(i, bar);
        }
        if (page > 0) {
            inv.setItem(SLOT_PREV, control(Material.ARROW, "<yellow>Vorherige Seite"));
        }
        if (page < maxPage) {
            inv.setItem(SLOT_NEXT, control(Material.ARROW, "<yellow>Naechste Seite"));
        }
        inv.setItem(SLOT_BALANCE, control(Material.GOLD_NUGGET, "<gold>Dein Geld: <yellow>"
                + economy.format(economy.getBalance(player.getUniqueId()))));
        inv.setItem(SLOT_HELP, control(Material.BOOK, "<aqua>So geht's",
                "<white>Kaufen: <gray>Linksklick = Taler,",
                "<gray>Rechtsklick = mit Spielerkoepfen (Kopfgeld).",
                "<white>Verkaufen: <gray>Item in die Hand nehmen,",
                "<gray>dann auf den <green>Smaragd<gray> klicken",
                "<gray>oder <white>/ah <Preis><gray> eingeben.",
                "<white>Eigenes Angebot: <gray>anklicken = zurueck.",
                "<gray>Geld kommt automatisch aufs Konto."));
        ItemStack hand = player.getInventory().getItemInMainHand();
        inv.setItem(SLOT_SELL, control(Material.EMERALD, "<green><bold>Item verkaufen</bold>",
                hand == null || hand.getType().isAir()
                        ? "<red>Nimm zuerst ein Item in die Hand."
                        : "<gray>In der Hand: <white>" + hand.getAmount() + "x " + pretty(hand.getType()),
                "<yellow>Klicken, Preis waehlen, fertig."));
        if (pickups.containsKey(player.getUniqueId())) {
            inv.setItem(SLOT_PICKUP, control(Material.CHEST, "<aqua>Abholungen bereit!",
                    "<gray>Klick: Items aus Tauschgeschaeften abholen."));
        }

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
        if (offer.isForMoney()) {
            lore.add(Msg.mm("<!italic><gold>Preis: <yellow>" + economy.format(offer.getPrice())));
        } else {
            lore.add(Msg.mm("<!italic><gold>Tausch gegen: <yellow>" + offer.getWantAmount() + "x "
                    + pretty(offer.getWantMaterial())));
        }
        lore.add(Msg.mm("<!italic><dark_gray>---------------"));
        if (offer.getSeller().equals(viewer.getUniqueId())) {
            lore.add(Msg.mm("<!italic><red>Klick: Angebot abbrechen"));
        } else if (offer.isForMoney()) {
            lore.add(Msg.mm("<!italic><green>Linksklick: mit Talern kaufen"));
            lore.add(Msg.mm("<!italic><gold>Rechtsklick: mit Kopfgeld (Koepfen) bezahlen"));
        } else {
            lore.add(Msg.mm("<!italic><green>Klick: tauschen"));
        }
        meta.lore(lore);
        icon.setItemMeta(meta);
        return icon;
    }

    /** Verkaufen-Menue: Preis mit Knoepfen einstellen und bestaetigen. */
    public void openSellMenu(Player player, long price) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand == null || hand.getType().isAir()) {
            Msg.send(player, "<red>Nimm das Item, das du verkaufen willst, in die Hand.");
            player.closeInventory();
            return;
        }
        price = Math.clamp(price, 1, MAX_PRICE);
        AuctionSellHolder holder = new AuctionSellHolder(hand.clone(), player.getInventory().getHeldItemSlot(), price);
        Inventory inv = Bukkit.createInventory(holder, 27, Msg.mm("<dark_green>Verkaufen <gray>- Preis waehlen"));
        holder.setInventory(inv);

        ItemStack filler = control(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < inv.getSize(); i++) {
            inv.setItem(i, filler);
        }
        inv.setItem(SELL_MINUS_1000, control(Material.RED_STAINED_GLASS_PANE, "<red>- 1.000"));
        inv.setItem(SELL_MINUS_100, control(Material.RED_STAINED_GLASS_PANE, "<red>- 100"));
        inv.setItem(SELL_MINUS_10, control(Material.RED_STAINED_GLASS_PANE, "<red>- 10"));
        inv.setItem(SELL_PLUS_10, control(Material.LIME_STAINED_GLASS_PANE, "<green>+ 10"));
        inv.setItem(SELL_PLUS_100, control(Material.LIME_STAINED_GLASS_PANE, "<green>+ 100"));
        inv.setItem(SELL_PLUS_1000, control(Material.LIME_STAINED_GLASS_PANE, "<green>+ 1.000"));

        ItemStack preview = hand.clone();
        ItemMeta meta = preview.getItemMeta();
        List<Component> lore = new ArrayList<>();
        lore.add(Msg.mm("<!italic><dark_gray>---------------"));
        lore.add(Msg.mm("<!italic><gold>Preis: <yellow><bold>" + economy.format(price)));
        meta.lore(lore);
        preview.setItemMeta(meta);
        inv.setItem(SELL_ITEM, preview);

        inv.setItem(SELL_CANCEL, control(Material.BARRIER, "<red>Abbrechen"));
        inv.setItem(SELL_CONFIRM, control(Material.EMERALD_BLOCK, "<green><bold>Fuer " + economy.format(price) + " verkaufen</bold>",
                "<gray>Das Item kommt in die Boerse,",
                "<gray>das Geld spaeter auf dein Konto."));
        player.openInventory(inv);
    }

    /** Bestaetigt den Verkauf aus dem Verkaufen-Menue (nur wenn noch dasselbe Item in der Hand liegt). */
    public void confirmSale(Player player, AuctionSellHolder holder) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (player.getInventory().getHeldItemSlot() != holder.getHeldSlot()
                || hand == null || !hand.isSimilar(holder.getSnapshot())
                || hand.getAmount() != holder.getSnapshot().getAmount()) {
            Msg.send(player, "<red>Das Item in deiner Hand hat sich geaendert - bitte nochmal.");
            player.closeInventory();
            return;
        }
        if (createSale(player, holder.getPrice())) {
            openMenu(player, 0);
        } else {
            player.closeInventory();
        }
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
                        long price = sec.getLong(key + ".price", 0);
                        long created = sec.getLong(key + ".created", System.currentTimeMillis());
                        if (item != null && (want != null || price > 0)) {
                            offers.put(id, new AuctionOffer(id, seller, sellerName, item,
                                    want, want != null ? wantAmount : 0, want != null ? 0 : price, created));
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
            if (offer.isForMoney()) {
                cfg.set(base + ".price", offer.getPrice());
            } else {
                cfg.set(base + ".want-material", offer.getWantMaterial().name());
                cfg.set(base + ".want-amount", offer.getWantAmount());
            }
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
