package de.vigo.friendssmp.world;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * /wild - teleportiert sicher an einen zufaelligen Ort (meidet Wasser & Lava).
 */
public class WildCommand implements CommandExecutor {

    private final String worldName;
    private final int radius;
    private final int cooldownSeconds;
    private final int minY;
    private final Map<UUID, Long> cooldowns = new HashMap<>();

    public WildCommand(String worldName, int radius, int cooldownSeconds, int minY) {
        this.worldName = worldName;
        this.radius = radius;
        this.cooldownSeconds = cooldownSeconds;
        this.minY = minY;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Msg.send(sender, "<red>Nur Spieler.");
            return true;
        }

        long now = System.currentTimeMillis();
        Long until = cooldowns.get(player.getUniqueId());
        if (until != null && now < until && !player.hasPermission("friendssmp.admin")) {
            long sec = (until - now) / 1000 + 1;
            Msg.send(player, "<red>Bitte warte noch <white>" + sec + "s<red>.");
            return true;
        }

        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            Msg.send(player, "<red>Survival-Welt '" + worldName + "' nicht gefunden.");
            return true;
        }

        Location dest = findSafe(world);
        if (dest == null) {
            Msg.send(player, "<red>Kein sicherer Ort gefunden, bitte nochmal versuchen.");
            return true;
        }

        player.teleport(dest);
        player.playSound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
        cooldowns.put(player.getUniqueId(), now + cooldownSeconds * 1000L);
        Msg.send(player, "<green>Du wurdest in die Wildnis teleportiert: <white>"
                + dest.getBlockX() + ", " + dest.getBlockY() + ", " + dest.getBlockZ());
        return true;
    }

    private Location findSafe(World world) {
        for (int attempt = 0; attempt < 40; attempt++) {
            int x = ThreadLocalRandom.current().nextInt(-radius, radius + 1);
            int z = ThreadLocalRandom.current().nextInt(-radius, radius + 1);
            Block top = world.getHighestBlockAt(x, z);
            Material type = top.getType();
            if (type == Material.WATER || type == Material.LAVA) {
                continue;
            }
            if (top.getY() < minY) {
                continue;
            }
            if (!top.getType().isSolid()) {
                continue;
            }
            return top.getLocation().add(0.5, 1.0, 0.5);
        }
        return null;
    }
}
