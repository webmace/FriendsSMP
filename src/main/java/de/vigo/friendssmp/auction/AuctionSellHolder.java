package de.vigo.friendssmp.auction;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/** Preis-Auswahl beim Verkaufen: merkt sich Item, Hotbar-Slot und aktuellen Preis. */
public class AuctionSellHolder implements InventoryHolder {

    private final ItemStack snapshot;
    private final int heldSlot;
    private final long price;
    private Inventory inventory;

    public AuctionSellHolder(ItemStack snapshot, int heldSlot, long price) {
        this.snapshot = snapshot;
        this.heldSlot = heldSlot;
        this.price = price;
    }

    public ItemStack getSnapshot() {
        return snapshot;
    }

    public int getHeldSlot() {
        return heldSlot;
    }

    public long getPrice() {
        return price;
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
