package de.vigo.friendssmp.scythe;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.ShapedRecipe;

import java.util.Map;

/**
 * Listener fuer die Schattensense: Crafting-Freigabe, GUI-Klicks und Animationen.
 */
public class ShadowScytheListener implements Listener {

    private final ShadowScytheManager manager;

    public ShadowScytheListener(ShadowScytheManager manager) {
        this.manager = manager;
    }

    @EventHandler
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        Recipe recipe = event.getRecipe();
        if (recipe instanceof ShapedRecipe shaped && shaped.getKey().equals(manager.getRecipeKey())) {
            if (!manager.isEnabled()) {
                event.getInventory().setResult(null);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        Recipe recipe = event.getRecipe();
        if (!(recipe instanceof ShapedRecipe shaped) || !shaped.getKey().equals(manager.getRecipeKey())) {
            return;
        }
        if (!manager.isEnabled()) {
            event.setCancelled(true);
            return;
        }
        if (event.getWhoClicked() instanceof Player player) {
            player.getWorld().playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 0.8f);
            Bukkit.broadcast(Msg.pre("<white>" + player.getName()
                    + " <light_purple>hat die <bold>Schattensense</bold> aus dem Enderdrachenei geschmiedet!"));
        }
    }

    @EventHandler
    public void onGuiClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof ShadowScytheHolder)) {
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
        if (!player.hasPermission(ShadowScytheManager.ADMIN_PERM)) {
            return;
        }

        int slot = event.getSlot();
        if (slot == ShadowScytheManager.SLOT_TOGGLE) {
            boolean now = manager.toggle();
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1f, now ? 1.2f : 0.8f);
            Bukkit.broadcast(Msg.pre("<light_purple>Die <bold>Schattensense</bold> ist jetzt "
                    + (now ? "<green><bold>AN</bold>" : "<red><bold>AUS</bold>") + "<light_purple>."));
            manager.openMenu(player);
        } else if (slot == ShadowScytheManager.SLOT_GIVE) {
            Map<Integer, ItemStack> left = player.getInventory().addItem(manager.createScythe());
            for (ItemStack item : left.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), item);
            }
            player.playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 0.8f, 0.8f);
            Msg.send(player, "<light_purple>Du hast die <bold>Schattensense</bold> erhalten.");
        }
    }

    @EventHandler
    public void onGuiDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof ShadowScytheHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!manager.isEnabled()) {
            return;
        }
        if (event.getDamager() instanceof Player player
                && manager.isScythe(player.getInventory().getItemInMainHand())) {
            manager.playSlashAnimation(player, event.getEntity().getLocation());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInteract(PlayerInteractEvent event) {
        if (!manager.isEnabled() || event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Player player = event.getPlayer();
        if (!manager.isScythe(player.getInventory().getItemInMainHand())) {
            return;
        }
        Action action = event.getAction();
        if (action == Action.LEFT_CLICK_AIR) {
            manager.playSlashAnimation(player, null);
        } else if (action == Action.RIGHT_CLICK_AIR) {
            manager.playShowcaseAnimation(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onKill(EntityDeathEvent event) {
        if (!manager.isEnabled()) {
            return;
        }
        Player killer = event.getEntity().getKiller();
        if (killer != null && manager.isScythe(killer.getInventory().getItemInMainHand())) {
            manager.playKillAnimation(event.getEntity().getLocation());
        }
    }
}
