package de.vigo.friendssmp.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * Kleiner Helfer fuer MiniMessage-Texte, Prefix, Action-Bars.
 */
public final class Msg {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static String prefix = "<gray>";

    private Msg() {
    }

    public static void setPrefix(String p) {
        if (p != null) {
            prefix = p;
        }
    }

    public static Component mm(String s) {
        return MM.deserialize(s);
    }

    public static Component pre(String s) {
        return MM.deserialize(prefix + s);
    }

    public static void send(CommandSender who, String s) {
        who.sendMessage(pre(s));
    }

    public static void raw(CommandSender who, String s) {
        who.sendMessage(mm(s));
    }

    public static void actionbar(Player p, String s) {
        p.sendActionBar(mm(s));
    }
}
