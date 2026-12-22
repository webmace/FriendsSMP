package de.vigo.friendssmp.auction;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

/**
 * Ein Angebot in der Tauschboerse. Entweder fuer Taler ({@code price} &gt; 0, Standard)
 * oder als Item-Tausch ({@code wantAmount}x {@code wantMaterial}).
 */
public class AuctionOffer {

    private final UUID id;
    private final UUID seller;
    private final String sellerName;
    private final ItemStack offered;
    private final Material wantMaterial;
    private final int wantAmount;
    private final long price;
    private final long createdAt;

    public AuctionOffer(UUID id, UUID seller, String sellerName, ItemStack offered,
                        Material wantMaterial, int wantAmount, long price, long createdAt) {
        this.id = id;
        this.seller = seller;
        this.sellerName = sellerName;
        this.offered = offered;
        this.wantMaterial = wantMaterial;
        this.wantAmount = wantAmount;
        this.price = price;
        this.createdAt = createdAt;
    }

    /** true = Verkauf fuer Taler, false = Item-Tausch. */
    public boolean isForMoney() {
        return wantMaterial == null;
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

    public long getPrice() {
        return price;
    }

    public long getCreatedAt() {
        return createdAt;
    }
}
