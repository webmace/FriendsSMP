package de.vigo.friendssmp.grave;

import org.bukkit.Location;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.UUID;

public class Grave {

    private final UUID id;
    private final UUID owner;
    private final String ownerName;
    private final Location block;
    private final List<ItemStack> items;
    private final int xp;
    private final long createdAt;
    private UUID hologramId;
    /** Block, der fuer die Grab-Kiste ersetzt wurde (z. B. Wasser, Gras, Schnee); null = Luft. */
    private String replacedBlock;

    public Grave(UUID id, UUID owner, String ownerName, Location block,
                 List<ItemStack> items, int xp, long createdAt, UUID hologramId) {
        this.id = id;
        this.owner = owner;
        this.ownerName = ownerName;
        this.block = block;
        this.items = items;
        this.xp = xp;
        this.createdAt = createdAt;
        this.hologramId = hologramId;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwner() {
        return owner;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public Location getBlock() {
        return block;
    }

    public List<ItemStack> getItems() {
        return items;
    }

    public int getXp() {
        return xp;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public UUID getHologramId() {
        return hologramId;
    }

    public String getReplacedBlock() {
        return replacedBlock;
    }

    public void setReplacedBlock(String replacedBlock) {
        this.replacedBlock = replacedBlock;
    }

    public void setHologramId(UUID hologramId) {
        this.hologramId = hologramId;
    }
}
