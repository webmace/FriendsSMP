package de.vigo.friendssmp.rank;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

public class RankGUIListener implements Listener {

    private final RankManager ranks;

    public RankGUIListener(RankManager ranks) {
        this.ranks = ranks;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof RankHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (event.getClickedInventory() == null
                || !event.getClickedInventory().equals(event.getView().getTopInventory())) {
            return;
        }
        String rankId = holder.rankAt(event.getSlot());
        if (rankId != null) {
            player.closeInventory();
            ranks.purchase(player, rankId);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof RankHolder) {
            event.setCancelled(true);
        }
    }
}
