package de.vigo.friendssmp.abuse;

import de.vigo.friendssmp.util.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Verwaltet das Admin-Abuse-Menue (nur Owner/OP):
 * - Doppeltes Kopfgeld (An/Aus)
 * - Inventar behalten fuer alle Spieler (An/Aus, ohne Grab-Kisten)
 * - Staerke II fuer alle Spieler fuer eine waehlbare Dauer
 */
public class AdminAbuseManager {

    public static final String ADMIN_PERM = "friendssmp.admin";

    public static final int SLOT_EXPLOSION_SHIELD = 4;
    public static final int SLOT_DOUBLE_BOUNTY = 11;
    public static final int SLOT_KEEP_INVENTORY = 13;
    public static final int SLOT_STRENGTH_STATUS = 15;

    public static final int SLOT_STRENGTH_1M = 19;
    public static final int SLOT_STRENGTH_5M = 20;
    public static final int SLOT_STRENGTH_10M = 22;
    public static final int SLOT_STRENGTH_30M = 24;
    public static final int SLOT_STRENGTH_STOP = 25;

    private final Plugin plugin;
    private final File stateFile;

    private boolean doubleBounty;
    private boolean keepInventory;
    private long strengthUntilMillis;
    /** Spieler, die den Explosionsschutz fuer sich selbst aktiviert haben. */
    private final Set<UUID> explosionShield = new HashSet<>();
    private BukkitTask strengthExpireTask;

    public AdminAbuseManager(Plugin plugin) {
        this.plugin = plugin;
        this.stateFile = new File(plugin.getDataFolder(), "admin-abuse.yml");
        load();
    }

    public boolean isDoubleBounty() {
        return doubleBounty;
    }

    public boolean isKeepInventory() {
        return keepInventory;
    }

    public boolean isStrengthActive() {
        return strengthUntilMillis > System.currentTimeMillis();
    }

    public long strengthRemainingMillis() {
        return Math.max(0L, strengthUntilMillis - System.currentTimeMillis());
    }

    // ------------------------------------------------------------ Aktionen

    public boolean hasExplosionShield(UUID player) {
        return explosionShield.contains(player);
    }

    /** Schaltet den Explosionsschutz NUR fuer diesen Spieler um (keine Server-Nachricht). */
    public boolean toggleExplosionShield(Player player) {
        boolean now;
        if (explosionShield.remove(player.getUniqueId())) {
            now = false;
            Msg.send(player, "<yellow>💥 Explosionsschutz fuer dich <red><bold>AUS</bold><yellow>.");
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.8f);
        } else {
            explosionShield.add(player.getUniqueId());
            now = true;
            Msg.send(player, "<yellow>💥 Explosionsschutz fuer dich <green><bold>AN</bold><yellow> - Explosionen lassen dir immer mindestens 1 Herz.");
            player.playSound(player.getLocation(), Sound.ITEM_TOTEM_USE, 0.5f, 1.4f);
        }
        save();
        return now;
    }

    public boolean toggleDoubleBounty() {
        this.doubleBounty = !this.doubleBounty;
        save();
        if (doubleBounty) {
            broadcastWithSound("<gold><bold>⚡ Doppeltes Kopfgeld</bold> <green>wurde aktiviert! Alle Spielerkoepfe bringen jetzt <gold>2x Taler<green>!",
                    Sound.ENTITY_PLAYER_LEVELUP, 1.1f);
        } else {
            broadcastWithSound("<gold><bold>⚡ Doppeltes Kopfgeld</bold> <red>wurde deaktiviert.",
                    Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f);
        }
        return doubleBounty;
    }

    public boolean toggleKeepInventory() {
        this.keepInventory = !this.keepInventory;
        save();
        if (keepInventory) {
            broadcastWithSound("<aqua><bold>🛡 Inventar behalten</bold> <green>ist jetzt fuer alle Spieler <bold>AKTIV</bold> <gray>(keine Grab-Kisten).",
                    Sound.ITEM_TOTEM_USE, 1.1f);
        } else {
            broadcastWithSound("<aqua><bold>🛡 Inventar behalten</bold> <red>wurde deaktiviert <gray>(Grab-Kisten wieder aktiv).",
                    Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f);
        }
        return keepInventory;
    }

    public void activateStrength(int minutes) {
        if (minutes <= 0) {
            stopStrength(true);
            return;
        }
        cancelStrengthTask();
        long durationMillis = minutes * 60_000L;
        this.strengthUntilMillis = System.currentTimeMillis() + durationMillis;
        int ticks = minutes * 60 * 20;

        PotionEffect effect = new PotionEffect(PotionEffectType.STRENGTH, ticks, 1, false, true, true);
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.addPotionEffect(effect);
        }

        this.strengthExpireTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            this.strengthUntilMillis = 0L;
            this.strengthExpireTask = null;
            Bukkit.broadcast(Msg.pre("<red><bold>⚔ Staerke II</bold> <gray>fuer alle Spieler ist abgelaufen."));
        }, ticks);

        String label = minutes == 1 ? "1 Minute" : minutes + " Minuten";
        broadcastWithSound("<red><bold>⚔ Staerke II</bold> <green>wurde fuer <white>" + label + "<green> fuer alle Spieler aktiviert!",
                Sound.ENTITY_ENDER_DRAGON_GROWL, 1.2f);
    }

    public void stopStrength(boolean announce) {
        boolean wasActive = isStrengthActive();
        cancelStrengthTask();
        this.strengthUntilMillis = 0L;
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.removePotionEffect(PotionEffectType.STRENGTH);
        }
        if (announce && wasActive) {
            broadcastWithSound("<red><bold>⚔ Staerke II</bold> <yellow>wurde vorzeitig beendet.",
                    Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f);
        }
    }

    /** Wendet aktives Staerke II auf einen neu gejointen oder respawnten Spieler an. */
    public void applyActiveStrengthTo(Player player) {
        long remainMs = strengthRemainingMillis();
        if (remainMs <= 0L) {
            return;
        }
        int ticks = (int) Math.min(Integer.MAX_VALUE, Math.max(20L, remainMs / 50L));
        player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, ticks, 1, false, true, true));
    }

    public void shutdown() {
        cancelStrengthTask();
        save();
    }

    private void cancelStrengthTask() {
        if (strengthExpireTask != null) {
            strengthExpireTask.cancel();
            strengthExpireTask = null;
        }
    }

    private void broadcastWithSound(String message, Sound sound, float pitch) {
        Bukkit.broadcast(Msg.pre(message));
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.playSound(p.getLocation(), sound, 0.7f, pitch);
        }
    }

    // ------------------------------------------------------------ GUI

    public void openMenu(Player player) {
        AdminAbuseHolder holder = new AdminAbuseHolder();
        Inventory inv = Bukkit.createInventory(holder, 27, Msg.mm("<dark_red><bold>Admin-Abuse Menue</bold>"));
        holder.setInventory(inv);

        ItemStack filler = buildItem(Material.GRAY_STAINED_GLASS_PANE, " ", List.of(), false);
        for (int i = 0; i < inv.getSize(); i++) {
            inv.setItem(i, filler);
        }

        // Explosionsschutz (nur fuer den Spieler, der das Menue gerade benutzt)
        boolean shield = explosionShield.contains(player.getUniqueId());
        inv.setItem(SLOT_EXPLOSION_SHIELD, buildItem(
                shield ? Material.TNT : Material.GUNPOWDER,
                "<yellow><bold>Explosionsschutz (nur du)</bold>",
                List.of(
                        "<gray>Status: " + (shield ? "<green><bold>AN" : "<red><bold>AUS"),
                        "<gray>Du ueberlebst jede Explosion",
                        "<gray>(TNT, Creeper, Kristall, Anker, Bett)",
                        "<gray>mit mindestens <red>1 Herz<gray>.",
                        "<gray>Gilt nur fuer dich, nicht fuer andere.",
                        "<dark_gray>---------------",
                        "<yellow>Klicken zum Umschalten"
                ),
                shield
        ));

        // Doppeltes Kopfgeld
        inv.setItem(SLOT_DOUBLE_BOUNTY, buildItem(
                doubleBounty ? Material.GOLD_BLOCK : Material.GOLD_INGOT,
                "<gold><bold>Doppeltes Kopfgeld</bold>",
                List.of(
                        "<gray>Status: " + (doubleBounty ? "<green><bold>AN (2x)" : "<red><bold>AUS (1x)"),
                        "<gray>Verdoppelt den Verkaufswert",
                        "<gray>aller Spielerkoepfe.",
                        "<dark_gray>---------------",
                        "<yellow>Klicken zum Umschalten"
                ),
                doubleBounty
        ));

        // Inventar behalten
        inv.setItem(SLOT_KEEP_INVENTORY, buildItem(
                keepInventory ? Material.TOTEM_OF_UNDYING : Material.CHEST,
                "<aqua><bold>Inventar behalten</bold>",
                List.of(
                        "<gray>Status: " + (keepInventory ? "<green><bold>AN" : "<red><bold>AUS"),
                        "<gray>Alle Spieler behalten beim Tod",
                        "<gray>ihr Inventar & XP (keine Grab-Kisten).",
                        "<dark_gray>---------------",
                        "<yellow>Klicken zum Umschalten"
                ),
                keepInventory
        ));

        // Staerke II Status
        boolean strengthOn = isStrengthActive();
        List<String> strengthLore = new ArrayList<>();
        if (strengthOn) {
            strengthLore.add("<gray>Status: <green><bold>AKTIV");
            strengthLore.add("<gray>Verbleibend: <white>" + formatRemaining(strengthRemainingMillis()));
            strengthLore.add("<dark_gray>---------------");
            strengthLore.add("<red>Klicken zum Beenden");
        } else {
            strengthLore.add("<gray>Status: <red><bold>AUS");
            strengthLore.add("<gray>Waehle unten eine Dauer aus,");
            strengthLore.add("<gray>um allen Staerke II zu geben.");
        }
        inv.setItem(SLOT_STRENGTH_STATUS, buildItem(
                Material.BLAZE_POWDER,
                "<red><bold>Staerke II (Alle Spieler)</bold>",
                strengthLore,
                strengthOn
        ));

        // Zeit-Buttons fuer Staerke II
        inv.setItem(SLOT_STRENGTH_1M, durationButton(Material.REDSTONE, 1));
        inv.setItem(SLOT_STRENGTH_5M, durationButton(Material.GLOWSTONE_DUST, 5));
        inv.setItem(SLOT_STRENGTH_10M, durationButton(Material.BLAZE_ROD, 10));
        inv.setItem(SLOT_STRENGTH_30M, durationButton(Material.NETHER_STAR, 30));

        inv.setItem(SLOT_STRENGTH_STOP, buildItem(
                Material.BARRIER,
                "<red><bold>Staerke II stoppen</bold>",
                List.of(
                        strengthOn
                                ? "<gray>Beendet Staerke II sofort fuer alle."
                                : "<dark_gray>Aktuell nicht aktiv."
                ),
                false
        ));

        player.openInventory(inv);
    }

    private ItemStack durationButton(Material mat, int minutes) {
        String label = minutes == 1 ? "1 Minute" : minutes + " Minuten";
        return buildItem(
                mat,
                "<red>Staerke II: <white><bold>" + label + "</bold>",
                List.of(
                        "<gray>Gibt allen Spielern auf dem Server",
                        "<red>Staerke II <gray>fuer <white>" + label + "<gray>.",
                        "<dark_gray>---------------",
                        "<yellow>Klicken zum Starten"
                ),
                false
        );
    }

    private ItemStack buildItem(Material mat, String name, List<String> loreLines, boolean glint) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Msg.mm("<!italic>" + name));
        if (!loreLines.isEmpty()) {
            List<Component> lore = new ArrayList<>(loreLines.size());
            for (String line : loreLines) {
                lore.add(Msg.mm("<!italic>" + line));
            }
            meta.lore(lore);
        }
        if (glint) {
            meta.setEnchantmentGlintOverride(true);
        }
        stack.setItemMeta(meta);
        return stack;
    }

    private static String formatRemaining(long ms) {
        long totalSec = (ms + 999) / 1000;
        long min = totalSec / 60;
        long sec = totalSec % 60;
        return String.format("%d:%02d Min", min, sec);
    }

    // ------------------------------------------------------------ Persistierung

    private void load() {
        if (!stateFile.exists()) {
            return;
        }
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(stateFile);
        this.doubleBounty = cfg.getBoolean("double-bounty", false);
        this.keepInventory = cfg.getBoolean("keep-inventory", false);
        for (String s : cfg.getStringList("explosion-shield")) {
            try {
                explosionShield.add(UUID.fromString(s));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public void save() {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("double-bounty", doubleBounty);
        cfg.set("keep-inventory", keepInventory);
        List<String> shieldList = new ArrayList<>();
        for (UUID id : explosionShield) {
            shieldList.add(id.toString());
        }
        cfg.set("explosion-shield", shieldList);
        try {
            if (!stateFile.getParentFile().exists()) {
                stateFile.getParentFile().mkdirs();
            }
            cfg.save(stateFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Konnte admin-abuse.yml nicht speichern: " + e.getMessage());
        }
    }
}
