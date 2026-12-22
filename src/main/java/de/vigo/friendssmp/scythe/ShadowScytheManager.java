package de.vigo.friendssmp.scythe;

import de.vigo.friendssmp.util.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Verwaltet die Trophaeen-Waffe "Schattensense" (craftbar aus dem Enderdrachenei,
 * Diamantschwert-Werte, unzerstoerbar, epische Partikel-/Sound-Animationen)
 * sowie ihren An/Aus-Status und das /schattensense-Menue.
 */
public class ShadowScytheManager {

    public static final String ADMIN_PERM = "friendssmp.admin";
    public static final int SLOT_TOGGLE = 16;
    public static final int SLOT_GIVE = 25;

    private static final long SHOWCASE_COOLDOWN_MS = 5_000L;

    private static final Particle.DustOptions DUST_DEEP_PURPLE =
            new Particle.DustOptions(Color.fromRGB(115, 0, 230), 1.25f);
    private static final Particle.DustOptions DUST_SHADOW_BLACK =
            new Particle.DustOptions(Color.fromRGB(22, 5, 36), 1.35f);
    private static final Particle.DustOptions DUST_NEON_VIOLET =
            new Particle.DustOptions(Color.fromRGB(210, 80, 255), 1.0f);

    private final Plugin plugin;
    private final File stateFile;
    private final NamespacedKey itemKey;
    private final NamespacedKey recipeKey;
    private final Map<UUID, Long> showcaseCooldowns = new HashMap<>();

    private boolean enabled;
    private BukkitTask auraTask;

    public ShadowScytheManager(Plugin plugin, boolean defaultEnabled) {
        this.plugin = plugin;
        this.stateFile = new File(plugin.getDataFolder(), "schattensense.yml");
        this.itemKey = new NamespacedKey(plugin, "schattensense");
        this.recipeKey = new NamespacedKey(plugin, "schattensense_recipe");
        this.enabled = defaultEnabled;
        load();
        registerRecipe();
        startAuraTask();
    }

    public boolean isEnabled() {
        return enabled;
    }

    public NamespacedKey getRecipeKey() {
        return recipeKey;
    }

    public boolean toggle() {
        setEnabled(!enabled);
        return enabled;
    }

    public void setEnabled(boolean value) {
        this.enabled = value;
        save();
    }

    public void shutdown() {
        if (auraTask != null) {
            auraTask.cancel();
            auraTask = null;
        }
        Bukkit.removeRecipe(recipeKey);
        save();
    }

    // ------------------------------------------------------------ Item & Rezept

    /** Erstellt die Schattensense (Diamantschwert-Verhalten, Netherite-Sensen-Optik, unzerstoerbar). */
    public ItemStack createScythe() {
        ItemStack item = new ItemStack(Material.DIAMOND_SWORD);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Msg.mm("<!italic><gradient:#6A00F4:#D946EF><bold>Schattensense</bold></gradient>"));
        meta.lore(List.of(
                Msg.mm("<!italic><dark_purple>Enderdrachen-Trophaee"),
                Msg.mm("<!italic><gray>Geschmiedet aus dem <light_purple>Enderdrachenei<gray>."),
                Msg.mm("<!italic><dark_gray>---------------"),
                Msg.mm("<!italic><gray>Staerke: <aqua>Wie ein Diamantschwert"),
                Msg.mm("<!italic><gray>Haltbarkeit: <gold>Unzerstoerbar"),
                Msg.mm("<!italic><gray>Rechtsklick: <light_purple>Schattenwirbel-Animation")
        ));
        meta.setUnbreakable(true);
        meta.setItemModel(Material.NETHERITE_HOE.getKey());
        meta.setEnchantmentGlintOverride(true);
        meta.addItemFlags(ItemFlag.HIDE_UNBREAKABLE);
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public boolean isScythe(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(itemKey, PersistentDataType.BYTE);
    }

    private void registerRecipe() {
        Bukkit.removeRecipe(recipeKey);
        ShapedRecipe recipe = new ShapedRecipe(recipeKey, createScythe());
        recipe.shape("DEO", " BO", " B ");
        recipe.setIngredient('D', Material.DIAMOND);
        recipe.setIngredient('E', Material.DRAGON_EGG);
        recipe.setIngredient('O', Material.OBSIDIAN);
        recipe.setIngredient('B', Material.BLAZE_ROD);
        Bukkit.addRecipe(recipe);
    }

    // ------------------------------------------------------------ Animationen (rein kosmetisch)

    private void startAuraTask() {
        this.auraTask = Bukkit.getScheduler().runTaskTimer(plugin, new Runnable() {
            private double angle = 0.0;

            @Override
            public void run() {
                if (!enabled) {
                    return;
                }
                angle = (angle + 0.45) % (Math.PI * 2.0);
                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (!isScythe(player.getInventory().getItemInMainHand())) {
                        continue;
                    }
                    World world = player.getWorld();
                    Location base = player.getLocation();
                    double radius = 0.75;
                    double x1 = Math.cos(angle) * radius;
                    double z1 = Math.sin(angle) * radius;
                    double y = 0.9 + Math.sin(angle * 2.0) * 0.25;

                    world.spawnParticle(Particle.DUST,
                            base.getX() + x1, base.getY() + y, base.getZ() + z1,
                            1, 0, 0, 0, 0, DUST_DEEP_PURPLE);
                    world.spawnParticle(Particle.DUST,
                            base.getX() - x1, base.getY() + (1.8 - y), base.getZ() - z1,
                            1, 0, 0, 0, 0, DUST_SHADOW_BLACK);
                    if (Math.sin(angle) > 0.7) {
                        world.spawnParticle(Particle.REVERSE_PORTAL,
                                base.getX(), base.getY() + 1.0, base.getZ(),
                                2, 0.35, 0.45, 0.35, 0.02);
                    }
                }
            }
        }, 10L, 4L);
    }

    /** Epischer Schatten-Sichelbogen beim Schwingen oder Treffen. */
    public void playSlashAnimation(Player player, Location hitTarget) {
        if (!enabled) {
            return;
        }
        World world = player.getWorld();
        Location eye = player.getEyeLocation();
        Vector forward = eye.getDirection().normalize();
        Vector worldUp = new Vector(0, 1, 0);
        Vector right = forward.clone().crossProduct(worldUp);
        if (right.lengthSquared() < 1e-4) {
            right = new Vector(1, 0, 0);
        } else {
            right.normalize();
        }
        Vector up = right.clone().crossProduct(forward).normalize();

        // 15-Punkt Sichelbogen vor dem Spieler
        int points = 15;
        double reach = 2.1;
        for (int i = 0; i < points; i++) {
            double t = (double) i / (points - 1); // 0..1
            double theta = Math.toRadians(-70.0 + t * 140.0);
            double tilt = (t - 0.5) * 0.55;
            Vector offset = forward.clone().multiply(Math.cos(theta) * reach)
                    .add(right.clone().multiply(Math.sin(theta) * reach))
                    .add(up.clone().multiply(tilt - 0.15));
            Location p = eye.clone().add(offset);

            world.spawnParticle(Particle.DUST, p, 2, 0.04, 0.04, 0.04, 0,
                    (i % 2 == 0) ? DUST_DEEP_PURPLE : DUST_SHADOW_BLACK);
            if (i % 3 == 0) {
                world.spawnParticle(Particle.WITCH, p, 1, 0.05, 0.05, 0.05, 0.01);
            }
            if (i == points / 2) {
                world.spawnParticle(Particle.SWEEP_ATTACK, p, 1, 0, 0, 0, 0);
            }
        }

        world.playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.9f, 0.55f);

        if (hitTarget != null) {
            Location center = hitTarget.clone().add(0, 1.0, 0);
            world.spawnParticle(Particle.DRAGON_BREATH, center, 16, 0.35, 0.45, 0.35, 0.06);
            world.spawnParticle(Particle.SOUL_FIRE_FLAME, center, 8, 0.25, 0.35, 0.25, 0.04);
            world.spawnParticle(Particle.DUST, center, 14, 0.4, 0.4, 0.4, 0, DUST_NEON_VIOLET);
            world.playSound(center, Sound.ENTITY_ENDERMAN_TELEPORT, 0.45f, 0.55f);
            world.playSound(center, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 0.4f, 1.45f);
        }
    }

    /** Seelen-Saeule beim Besiegen eines Gegners mit der Schattensense. */
    public void playKillAnimation(Location loc) {
        if (!enabled || loc.getWorld() == null) {
            return;
        }
        World world = loc.getWorld();
        world.playSound(loc, Sound.PARTICLE_SOUL_ESCAPE, 1.0f, 0.7f);
        world.playSound(loc, Sound.ENTITY_PHANTOM_DEATH, 0.6f, 0.5f);

        for (int step = 0; step < 12; step++) {
            final int s = step;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                double y = s * 0.32;
                double a = s * 0.75;
                double r = 0.65 - s * 0.03;
                Location p1 = loc.clone().add(Math.cos(a) * r, y, Math.sin(a) * r);
                Location p2 = loc.clone().add(-Math.cos(a) * r, y, -Math.sin(a) * r);
                world.spawnParticle(Particle.SOUL, p1, 1, 0, 0.05, 0, 0.02);
                world.spawnParticle(Particle.DUST, p1, 2, 0.05, 0.05, 0.05, 0, DUST_NEON_VIOLET);
                world.spawnParticle(Particle.DUST, p2, 2, 0.05, 0.05, 0.05, 0, DUST_SHADOW_BLACK);
                world.spawnParticle(Particle.DRAGON_BREATH, loc.clone().add(0, y, 0), 2, 0.15, 0.05, 0.15, 0.01);
            }, step * 2L);
        }
    }

    /** Epische Schattenwirbel-Animation per Rechtsklick (rein optisch, kein Extraschaden). */
    public void playShowcaseAnimation(Player player) {
        if (!enabled) {
            return;
        }
        long now = System.currentTimeMillis();
        long until = showcaseCooldowns.getOrDefault(player.getUniqueId(), 0L);
        if (now < until) {
            long sec = Math.max(1, (until - now + 999) / 1000);
            Msg.actionbar(player, "<dark_purple>Schattenwirbel bereit in <white>" + sec + "s<dark_purple>.");
            return;
        }
        showcaseCooldowns.put(player.getUniqueId(), now + SHOWCASE_COOLDOWN_MS);

        World world = player.getWorld();
        Location origin = player.getLocation();
        world.playSound(origin, Sound.ENTITY_ENDER_DRAGON_FLAP, 0.85f, 0.65f);
        world.playSound(origin, Sound.ENTITY_ILLUSIONER_CAST_SPELL, 0.8f, 0.6f);

        // 16 Ticks aufsteigende Doppel-Helix + abschliessende Schockwelle
        for (int tick = 0; tick <= 16; tick++) {
            final int t = tick;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!player.isOnline()) {
                    return;
                }
                Location base = player.getLocation();
                World w = base.getWorld();
                if (w == null) {
                    return;
                }
                double progress = t / 16.0;
                double y = progress * 2.6;
                double radius = 1.4 - progress * 0.4;
                double a = t * 0.65;

                for (int arm = 0; arm < 3; arm++) {
                    double armAngle = a + arm * (Math.PI * 2.0 / 3.0);
                    double x = Math.cos(armAngle) * radius;
                    double z = Math.sin(armAngle) * radius;
                    Location pt = base.clone().add(x, y, z);
                    w.spawnParticle(Particle.DUST, pt, 2, 0.05, 0.05, 0.05, 0,
                            arm == 0 ? DUST_NEON_VIOLET : (arm == 1 ? DUST_DEEP_PURPLE : DUST_SHADOW_BLACK));
                    w.spawnParticle(Particle.DRAGON_BREATH, pt, 1, 0.02, 0.02, 0.02, 0.01);
                }

                if (t == 16) {
                    // Finale Schatten-Schockwelle am Boden
                    w.playSound(base, Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.35f);
                    w.playSound(base, Sound.ENTITY_WITHER_SHOOT, 0.45f, 0.55f);
                    int ringPoints = 32;
                    for (int i = 0; i < ringPoints; i++) {
                        double ra = (Math.PI * 2.0 * i) / ringPoints;
                        Location rp = base.clone().add(Math.cos(ra) * 2.5, 0.2, Math.sin(ra) * 2.5);
                        w.spawnParticle(Particle.SOUL_FIRE_FLAME, rp, 1, 0, 0.08, 0, 0.03);
                        w.spawnParticle(Particle.DUST, rp, 2, 0.08, 0.08, 0.08, 0, DUST_DEEP_PURPLE);
                        if (i % 2 == 0) {
                            w.spawnParticle(Particle.END_ROD, rp.clone().add(0, 0.3, 0), 1, 0, 0.06, 0, 0.02);
                        }
                    }
                }
            }, tick * 2L);
        }
    }

    // ------------------------------------------------------------ GUI

    public void openMenu(Player player) {
        ShadowScytheHolder holder = new ShadowScytheHolder();
        Inventory inv = Bukkit.createInventory(holder, 27, Msg.mm("<dark_purple><bold>Schattensense</bold>"));
        holder.setInventory(inv);

        ItemStack filler = simpleItem(Material.BLACK_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < inv.getSize(); i++) {
            inv.setItem(i, filler);
        }

        // 3x3 Crafting-Rezept (Slots 1-3, 10-12, 19-21)
        ItemStack emptySlot = simpleItem(Material.GRAY_STAINED_GLASS_PANE, "<dark_gray>Leer", List.of());
        inv.setItem(1, recipeIngredient(Material.DIAMOND, "<aqua>Diamant"));
        inv.setItem(2, recipeIngredient(Material.DRAGON_EGG, "<light_purple>Enderdrachenei"));
        inv.setItem(3, recipeIngredient(Material.OBSIDIAN, "<dark_purple>Obsidian"));

        inv.setItem(10, emptySlot);
        inv.setItem(11, recipeIngredient(Material.BLAZE_ROD, "<gold>Lohenrute"));
        inv.setItem(12, recipeIngredient(Material.OBSIDIAN, "<dark_purple>Obsidian"));

        inv.setItem(19, emptySlot);
        inv.setItem(20, recipeIngredient(Material.BLAZE_ROD, "<gold>Lohenrute"));
        inv.setItem(21, emptySlot);

        // Pfeil & Ergebnis-Vorschau
        inv.setItem(13, simpleItem(Material.AMETHYST_SHARD, "<light_purple>Crafting-Rezept ➡",
                List.of("<gray>Lege die Zutaten links", "<gray>in eine Werkbank.")));
        inv.setItem(14, createScythe());

        // Status / Admin-Schalter
        boolean isAdmin = player.hasPermission(ADMIN_PERM);
        List<String> statusLore = new ArrayList<>();
        statusLore.add(enabled
                ? "<green>Craftbar & Animationen aktiv."
                : "<red>Aktuell deaktiviert.");
        if (isAdmin) {
            statusLore.add("<dark_gray>---------------");
            statusLore.add("<yellow>Klicken zum Umschalten");
        }
        inv.setItem(SLOT_TOGGLE, simpleItem(
                enabled ? Material.LIME_DYE : Material.GRAY_DYE,
                enabled ? "<green><bold>Status: AN</bold>" : "<red><bold>Status: AUS</bold>",
                statusLore
        ));

        if (isAdmin) {
            inv.setItem(SLOT_GIVE, simpleItem(
                    Material.NETHER_STAR,
                    "<gold><bold>Schattensense erhalten</bold>",
                    List.of("<gray>Gibt dir eine Schattensense", "<yellow>Nur fuer Owner/OP")
            ));
        }

        player.openInventory(inv);
    }

    private ItemStack recipeIngredient(Material mat, String name) {
        return simpleItem(mat, name, List.of("<gray>Rezept-Zutat"));
    }

    private ItemStack simpleItem(Material mat, String name, List<String> loreLines) {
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
        stack.setItemMeta(meta);
        return stack;
    }

    // ------------------------------------------------------------ Persistierung

    private void load() {
        if (!stateFile.exists()) {
            return;
        }
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(stateFile);
        this.enabled = cfg.getBoolean("enabled", this.enabled);
    }

    public void save() {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("enabled", enabled);
        try {
            if (!stateFile.getParentFile().exists()) {
                stateFile.getParentFile().mkdirs();
            }
            cfg.save(stateFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Konnte schattensense.yml nicht speichern: " + e.getMessage());
        }
    }
}
