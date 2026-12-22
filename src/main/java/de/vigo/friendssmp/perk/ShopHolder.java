package de.vigo.friendssmp.perk;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;

/** Markiert das /shop-Menue (Prime/Suprime). */
public class ShopHolder implements InventoryHolder {

    private final Map<Integer, String> slotToTier = new HashMap<>();
    private Inventory inventory;

    public void mapSlot(int slot, String tier) {
        slotToTier.put(slot, tier);
    }

    public String tierAt(int slot) {
        return slotToTier.get(slot);
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
