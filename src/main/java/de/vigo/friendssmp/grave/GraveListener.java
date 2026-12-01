package de.vigo.friendssmp.grave;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;

import java.util.Iterator;

public class GraveListener implements Listener {

    private final GraveManager graves;

    public GraveListener(GraveManager graves) {
        this.graves = graves;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) {
            return;
        }
        Grave grave = graves.getGraveAtBlock(event.getClickedBlock().getLocation());
        if (grave == null) {
            return;
        }
        event.setCancelled(true);
        graves.open(event.getPlayer(), grave);
    }

    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        if (graves.isGraveBlock(event.getBlock().getLocation())) {
            event.setCancelled(true);
            Msg.actionbar(event.getPlayer(), "<red>Oeffne das Grab mit Rechtsklick.");
        }
    }

    @EventHandler
    public void onEntityExplode(EntityExplodeEvent event) {
        protect(event.blockList().iterator());
    }

    @EventHandler
    public void onBlockExplode(BlockExplodeEvent event) {
        protect(event.blockList().iterator());
    }

    private void protect(Iterator<Block> it) {
        while (it.hasNext()) {
            Block block = it.next();
            if (graves.isGraveBlock(block.getLocation())) {
                it.remove();
            }
        }
    }
}
