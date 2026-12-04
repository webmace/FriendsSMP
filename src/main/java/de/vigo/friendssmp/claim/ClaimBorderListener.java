package de.vigo.friendssmp.claim;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Ravager;
import org.bukkit.entity.Wither;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;

import java.util.EnumSet;
import java.util.Set;

/**
 * Schutz vor Wirkungen ueber die Claim-Grenze (Kolben, Fluessigkeiten, Feuer, Werfer)
 * und vor Mobs, die Bloecke veraendern (Endermen, Ravager, Wither).
 * Regel: Von aussen darf nur wirken, was demselben (oder einem vertrauten) Besitzer gehoert.
 */
public class ClaimBorderListener implements Listener {

    /** Werfer-Items, die Bloecke setzen oder entfernen. */
    private static final Set<Material> RISKY_DISPENSE = EnumSet.of(
            Material.WATER_BUCKET, Material.LAVA_BUCKET, Material.POWDER_SNOW_BUCKET, Material.BUCKET,
            Material.FLINT_AND_STEEL, Material.FIRE_CHARGE, Material.TNT,
            Material.PUFFERFISH_BUCKET, Material.SALMON_BUCKET, Material.COD_BUCKET,
            Material.TROPICAL_FISH_BUCKET, Material.AXOLOTL_BUCKET, Material.TADPOLE_BUCKET);

    private final ClaimManager claims;

    public ClaimBorderListener(ClaimManager claims) {
        this.claims = claims;
    }

    private boolean crosses(Block from, Block to) {
        return !claims.canCross(from.getLocation(), to.getLocation());
    }

    // ------------------------------------------------------------ Kolben

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        Block piston = event.getBlock();
        BlockFace dir = event.getDirection();
        if (crosses(piston, piston.getRelative(dir))) {
            event.setCancelled(true);
            return;
        }
        for (Block moved : event.getBlocks()) {
            if (crosses(piston, moved) || crosses(piston, moved.getRelative(dir))) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        Block piston = event.getBlock();
        for (Block moved : event.getBlocks()) {
            if (crosses(piston, moved)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    // ------------------------------------------------------------ Fluessigkeiten

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onFlow(BlockFromToEvent event) {
        if (crosses(event.getBlock(), event.getToBlock())) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------ Feuer

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onSpread(BlockSpreadEvent event) {
        Material type = event.getSource().getType();
        if ((type == Material.FIRE || type == Material.SOUL_FIRE) && crosses(event.getSource(), event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onBurn(BlockBurnEvent event) {
        Block source = event.getIgnitingBlock();
        if (source != null && crosses(source, event.getBlock())) {
            event.setCancelled(true);
        }
    }

    /** Entzuendung ohne Spieler (Ausbreitung, Lava) ueber die Grenze. */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onIgnite(BlockIgniteEvent event) {
        Block source = event.getIgnitingBlock();
        if (event.getPlayer() == null && source != null && crosses(source, event.getBlock())) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------ Werfer / Spender

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onDispense(BlockDispenseEvent event) {
        Block block = event.getBlock();
        if (!RISKY_DISPENSE.contains(event.getItem().getType())
                || !(block.getBlockData() instanceof Directional directional)) {
            return;
        }
        if (crosses(block, block.getRelative(directional.getFacing()))) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------ Mobs

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onMobChangeBlock(EntityChangeBlockEvent event) {
        Entity entity = event.getEntity();
        boolean griefer = entity instanceof Enderman || entity instanceof Ravager || entity instanceof Wither;
        if (griefer && claims.blockMobGriefing() && claims.ownerAt(event.getBlock().getLocation()) != null) {
            event.setCancelled(true);
        }
    }
}
