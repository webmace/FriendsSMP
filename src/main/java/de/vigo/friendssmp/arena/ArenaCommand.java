package de.vigo.friendssmp.arena;

import de.vigo.friendssmp.util.Msg;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class ArenaCommand implements CommandExecutor {

    private final ArenaManager arena;

    public ArenaCommand(ArenaManager arena) {
        this.arena = arena;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Msg.send(sender, "<red>Nur Spieler.");
            return true;
        }
        String name = command.getName().toLowerCase();

        if (name.equals("arena")) {
            arena.join(player);
            return true;
        }

        if (!player.hasPermission("friendssmp.admin")) {
            Msg.send(player, "<red>Dafuer fehlt dir die Berechtigung.");
            return true;
        }
        switch (name) {
            case "setarena1" -> arena.setCorner1(player);
            case "setarena2" -> arena.setCorner2(player);
            case "setarenalobby" -> arena.setArenaSpawn(player);
            default -> {
            }
        }
        return true;
    }
}
