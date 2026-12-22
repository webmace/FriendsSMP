package de.vigo.friendssmp.rank;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * Anbindung an das Ranks-Plugin. Ranks ist ein Paper-Plugin mit isoliertem
 * Classloader, deshalb werden seine oeffentlichen API-Methoden (nur JDK-Typen)
 * per Reflection aufgerufen. Fehlt Ranks oder schlaegt ein Aufruf fehl, liefert
 * die Bridge neutrale Werte (null / -1 / false).
 */
public class RanksBridge {

    private static final String PLUGIN_NAME = "Ranks";

    private final Logger logger;

    private Plugin ranks;
    private Method getEffectiveRankId;
    private Method getRankWeight;
    private Method getRankDisplayName;
    private Method getRankPrefix;
    private Method isRankFromOp;
    private Method setPlayerRank;
    private Method setPlayerTag;
    private boolean warned;

    public RanksBridge(Logger logger) {
        this.logger = logger;
    }

    /** true, wenn Ranks installiert, aktiv und mit passender API vorhanden ist. */
    public boolean isAvailable() {
        Plugin plugin = Bukkit.getPluginManager().getPlugin(PLUGIN_NAME);
        if (plugin == null || !plugin.isEnabled()) {
            return false;
        }
        if (plugin == ranks) {
            return true;
        }
        try {
            Class<?> c = plugin.getClass();
            getEffectiveRankId = c.getMethod("getEffectiveRankId", UUID.class, boolean.class);
            getRankWeight = c.getMethod("getRankWeight", String.class);
            getRankDisplayName = c.getMethod("getRankDisplayName", String.class);
            getRankPrefix = c.getMethod("getRankPrefix", String.class);
            isRankFromOp = c.getMethod("isRankFromOp", boolean.class);
            setPlayerRank = c.getMethod("setPlayerRank", UUID.class, String.class, String.class);
            try {
                setPlayerTag = c.getMethod("setPlayerTag", UUID.class, String.class);
            } catch (NoSuchMethodException e) {
                setPlayerTag = null; // aeltere Ranks-Version: kein Premium-Abzeichen
            }
            ranks = plugin;
            return true;
        } catch (NoSuchMethodException | LinkageError e) {
            warnOnce("Ranks-Plugin gefunden, aber ohne passende API (" + e.getMessage()
                    + "). Bitte Ranks aktualisieren.");
            ranks = null;
            return false;
        }
    }

    /** Aktueller (effektiver) Rang des Spielers oder null. */
    public String currentRankId(Player player) {
        return currentRankId(player.getUniqueId(), player.isOp());
    }

    /** Auch fuer Offline-Spieler (z. B. beim Claimen ueber die Web-Karte). */
    public String currentRankId(UUID player, boolean op) {
        Object r = call(getEffectiveRankId, player, op);
        return r instanceof String s ? s : null;
    }

    /** Gewicht eines Rangs oder -1, wenn unbekannt. */
    public int weight(String rankId) {
        if (rankId == null) {
            return -1;
        }
        Object r = call(getRankWeight, rankId);
        return r instanceof Integer i ? i : -1;
    }

    public String displayName(String rankId) {
        Object r = call(getRankDisplayName, rankId);
        return r instanceof String s ? s : null;
    }

    public String prefix(String rankId) {
        Object r = call(getRankPrefix, rankId);
        return r instanceof String s ? s : null;
    }

    public boolean isRankFromOp(Player player) {
        Object r = call(isRankFromOp, player.isOp());
        return r instanceof Boolean b && b;
    }

    public boolean setRank(Player player, String rankId) {
        Object r = call(setPlayerRank, player.getUniqueId(), player.getName(), rankId);
        return r instanceof Boolean b && b;
    }

    /** Rang auch fuer Offline-Spieler setzen. */
    public boolean setRank(UUID player, String name, String rankId) {
        Object r = call(setPlayerRank, player, name, rankId);
        return r instanceof Boolean b && b;
    }

    /** Premium-Abzeichen vor dem Rang (braucht Ranks mit setPlayerTag). */
    public boolean setTag(UUID player, String miniMessageTag) {
        if (!isAvailable() || setPlayerTag == null) {
            return false;
        }
        call(setPlayerTag, player, miniMessageTag);
        return true;
    }

    private Object call(Method method, Object... args) {
        if (!isAvailable()) {
            return null;
        }
        try {
            return method.invoke(ranks, args);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            logger.warning("Aufruf an Ranks fehlgeschlagen (" + method.getName() + "): " + cause);
            return null;
        }
    }

    private void warnOnce(String msg) {
        if (!warned) {
            warned = true;
            logger.warning(msg);
        }
    }
}
