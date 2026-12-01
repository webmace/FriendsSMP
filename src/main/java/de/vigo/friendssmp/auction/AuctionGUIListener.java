package de.vigo.friendssmp.auction;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.InventoryHolder;

import java.util.UUID;

public class AuctionGUIListener implements Listener {

    private final AuctionManager auctions;

    public AuctionGUIListener(AuctionManager auctions) {
        this.auctions = auctions;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (!(holder instanceof AuctionHolder auctionHolder)) {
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
        switch (slot) {
            case 45 -> auctions.openMenu(player, auctionHolder.getPage() - 1);
            case 53 -> auctions.openMenu(player, auctionHolder.getPage() + 1);
            case 48 -> Msg.send(player, "<gray>Item in die Hand nehmen und <white>/tauschen erstellen <Material> <Anzahl><gray> nutzen.");
            case 49 -> {
                player.closeInventory();
                auctions.givePickups(player);
            }
            default -> {
                UUID offerId = auctionHolder.offerAt(slot);
                if (offerId != null) {
                    auctions.buy(player, offerId);
                    auctions.openMenu(player, auctionHolder.getPage());
                }
            }
        }
    }
}
