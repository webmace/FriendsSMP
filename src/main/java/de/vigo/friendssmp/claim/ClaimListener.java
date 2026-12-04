package de.vigo.friendssmp.claim;

import de.vigo.friendssmp.claim.ClaimStore.ChunkPos;
import de.vigo.friendssmp.util.Msg;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.Container;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.data.Openable;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.minecart.ExplosiveMinecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.TNTPrimeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.InventoryHolder;

import java.util.EnumSet;
import java.util.Set;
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
            return;
        }
        // Kiste neben einer Kiste in einem fremden Claim wuerde zur Doppelkiste verschmelzen
        // (und liesse sich dann z. B. per Trichter leeren).
        Block placed = event.getBlockPlaced();
        if (placed.getType() == Material.CHEST || placed.getType() == Material.TRAPPED_CHEST) {
            for (BlockFace face : new BlockFace[]{BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST}) {
                Block neighbor = placed.getRelative(face);
                if (neighbor.getType() == placed.getType() && deny(event.getPlayer(), neighbor)) {
                    event.setCancelled(true);
                    return;
                }
            }
        }
        // Betten u. a.: auch der zweite Block darf nicht in einem fremden Claim landen.
        if (event instanceof BlockMultiPlaceEvent multi) {
            for (BlockState state : multi.getReplacedBlockStates()) {
                if (deny(event.getPlayer(), state.getBlock())) {
                    event.setCancelled(true);
                    return;
                }
            }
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

    // ------------------------------------------------------------ Kisten, Tueren, Redstone

    /** Bloecke mit nicht-geschuetzter Rechtsklick-Funktion bleiben fuer alle nutzbar (z. B. Werkbank). */
    private static final Set<Material> PROTECTED_INTERACT = EnumSet.of(
            Material.LEVER, Material.REPEATER, Material.COMPARATOR, Material.DAYLIGHT_DETECTOR,
            Material.NOTE_BLOCK, Material.JUKEBOX, Material.CAKE, Material.LECTERN,
            Material.CHISELED_BOOKSHELF, Material.DECORATED_POT, Material.BEACON,
            Material.RESPAWN_ANCHOR, Material.COMPOSTER);

    private static boolean isProtectedInteract(Block block) {
        Material type = block.getType();
        return PROTECTED_INTERACT.contains(type)
                || Tag.BUTTONS.isTagged(type)
                || Tag.FLOWER_POTS.isTagged(type)
                || Tag.CANDLE_CAKES.isTagged(type)
                || block.getBlockData() instanceof Openable
                || block.getState(false) instanceof Container;
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (block == null) {
            return;
        }
        Player player = event.getPlayer();
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            if (isProtectedInteract(block) && (deny(player, block) || denyOtherChestHalf(player, block))) {
                event.setCancelled(true);
            }
        } else if (event.getAction() == Action.PHYSICAL) {
            // Druckplatten, Stolperdraht, Ackerland zertrampeln: still abbrechen (wuerde sonst spammen).
            Material type = block.getType();
            boolean physical = Tag.PRESSURE_PLATES.isTagged(type) || type == Material.TRIPWIRE
                    || type == Material.FARMLAND || type == Material.TURTLE_EGG;
            if (physical && !claims.canBuild(player, block.getLocation())) {
                event.setCancelled(true);
            }
        }
    }

    /** Doppelkiste ueber die Claim-Grenze: auch die andere Haelfte pruefen. */
    private boolean denyOtherChestHalf(Player player, Block block) {
        if (!(block.getState(false) instanceof Chest chest)
                || !(chest.getInventory().getHolder() instanceof DoubleChest dc)) {
            return false;
        }
        for (InventoryHolder side : new InventoryHolder[]{dc.getLeftSide(), dc.getRightSide()}) {
            if (side instanceof BlockState half && deny(player, half.getBlock())) {
                return true;
            }
        }
        return false;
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
        Player player = ClaimManager.playerOf(event.getPrimingEntity());
        if (player != null && deny(player, event.getBlock())) {
            event.setCancelled(true);
        }
    }

    /**
     * TNT (auch von ausserhalb gezuendet) zerstoert keine fremden Claims.
     * Mit claims.block-mob-griefing gilt das auch fuer Creeper, Ghast-Feuerbaelle, Wither usw.
     */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onEntityExplode(EntityExplodeEvent event) {
        Entity entity = event.getEntity();
        UUID actor;
        if (entity instanceof TNTPrimed tnt) {
            Player source = ClaimManager.playerOf(tnt.getSource());
            actor = source == null ? null : source.getUniqueId();
        } else if (entity instanceof ExplosiveMinecart || claims.blockMobGriefing()) {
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
