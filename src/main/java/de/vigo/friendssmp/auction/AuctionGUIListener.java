package de.vigo.friendssmp.auction;

import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.InventoryHolder;

import java.util.UUID;

public class AuctionGUIListener implements Listener {

    /** Doppelklick-Schutz: nach einem Klick auf ein Angebot rutscht die Liste nach. */
    private static final long OFFER_CLICK_COOLDOWN_MS = 750;

    private final AuctionManager auctions;
    private final java.util.Map<UUID, Long> lastOfferClick = new java.util.HashMap<>();

    public AuctionGUIListener(AuctionManager auctions) {
        this.auctions = auctions;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (!(holder instanceof AuctionHolder) && !(holder instanceof AuctionSellHolder)) {
            return;
        }
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        // Nur Klicks im oberen (GUI-)Inventar behandeln.
        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(event.getView().getTopInventory())) {
            return;
        }
        int slot = event.getSlot();

        if (holder instanceof AuctionSellHolder sell) {
            long price = sell.getPrice();
            long step = switch (slot) {
                case AuctionManager.SELL_MINUS_1000 -> -1000;
                case AuctionManager.SELL_MINUS_100 -> -100;
                case AuctionManager.SELL_MINUS_10 -> -10;
                case AuctionManager.SELL_PLUS_10 -> 10;
                case AuctionManager.SELL_PLUS_100 -> 100;
                case AuctionManager.SELL_PLUS_1000 -> 1000;
                default -> 0;
            };
            if (step != 0) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, step > 0 ? 1.3f : 0.9f);
                auctions.openSellMenu(player, price + step);
            } else if (slot == AuctionManager.SELL_CONFIRM) {
                auctions.confirmSale(player, sell);
            } else if (slot == AuctionManager.SELL_CANCEL) {
                auctions.openMenu(player, 0);
            }
            return;
        }

        AuctionHolder auctionHolder = (AuctionHolder) holder;
        switch (slot) {
            case AuctionManager.SLOT_PREV -> auctions.openMenu(player, auctionHolder.getPage() - 1);
            case AuctionManager.SLOT_NEXT -> auctions.openMenu(player, auctionHolder.getPage() + 1);
            case AuctionManager.SLOT_SELL -> auctions.openSellMenu(player, AuctionManager.DEFAULT_PRICE);
            case AuctionManager.SLOT_PICKUP -> {
                player.closeInventory();
                auctions.givePickups(player);
            }
            default -> {
                UUID offerId = auctionHolder.offerAt(slot);
                if (offerId != null) {
                    long now = System.currentTimeMillis();
                    if (now - lastOfferClick.getOrDefault(player.getUniqueId(), 0L) < OFFER_CLICK_COOLDOWN_MS) {
                        return;
                    }
                    lastOfferClick.put(player.getUniqueId(), now);
                    if (event.isRightClick()) {
                        auctions.buyWithHeads(player, offerId);
                    } else {
                        auctions.buy(player, offerId);
                    }
                    auctions.openMenu(player, auctionHolder.getPage());
                }
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof AuctionHolder || holder instanceof AuctionSellHolder) {
            event.setCancelled(true);
        }
    }
}
