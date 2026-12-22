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
import org.bukkit.entity.Entity;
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
 * Rang-Besitz und Faehigkeiten. Ein Spieler kann mehrere Raenge besitzen (auch Prime/Suprime),
 * aber nur der AUSGERUESTETE Rang gibt Faehigkeiten und Prefix. Homes/Claims kommen vom besten besessenen Rang.
 * Premium (Prime/Suprime) vergibt nur ein Admin mit /rang give; die Vorteile sind rein kosmetisch.
 */
public class PerkManager {

    public static final String ADMIN_PERM = "friendssmp.admin";

    public record PremiumTier(String id, String name, String tag, String price, Material icon, Set<Ability> abilities) {
    }

    private final Plugin plugin;
    private final RankManager ranks;
    private final File file;
    private final Map<String, PremiumTier> tiers = new LinkedHashMap<>();

    private final Map<UUID, Set<String>> owned = new HashMap<>();
    private final Map<UUID, String> equipped = new HashMap<>();
    private final Map<UUID, String> names = new HashMap<>();
    private final Set<UUID> nightVision = new HashSet<>();
    private final Set<UUID> trail = new HashSet<>();
    private final Set<UUID> claimFly = new HashSet<>();
    /** Aus dem Claim-Flug gefallen: bis zur Landung kein Fallschaden. */
    private final Set<UUID> safeLanding = new HashSet<>();
    private final Map<UUID, Long> combatUntil = new HashMap<>();
    private final Map<UUID, Location> lastDeath = new HashMap<>();

    private ClaimManager claims;
    private BukkitTask task;

    public PerkManager(Plugin plugin, RankManager ranks, ConfigurationSection premiumSection) {
        this.plugin = plugin;
        this.ranks = ranks;
        this.file = new File(plugin.getDataFolder(), "premium.yml");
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

    /** Nur die Faehigkeiten des AUSGERUESTETEN Rangs zaehlen (Admins haben alle). */
    public Set<Ability> abilities(Player player) {
        if (player.hasPermission(ADMIN_PERM)) {
            return EnumSet.allOf(Ability.class);
        }
        Set<Ability> set = EnumSet.noneOf(Ability.class);
        String active = equipped(player.getUniqueId());
        PremiumTier tier = tier(active);
        if (tier != null) {
            set.addAll(tier.abilities());
        } else if (active != null) {
            set.addAll(ranks.abilitiesOf(active));
        } else {
            set.addAll(ranks.abilities(player)); // noch nichts ausgeruestet: aktueller Ranks-Rang
        }
        return set;
    }

    /** Prueft die Faehigkeit und meldet sonst, welcher Rang sie hat. */
    public boolean require(Player player, Ability ability) {
        if (has(player, ability)) {
            return true;
        }
        Msg.send(player, "<red>" + ability.label() + " gibt es erst mit einem hoeheren Rang. <gray>Siehe <white>/rang<gray>.");
        return false;
    }

    public Map<String, PremiumTier> tiers() {
        return tiers;
    }

    public PremiumTier tier(String id) {
        return id == null ? null : tiers.get(id.toLowerCase(Locale.ROOT));
    }

    /** Premium-Stufe, wenn sie gerade ausgeruestet ist. */
    public PremiumTier tierOf(UUID player) {
        return tier(equipped.get(player));
    }

    // ------------------------------------------------------------ Rang-Besitz

    public boolean isTier(String id) {
        return tier(id) != null;
    }

    /** Alle Raenge, die der Spieler besitzt (normale + Premium). */
    public Set<String> owned(UUID player) {
        return owned.getOrDefault(player, Set.of());
    }

    public boolean owns(UUID player, String id) {
        return id != null && owned(player).contains(id.toLowerCase(Locale.ROOT));
    }

    public String equipped(UUID player) {
        return equipped.get(player);
    }

    /** Rang in den Besitz geben und sofort ausruesten. */
    public void grant(UUID id, String name, String rankId) {
        String key = rankId.toLowerCase(Locale.ROOT);
        owned.computeIfAbsent(id, k -> new java.util.LinkedHashSet<>()).add(key);
        names.put(id, name);
        equip(id, name, key);
    }

    /**
     * Ruestet einen besessenen Rang aus. Normale Raenge werden im Ranks-Plugin gesetzt
     * (Prefix), Premium setzt das Abzeichen. Faehigkeiten kommen nur vom ausgeruesteten Rang.
     */
    public boolean equip(UUID id, String name, String rankId) {
        String key = rankId.toLowerCase(Locale.ROOT);
        if (!owns(id, key)) {
            return false;
        }
        // Team-Raenge (Sup/Mod/Mod+) bleiben im Ranks-Plugin immer gesetzt (Prefix, [TEAM], Ban-Rechte);
        // ein anderer ausgeruesteter Rang wechselt dann nur die Faehigkeiten.
        String team = bestTeamRank(id);
        RankManager.RankOffer target = ranks.offer(key);
        String ranksRank = isTier(key) ? null : key;
        if (team != null && (target == null || !target.team())) {
            ranksRank = team;
        }
        if (ranksRank != null && !ranks.giveRank(id, name, ranksRank)) {
            return false;
        }
        equipped.put(id, key);
        names.put(id, name);
        save();
        applyTag(id);
        Player online = Bukkit.getPlayer(id);
        if (online != null) {
            refreshAbilities(online);
        }
        return true;
    }

    /** Hoechster besessener Team-Rang oder null. */
    public String bestTeamRank(UUID player) {
        String best = null;
        int bestWeight = Integer.MIN_VALUE;
        for (String id : owned(player)) {
            RankManager.RankOffer o = ranks.offer(id);
            if (o != null && o.team()) {
                int w = ranks.bridge().weight(id);
                if (best == null || w > bestWeight) {
                    best = id;
                    bestWeight = w;
                }
            }
        }
        return best;
    }

    /**
     * Nimmt einen Rang weg. War er ausgeruestet, wird der beste verbleibende ausgeruestet. Ist er im
     * Ranks-Plugin gesetzt (auch wenn gerade Premium ausgeruestet ist), wird er dort ebenfalls ersetzt.
     */
    public boolean revoke(UUID id, String name, String rankId) {
        String key = rankId.toLowerCase(Locale.ROOT);
        boolean activeInRanks = !isTier(key) && key.equals(ranks.bridge().currentRankId(id, false));
        Set<String> set = owned.get(id);
        boolean removed = set != null && set.remove(key);
        if (!removed && !activeInRanks) {
            return false;
        }
        String bestNormal = null;
        String anyTier = null;
        for (String other : owned(id)) {
            if (isTier(other)) {
                anyTier = other;
            } else if (bestNormal == null || ranks.bridge().weight(other) > ranks.bridge().weight(bestNormal)) {
                bestNormal = other;
            }
        }
        if (key.equals(equipped.get(id))) {
            String next = bestNormal != null ? bestNormal : anyTier;
            if (next != null) {
                equipped.put(id, next);
            } else {
                equipped.remove(id);
            }
        }
        if (activeInRanks) {
            // Reihenfolge wie bei equip: Team-Rang, ausgeruesteter Rang, bester uebriger Rang
            String replacement = bestTeamRank(id);
            if (replacement == null) {
                String active = equipped.get(id);
                replacement = active != null && !isTier(active) ? active : bestNormal;
            }
            ranks.giveRank(id, name, replacement != null ? replacement : "player");
        }
        save();
        applyTag(id);
        Player online = Bukkit.getPlayer(id);
        if (online != null) {
            refreshAbilities(online);
        }
        return true;
    }

    /** true, wenn das Team dem Spieler im Ranks-Plugin einen Rang gegeben hat, der nicht im Shop ist (z. B. admin). */
    public boolean hasAssignedRank(UUID id) {
        String current = ranks.bridge().currentRankId(id, false);
        RankManager.RankOffer offer = ranks.offer(current);
        return offer != null && !offer.visibleInShop() && !offer.id().equals(RankManager.DEFAULT_ID)
                && !owns(id, current);
    }

    /** true, wenn das Ausruesten von key einen vom Team vergebenen Rang im Ranks-Plugin ueberschreiben wuerde. */
    public boolean wouldReplaceAssignedRank(UUID id, String key) {
        return hasAssignedRank(id) && (!isTier(key) || bestTeamRank(id) != null);
    }

    /**
     * Uebernimmt beim Join den aktuellen Ranks-Rang in den Besitz (fuer alte Spielstaende).
     * Nur Shop-Raenge: Team-Raenge (admin, owner) duerfen nach /rank set nicht wieder ausruestbar sein.
     */
    public void adoptCurrentRank(Player player) {
        if (!ranks.bridge().isAvailable() || ranks.bridge().isRankFromOp(player)) {
            return;
        }
        String current = ranks.bridge().currentRankId(player);
        RankManager.RankOffer offer = ranks.offer(current);
        if (offer == null || !offer.visibleInShop()) {
            return;
        }
        Set<String> set = owned.computeIfAbsent(player.getUniqueId(), k -> new java.util.LinkedHashSet<>());
        boolean changed = set.add(current);
        if (!equipped.containsKey(player.getUniqueId())) {
            equipped.put(player.getUniqueId(), current);
            changed = true;
        }
        names.put(player.getUniqueId(), player.getName());
        if (changed) {
            save();
        }
    }

    /** Faehigkeiten, die man nicht mehr hat, abschalten. */
    private void refreshAbilities(Player player) {
        if (!has(player, Ability.NACHTSICHT)) {
            player.removePotionEffect(PotionEffectType.NIGHT_VISION);
        } else {
            applyNightVision(player);
        }
        if (!has(player, Ability.CLAIMFLUG)) {
            stopFlying(player, true);
        }
    }

    /** Premium-Abzeichen im Ranks-Plugin setzen/entfernen (nur wenn Premium ausgeruestet). */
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

    public boolean inCombat(Player player) {
        return combatUntil.getOrDefault(player.getUniqueId(), 0L) > System.currentTimeMillis();
    }

    private final Map<UUID, Long> healCooldown = new HashMap<>();

    /** Restzeit der Heilung in Sekunden (0 = bereit). */
    public long healCooldownSeconds(Player player) {
        long until = healCooldown.getOrDefault(player.getUniqueId(), 0L);
        return Math.max(0, (until - System.currentTimeMillis() + 999) / 1000);
    }

    public void startHealCooldown(Player player) {
        healCooldown.put(player.getUniqueId(), System.currentTimeMillis() + 15 * 60_000L);
        save();
    }

    public void quit(Player player) {
        if (claimFly.contains(player.getUniqueId())) {
            stopFlying(player, false);
        }
        // Kampfsperre bleibt: sonst liesse sie sich durch kurzes Ausloggen umgehen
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
            safeLanding.add(player.getUniqueId());
            player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 120, 0, true, false, true));
        }
    }

    /** Verbraucht den Landeschutz; true, wenn der Fallschaden entfallen soll. */
    public boolean consumeSafeLanding(Player player) {
        return safeLanding.remove(player.getUniqueId());
    }

    private int tickCount;

    private void tick() {
        tickCount++;
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID id = player.getUniqueId();
            if (safeLanding.contains(id) && (((Entity) player).isOnGround() || player.isInWater())) {
                safeLanding.remove(id);
            }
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
        ConfigurationSection sec = cfg.getConfigurationSection("besitz");
        if (sec != null) {
            for (String key : sec.getKeys(false)) {
                try {
                    UUID id = UUID.fromString(key);
                    Set<String> set = new java.util.LinkedHashSet<>(sec.getStringList(key + ".raenge"));
                    owned.put(id, set);
                    String active = sec.getString(key + ".aktiv");
                    if (active != null && set.contains(active)) {
                        equipped.put(id, active);
                    }
                    names.put(id, sec.getString(key + ".name", "?"));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        // Altdaten (1.3.0): premium.<uuid>.tier
        ConfigurationSection old = cfg.getConfigurationSection("premium");
        if (old != null) {
            for (String key : old.getKeys(false)) {
                try {
                    UUID id = UUID.fromString(key);
                    String tierId = old.getString(key + ".tier", "");
                    if (!tierId.isEmpty()) {
                        owned.computeIfAbsent(id, k -> new java.util.LinkedHashSet<>()).add(tierId);
                        equipped.putIfAbsent(id, tierId);
                        names.putIfAbsent(id, old.getString(key + ".name", "?"));
                    }
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        ConfigurationSection heal = cfg.getConfigurationSection("heilung");
        if (heal != null) {
            for (String key : heal.getKeys(false)) {
                try {
                    healCooldown.put(UUID.fromString(key), heal.getLong(key));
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
        for (Map.Entry<UUID, Set<String>> e : owned.entrySet()) {
            String base = "besitz." + e.getKey();
            cfg.set(base + ".name", names.getOrDefault(e.getKey(), "?"));
            cfg.set(base + ".raenge", new ArrayList<>(e.getValue()));
            cfg.set(base + ".aktiv", equipped.get(e.getKey()));
        }
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Long> e : healCooldown.entrySet()) {
            if (e.getValue() > now) {
                cfg.set("heilung." + e.getKey(), e.getValue());
            }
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
