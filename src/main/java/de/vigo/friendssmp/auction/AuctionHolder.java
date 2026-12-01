package de.vigo.friendssmp.auction;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Markiert das Tauschboersen-GUI und merkt sich, welches Angebot in welchem
 * Slot liegt sowie die aktuelle Seite.
 */
public class AuctionHolder implements InventoryHolder {

    private final int page;
    private final Map<Integer, UUID> slotToOffer = new HashMap<>();
    private Inventory inventory;

    public AuctionHolder(int page) {
        this.page = page;
    }

    public int getPage() {
        return page;
    }

    public void mapSlot(int slot, UUID offerId) {
        slotToOffer.put(slot, offerId);
    }

    public UUID offerAt(int slot) {
        return slotToOffer.get(slot);
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
