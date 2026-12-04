package de.vigo.friendssmp.claim;

import de.vigo.friendssmp.claim.ClaimStore.ChunkPos;
import de.vigo.friendssmp.economy.EconomyManager;
import de.vigo.friendssmp.rank.RankManager;
import de.vigo.friendssmp.util.Msg;
import de.vigo.friendssmp.world.SpawnManager;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Chunk-Claims: Besitz, Limits pro Rang, Vertraute und Speicherung (claims.yml).
 */
public class ClaimManager {

    public static final String BYPASS = "friendssmp.admin";

    private final Plugin plugin;
    private final RankManager ranks;
    private final EconomyManager economy;
    private final SpawnManager spawn;
    private final Set<String> worlds;
    private final int mapRange;
    private final boolean blockMobGriefing;
    private final File file;
    private final ClaimStore store = new ClaimStore();

    public ClaimManager(Plugin plugin, RankManager ranks, EconomyManager economy, SpawnManager spawn,
                        List<String> worlds, int mapRange, boolean blockMobGriefing) {
        this.plugin = plugin;
        this.ranks = ranks;
        this.economy = economy;
        this.spawn = spawn;
        this.worlds = new HashSet<>(worlds);
        this.mapRange = Math.max(1, mapRange);
        this.blockMobGriefing = blockMobGriefing;
        this.file = new File(plugin.getDataFolder(), "claims.yml");
        load();
    }

    // ------------------------------------------------------------ Abfragen

    public static ChunkPos posOf(Location loc) {
        return ChunkPos.ofBlock(loc.getWorld().getName(), loc.getBlockX(), loc.getBlockZ());
    }

    public UUID ownerAt(Location loc) {
        return loc.getWorld() == null ? null : store.ownerOf(posOf(loc));
    }

    public UUID ownerOf(ChunkPos pos) {
        return store.ownerOf(pos);
    }

    /** Darf der Spieler an dieser Stelle bauen/abbauen/Kisten oeffnen? */
    public boolean canBuild(Player player, Location loc) {
        if (loc.getWorld() == null || player.hasPermission(BYPASS)) {
            return true;
        }
        return store.canAccess(player.getUniqueId(), posOf(loc));
    }

    /** Darf ein (evtl. unbekannter) Verursacher hier etwas zerstoeren? null = niemand Bestimmtes. */
    public boolean canAffect(UUID actor, Location loc) {
        if (loc.getWorld() == null) {
            return true;
        }
        ChunkPos pos = posOf(loc);
        if (store.ownerOf(pos) == null) {
            return true;
        }
        return actor != null && store.canAccess(actor, pos);
    }

    public boolean trusts(UUID owner, UUID player) {
        return store.trusts(owner, player);
    }

    /** Darf etwas (Kolben, Fluessigkeit, Feuer, Werfer) von {@code from} nach {@code to} wirken? */
    public boolean canCross(Location from, Location to) {
        if (from.getWorld() == null || to.getWorld() == null) {
            return true;
        }
        if (from.getWorld().equals(to.getWorld())
                && (from.getBlockX() >> 4) == (to.getBlockX() >> 4)
                && (from.getBlockZ() >> 4) == (to.getBlockZ() >> 4)) {
            return true;
        }
        return store.mayCross(posOf(from), posOf(to));
    }

    /** Ob Mobs (Creeper, Endermen, Ravager, Wither) in Claims Bloecke zerstoeren/aufheben duerfen. */
    public boolean blockMobGriefing() {
        return blockMobGriefing;
    }

    /** Der verantwortliche Spieler: direkt oder Schuetze eines Projektils, sonst null. */
    public static Player playerOf(Entity entity) {
        if (entity instanceof Player p) {
            return p;
        }
        if (entity instanceof Projectile proj && proj.getShooter() instanceof Player p) {
            return p;
        }
        return null;
    }

    public int count(Player player) {
        return store.count(player.getUniqueId());
    }

    public int limit(Player player) {
        return ranks.maxClaims(player);
    }

    public List<ChunkPos> claimsOf(Player player) {
        return store.claimsOf(player.getUniqueId());
    }

    public Set<UUID> trustedBy(Player player) {
        return store.trustedBy(player.getUniqueId());
    }

    public boolean isClaimWorld(World world) {
        return world != null && worlds.contains(world.getName());
    }

    public int mapRange() {
        return mapRange;
    }

    /** Chebyshev-Abstand in Chunks zwischen Spieler und Chunk. */
    public static int distance(Player player, ChunkPos pos) {
        ChunkPos here = posOf(player.getLocation());
        return Math.max(Math.abs(here.x() - pos.x()), Math.abs(here.z() - pos.z()));
    }

    /** Ueberschneidet sich der Chunk mit dem Lobby-Schutzradius? */
    public boolean overlapsLobby(ChunkPos pos) {
        Location lobby = spawn.getLobby();
        if (lobby == null || lobby.getWorld() == null || !lobby.getWorld().getName().equals(pos.world())) {
            return false;
        }
        double minX = pos.x() * 16.0;
        double minZ = pos.z() * 16.0;
        double x = Math.clamp(lobby.getX(), minX, minX + 16);
        double z = Math.clamp(lobby.getZ(), minZ, minZ + 16);
        return spawn.isInLobby(new Location(lobby.getWorld(), x, lobby.getY(), z));
    }

    public String nameOf(UUID id) {
        if (id == null) {
            return "?";
        }
        String name = Bukkit.getOfflinePlayer(id).getName();
        if (name == null && economy.hasAccount(id)) {
            name = economy.getName(id);
        }
        return name != null ? name : "?";
    }

    /** Spieler ueber den Namen finden, ohne Web-Abfrage (online oder bekanntes Konto). */
    public UUID findPlayer(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online.getUniqueId();
        }
        return economy.findByName(name);
    }

    // ------------------------------------------------------------ Aktionen

    /** @return true bei Erfolg */
    public boolean claim(Player player, ChunkPos pos) {
        World world = Bukkit.getWorld(pos.world());
        if (!isClaimWorld(world)) {
            Msg.send(player, "<red>In dieser Welt kann man keine Chunks claimen.");
            return false;
        }
        if (distance(player, pos) > mapRange) {
            Msg.send(player, "<red>Dieser Chunk ist zu weit weg (max. " + mapRange + " Chunks).");
            return false;
        }
        if (overlapsLobby(pos)) {
            Msg.send(player, "<red>Chunks an der Lobby koennen nicht geclaimt werden.");
            return false;
        }
        int limit = limit(player);
        switch (store.claim(player.getUniqueId(), pos, limit)) {
            case OK -> {
                save();
                Msg.send(player, "<green>Chunk <white>" + pos.x() + ", " + pos.z() + "<green> geclaimt. <gray>("
                        + count(player) + "/" + limit + ")");
                return true;
            }
            case ALREADY_OWN -> Msg.send(player, "<yellow>Dieser Chunk gehoert dir schon.");
            case TAKEN -> Msg.send(player, "<red>Dieser Chunk gehoert <white>" + nameOf(store.ownerOf(pos)) + "<red>.");
            case LIMIT -> Msg.send(player, limit == 0
                    ? "<red>Mit deinem Rang kannst du keine Chunks claimen. Mehr unter <white>/rang<red>."
                    : "<red>Du hast schon alle <white>" + limit + "<red> Chunks geclaimt. Mehr unter <white>/rang<red>.");
            default -> {
            }
        }
        return false;
    }

    public boolean unclaim(Player player, ChunkPos pos) {
        switch (store.unclaim(player.getUniqueId(), pos)) {
            case OK -> {
                save();
                Msg.send(player, "<yellow>Chunk <white>" + pos.x() + ", " + pos.z() + "<yellow> freigegeben.");
                return true;
            }
            case NOT_CLAIMED -> Msg.send(player, "<red>Dieser Chunk ist nicht geclaimt.");
            case NOT_OWNER -> Msg.send(player, "<red>Dieser Chunk gehoert dir nicht.");
            default -> {
            }
        }
        return false;
    }

    public void trust(Player owner, String name) {
        UUID target = findPlayer(name);
        if (target == null) {
            Msg.send(owner, "<red>Spieler <white>" + name + "<red> ist unbekannt.");
            return;
        }
        if (target.equals(owner.getUniqueId())) {
            Msg.send(owner, "<red>Dir selbst musst du nicht vertrauen.");
            return;
        }
        if (!store.trust(owner.getUniqueId(), target)) {
            Msg.send(owner, "<yellow>" + nameOf(target) + " ist schon in deinen Claims vertraut.");
            return;
        }
        save();
        Msg.send(owner, "<green>" + nameOf(target) + " darf jetzt in deinen Claims bauen.");
        Player online = Bukkit.getPlayer(target);
        if (online != null) {
            Msg.send(online, "<green>Du darfst jetzt in den Claims von " + owner.getName() + " bauen.");
        }
    }

    public void untrust(Player owner, String name) {
        UUID target = findPlayer(name);
        if (target == null || !store.untrust(owner.getUniqueId(), target)) {
            Msg.send(owner, "<red>" + name + " ist in deinen Claims nicht vertraut.");
            return;
        }
        save();
        Msg.send(owner, "<yellow>" + nameOf(target) + " darf in deinen Claims nicht mehr bauen.");
    }

    // ------------------------------------------------------------ Persistierung

    private void load() {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = cfg.getConfigurationSection("owners");
        if (sec == null) {
            return;
        }
        for (String key : sec.getKeys(false)) {
            UUID owner;
            try {
                owner = UUID.fromString(key);
            } catch (IllegalArgumentException e) {
                continue;
            }
            for (String chunk : sec.getStringList(key + ".chunks")) {
                try {
                    store.put(owner, ChunkPos.parse(chunk));
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("claims.yml: ungueltiger Chunk '" + chunk + "' ignoriert.");
                }
            }
            for (String t : sec.getStringList(key + ".trusted")) {
                try {
                    store.trust(owner, UUID.fromString(t));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
    }

    public void save() {
        YamlConfiguration cfg = new YamlConfiguration();
        for (UUID owner : store.allOwners()) {
            List<String> chunks = new ArrayList<>();
            for (ChunkPos pos : store.claimsOf(owner)) {
                chunks.add(pos.serialize());
            }
            List<String> trusted = new ArrayList<>();
            for (UUID t : store.trustedBy(owner)) {
                trusted.add(t.toString());
            }
            String base = "owners." + owner;
            cfg.set(base + ".name", nameOf(owner));
            cfg.set(base + ".chunks", chunks);
            cfg.set(base + ".trusted", trusted);
        }
        try {
            if (!file.getParentFile().exists()) {
                file.getParentFile().mkdirs();
            }
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Konnte claims.yml nicht speichern: " + e.getMessage());
        }
    }
}
