package de.vigo.friendssmp.abuse;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.Plugin;

/**
 * Listener fuer das Admin-Abuse-Menue sowie das Nachziehen von aktivem Staerke II
 * beim Join und Respawn.
 */
public class AdminAbuseListener implements Listener {

    private final Plugin plugin;
    private final AdminAbuseManager manager;

    public AdminAbuseListener(Plugin plugin, AdminAbuseManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof AdminAbuseHolder)) {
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
        if (!player.hasPermission(AdminAbuseManager.ADMIN_PERM)) {
            player.closeInventory();
            return;
        }

        int slot = event.getSlot();
        switch (slot) {
            case AdminAbuseManager.SLOT_EXPLOSION_SHIELD -> {
                manager.toggleExplosionShield(player);
                manager.openMenu(player);
            }
            case AdminAbuseManager.SLOT_DOUBLE_BOUNTY -> {
                manager.toggleDoubleBounty();
                manager.openMenu(player);
            }
            case AdminAbuseManager.SLOT_KEEP_INVENTORY -> {
                manager.toggleKeepInventory();
                manager.openMenu(player);
            }
            case AdminAbuseManager.SLOT_STRENGTH_STATUS, AdminAbuseManager.SLOT_STRENGTH_STOP -> {
                if (manager.isStrengthActive()) {
                    manager.stopStrength(true);
                    manager.openMenu(player);
                } else {
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 0.8f);
                }
            }
            case AdminAbuseManager.SLOT_STRENGTH_1M -> {
                manager.activateStrength(1);
                manager.openMenu(player);
            }
            case AdminAbuseManager.SLOT_STRENGTH_5M -> {
                manager.activateStrength(5);
                manager.openMenu(player);
            }
            case AdminAbuseManager.SLOT_STRENGTH_10M -> {
                manager.activateStrength(10);
                manager.openMenu(player);
            }
            case AdminAbuseManager.SLOT_STRENGTH_30M -> {
                manager.activateStrength(30);
                manager.openMenu(player);
            }
            default -> {
            }
        }
    }

    /** Zeitpunkt des letzten Explosionstreffers (fuer Fallschaden nach dem Wegschleudern). */
    private final java.util.Map<java.util.UUID, Long> lastBlast = new java.util.HashMap<>();

    /** Explosionsschutz: Explosionen (auch TNT-Loren) und der Fallschaden danach lassen immer mindestens 1 Herz. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onExplosionDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (!manager.hasExplosionShield(player.getUniqueId())) {
            return;
        }
        EntityDamageEvent.DamageCause cause = event.getCause();
        org.bukkit.damage.DamageType type = event.getDamageSource().getDamageType();
        boolean explosion = cause == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION
                || cause == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION
                || type == org.bukkit.damage.DamageType.EXPLOSION
                || type == org.bukkit.damage.DamageType.PLAYER_EXPLOSION
                || type == org.bukkit.damage.DamageType.BAD_RESPAWN_POINT;
        if (explosion) {
            // TNT, TNT-Loren, Creeper, Betten/Anker: merken, damit auch der Fallschaden danach abgefangen wird
            lastBlast.put(player.getUniqueId(), System.currentTimeMillis());
        } else {
            Long blast = lastBlast.get(player.getUniqueId());
            boolean blastFall = blast != null && System.currentTimeMillis() - blast < 8000
                    && (cause == EntityDamageEvent.DamageCause.FALL
                    || cause == EntityDamageEvent.DamageCause.FLY_INTO_WALL);
            if (!blastFall) {
                return;
            }
        }
        double oneHeart = 2.0;
        double health = player.getHealth();
        double afterHit = health + player.getAbsorptionAmount() - event.getFinalDamage();
        if (afterHit >= oneHeart) {
            return; // nicht toedlich - normaler Schaden
        }
        // Toedlicher Treffer: Schaden abfangen und auf 1 Herz setzen (Totem wird nicht verbraucht)
        event.setCancelled(true);
        if (health > oneHeart) {
            player.setHealth(oneHeart);
        }
        player.playHurtAnimation(0f);
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_HURT, 1f, 1f);
        Msg.actionbar(player, "<yellow>💥 Explosionsschutz: <red>1 Herz</red> uebrig!");
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof AdminAbuseHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        manager.applyActiveStrengthTo(event.getPlayer());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        if (!manager.isStrengthActive()) {
            return;
        }
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                manager.applyActiveStrengthTo(player);
            }
        });
    }
}
