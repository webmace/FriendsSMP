package de.vigo.friendssmp.perk;

import de.vigo.friendssmp.claim.ClaimManager;
import de.vigo.friendssmp.rank.RankManager;
import de.vigo.friendssmp.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Rang-Faehigkeiten und Premium-Status (Prime/Suprime, mit Echtgeld gekauft).
 * Premium ist unabhaengig vom normalen Rang: ein Prime-Spieler kann trotzdem VIP usw. kaufen.
 * Premium-Faehigkeiten sind rein kosmetisch (Minecraft-Regeln fuer Server-Shops).
 */
public class PerkManager {

    public static final String ADMIN_PERM = "friendssmp.admin";

    public record PremiumTier(String id, String name, String tag, String price, Material icon, Set<Ability> abilities) {
    }

    private final Plugin plugin;
    private final RankManager ranks;
    private final File file;
    private final Map<String, PremiumTier> tiers = new LinkedHashMap<>();
    private final String storeUrl;

    private final Map<UUID, String> premium = new HashMap<>();
    private final Map<UUID, String> premiumNames = new HashMap<>();
    private final Set<UUID> nightVision = new HashSet<>();
    private final Set<UUID> trail = new HashSet<>();
    private final Set<UUID> claimFly = new HashSet<>();
    private final Map<UUID, Long> combatUntil = new HashMap<>();
    private final Map<UUID, Location> lastDeath = new HashMap<>();

    private ClaimManager claims;
    private BukkitTask task;

    public PerkManager(Plugin plugin, RankManager ranks, ConfigurationSection premiumSection) {
        this.plugin = plugin;
        this.ranks = ranks;
        this.file = new File(plugin.getDataFolder(), "premium.yml");
        this.storeUrl = premiumSection == null ? "" : premiumSection.getString("store-url", "");
        if (premiumSection != null) {
            for (String key : premiumSection.getKeys(false)) {
                ConfigurationSection s = premiumSection.getConfigurationSection(key);
                if (s == null) {
                    continue;
                }
                Set<Ability> abilities = EnumSet.noneOf(Ability.class);
                for (String a : s.getStringList("abilities")) {
                    Ability ab = Ability.byId(a);
                    if (ab != null) {
                        abilities.add(ab);
                    }
                }
                Material icon = Material.matchMaterial(s.getString("icon", "AMETHYST_SHARD"));
                String id = key.toLowerCase(Locale.ROOT);
                tiers.put(id, new PremiumTier(id, s.getString("name", key), s.getString("tag", ""),
                        s.getString("price", "?"), icon == null ? Material.AMETHYST_SHARD : icon, abilities));
            }
        }
        load();
    }

    public void setClaims(ClaimManager claims) {
        this.claims = claims;
    }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 5L);
    }

    public void shutdown() {
        if (task != null) {
            task.cancel();
        }
        for (UUID id : new ArrayList<>(claimFly)) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                stopFlying(p, false);
            }
        }
        save();
    }

    // ------------------------------------------------------------ Abfragen

    public boolean has(Player player, Ability ability) {
        return abilities(player).contains(ability);
    }

    public Set<Ability> abilities(Player player) {
        if (player.hasPermission(ADMIN_PERM)) {
            return EnumSet.allOf(Ability.class);
        }
        Set<Ability> set = EnumSet.noneOf(Ability.class);
        set.addAll(ranks.abilities(player));
        PremiumTier tier = tierOf(player.getUniqueId());
        if (tier != null) {
            set.addAll(tier.abilities());
        }
        return set;
    }

    /** Prueft die Faehigkeit und meldet sonst, welcher Rang sie hat. */
    public boolean require(Player player, Ability ability) {
        if (has(player, ability)) {
            return true;
        }
        Msg.send(player, "<red>" + ability.label() + " gibt es erst mit einem hoeheren Rang. <gray>Siehe <white>/rang<gray> oder <white>/shop<gray>.");
        return false;
    }

    public Map<String, PremiumTier> tiers() {
        return tiers;
    }

    public PremiumTier tier(String id) {
        return id == null ? null : tiers.get(id.toLowerCase(Locale.ROOT));
    }

    public PremiumTier tierOf(UUID player) {
        return tier(premium.get(player));
    }

    public String storeUrl() {
        return storeUrl;
    }

    // ------------------------------------------------------------ Premium

    public void setPremium(UUID id, String name, PremiumTier tier) {
        premium.put(id, tier.id());
        premiumNames.put(id, name);
        save();
        Player online = Bukkit.getPlayer(id);
        applyTag(id);
        if (online != null) {
            Msg.send(online, "<green>Danke! Du hast jetzt <bold>" + tier.name() + "</bold><green>. Deine Vorteile: <white>/faehigkeiten");
        }
    }

    public boolean removePremium(UUID id) {
        boolean had = premium.remove(id) != null;
        premiumNames.remove(id);
        save();
        applyTag(id);
        Player online = Bukkit.getPlayer(id);
        if (online != null) {
            trail.remove(id);
            if (!has(online, Ability.CLAIMFLUG)) {
                stopFlying(online, false);
            }
        }
        return had;
    }

    /** Premium-Abzeichen im Ranks-Plugin setzen/entfernen. */
    public void applyTag(UUID id) {
        PremiumTier tier = tierOf(id);
        ranks.bridge().setTag(id, tier == null ? null : tier.tag());
    }

    // ------------------------------------------------------------ Faehigkeiten

    public boolean toggleNightVision(Player player) {
        if (nightVision.remove(player.getUniqueId())) {
            player.removePotionEffect(PotionEffectType.NIGHT_VISION);
            return false;
        }
        nightVision.add(player.getUniqueId());
        applyNightVision(player);
        return true;
    }

    public void applyNightVision(Player player) {
        if (nightVision.contains(player.getUniqueId()) && has(player, Ability.NACHTSICHT)) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION,
                    PotionEffect.INFINITE_DURATION, 0, true, false, true));
        }
    }

    public boolean toggleTrail(Player player) {
        if (trail.remove(player.getUniqueId())) {
            return false;
        }
        trail.add(player.getUniqueId());
        return true;
    }

    public void setLastDeath(Player player, Location loc) {
        lastDeath.put(player.getUniqueId(), loc.clone());
    }

    public Location lastDeath(Player player) {
        return lastDeath.get(player.getUniqueId());
    }

    public boolean toggleClaimFly(Player player) {
        if (claimFly.contains(player.getUniqueId())) {
            stopFlying(player, true);
            claimFly.remove(player.getUniqueId());
            return false;
        }
        claimFly.add(player.getUniqueId());
        return true;
    }

    /** Im Kampf (von Spielern getroffen) wird der Claim-Flug 10 Sekunden gesperrt. */
    public void markCombat(Player player) {
        combatUntil.put(player.getUniqueId(), System.currentTimeMillis() + 10_000L);
        if (player.getAllowFlight() && claimFly.contains(player.getUniqueId())) {
            stopFlying(player, true);
            Msg.actionbar(player, "<red>Im Kampf kein Claim-Flug (10s).");
        }
    }

    public void quit(Player player) {
        if (claimFly.contains(player.getUniqueId())) {
            stopFlying(player, false);
        }
        combatUntil.remove(player.getUniqueId());
    }

    private boolean canFlyHere(Player player) {
        if (claims == null || player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) {
            return false;
        }
        if (combatUntil.getOrDefault(player.getUniqueId(), 0L) > System.currentTimeMillis()) {
            return false;
        }
        UUID owner = claims.ownerAt(player.getLocation());
        return owner != null && (owner.equals(player.getUniqueId()) || claims.trusts(owner, player.getUniqueId()));
    }

    private void stopFlying(Player player, boolean softLanding) {
        if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        boolean wasFlying = player.isFlying();
        player.setFlying(false);
        player.setAllowFlight(false);
        if (softLanding && wasFlying) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 120, 0, true, false, true));
        }
    }

    private int tickCount;

    private void tick() {
        tickCount++;
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID id = player.getUniqueId();
            // Claim-Flug: an im eigenen/vertrauten Claim, aus draussen
            if (claimFly.contains(id) && tickCount % 2 == 0) {
                boolean allowed = has(player, Ability.CLAIMFLUG) && canFlyHere(player);
                if (allowed && !player.getAllowFlight()) {
                    player.setAllowFlight(true);
                    Msg.actionbar(player, "<aqua>Claim-Flug bereit (2x Leertaste).");
                } else if (!allowed && player.getAllowFlight()
                        && player.getGameMode() != GameMode.CREATIVE && player.getGameMode() != GameMode.SPECTATOR) {
                    stopFlying(player, true);
                    Msg.actionbar(player, "<yellow>Claim verlassen - Flug aus.");
                }
            }
            // Partikel-Spur (rein optisch)
            if (trail.contains(id) && has(player, Ability.SPUR) && !player.isInvisible()
                    && player.getGameMode() != GameMode.SPECTATOR) {
                Location l = player.getLocation().add(0, 0.15, 0);
                boolean suprime = tierOf(id) != null && tierOf(id).abilities().contains(Ability.FEUERWERK);
                Color c = suprime ? Color.fromRGB(255, 170, 0) : Color.fromRGB(85, 255, 255);
                player.getWorld().spawnParticle(Particle.DUST, l, 3, 0.2, 0.05, 0.2, 0,
                        new Particle.DustOptions(c, 1.1f));
                if (tickCount % 4 == 0) {
                    player.getWorld().spawnParticle(Particle.END_ROD, l, 1, 0.15, 0.05, 0.15, 0.005);
                }
            }
        }
    }

    // ------------------------------------------------------------ Persistierung

    private void load() {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = cfg.getConfigurationSection("premium");
        if (sec != null) {
            for (String key : sec.getKeys(false)) {
                try {
                    UUID id = UUID.fromString(key);
                    premium.put(id, sec.getString(key + ".tier", ""));
                    premiumNames.put(id, sec.getString(key + ".name", "?"));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        for (String s : cfg.getStringList("nachtsicht")) {
            addUuid(nightVision, s);
        }
        for (String s : cfg.getStringList("spur")) {
            addUuid(trail, s);
        }
        for (String s : cfg.getStringList("claimflug")) {
            addUuid(claimFly, s);
        }
    }

    private static void addUuid(Set<UUID> set, String s) {
        try {
            set.add(UUID.fromString(s));
        } catch (IllegalArgumentException ignored) {
        }
    }

    public void save() {
        YamlConfiguration cfg = new YamlConfiguration();
        for (Map.Entry<UUID, String> e : premium.entrySet()) {
            cfg.set("premium." + e.getKey() + ".tier", e.getValue());
            cfg.set("premium." + e.getKey() + ".name", premiumNames.getOrDefault(e.getKey(), "?"));
        }
        cfg.set("nachtsicht", toStrings(nightVision));
        cfg.set("spur", toStrings(trail));
        cfg.set("claimflug", toStrings(claimFly));
        try {
            if (!file.getParentFile().exists()) {
                file.getParentFile().mkdirs();
            }
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Konnte premium.yml nicht speichern: " + e.getMessage());
        }
    }

    private static List<String> toStrings(Set<UUID> set) {
        List<String> out = new ArrayList<>();
        for (UUID id : set) {
            out.add(id.toString());
        }
        return out;
    }
}
