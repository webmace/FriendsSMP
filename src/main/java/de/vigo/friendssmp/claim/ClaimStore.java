package de.vigo.friendssmp.claim;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Wem gehoert welcher Chunk und wem vertraut ein Besitzer (ohne Bukkit-Abhaengigkeit).
 * Jede Aenderung wird hier neu geprueft, damit z. B. ein veraltetes GUI nichts
 * doppelt claimen kann.
 */
public final class ClaimStore {

    public record ChunkPos(String world, int x, int z) {

        /** Chunk eines Blocks. Bit-Shift statt /16, damit negative Koordinaten stimmen. */
        public static ChunkPos ofBlock(String world, int blockX, int blockZ) {
            return new ChunkPos(world, blockX >> 4, blockZ >> 4);
        }

        /** Serialisierung als "welt;x;z" (Weltname darf Punkte enthalten). */
        public String serialize() {
            return world + ";" + x + ";" + z;
        }

        public static ChunkPos parse(String s) {
            int b = s.lastIndexOf(';');
            int a = b <= 0 ? -1 : s.lastIndexOf(';', b - 1);
            if (a <= 0) {
                throw new IllegalArgumentException("Ungueltiger Chunk: " + s);
            }
            return new ChunkPos(s.substring(0, a),
                    Integer.parseInt(s.substring(a + 1, b)),
                    Integer.parseInt(s.substring(b + 1)));
        }
    }

    public enum Result { OK, ALREADY_OWN, TAKEN, LIMIT, NOT_CLAIMED, NOT_OWNER }

    private final Map<ChunkPos, UUID> owners = new HashMap<>();
    private final Map<UUID, Set<UUID>> trusted = new HashMap<>();

    // ------------------------------------------------------------ Abfragen

    public UUID ownerOf(ChunkPos pos) {
        return owners.get(pos);
    }

    /** true, wenn der Spieler hier alles darf (frei, eigener Chunk oder vertraut). */
    public boolean canAccess(UUID player, ChunkPos pos) {
        UUID owner = owners.get(pos);
        return owner == null || owner.equals(player) || trusts(owner, player);
    }

    /**
     * Darf etwas von {@code from} nach {@code to} wirken (Kolben, Fluessigkeit, Feuer, Werfer)?
     * Erlaubt, wenn das Ziel frei ist, beide demselben Besitzer gehoeren oder der
     * Besitzer des Ziels dem Besitzer der Quelle vertraut.
     */
    public boolean mayCross(ChunkPos from, ChunkPos to) {
        UUID target = owners.get(to);
        if (target == null || from.equals(to)) {
            return true;
        }
        UUID source = owners.get(from);
        return source != null && (source.equals(target) || trusts(target, source));
    }

    public boolean trusts(UUID owner, UUID player) {
        Set<UUID> set = trusted.get(owner);
        return set != null && set.contains(player);
    }

    public Set<UUID> trustedBy(UUID owner) {
        return trusted.getOrDefault(owner, Set.of());
    }

    public int count(UUID owner) {
        int n = 0;
        for (UUID id : owners.values()) {
            if (id.equals(owner)) {
                n++;
            }
        }
        return n;
    }

    public List<ChunkPos> claimsOf(UUID owner) {
        List<ChunkPos> out = new ArrayList<>();
        for (Map.Entry<ChunkPos, UUID> e : owners.entrySet()) {
            if (e.getValue().equals(owner)) {
                out.add(e.getKey());
            }
        }
        return out;
    }

    /** Alle Claims einer Welt (Kopie). */
    public Map<ChunkPos, UUID> claimsIn(String world) {
        Map<ChunkPos, UUID> out = new HashMap<>();
        for (Map.Entry<ChunkPos, UUID> e : owners.entrySet()) {
            if (e.getKey().world().equals(world)) {
                out.put(e.getKey(), e.getValue());
            }
        }
        return out;
    }

    /** Alle Besitzer (auch solche, die nur noch Vertraute, aber keine Chunks haben). */
    public Set<UUID> allOwners() {
        Set<UUID> out = new LinkedHashSet<>(owners.values());
        out.addAll(trusted.keySet());
        return out;
    }

    // ------------------------------------------------------------ Aenderungen

    public Result claim(UUID player, ChunkPos pos, int limit) {
        UUID owner = owners.get(pos);
        if (owner != null) {
            return owner.equals(player) ? Result.ALREADY_OWN : Result.TAKEN;
        }
        if (count(player) >= limit) {
            return Result.LIMIT;
        }
        owners.put(pos, player);
        return Result.OK;
    }

    public Result unclaim(UUID player, ChunkPos pos) {
        UUID owner = owners.get(pos);
        if (owner == null) {
            return Result.NOT_CLAIMED;
        }
        if (!owner.equals(player)) {
            return Result.NOT_OWNER;
        }
        owners.remove(pos);
        return Result.OK;
    }

    /** @return false, wenn der Spieler schon vertraut war oder man sich selbst vertrauen will */
    public boolean trust(UUID owner, UUID player) {
        if (owner.equals(player)) {
            return false;
        }
        return trusted.computeIfAbsent(owner, k -> new LinkedHashSet<>()).add(player);
    }

    public boolean untrust(UUID owner, UUID player) {
        Set<UUID> set = trusted.get(owner);
        if (set == null || !set.remove(player)) {
            return false;
        }
        if (set.isEmpty()) {
            trusted.remove(owner);
        }
        return true;
    }

    /** Fuer das Laden aus der Datei: ohne Limit-Pruefung. */
    public void put(UUID owner, ChunkPos pos) {
        owners.putIfAbsent(pos, owner);
    }
}
