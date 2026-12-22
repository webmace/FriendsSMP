package de.vigo.friendssmp.death;

import de.vigo.friendssmp.arena.ArenaManager;
import de.vigo.friendssmp.grave.Grave;
import de.vigo.friendssmp.grave.GraveManager;
import de.vigo.friendssmp.util.Msg;
import de.vigo.friendssmp.world.SpawnManager;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;

public class DeathListener implements Listener {

    private final ArenaManager arena;
    private final GraveManager graves;
    private final SpawnManager spawn;
    private final boolean dropHeadOnPvp;
    private final double headDropChance;
    private final boolean arenaKeepInventory;
    private final BooleanSupplier globalKeepInventory;

    private final Set<java.util.UUID> arenaDeaths = new HashSet<>();

    public DeathListener(ArenaManager arena, GraveManager graves, SpawnManager spawn,
                         boolean dropHeadOnPvp, double headDropChancePercent, boolean arenaKeepInventory,
                         BooleanSupplier globalKeepInventory) {
        this.arena = arena;
        this.graves = graves;
        this.spawn = spawn;
        this.dropHeadOnPvp = dropHeadOnPvp;
        this.headDropChance = Math.clamp(headDropChancePercent, 0.0, 100.0) / 100.0;
        this.arenaKeepInventory = arenaKeepInventory;
        this.globalKeepInventory = globalKeepInventory != null ? globalKeepInventory : () -> false;
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Location deathLoc = victim.getLocation();
        boolean keepAll = globalKeepInventory.getAsBoolean();

        // --- Arena: kein Grab, kein Kopf, Respawn in der Lobby ---
        if (arena.isInArena(deathLoc)) {
            if (arenaKeepInventory || keepAll) {
                // Keine Item-/XP-Verluste
                event.setKeepInventory(true);
                event.getDrops().clear();
                event.setKeepLevel(true);
                event.setDroppedExp(0);
            }
            // sonst: Items/XP droppen ganz normal (Vanilla) in der Arena
            arenaDeaths.add(victim.getUniqueId());
            return;
        }

        // --- Globales Inventar behalten (Admin-Abuse): KEINE Grab-Kiste erstellen ---
        if (keepAll) {
            event.setKeepInventory(true);
            event.getDrops().clear();
            event.setKeepLevel(true);
            event.setDroppedExp(0);
            Msg.send(victim, "<aqua>Inventar behalten ist aktiv - du hast deine Items und XP behalten.");
            maybeDropPvpHead(victim, deathLoc);
            return;
        }

        // --- Normale Welt: Grab erstellen ---
        List<ItemStack> drops = new ArrayList<>(event.getDrops());
        int xp = event.getDroppedExp();
        event.getDrops().clear();
        event.setDroppedExp(0);

        Grave grave = graves.createGrave(victim, deathLoc, drops, xp);
        if (grave == null) {
            // Fallback: normal droppen, falls kein Grab moeglich war
            for (ItemStack item : drops) {
                if (item != null && !item.getType().isAir() && deathLoc.getWorld() != null) {
                    deathLoc.getWorld().dropItemNaturally(deathLoc, item);
                }
            }
            event.setDroppedExp(xp);
        } else {
            Location graveLoc = grave.getBlock();
            Msg.send(victim, "<gray>Deine Items liegen in deinem Grab bei <white>"
                    + graveLoc.getBlockX() + ", " + graveLoc.getBlockY() + ", " + graveLoc.getBlockZ() + "<gray>.");
        }

        maybeDropPvpHead(victim, deathLoc);
    }

    private void maybeDropPvpHead(Player victim, Location deathLoc) {
        // --- Spielerkopf bei PvP ---
        Player killer = victim.getKiller();
        // Nur mit einer gewissen Chance, damit sich Kopfgeld-Farmen nicht lohnt.
        if (dropHeadOnPvp && killer != null && !killer.getUniqueId().equals(victim.getUniqueId())
                && deathLoc.getWorld() != null && ThreadLocalRandom.current().nextDouble() < headDropChance) {
            deathLoc.getWorld().dropItemNaturally(deathLoc, buildHead(victim, killer.getName()));
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (arenaDeaths.remove(player.getUniqueId())) {
            Location lobby = spawn.getLobby();
            if (lobby == null) {
                lobby = arena.getArenaSpawn();
            }
            if (lobby != null) {
                event.setRespawnLocation(lobby);
            }
        }
    }

    private ItemStack buildHead(Player victim, String killerName) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        meta.setOwningPlayer(victim);
        meta.displayName(Msg.mm("<!italic><gold>Kopf von " + victim.getName()));
        String date = new SimpleDateFormat("dd.MM.yyyy").format(new Date());
        List<Component> lore = new ArrayList<>();
        lore.add(Msg.mm("<!italic><gray>Besiegt von <white>" + killerName));
        lore.add(Msg.mm("<!italic><gray>am <white>" + date));
        meta.lore(lore);
        head.setItemMeta(meta);
        return head;
    }
}
