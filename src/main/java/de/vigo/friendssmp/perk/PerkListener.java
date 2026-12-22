package de.vigo.friendssmp.perk;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.plugin.Plugin;

public class PerkListener implements Listener {

    private final Plugin plugin;
    private final PerkManager perks;

    public PerkListener(Plugin plugin, PerkManager perks) {
        this.plugin = plugin;
        this.perks = perks;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        // nach Ranks (das beim Join Prefix setzt) das Abzeichen setzen
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            perks.adoptCurrentRank(player);
            perks.applyTag(player.getUniqueId());
            perks.applyNightVision(player);
            PerkManager.PremiumTier tier = perks.tierOf(player.getUniqueId());
            if (tier != null && tier.abilities().contains(Ability.FEUERWERK)) {
                Bukkit.broadcast(Msg.pre("<gold>✦ <white>" + player.getName() + " <gold>(" + tier.name() + ") ist da! ✦"));
                launchFirework(player);
            }
        }, 10L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        perks.quit(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        perks.setLastDeath(event.getEntity(), event.getEntity().getLocation());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                perks.applyNightVision(player);
            }
        });
    }

    /** Von einem Spieler getroffen -> kurz kein Claim-Flug. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPvp(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        Player attacker = null;
        if (event.getDamager() instanceof Player p) {
            attacker = p;
        } else if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player p) {
            attacker = p;
        }
        if (attacker != null && !attacker.equals(victim)) {
            perks.markCombat(victim);
            perks.markCombat(attacker);
        }
    }

    /** Nach dem Claim-Flug landet man ohne Fallschaden, egal aus welcher Hoehe. */
    @EventHandler(ignoreCancelled = true)
    public void onFall(org.bukkit.event.entity.EntityDamageEvent event) {
        if (event.getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.FALL
                && event.getEntity() instanceof Player player && perks.consumeSafeLanding(player)) {
            event.setCancelled(true);
        }
    }

    /** Feuerwerk vom Join soll niemandem schaden. */
    @EventHandler(ignoreCancelled = true)
    public void onFireworkDamage(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Firework fw && fw.getPersistentDataContainer().has(
                new org.bukkit.NamespacedKey(plugin, "join_firework"))) {
            event.setCancelled(true);
        }
    }

    private void launchFirework(Player player) {
        Firework fw = player.getWorld().spawn(player.getLocation().add(0, 1, 0), Firework.class);
        fw.getPersistentDataContainer().set(new org.bukkit.NamespacedKey(plugin, "join_firework"),
                org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
        FireworkMeta meta = fw.getFireworkMeta();
        meta.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.STAR)
                .withColor(Color.fromRGB(255, 170, 0), Color.fromRGB(255, 85, 255))
                .withFade(Color.WHITE).trail(true).flicker(true).build());
        meta.setPower(1);
        fw.setFireworkMeta(meta);
    }
}
