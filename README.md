# FriendsSMP

All-in-One SMP- und PvP-Plugin fuer einen privaten Freunde-Server (Paper 26.2, Java 21+, mit eigener Waehrung).

Die fertige Jar gibt es unter [Releases](../../releases).

```
INSTALLATION
------------
1. FriendsSMP.jar in den Ordner  plugins/  des Paper-Servers legen.
2. Server neu starten (nicht /reload).
3. config.yml wird unter  plugins/FriendsSMP/config.yml  erzeugt.
4. Dich selbst zum Admin machen (Server-Konsole):  op DEIN_NAME

WICHTIGE EINSTELLUNG
--------------------
In der config.yml:
  arena:
    keep-inventory: true    # true = kein Item-Verlust in der Arena
                            # false = Items droppen in der Arena normal

BEFEHLE (Auszug)
----------------
/tauschen (/trade /ah /shop)   Tauschboerse
/tauschen erstellen <Mat> <N>  Angebot aus Item in der Hand
/tpa /tpahere /tpaccept /tpdeny  Teleport-Anfragen
/sethome /home /delhome        Homes (Anzahl je nach Rang)
/setlobby* /lobby (/spawn)     Lobby/Spawn
/wild                          zufaelliger sicherer Ort
/arena                         PvP-Arena betreten
/setarena1* /setarena2* /setarenalobby*   Arena einrichten
/setstats <kills|deaths|blocks|playtime>* Statistik-Wand
/endtoggle*                    End-Sperre manuell schalten
/money (/geld /balance /bal)   eigener Kontostand
/money <Spieler>*              Kontostand eines Spielers
/money give|take|set <Spieler> <Betrag>*  Kontostand aendern
/rang (/raenge /rangshop)      Raenge ansehen und kaufen
/kopfgeld (/bounty /koepfe)    Kopfgeld-Liste aller Spielerkoepfe
/kopfgeld verkaufen            Kopf(-Stapel) in der Hand verkaufen
/kopfgeld neuberechnen*        Kopfwerte sofort neu berechnen
/claim (/claims /gebiet)       Chunk-Karte: claimen und freigeben
/claim hier | entfernen        aktuellen Chunk claimen / freigeben
/claim info | liste            Besitzer hier / eigene Chunks
/claim trust|untrust <Spieler> Freund darf in deinen Claims bauen
/karte (/map /webkarte)        Anmelde-Link fuer die Web-Karte
/schattensense (/scythe)       Rezept- & Status-Menue fuer die Schattensense
/schattensense an|aus|toggle*  Schattensense ein- oder ausschalten
/schattensense give [Spieler]* Schattensense vergeben
/adminabuse (/abuse)*          Admin-Abuse-Menue (2x Kopfgeld, Inventar behalten, Staerke II)

Befehle mit * brauchen die Permission friendssmp.admin (= Owner/OP).

RAENGE
------
Kaufbare Raenge (/rang) brauchen das Ranks-Plugin im plugins/-Ordner.
Prefix und Permissions eines Rangs stehen in plugins/Ranks/config.yml,
Preis, Homes und Chunk-Claims in der config.yml von FriendsSMP unter ranks:.
Die Rang-IDs muessen in beiden Dateien gleich sein (z. B. vip).

Die End-Sperre laeuft standardmaessig 60 Tage ab erstem Serverstart
(in der config.yml unter end: anpassbar).
```

## Web-Karte (BlueMap)

Optional: eine Karte im Browser, auf der Spieler alle Claims sehen und Chunks
claimen oder freigeben koennen. Anmeldung ohne Passwort: im Spiel `/karte`
eingeben und auf den Link klicken (gilt 5 Minuten und nur einmal). Nur Spieler,
die auf den Server duerfen (Whitelist, nicht gebannt), sehen die Karte.

```
Browser --HTTPS--> Reverse Proxy --> FriendsSMP-Webserver (:8100) --> BlueMap (127.0.0.1:8101)
```

1. **BlueMap** (5.30 oder neuer) in `plugins/` legen, Server starten,
   in `plugins/BlueMap/core.conf` `accept-download: true` setzen.
2. In `plugins/BlueMap/webserver.conf` BlueMap nur intern erreichbar machen:
   ```
   ip: "127.0.0.1"
   port: 8101
   ```
3. In der `config.yml` von FriendsSMP unter `web:` `enabled: true` setzen und
   `public-url` auf die Adresse der Karte stellen (z. B. `https://map.example.org`).
   `bind` ist die Adresse, auf der der Reverse Proxy den Webserver erreicht.
   Unter `maps:` stehen die BlueMap-Karten, auf denen geclaimt werden kann
   (Karten-ID wie in `plugins/BlueMap/maps/<id>.conf` -> Weltname).
4. Server neu starten.
5. Reverse Proxy mit HTTPS auf `http://<Server>:8100` zeigen lassen.
   Health-Check: `GET /up`.

**Beispiel: kamal-proxy von ONCE auf einem anderen Rechner (z. B. ueber Tailscale)**

```
docker exec once-proxy kamal-proxy deploy map \
  --target <Tailscale-IP des Minecraft-Servers>:8100 \
  --host map.example.org --tls --health-check-path /up
```

Vorher pruefen, ob der Proxy-Container den Server erreicht:
`docker run --rm --network once curlimages/curl -sS http://<Tailscale-IP>:8100/up`

## Selbst bauen

    mvn package

Die Jar liegt danach in `target/FriendsSMP.jar`.
