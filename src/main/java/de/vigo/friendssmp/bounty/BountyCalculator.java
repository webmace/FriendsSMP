package de.vigo.friendssmp.bounty;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Berechnet die Kopfgeld-Werte aller Spieler (ohne Bukkit-Abhaengigkeit).
 *
 * <ul>
 *   <li>Grundwert = base + Kills * perKill + Spielstunden * perHour</li>
 *   <li>Alle Koepfe haben unterschiedliche Werte: bei Gleichstand (sortiert nach
 *       Grundwert, dann UUID) bekommt der naechste Kopf mindestens 1 mehr.</li>
 *   <li>Der Top-Spieler (z. B. webmace) ist immer am wertvollsten: mindestens
 *       hoechster anderer Wert * topFactor und mindestens 1 mehr.</li>
 * </ul>
 */
public final class BountyCalculator {

    public record Entry(UUID id, String name, int kills, long playtimeSeconds) {
    }

    public record Settings(long base, long perKill, long perPlaytimeHour, String topPlayer, double topFactor) {
    }

    private BountyCalculator() {
    }

    /** Liefert die Werte, absteigend sortiert (wertvollster Kopf zuerst). */
    public static Map<UUID, Long> calculate(List<Entry> players, Settings s) {
        Entry top = null;
        List<Entry> others = new ArrayList<>();
        for (Entry e : players) {
            if (top == null && e.name() != null && e.name().equalsIgnoreCase(s.topPlayer())) {
                top = e;
            } else {
                others.add(e);
            }
        }

        others.sort(Comparator.comparingLong((Entry e) -> score(e, s)).thenComparing(e -> e.id().toString()));
        List<Map.Entry<UUID, Long>> ascending = new ArrayList<>();
        long previous = Long.MIN_VALUE;
        for (Entry e : others) {
            long value = score(e, s);
            if (previous != Long.MIN_VALUE && value <= previous) {
                value = previous + 1;
            }
            ascending.add(Map.entry(e.id(), value));
            previous = value;
        }

        Map<UUID, Long> result = new LinkedHashMap<>();
        if (top != null) {
            long value = score(top, s);
            if (previous != Long.MIN_VALUE) {
                long byFactor = (long) Math.ceil(previous * Math.max(1.0, s.topFactor()));
                value = Math.max(value, Math.max(byFactor, previous + 1));
            }
            result.put(top.id(), value);
        }
        for (int i = ascending.size() - 1; i >= 0; i--) {
            result.put(ascending.get(i).getKey(), ascending.get(i).getValue());
        }
        return result;
    }

    static long score(Entry e, Settings s) {
        long hours = Math.max(0, e.playtimeSeconds()) / 3600;
        return Math.max(1, s.base() + (long) Math.max(0, e.kills()) * s.perKill() + hours * s.perPlaytimeHour());
    }
}
