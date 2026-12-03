package de.vigo.friendssmp.rank;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;

/**
 * Markiert das Rang-GUI und merkt sich, welcher Rang in welchem Slot liegt.
 */
public class RankHolder implements InventoryHolder {

    private final Map<Integer, String> slotToRank = new HashMap<>();
    private Inventory inventory;

    public void mapSlot(int slot, String rankId) {
        slotToRank.put(slot, rankId);
    }

    public String rankAt(int slot) {
        return slotToRank.get(slot);
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
