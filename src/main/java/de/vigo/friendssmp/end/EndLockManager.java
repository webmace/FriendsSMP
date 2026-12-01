package de.vigo.friendssmp.end;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.text.ParseException;
import java.text.SimpleDateFormat;

public class EndLockManager {

    private final Plugin plugin;
    private final File file;

    private long firstStart;
    private long unlockAt;
    private boolean manualUnlock;

    public EndLockManager(Plugin plugin, int lockDays, String unlockDateStr) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "end.yml");
        load();

        if (firstStart <= 0) {
            firstStart = System.currentTimeMillis();
        }

        long computed = firstStart + lockDays * 86_400_000L;
        if (unlockDateStr != null && !unlockDateStr.isBlank()) {
            try {
                computed = new SimpleDateFormat("yyyy-MM-dd HH:mm").parse(unlockDateStr.trim()).getTime();
            } catch (ParseException e) {
                plugin.getLogger().warning("Ungueltiges end.unlock-date: " + unlockDateStr + " - nutze lock-days.");
            }
        }
        this.unlockAt = computed;
        save();
    }

    public boolean isUnlocked() {
        return manualUnlock || System.currentTimeMillis() >= unlockAt;
    }

    public long remainingMillis() {
        return Math.max(0, unlockAt - System.currentTimeMillis());
    }

    public String remainingText() {
        long ms = remainingMillis();
        long totalHours = ms / 3_600_000L;
        long days = totalHours / 24;
        long hours = totalHours % 24;
        return days + " Tagen, " + hours + " Stunden";
    }

    public boolean toggleManual() {
        manualUnlock = !manualUnlock;
        save();
        return manualUnlock;
    }

    private void load() {
        if (!file.exists()) {
            return;
        }
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        this.firstStart = cfg.getLong("first-start", 0L);
        this.manualUnlock = cfg.getBoolean("manual-unlock", false);
    }

    public void save() {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("first-start", firstStart);
        cfg.set("manual-unlock", manualUnlock);
        try {
            if (!file.getParentFile().exists()) {
                file.getParentFile().mkdirs();
            }
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Konnte end.yml nicht speichern: " + e.getMessage());
        }
    }
}
