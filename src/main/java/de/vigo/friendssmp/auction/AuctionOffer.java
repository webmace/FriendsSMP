package de.vigo.friendssmp.auction;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

/**
 * Ein Tauschangebot: Verkaeufer gibt {@code offered} und moechte dafuer
 * {@code wantAmount}x {@code wantMaterial}.
 */
public class AuctionOffer {

    private final UUID id;
    private final UUID seller;
    private final String sellerName;
    private final ItemStack offered;
    private final Material wantMaterial;
    private final int wantAmount;
    private final long createdAt;

    public AuctionOffer(UUID id, UUID seller, String sellerName, ItemStack offered,
                        Material wantMaterial, int wantAmount, long createdAt) {
        this.id = id;
        this.seller = seller;
        this.sellerName = sellerName;
        this.offered = offered;
        this.wantMaterial = wantMaterial;
        this.wantAmount = wantAmount;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getSeller() {
        return seller;
    }

    public String getSellerName() {
        return sellerName;
    }

    public ItemStack getOffered() {
        return offered.clone();
    }

    public Material getWantMaterial() {
        return wantMaterial;
    }

    public int getWantAmount() {
        return wantAmount;
    }

    public long getCreatedAt() {
        return createdAt;
    }
}
