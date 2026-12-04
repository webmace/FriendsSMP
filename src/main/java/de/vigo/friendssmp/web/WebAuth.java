package de.vigo.friendssmp.web;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Anmeldung fuer die Web-Karte (ohne Bukkit-Abhaengigkeit, thread-safe).
 *
 * <ul>
 *   <li>Einmal-Code: im Spiel per /karte erzeugt, kurz gueltig, nur einmal einloesbar.</li>
 *   <li>Sitzung: nach dem Einloesen; das Token steht im Cookie des Browsers.
 *       Gespeichert wird nur sein SHA-256-Hash.</li>
 * </ul>
 */
public final class WebAuth {

    public record Session(UUID player, long expiresAt) {
    }

    private record Code(UUID player, long expiresAt) {
    }

    private static final SecureRandom RANDOM = new SecureRandom();

    private final long codeMillis;
    private final long sessionMillis;
    private final Map<String, Code> codes = new HashMap<>();
    /** Hash des Tokens -> Sitzung. */
    private final Map<String, Session> sessions = new HashMap<>();

    public WebAuth(long codeMillis, long sessionMillis) {
        this.codeMillis = codeMillis;
        this.sessionMillis = sessionMillis;
    }

    public synchronized String createCode(UUID player, long now) {
        purge(now);
        String code = randomToken(24);
        codes.put(code, new Code(player, now + codeMillis));
        return code;
    }

    /** Loest einen Code ein (nur einmal). @return Spieler oder null */
    public synchronized UUID redeem(String code, long now) {
        if (code == null) {
            return null;
        }
        Code c = codes.remove(code);
        return c == null || c.expiresAt() < now ? null : c.player();
    }

    /** @return das Token fuer das Cookie */
    public synchronized String createSession(UUID player, long now) {
        String token = randomToken(32);
        sessions.put(hash(token), new Session(player, now + sessionMillis));
        return token;
    }

    /** @return Spieler der Sitzung oder null, wenn unbekannt/abgelaufen */
    public synchronized UUID sessionPlayer(String token, long now) {
        if (token == null || token.isEmpty()) {
            return null;
        }
        String key = hash(token);
        Session s = sessions.get(key);
        if (s == null) {
            return null;
        }
        if (s.expiresAt() < now) {
            sessions.remove(key);
            return null;
        }
        return s.player();
    }

    public synchronized void endSession(String token) {
        if (token != null) {
            sessions.remove(hash(token));
        }
    }

    /** Alle Sitzungen eines Spielers beenden (z. B. bei Entfernung von der Whitelist). */
    public synchronized void endSessions(UUID player) {
        sessions.values().removeIf(s -> s.player().equals(player));
    }

    public long codeMillis() {
        return codeMillis;
    }

    public long sessionMillis() {
        return sessionMillis;
    }

    // ------------------------------------------------------------ Speichern

    public synchronized Map<String, Session> exportSessions(long now) {
        purge(now);
        return new HashMap<>(sessions);
    }

    public synchronized void importSession(String tokenHash, Session session) {
        sessions.put(tokenHash, session);
    }

    // ------------------------------------------------------------ Intern

    private void purge(long now) {
        codes.values().removeIf(c -> c.expiresAt() < now);
        for (Iterator<Session> it = sessions.values().iterator(); it.hasNext(); ) {
            if (it.next().expiresAt() < now) {
                it.remove();
            }
        }
    }

    private static String randomToken(int bytes) {
        byte[] b = new byte[bytes];
        RANDOM.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    static String hash(String token) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(d);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
