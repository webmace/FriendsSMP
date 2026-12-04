package de.vigo.friendssmp.claim;

import de.vigo.friendssmp.claim.ClaimStore.ChunkPos;
import de.vigo.friendssmp.util.Msg;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.minecart.ExplosiveMinecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.TNTPrimeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;

import java.util.UUID;

/**
 * Griefing-Schutz in geclaimten Chunks und Klicks im Karten-GUI.
 * Geprueft wird immer der betroffene Block, nicht die Position des Spielers.
 */
public class ClaimListener implements Listener {

    private final ClaimManager claims;

    public ClaimListener(ClaimManager claims) {
        this.claims = claims;
    }

    private boolean deny(Player player, Block block) {
        if (claims.canBuild(player, block.getLocation())) {
            return false;
        }
        Msg.actionbar(player, "<red>Dieses Gebiet gehoert <white>" + claims.nameOf(claims.ownerAt(block.getLocation())) + "<red>.");
        return true;
    }

    // ------------------------------------------------------------ Bauen / Abbauen

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onBreak(BlockBreakEvent event) {
        if (deny(event.getPlayer(), event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onPlace(BlockPlaceEvent event) {
        if (deny(event.getPlayer(), event.getBlockPlaced())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        if (deny(event.getPlayer(), event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onBucketFill(PlayerBucketFillEvent event) {
        if (deny(event.getPlayer(), event.getBlockClicked())) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------ Kisten

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || block == null) {
            return;
        }
        if (block.getState(false) instanceof Container && deny(event.getPlayer(), block)) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------ Feuer / TNT

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onIgnite(BlockIgniteEvent event) {
        Player player = event.getPlayer();
        if (player != null && deny(player, event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onTntPrime(TNTPrimeEvent event) {
        Player player = asPlayer(event.getPrimingEntity());
        if (player != null && deny(player, event.getBlock())) {
            event.setCancelled(true);
        }
    }

    /** TNT (auch von ausserhalb gezuendet) zerstoert keine fremden Claims. */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onEntityExplode(EntityExplodeEvent event) {
        Entity entity = event.getEntity();
        UUID actor;
        if (entity instanceof TNTPrimed tnt) {
            Player source = asPlayer(tnt.getSource());
            actor = source == null ? null : source.getUniqueId();
        } else if (entity instanceof ExplosiveMinecart) {
            actor = null;
        } else {
            return;
        }
        event.blockList().removeIf(b -> !claims.canAffect(actor, b.getLocation()));
    }

    /** Explodierende Bloecke (z. B. Betten, Seelenanker) zerstoeren keine Claims. */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(b -> !claims.canAffect(null, b.getLocation()));
    }

    private static Player asPlayer(Entity entity) {
        if (entity instanceof Player p) {
            return p;
        }
        if (entity instanceof Projectile proj && proj.getShooter() instanceof Player p) {
            return p;
        }
        return null;
    }

    // ------------------------------------------------------------ Karten-GUI

    @EventHandler
    public void onMapClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof ClaimMap map)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)
                || event.getClickedInventory() == null
                || !event.getClickedInventory().equals(event.getView().getTopInventory())) {
            return;
        }
        switch (event.getSlot()) {
            case ClaimMap.SLOT_WEST -> map.pan(-1, 0);
            case ClaimMap.SLOT_EAST -> map.pan(1, 0);
            case ClaimMap.SLOT_NORTH -> map.pan(0, -1);
            case ClaimMap.SLOT_SOUTH -> map.pan(0, 1);
            case ClaimMap.SLOT_CENTER -> map.recenter();
            case ClaimMap.SLOT_CLOSE -> player.closeInventory();
            default -> {
                ChunkPos pos = map.chunkAt(event.getSlot());
                if (pos == null) {
                    return;
                }
                UUID owner = claims.ownerOf(pos);
                if (owner == null) {
                    claims.claim(player, pos);
                } else if (owner.equals(player.getUniqueId()) && event.isShiftClick()) {
                    claims.unclaim(player, pos);
                } else {
                    return;
                }
                map.render();
            }
        }
    }

    @EventHandler
    public void onMapDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof ClaimMap) {
            event.setCancelled(true);
        }
    }
}
