package de.vigo.friendssmp.teleport;

import de.vigo.friendssmp.util.Msg;
import de.vigo.friendssmp.util.WarmupManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class TpaManager {

    private record Request(UUID from, boolean here, long expiresAt) {
    }

    private final Plugin plugin;
    private final WarmupManager warmup;
    private final int expireSeconds;
    private final int warmupSeconds;

    // Schluessel = Ziel-Spieler (der annimmt/ablehnt)
    private final Map<UUID, Request> byTarget = new HashMap<>();

    public TpaManager(Plugin plugin, WarmupManager warmup, int expireSeconds, int warmupSeconds) {
        this.plugin = plugin;
        this.warmup = warmup;
        this.expireSeconds = expireSeconds;
        this.warmupSeconds = warmupSeconds;
    }

    public void request(Player from, Player target, boolean here) {
        if (from.getUniqueId().equals(target.getUniqueId())) {
            Msg.send(from, "<red>Du kannst dich nicht selbst anfragen.");
            return;
        }
        byTarget.put(target.getUniqueId(), new Request(from.getUniqueId(), here,
                System.currentTimeMillis() + expireSeconds * 1000L));

        String what = here
                ? "<white>" + from.getName() + " <gray>moechte, dass du dich zu ihm teleportierst."
                : "<white>" + from.getName() + " <gray>moechte sich zu dir teleportieren.";

        Component accept = Msg.mm("<green><bold>[Annehmen]</bold>")
                .clickEvent(ClickEvent.runCommand("/tpaccept"))
                .hoverEvent(HoverEvent.showText(Msg.mm("<green>Anfrage annehmen")));
        Component deny = Msg.mm("<red><bold>[Ablehnen]</bold>")
                .clickEvent(ClickEvent.runCommand("/tpdeny"))
                .hoverEvent(HoverEvent.showText(Msg.mm("<red>Anfrage ablehnen")));

        target.sendMessage(Msg.pre(what));
        target.sendMessage(accept.append(Component.space()).append(deny));
        Msg.send(from, "<green>Anfrage an <white>" + target.getName() + " <green>gesendet (laeuft in "
                + expireSeconds + "s ab).");
    }

    public void accept(Player target) {
        Request req = byTarget.remove(target.getUniqueId());
        if (req == null || System.currentTimeMillis() > req.expiresAt()) {
            Msg.send(target, "<red>Keine (gueltige) Anfrage vorhanden.");
            return;
        }
        Player from = plugin.getServer().getPlayer(req.from());
        if (from == null || !from.isOnline()) {
            Msg.send(target, "<red>Der Anfragende ist nicht mehr online.");
            return;
        }

        Player mover = req.here() ? target : from;
        Location dest = (req.here() ? from : target).getLocation();

        Msg.send(from, "<green>Anfrage angenommen.");
        Msg.send(target, "<green>Anfrage angenommen.");
        warmup.start(mover, warmupSeconds, dest, () ->
                Msg.send(mover, "<green>Teleport abgeschlossen."));
    }

    public void deny(Player target) {
        Request req = byTarget.remove(target.getUniqueId());
        if (req == null) {
            Msg.send(target, "<red>Keine Anfrage vorhanden.");
            return;
        }
        Player from = plugin.getServer().getPlayer(req.from());
        if (from != null && from.isOnline()) {
            Msg.send(from, "<red>" + target.getName() + " hat deine Anfrage abgelehnt.");
        }
        Msg.send(target, "<yellow>Anfrage abgelehnt.");
    }
}
