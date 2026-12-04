package de.vigo.friendssmp.web;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import de.vigo.friendssmp.claim.ClaimManager;
import de.vigo.friendssmp.claim.ClaimStore.ChunkPos;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Kleiner Webserver vor BlueMap: Anmeldung per Einmal-Code aus dem Spiel,
 * Claim-API fuer die Karte und Weiterleitung aller anderen Anfragen an BlueMap
 * (nur fuer angemeldete Spieler, die noch auf den Server duerfen).
 */
public class WebServer {

    private static final String COOKIE = "fsmp_session";
    private static final Set<String> PROXY_REQUEST_HEADERS = Set.of(
            "accept", "accept-encoding", "accept-language", "if-none-match", "if-modified-since", "range");
    private static final Set<String> HOP_BY_HOP = Set.of(
            "connection", "keep-alive", "transfer-encoding", "content-length", "upgrade",
            "proxy-authenticate", "proxy-authorization", "te", "trailer");
    private static final Set<String> STATIC_FILES = Set.of("claims.js", "claims.css");

    private final Plugin plugin;
    private final ClaimManager claims;
    private final WebAuth auth;
    private final String bind;
    private final int port;
    private final String publicUrl;
    private final String bluemapUrl;
    private final Map<String, String> mapWorlds;
    private final boolean secureCookie;
    private final File sessionFile;
    private final Gson gson = new Gson();
    private final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    /** Spieler mit Sitzung, die noch auf den Server duerfen (Whitelist, nicht gebannt). */
    private final Set<UUID> allowed = ConcurrentHashMap.newKeySet();

    private HttpServer server;
    private ExecutorService executor;
    private BukkitTask accessTask;

    public WebServer(Plugin plugin, ClaimManager claims, ConfigurationSection cfg) {
        this.plugin = plugin;
        this.claims = claims;
        this.bind = cfg.getString("bind", "0.0.0.0");
        this.port = cfg.getInt("port", 8100);
        this.publicUrl = stripSlash(cfg.getString("public-url", "http://localhost:8100"));
        this.bluemapUrl = stripSlash(cfg.getString("bluemap-url", "http://127.0.0.1:8101"));
        this.secureCookie = publicUrl.startsWith("https://");
        this.auth = new WebAuth(
                TimeUnit.MINUTES.toMillis(Math.max(1, cfg.getLong("code-minutes", 5))),
                TimeUnit.DAYS.toMillis(Math.max(1, cfg.getLong("session-days", 14))));
        this.mapWorlds = new ConcurrentHashMap<>();
        ConfigurationSection maps = cfg.getConfigurationSection("maps");
        if (maps != null) {
            for (String mapId : maps.getKeys(false)) {
                mapWorlds.put(mapId, maps.getString(mapId, mapId));
            }
        }
        this.sessionFile = new File(plugin.getDataFolder(), "web-sessions.yml");
    }

    // ------------------------------------------------------------ Start / Stopp

    public void start() throws IOException {
        loadSessions();
        refreshAccess();
        server = HttpServer.create(new InetSocketAddress(bind, port), 0);
        executor = Executors.newFixedThreadPool(16, r -> {
            Thread t = new Thread(r, "FriendsSMP-Web");
            t.setDaemon(true);
            return t;
        });
        server.setExecutor(executor);
        server.createContext("/", this::handle);
        server.start();
        // Whitelist/Bann regelmaessig pruefen (auf dem Main-Thread).
        accessTask = Bukkit.getScheduler().runTaskTimer(plugin, this::refreshAccess, 200L, 200L);
        plugin.getLogger().info("Web-Karte laeuft auf " + bind + ":" + port + " (" + publicUrl + ").");
    }

    public void stop() {
        if (accessTask != null) {
            accessTask.cancel();
        }
        if (server != null) {
            server.stop(0);
        }
        if (executor != null) {
            executor.shutdownNow();
        }
        saveSessions();
    }

    /** Erzeugt einen Anmelde-Link fuer /karte. Main-Thread. */
    public String loginLink(Player player) {
        allowed.add(player.getUniqueId());
        String code = auth.createCode(player.getUniqueId(), System.currentTimeMillis());
        return publicUrl + "/login?code=" + code;
    }

    public long codeMinutes() {
        return TimeUnit.MILLISECONDS.toMinutes(auth.codeMillis());
    }

    private void refreshAccess() {
        boolean whitelist = Bukkit.hasWhitelist();
        Set<UUID> fresh = new java.util.HashSet<>();
        for (WebAuth.Session s : auth.exportSessions(System.currentTimeMillis()).values()) {
            OfflinePlayer p = Bukkit.getOfflinePlayer(s.player());
            boolean ok = !p.isBanned() && (!whitelist || p.isWhitelisted() || p.isOp());
            if (ok) {
                fresh.add(s.player());
            } else {
                auth.endSessions(s.player());
            }
        }
        // Spieler mit frisch erzeugtem Code (noch ohne Sitzung) behalten.
        for (UUID id : allowed) {
            if (Bukkit.getPlayer(id) != null) {
                fresh.add(id);
            }
        }
        allowed.retainAll(fresh);
        allowed.addAll(fresh);
    }

    // ------------------------------------------------------------ Anfragen

    private void handle(HttpExchange ex) throws IOException {
        try (ex) {
            Headers h = ex.getResponseHeaders();
            h.set("X-Content-Type-Options", "nosniff");
            h.set("Referrer-Policy", "no-referrer");
            String path = ex.getRequestURI().getPath();

            if (path.equals("/up")) {
                text(ex, 200, "text/plain", "ok");
                return;
            }
            if (path.equals("/login")) {
                login(ex);
                return;
            }

            String token = cookie(ex, COOKIE);
            long now = System.currentTimeMillis();
            UUID user = auth.sessionPlayer(token, now);
            if (path.equals("/logout")) {
                auth.endSession(token);
                h.add("Set-Cookie", cookieHeader("", 0));
                text(ex, 200, "text/html; charset=utf-8", page("Abgemeldet",
                        "Du bist abgemeldet. Neu anmelden: im Spiel <b>/karte</b> eingeben."));
                return;
            }
            if (user == null || !allowed.contains(user)) {
                text(ex, 401, "text/html; charset=utf-8", page("Anmeldung noetig",
                        "Gib im Spiel <b>/karte</b> ein und klicke auf den Link, um die Karte zu oeffnen."));
                return;
            }

            if (path.startsWith("/fsmp/api/")) {
                api(ex, user, path.substring("/fsmp/api/".length()));
            } else if (path.startsWith("/fsmp/")) {
                staticFile(ex, path.substring("/fsmp/".length()));
            } else {
                proxy(ex, path);
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Web-Anfrage fehlgeschlagen: " + e);
        }
    }

    private void login(HttpExchange ex) throws IOException {
        String code = query(ex, "code");
        long now = System.currentTimeMillis();
        UUID user = auth.redeem(code, now);
        if (user == null || !allowed.contains(user)) {
            text(ex, 403, "text/html; charset=utf-8", page("Link ungueltig",
                    "Der Link ist abgelaufen oder wurde schon benutzt. Gib im Spiel erneut <b>/karte</b> ein."));
            return;
        }
        String token = auth.createSession(user, now);
        saveSessions();
        ex.getResponseHeaders().add("Set-Cookie", cookieHeader(token, auth.sessionMillis() / 1000));
        ex.getResponseHeaders().set("Location", "/");
        ex.sendResponseHeaders(303, -1);
    }

    // ------------------------------------------------------------ Claim-API

    private void api(HttpExchange ex, UUID user, String endpoint) throws Exception {
        String method = ex.getRequestMethod();
        switch (endpoint) {
            case "me" -> json(ex, 200, sync(() -> {
                JsonObject o = new JsonObject();
                o.addProperty("uuid", user.toString());
                o.addProperty("name", claims.nameOf(user));
                o.addProperty("claims", claims.count(user));
                o.addProperty("limit", claims.limit(user));
                JsonObject maps = new JsonObject();
                mapWorlds.forEach(maps::addProperty);
                o.add("maps", maps);
                return o;
            }));
            case "claims" -> {
                String world = worldOf(query(ex, "map"));
                if (world == null) {
                    json(ex, 200, new JsonArray());
                    return;
                }
                json(ex, 200, sync(() -> {
                    JsonArray arr = new JsonArray();
                    for (Map.Entry<ChunkPos, UUID> e : claims.claimsIn(world).entrySet()) {
                        UUID owner = e.getValue();
                        JsonObject o = new JsonObject();
                        o.addProperty("x", e.getKey().x());
                        o.addProperty("z", e.getKey().z());
                        o.addProperty("owner", claims.nameOf(owner));
                        o.addProperty("mine", owner.equals(user));
                        o.addProperty("trusted", claims.trusts(owner, user));
                        arr.add(o);
                    }
                    return arr;
                }));
            }
            case "claim", "unclaim" -> {
                // Eigener Header: verhindert Cross-Site-Anfragen (CORS-Preflight wird nie erlaubt).
                if (!method.equals("POST") || !"1".equals(ex.getRequestHeaders().getFirst("X-FSMP"))) {
                    json(ex, 405, error("Nicht erlaubt."));
                    return;
                }
                JsonObject body;
                try (InputStream in = ex.getRequestBody()) {
                    body = JsonParser.parseString(new String(in.readNBytes(4096), StandardCharsets.UTF_8))
                            .getAsJsonObject();
                }
                String world = worldOf(body.get("map").getAsString());
                if (world == null) {
                    json(ex, 400, error("Auf dieser Karte kann man nicht claimen."));
                    return;
                }
                ChunkPos pos = new ChunkPos(world, body.get("x").getAsInt(), body.get("z").getAsInt());
                boolean claim = endpoint.equals("claim");
                ClaimManager.Outcome outcome = sync(() -> {
                    ClaimManager.Outcome o = claim
                            ? claims.claimFor(user, pos, claims.limit(user))
                            : claims.unclaimFor(user, pos);
                    Player online = Bukkit.getPlayer(user);
                    if (o.ok() && online != null) {
                        online.sendMessage(de.vigo.friendssmp.util.Msg.pre("<gray>Web-Karte: " + o.message()));
                    }
                    return o;
                });
                JsonObject o = new JsonObject();
                o.addProperty("ok", outcome.ok());
                o.addProperty("message", outcome.message());
                json(ex, outcome.ok() ? 200 : 409, o);
            }
            default -> json(ex, 404, error("Unbekannt."));
        }
    }

    /** BlueMap-Karten-ID -> Weltname (nur fuer Welten, in denen geclaimt werden darf). */
    private String worldOf(String mapId) {
        return mapId == null ? null : mapWorlds.get(mapId);
    }

    private <T> T sync(Callable<T> task) throws Exception {
        return Bukkit.getScheduler().callSyncMethod(plugin, task).get(5, TimeUnit.SECONDS);
    }

    // ------------------------------------------------------------ Eigene Dateien

    private void staticFile(HttpExchange ex, String name) throws IOException {
        if (!STATIC_FILES.contains(name)) {
            text(ex, 404, "text/plain", "Nicht gefunden");
            return;
        }
        try (InputStream in = plugin.getResource("web/" + name)) {
            if (in == null) {
                text(ex, 404, "text/plain", "Nicht gefunden");
                return;
            }
            byte[] data = in.readAllBytes();
            ex.getResponseHeaders().set("Content-Type",
                    name.endsWith(".js") ? "text/javascript; charset=utf-8" : "text/css; charset=utf-8");
            ex.getResponseHeaders().set("Cache-Control", "no-cache");
            ex.sendResponseHeaders(200, data.length);
            ex.getResponseBody().write(data);
        }
    }

    // ------------------------------------------------------------ Weiterleitung an BlueMap

    private void proxy(HttpExchange ex, String path) throws Exception {
        String method = ex.getRequestMethod();
        if (!method.equals("GET") && !method.equals("HEAD")) {
            text(ex, 405, "text/plain", "Nicht erlaubt");
            return;
        }
        // settings.json unkomprimiert holen, um das eigene Skript und CSS einzutragen.
        boolean settings = path.equals("/settings.json");
        // Live-Stream (SSE) nicht durchreichen: jede offene Verbindung wuerde einen Thread
        // dauerhaft belegen. Bei 204 verbindet sich der Browser nicht neu, und BlueMap
        // aktualisiert Spieler und Marker stattdessen per regelmaessiger Abfrage.
        if (path.endsWith("/live/sse")) {
            ex.sendResponseHeaders(204, -1);
            return;
        }
        String raw = ex.getRequestURI().getRawPath();
        String q = ex.getRequestURI().getRawQuery();
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(bluemapUrl + raw + (q == null ? "" : "?" + q)))
                .timeout(Duration.ofSeconds(30))
                .method(method, HttpRequest.BodyPublishers.noBody());
        for (Map.Entry<String, List<String>> e : ex.getRequestHeaders().entrySet()) {
            String name = e.getKey().toLowerCase();
            if (PROXY_REQUEST_HEADERS.contains(name) && !(settings && (name.equals("accept-encoding")
                    || name.equals("if-none-match") || name.equals("if-modified-since") || name.equals("range")))) {
                for (String v : e.getValue()) {
                    req.header(e.getKey(), v);
                }
            }
        }

        HttpResponse<InputStream> res;
        try {
            res = client.send(req.build(), HttpResponse.BodyHandlers.ofInputStream());
        } catch (IOException e) {
            text(ex, 502, "text/html; charset=utf-8", page("Karte nicht erreichbar",
                    "BlueMap antwortet gerade nicht. Bitte spaeter erneut versuchen."));
            return;
        }

        Headers out = ex.getResponseHeaders();
        for (Map.Entry<String, List<String>> e : res.headers().map().entrySet()) {
            String name = e.getKey().toLowerCase();
            if (!HOP_BY_HOP.contains(name) && !name.startsWith(":")) {
                for (String v : e.getValue()) {
                    // Inhalte nur fuer Angemeldete: kein Zwischenspeichern in geteilten Caches.
                    out.add(e.getKey(), name.equals("cache-control") ? v.replace("public", "private") : v);
                }
            }
        }

        try (InputStream body = res.body()) {
            if (settings && res.statusCode() == 200) {
                String json = new String(body.readAllBytes(), StandardCharsets.UTF_8);
                byte[] data = injectScript(json).getBytes(StandardCharsets.UTF_8);
                out.remove("ETag");
                out.remove("Last-Modified");
                out.set("Cache-Control", "no-cache");
                ex.sendResponseHeaders(200, method.equals("HEAD") ? -1 : data.length);
                if (!method.equals("HEAD")) {
                    ex.getResponseBody().write(data);
                }
                return;
            }
            long length = res.headers().firstValueAsLong("content-length").orElse(0);
            boolean noBody = method.equals("HEAD") || res.statusCode() == 304 || res.statusCode() == 204;
            ex.sendResponseHeaders(res.statusCode(), noBody ? -1 : length);
            if (!noBody) {
                // Stueckweise weiterreichen und sofort senden (wichtig fuer Live-Daten per SSE).
                // Komprimierte Antworten (Content-Encoding: gzip) bleiben unveraendert.
                OutputStream os = ex.getResponseBody();
                byte[] buf = new byte[16384];
                int n;
                while ((n = body.read(buf)) != -1) {
                    os.write(buf, 0, n);
                    os.flush();
                }
            }
        }
    }

    /**
     * Traegt das eigene Skript und CSS in BlueMaps settings.json ein. BlueMap laedt
     * "scripts" erst, wenn die Karte fertig geladen ist.
     */
    static String injectScript(String settingsJson) {
        JsonObject o = JsonParser.parseString(settingsJson).getAsJsonObject();
        addOnce(o, "scripts", "fsmp/claims.js");
        addOnce(o, "styles", "fsmp/claims.css");
        return o.toString();
    }

    private static void addOnce(JsonObject o, String key, String value) {
        JsonArray arr = o.has(key) && o.get(key).isJsonArray() ? o.getAsJsonArray(key) : new JsonArray();
        for (var e : arr) {
            if (e.isJsonPrimitive() && e.getAsString().equals(value)) {
                return;
            }
        }
        arr.add(value);
        o.add(key, arr);
    }

    // ------------------------------------------------------------ Hilfen

    private String cookieHeader(String value, long maxAge) {
        return COOKIE + "=" + value + "; Path=/; HttpOnly; SameSite=Lax; Max-Age=" + maxAge
                + (secureCookie ? "; Secure" : "");
    }

    private static String cookie(HttpExchange ex, String name) {
        List<String> headers = ex.getRequestHeaders().get("Cookie");
        if (headers == null) {
            return null;
        }
        for (String header : headers) {
            for (String part : header.split(";")) {
                String p = part.trim();
                if (p.startsWith(name + "=")) {
                    return p.substring(name.length() + 1);
                }
            }
        }
        return null;
    }

    private static String query(HttpExchange ex, String key) {
        String q = ex.getRequestURI().getRawQuery();
        if (q == null) {
            return null;
        }
        for (String part : q.split("&")) {
            int i = part.indexOf('=');
            if (i > 0 && part.substring(0, i).equals(key)) {
                return URLDecoder.decode(part.substring(i + 1), StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    private void json(HttpExchange ex, int status, Object body) throws IOException {
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        text(ex, status, "application/json; charset=utf-8", gson.toJson(body));
    }

    private static JsonObject error(String message) {
        JsonObject o = new JsonObject();
        o.addProperty("ok", false);
        o.addProperty("message", message);
        return o;
    }

    private static void text(HttpExchange ex, int status, String type, String body) throws IOException {
        byte[] data = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", type);
        ex.sendResponseHeaders(status, data.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(data);
        }
    }

    private static String page(String title, String message) {
        return "<!DOCTYPE html><html lang=\"de\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<title>" + title + " - FriendsSMP-Karte</title>"
                + "<style>body{font-family:system-ui,sans-serif;background:#1e1b2e;color:#eee;display:flex;"
                + "align-items:center;justify-content:center;height:100vh;margin:0}"
                + "main{max-width:28rem;padding:2rem;background:#2a2540;border-radius:12px;text-align:center}"
                + "h1{color:#b388ff;font-size:1.4rem}</style></head><body><main><h1>" + title + "</h1><p>"
                + message + "</p></main></body></html>";
    }

    private static String stripSlash(String s) {
        return s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
    }

    // ------------------------------------------------------------ Sitzungen speichern

    private void loadSessions() {
        if (!sessionFile.exists()) {
            return;
        }
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(sessionFile);
        ConfigurationSection sec = cfg.getConfigurationSection("sessions");
        if (sec == null) {
            return;
        }
        for (String key : sec.getKeys(false)) {
            try {
                auth.importSession(key, new WebAuth.Session(
                        UUID.fromString(sec.getString(key + ".player", "")), sec.getLong(key + ".expires")));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private synchronized void saveSessions() {
        YamlConfiguration cfg = new YamlConfiguration();
        for (Map.Entry<String, WebAuth.Session> e : auth.exportSessions(System.currentTimeMillis()).entrySet()) {
            cfg.set("sessions." + e.getKey() + ".player", e.getValue().player().toString());
            cfg.set("sessions." + e.getKey() + ".expires", e.getValue().expiresAt());
        }
        try {
            cfg.save(sessionFile);
        } catch (IOException ex) {
            plugin.getLogger().warning("Konnte web-sessions.yml nicht speichern: " + ex.getMessage());
        }
    }
}
