package de.vigo.friendssmp.perk;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Set;

/** /werkbank, /ec, /nachtsicht, /todespunkt, /claimflug, /spur, /hut, /faehigkeiten */
public class PerkCommand implements CommandExecutor {

    private final PerkManager perks;
    private final PortableStations stations;

    public PerkCommand(PerkManager perks, PortableStations stations) {
        this.perks = perks;
        this.stations = stations;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Msg.send(sender, "<red>Nur Spieler.");
            return true;
        }
        switch (command.getName().toLowerCase()) {
            case "faehigkeiten" -> list(player);
            case "werkbank" -> {
                if (perks.require(player, Ability.WERKBANK)) {
                    player.openWorkbench(null, true);
                }
            }
            case "ec" -> {
                if (perks.require(player, Ability.ENDERKISTE)) {
                    player.openInventory(player.getEnderChest());
                    player.playSound(player.getLocation(), Sound.BLOCK_ENDER_CHEST_OPEN, 0.6f, 1f);
                }
            }
            case "muell" -> {
                if (perks.require(player, Ability.MUELL)) {
                    player.openInventory(org.bukkit.Bukkit.createInventory(null, 36, Msg.mm("<dark_red>Muelleimer <gray>(wird geloescht!)")));
                }
            }
            case "amboss" -> {
                if (perks.require(player, Ability.AMBOSS)) {
                    player.openAnvil(null, true);
                }
            }
            case "schleifstein" -> {
                if (perks.require(player, Ability.SCHLEIFSTEIN)) {
                    player.openGrindstone(null, true);
                }
            }
            case "schmiede" -> {
                if (perks.require(player, Ability.SCHMIEDE)) {
                    player.openSmithingTable(null, true);
                }
            }
            case "steinmetz" -> {
                if (perks.require(player, Ability.STEINMETZ)) {
                    player.openStonecutter(null, true);
                }
            }
            case "zaubertisch" -> {
                if (perks.require(player, Ability.ZAUBERTISCH)) {
                    stations.openEnchanting(player);
                }
            }
            case "braustand" -> {
                if (!perks.has(player, Ability.BRAUSTAND) && stations.returnBrewing(player)) {
                    return true;
                }
                if (perks.require(player, Ability.BRAUSTAND)) {
                    stations.openBrewing(player);
                }
            }
            case "heilen" -> {
                if (perks.require(player, Ability.HEILEN)) {
                    heal(player);
                }
            }
            case "nachtsicht" -> {
                if (perks.require(player, Ability.NACHTSICHT)) {
                    boolean on = perks.toggleNightVision(player);
                    Msg.send(player, "<gray>Nachtsicht: " + (on ? "<green>AN" : "<red>AUS"));
                }
            }
            case "todespunkt" -> {
                if (perks.require(player, Ability.TODESPUNKT)) {
                    deathPoint(player);
                }
            }
            case "claimflug" -> {
                if (perks.require(player, Ability.CLAIMFLUG)) {
                    boolean on = perks.toggleClaimFly(player);
                    Msg.send(player, "<gray>Claim-Flug: " + (on
                            ? "<green>AN <gray>(fliegen in eigenen/vertrauten Claims, 2x Leertaste)"
                            : "<red>AUS"));
                }
            }
            case "spur" -> {
                if (perks.require(player, Ability.SPUR)) {
                    boolean on = perks.toggleTrail(player);
                    Msg.send(player, "<gray>Partikel-Spur: " + (on ? "<green>AN" : "<red>AUS"));
                }
            }
            case "hut" -> {
                if (perks.require(player, Ability.HUT)) {
                    hat(player);
                }
            }
            default -> {
            }
        }
        return true;
    }

    private void list(Player player) {
        Set<Ability> own = perks.abilities(player);
        PerkManager.PremiumTier tier = perks.tierOf(player.getUniqueId());
        Msg.send(player, "<gold>Deine Faehigkeiten" + (tier != null ? " <gray>(" + tier.name() + ")" : "") + ":");
        for (Ability a : Ability.values()) {
            boolean has = own.contains(a);
            Msg.raw(player, (has ? "<green>✔ " : "<dark_gray>✘ ") + (has ? "<white>" : "<gray>") + a.label()
                    + " <dark_gray>" + a.command() + " <gray>- " + a.description());
        }
        Msg.raw(player, "<gray>Mehr Faehigkeiten mit einem hoeheren Rang: <white>/rang");
    }

    private void deathPoint(Player player) {
        Location death = perks.lastDeath(player);
        if (death == null || death.getWorld() == null) {
            Msg.send(player, "<gray>Seit dem letzten Serverstart bist du nicht gestorben.");
            return;
        }
        String where = "<white>" + death.getBlockX() + ", " + death.getBlockY() + ", " + death.getBlockZ()
                + " <gray>(" + death.getWorld().getName() + ")";
        if (!death.getWorld().equals(player.getWorld())) {
            Msg.send(player, "<gray>Letzter Todespunkt: " + where + "<gray> - andere Welt.");
            return;
        }
        double dx = death.getX() - player.getLocation().getX();
        double dz = death.getZ() - player.getLocation().getZ();
        int dist = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
        String[] dirs = {"Sueden", "Suedwesten", "Westen", "Nordwesten", "Norden", "Nordosten", "Osten", "Suedosten"};
        double angle = Math.toDegrees(Math.atan2(-dx, dz));
        int idx = (int) Math.round(((angle + 360) % 360) / 45.0) % 8;
        Msg.send(player, "<gray>Letzter Todespunkt: " + where + " <gray>- <white>" + dist + " Bloecke<gray> Richtung <white>" + dirs[idx]);
    }

    private void heal(Player player) {
        if (perks.inCombat(player)) {
            Msg.send(player, "<red>Im Kampf geht das nicht.");
            return;
        }
        long wait = perks.healCooldownSeconds(player);
        if (wait > 0 && !player.hasPermission(PerkManager.ADMIN_PERM)) {
            Msg.send(player, "<gray>Heilung wieder bereit in <white>" + (wait / 60) + ":" + String.format("%02d", wait % 60) + " Min<gray>.");
            return;
        }
        org.bukkit.attribute.AttributeInstance max = player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        player.setHealth(max == null ? 20.0 : max.getValue());
        player.setFoodLevel(20);
        player.setSaturation(10f);
        player.setFireTicks(0);
        perks.startHealCooldown(player);
        player.getWorld().spawnParticle(org.bukkit.Particle.HEART, player.getLocation().add(0, 2, 0), 6, 0.4, 0.3, 0.4, 0);
        player.playSound(player.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 0.7f, 1.6f);
        Msg.send(player, "<gold>Kaiserliche Heilung! <gray>(wieder in 15 Minuten)");
    }

    private void hat(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) {
            Msg.send(player, "<red>Nimm das Item, das du als Hut tragen willst, in die Hand.");
            return;
        }
        if (hand.getType() == Material.TNT) {
            Msg.send(player, "<red>Lieber nicht. 💥");
            return;
        }
        ItemStack oldHelmet = player.getInventory().getHelmet();
        ItemStack hat = hand.clone();
        hat.setAmount(1);
        hand.setAmount(hand.getAmount() - 1);
        player.getInventory().setItemInMainHand(hand.getAmount() <= 0 ? null : hand);
        player.getInventory().setHelmet(hat);
        if (oldHelmet != null && !oldHelmet.getType().isAir()) {
            for (ItemStack left : player.getInventory().addItem(oldHelmet).values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), left);
            }
        }
        Msg.send(player, "<green>Schicker Hut!");
    }
}
