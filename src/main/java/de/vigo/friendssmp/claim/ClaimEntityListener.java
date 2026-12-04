package de.vigo.friendssmp.claim;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Animals;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerLeashEntityEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerShearEntityEvent;
import org.bukkit.event.player.PlayerUnleashEntityEvent;

/**
 * Schutz fuer Entities in Claims: Rahmen, Gemaelde, Ruestungsstaender, Tiere und Dorfbewohner.
 */
public class ClaimEntityListener implements Listener {

    private final ClaimManager claims;

    public ClaimEntityListener(ClaimManager claims) {
        this.claims = claims;
    }

    private boolean deny(Player player, Entity entity) {
        if (player == null || claims.canBuild(player, entity.getLocation())) {
            return false;
        }
        Msg.actionbar(player, "<red>Dieses Gebiet gehoert <white>"
                + claims.nameOf(claims.ownerAt(entity.getLocation())) + "<red>.");
        return true;
    }

    private static boolean isProtectedEntity(Entity entity) {
        return entity instanceof Hanging || entity instanceof ArmorStand
                || entity instanceof Animals || entity instanceof AbstractVillager;
    }

    /** Schlagen/Beschiessen: Rahmen-Item herausschlagen, Staender zerstoeren, Tiere toeten. */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (isProtectedEntity(event.getEntity())
                && deny(ClaimManager.playerOf(event.getDamager()), event.getEntity())) {
            event.setCancelled(true);
        }
    }

    /** Explosionen zerstoeren in Claims keine Ruestungsstaender und Rahmen-Inhalte. */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onExplosionDamage(EntityDamageEvent event) {
        EntityDamageEvent.DamageCause cause = event.getCause();
        boolean explosion = cause == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION
                || cause == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION;
        Entity entity = event.getEntity();
        if (explosion && (entity instanceof ArmorStand || entity instanceof ItemFrame)
                && claims.ownerAt(entity.getLocation()) != null) {
            event.setCancelled(true);
        }
    }

    /** Rahmen: Item hineinlegen, drehen oder herausnehmen. */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (event.getRightClicked() instanceof ItemFrame && deny(event.getPlayer(), event.getRightClicked())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onArmorStand(PlayerArmorStandManipulateEvent event) {
        if (deny(event.getPlayer(), event.getRightClicked())) {
            event.setCancelled(true);
        }
    }

    /** Rahmen, Gemaelde und Leinenknoten abreissen. */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onHangingBreakByEntity(HangingBreakByEntityEvent event) {
        if (deny(ClaimManager.playerOf(event.getRemover()), event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onHangingExplode(HangingBreakEvent event) {
        if (event.getCause() == HangingBreakEvent.RemoveCause.EXPLOSION
                && claims.ownerAt(event.getEntity().getLocation()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onHangingPlace(HangingPlaceEvent event) {
        if (deny(event.getPlayer(), event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onLeash(PlayerLeashEntityEvent event) {
        if (deny(event.getPlayer(), event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onUnleash(PlayerUnleashEntityEvent event) {
        if (deny(event.getPlayer(), event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void onShear(PlayerShearEntityEvent event) {
        if (deny(event.getPlayer(), event.getEntity())) {
            event.setCancelled(true);
        }
    }
}
