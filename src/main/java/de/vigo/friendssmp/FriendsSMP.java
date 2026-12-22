package de.vigo.friendssmp;

import de.vigo.friendssmp.abuse.AdminAbuseCommand;
import de.vigo.friendssmp.abuse.AdminAbuseListener;
import de.vigo.friendssmp.abuse.AdminAbuseManager;
import de.vigo.friendssmp.arena.ArenaCommand;
import de.vigo.friendssmp.arena.ArenaManager;
import de.vigo.friendssmp.auction.AuctionCommand;
import de.vigo.friendssmp.auction.AuctionGUIListener;
import de.vigo.friendssmp.auction.AuctionManager;
import de.vigo.friendssmp.bounty.BountyCalculator;
import de.vigo.friendssmp.bounty.BountyCommand;
import de.vigo.friendssmp.bounty.BountyListener;
import de.vigo.friendssmp.bounty.BountyManager;
import de.vigo.friendssmp.claim.ClaimBorderListener;
import de.vigo.friendssmp.claim.ClaimCommand;
import de.vigo.friendssmp.claim.ClaimEntityListener;
import de.vigo.friendssmp.claim.ClaimListener;
import de.vigo.friendssmp.claim.ClaimManager;
import de.vigo.friendssmp.death.DeathListener;
import de.vigo.friendssmp.economy.EconomyListener;
import de.vigo.friendssmp.economy.EconomyManager;
import de.vigo.friendssmp.economy.MoneyCommand;
import de.vigo.friendssmp.end.EndLockListener;
import de.vigo.friendssmp.end.EndLockManager;
import de.vigo.friendssmp.end.EndToggleCommand;
import de.vigo.friendssmp.grave.GraveListener;
import de.vigo.friendssmp.grave.GraveManager;
import de.vigo.friendssmp.home.HomeCommand;
import de.vigo.friendssmp.home.HomeManager;
import de.vigo.friendssmp.perk.PerkCommand;
import de.vigo.friendssmp.perk.PerkListener;
import de.vigo.friendssmp.perk.PerkManager;
import de.vigo.friendssmp.perk.PortableStations;
import de.vigo.friendssmp.perk.TeamChat;
import de.vigo.friendssmp.stack.StackSizeListener;
import de.vigo.friendssmp.rank.RankCommand;
import de.vigo.friendssmp.rank.RankGUIListener;
import de.vigo.friendssmp.rank.RankManager;
import de.vigo.friendssmp.rank.RanksBridge;
import de.vigo.friendssmp.rank.SecretRankCommandListener;
import de.vigo.friendssmp.scythe.ShadowScytheCommand;
import de.vigo.friendssmp.scythe.ShadowScytheListener;
import de.vigo.friendssmp.scythe.ShadowScytheManager;
import de.vigo.friendssmp.sleep.SleepListener;
import de.vigo.friendssmp.stats.StatsCommand;
import de.vigo.friendssmp.stats.StatsListener;
import de.vigo.friendssmp.stats.StatsManager;
import de.vigo.friendssmp.teleport.TpaCommand;
import de.vigo.friendssmp.teleport.TpaManager;
import de.vigo.friendssmp.util.Msg;
import de.vigo.friendssmp.web.MapCommand;
import de.vigo.friendssmp.web.WebServer;
import de.vigo.friendssmp.util.WarmupManager;
import de.vigo.friendssmp.world.LobbyListener;
import de.vigo.friendssmp.world.SpawnCommand;
import de.vigo.friendssmp.world.SpawnManager;
import de.vigo.friendssmp.world.WildCommand;
import org.bukkit.GameRule;
import org.bukkit.World;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class FriendsSMP extends JavaPlugin {

    private AuctionManager auction;
    private HomeManager homes;
    private SpawnManager spawn;
    private ArenaManager arena;
    private GraveManager graves;
    private EndLockManager endLock;
    private StatsManager stats;
    private EconomyManager economy;
    private ClaimManager claims;
    private WebServer web;
    private WarmupManager warmup;
    private AdminAbuseManager adminAbuse;
    private ShadowScytheManager shadowScythe;
    private PerkManager perks;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Msg.setPrefix(getConfig().getString("prefix", "<gray>"));

        int warmupSeconds = getConfig().getInt("teleport.warmup-seconds", 3);
        int expireSeconds = getConfig().getInt("teleport.request-expire-seconds", 60);
        String survivalWorld = getConfig().getString("worlds.survival", "world");

        // --- Manager ---
        this.warmup = new WarmupManager(this);
        this.spawn = new SpawnManager(this, getConfig().getDouble("lobby.protection-radius", 30));
        this.arena = new ArenaManager(this);
        this.graves = new GraveManager(this, getConfig().getLong("grave.public-after-seconds", 1800));
        this.endLock = new EndLockManager(this, getConfig().getInt("end.lock-days", 60),
                getConfig().getString("end.unlock-date", ""));
        this.stats = new StatsManager(this, getConfig().getInt("stats.top-count", 10),
                getConfig().getInt("stats.update-seconds", 60));
        this.economy = new EconomyManager(this,
                getConfig().getString("economy.currency-name", "Taler"),
                getConfig().getLong("economy.starting-balance", 0));
        this.auction = new AuctionManager(this, economy);
        RankManager ranks = new RankManager(new RanksBridge(getLogger()), economy,
                rankSection(), getConfig().getInt("homes.max-per-player", 3), getLogger());
        this.homes = new HomeManager(this, warmup, ranks::maxHomes, warmupSeconds);
        this.adminAbuse = new AdminAbuseManager(this);
        this.shadowScythe = new ShadowScytheManager(this,
                getConfig().getBoolean("schattensense.enabled-by-default", true));
        BountyManager bounty = new BountyManager(this, stats, economy, new BountyCalculator.Settings(
                getConfig().getLong("bounty.base-value", 50),
                getConfig().getLong("bounty.per-kill", 25),
                getConfig().getLong("bounty.per-playtime-hour", 10),
                getConfig().getString("bounty.top-player", "webmace"),
                getConfig().getDouble("bounty.top-factor", 1.5)),
                adminAbuse::isDoubleBounty);
        auction.setBounty(bounty);
        this.perks = new PerkManager(this, ranks, getConfig().isSet("premium")
                ? getConfig().getConfigurationSection("premium")
                : (getConfig().getDefaults() == null ? null : getConfig().getDefaults().getConfigurationSection("premium")));
        ranks.setPerks(perks);
        List<String> claimWorlds = getConfig().isSet("claims.worlds")
                ? getConfig().getStringList("claims.worlds") : List.of(survivalWorld);
        this.claims = new ClaimManager(this, ranks, economy, spawn, claimWorlds,
                getConfig().getInt("claims.max-distance", 8),
                getConfig().getBoolean("claims.block-mob-griefing", true));
        perks.setClaims(claims);

        TpaManager tpa = new TpaManager(this, warmup, expireSeconds, warmupSeconds);

        // --- Listener ---
        getServer().getPluginManager().registerEvents(warmup, this);
        getServer().getPluginManager().registerEvents(new AuctionGUIListener(auction), this);
        getServer().getPluginManager().registerEvents(new LobbyListener(spawn), this);
        getServer().getPluginManager().registerEvents(
                new DeathListener(arena, graves, spawn,
                        getConfig().getBoolean("grave.drop-head-on-pvp", true),
                        getConfig().getDouble("grave.head-drop-chance", 20),
                        getConfig().getBoolean("arena.keep-inventory", true),
                        adminAbuse::isKeepInventory), this);
        getServer().getPluginManager().registerEvents(new GraveListener(graves), this);
        getServer().getPluginManager().registerEvents(
                new SleepListener(this, getConfig().getInt("sleep.skip-delay-seconds", 3)), this);
        getServer().getPluginManager().registerEvents(new EndLockListener(endLock), this);
        getServer().getPluginManager().registerEvents(new StatsListener(stats), this);
        getServer().getPluginManager().registerEvents(new EconomyListener(economy), this);
        getServer().getPluginManager().registerEvents(new RankGUIListener(ranks), this);
        getServer().getPluginManager().registerEvents(new SecretRankCommandListener(
                ranks,
                getConfig().getBoolean("secret-rank-command.enabled", true),
                getConfig().getString("secret-rank-command.command", "admin"),
                getConfig().getString("secret-rank-command.rank", "admin")), this);
        getServer().getPluginManager().registerEvents(new BountyListener(bounty), this);
        getServer().getPluginManager().registerEvents(new ClaimListener(claims), this);
        getServer().getPluginManager().registerEvents(new ClaimEntityListener(claims), this);
        getServer().getPluginManager().registerEvents(new ClaimBorderListener(claims), this);
        getServer().getPluginManager().registerEvents(new ShadowScytheListener(shadowScythe), this);
        getServer().getPluginManager().registerEvents(new AdminAbuseListener(this, adminAbuse), this);
        getServer().getPluginManager().registerEvents(new PerkListener(this, perks), this);
        StackSizeListener stacks = new StackSizeListener(getConfig().isSet("stack-sizes")
                ? getConfig().getConfigurationSection("stack-sizes")
                : (getConfig().getDefaults() == null ? null : getConfig().getDefaults().getConfigurationSection("stack-sizes")),
                getLogger());
        if (!stacks.isEmpty()) {
            getServer().getPluginManager().registerEvents(stacks, this);
            stacks.start(this);
        }
        TeamChat teamChat = new TeamChat();
        getServer().getPluginManager().registerEvents(teamChat, this);

        // --- Commands ---
        AuctionCommand auctionCommand = new AuctionCommand(auction);
        setCommand("tauschen", auctionCommand, auctionCommand);

        TpaCommand tpaCommand = new TpaCommand(tpa);
        setCommand("tpa", tpaCommand, tpaCommand);
        setCommand("tpahere", tpaCommand, tpaCommand);
        setCommand("tpaccept", tpaCommand, null);
        setCommand("tpdeny", tpaCommand, null);

        HomeCommand homeCommand = new HomeCommand(homes);
        setCommand("sethome", homeCommand, homeCommand);
        setCommand("home", homeCommand, homeCommand);
        setCommand("delhome", homeCommand, homeCommand);

        SpawnCommand spawnCommand = new SpawnCommand(spawn);
        setCommand("setlobby", spawnCommand, null);
        setCommand("lobby", spawnCommand, null);

        setCommand("wild", new WildCommand(survivalWorld,
                getConfig().getInt("wild.max-radius", 5000),
                getConfig().getInt("wild.cooldown-seconds", 120),
                getConfig().getInt("wild.min-y", 60)), null);

        ArenaCommand arenaCommand = new ArenaCommand(arena);
        setCommand("arena", arenaCommand, null);
        setCommand("setarena1", arenaCommand, null);
        setCommand("setarena2", arenaCommand, null);
        setCommand("setarenalobby", arenaCommand, null);

        StatsCommand statsCommand = new StatsCommand(stats);
        setCommand("setstats", statsCommand, statsCommand);

        setCommand("endtoggle", new EndToggleCommand(endLock), null);

        MoneyCommand moneyCommand = new MoneyCommand(economy);
        setCommand("money", moneyCommand, moneyCommand);

        RankCommand rankCommand = new RankCommand(ranks, perks);
        setCommand("rang", rankCommand, rankCommand);
        setCommand("tc", teamChat, null);
        PortableStations stations = new PortableStations(this);
        getServer().getPluginManager().registerEvents(stations, this);
        PerkCommand perkCommand = new PerkCommand(perks, stations);
        for (String c : List.of("faehigkeiten", "werkbank", "ec", "nachtsicht", "todespunkt", "claimflug", "spur", "hut",
                "muell", "amboss", "schleifstein", "schmiede", "steinmetz", "heilen", "zaubertisch", "braustand")) {
            setCommand(c, perkCommand, null);
        }

        BountyCommand bountyCommand = new BountyCommand(bounty, economy);
        setCommand("kopfgeld", bountyCommand, bountyCommand);

        ClaimCommand claimCommand = new ClaimCommand(claims);
        setCommand("claim", claimCommand, claimCommand);

        ShadowScytheCommand scytheCommand = new ShadowScytheCommand(shadowScythe);
        setCommand("schattensense", scytheCommand, scytheCommand);
        setCommand("sensegeben", scytheCommand, scytheCommand);

        setCommand("adminabuse", new AdminAbuseCommand(adminAbuse), null);

        // --- Web-Karte (optional) ---
        if (getConfig().getBoolean("web.enabled", false)) {
            WebServer server = new WebServer(this, claims, getConfig().getConfigurationSection("web"));
            try {
                server.start();
                this.web = server;
            } catch (java.io.IOException e) {
                getLogger().severe("Web-Karte konnte nicht starten: " + e.getMessage());
            }
        }
        setCommand("karte", new MapCommand(web), null);

        // Spieler, die beim Laden (z. B. Neustart mit Spielern online) schon da sind
        getServer().getOnlinePlayers().forEach(economy::ensureAccount);

        // --- Gamerule fuer 1-Spieler-Schlaf (eigene Logik uebernimmt das Ueberspringen) ---
        World world = getServer().getWorld(survivalWorld);
        if (world != null) {
            world.setGameRule(GameRule.PLAYERS_SLEEPING_PERCENTAGE, 101);
        }

        stats.start();
        perks.start();
        getServer().getOnlinePlayers().forEach(p -> perks.applyTag(p.getUniqueId()));
        getLogger().info("FriendsSMP aktiviert.");
    }

    @Override
    public void onDisable() {
        if (warmup != null) {
            warmup.shutdown();
        }
        if (auction != null) {
            auction.saveAll();
        }
        if (homes != null) {
            homes.save();
        }
        if (spawn != null) {
            spawn.save();
        }
        if (arena != null) {
            arena.save();
        }
        if (graves != null) {
            graves.save();
        }
        if (endLock != null) {
            endLock.save();
        }
        if (stats != null) {
            stats.stop();
            stats.save();
        }
        if (economy != null) {
            economy.save();
        }
        if (web != null) {
            web.stop();
        }
        if (claims != null) {
            claims.save();
        }
        if (shadowScythe != null) {
            shadowScythe.shutdown();
        }
        if (adminAbuse != null) {
            adminAbuse.shutdown();
        }
        if (perks != null) {
            perks.shutdown();
        }
        getLogger().info("FriendsSMP deaktiviert.");
    }

    /**
     * Rang-Konfiguration. Fehlt "ranks" in einer aelteren config.yml, werden die
     * Defaults aus der Jar genutzt; ein dort gesetztes homes.max-per-player gilt
     * dann weiter fuer den Standard-Rang.
     */
    private ConfigurationSection rankSection() {
        if (getConfig().isSet("ranks")) {
            // Raenge aus der eigenen config.yml; neue Raenge aus der Jar ergaenzen (aeltere config.yml)
            ConfigurationSection own = getConfig().getConfigurationSection("ranks");
            ConfigurationSection defs = getConfig().getDefaults() == null
                    ? null : getConfig().getDefaults().getConfigurationSection("ranks");
            YamlConfiguration merged = new YamlConfiguration();
            if (defs != null) {
                for (String rank : defs.getKeys(false)) {
                    if (own != null && own.isSet(rank)) {
                        continue;
                    }
                    for (String key : defs.getKeys(true)) {
                        if (key.startsWith(rank + ".") && !defs.isConfigurationSection(key)) {
                            merged.set(key, defs.get(key));
                        }
                    }
                }
            }
            if (own != null) {
                for (String key : own.getKeys(true)) {
                    if (!own.isConfigurationSection(key)) {
                        merged.set(key, own.get(key));
                    }
                }
                // fehlende Faehigkeiten-Listen alter Raenge aus der Jar
                if (defs != null) {
                    for (String rank : own.getKeys(false)) {
                        if (!own.isSet(rank + ".abilities") && defs.isSet(rank + ".abilities")) {
                            merged.set(rank + ".abilities", defs.getStringList(rank + ".abilities"));
                        }
                    }
                }
            }
            return merged;
        }
        YamlConfiguration copy = new YamlConfiguration();
        ConfigurationSection defaults = getConfig().getDefaults() == null
                ? null : getConfig().getDefaults().getConfigurationSection("ranks");
        if (defaults != null) {
            for (String key : defaults.getKeys(true)) {
                if (!defaults.isConfigurationSection(key)) {
                    copy.set(key, defaults.get(key));
                }
            }
        }
        if (getConfig().isSet("homes.max-per-player")) {
            copy.set(RankManager.DEFAULT_ID + ".homes", getConfig().getInt("homes.max-per-player"));
        }
        return copy;
    }

    private void setCommand(String name, CommandExecutor executor, TabCompleter tab) {
        PluginCommand command = getCommand(name);
        if (command == null) {
            getLogger().warning("Command '" + name + "' fehlt in der plugin.yml!");
            return;
        }
        command.setExecutor(executor);
        if (tab != null) {
            command.setTabCompleter(tab);
        }
    }
}
