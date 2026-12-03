package de.vigo.friendssmp.claim;

import de.vigo.friendssmp.claim.ClaimStore.ChunkPos;
import de.vigo.friendssmp.util.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Karten-GUI fuer Chunk-Claims: 9 x 5 Chunks rund um die Kartenmitte, Norden oben.
 * Freie Chunks zeigen ihren Oberflaechen-Block (nur wenn der Chunk geladen ist,
 * damit nichts nachgeladen oder generiert wird).
 */
public class ClaimMap implements InventoryHolder {

    public static final int COLS = 9;
    public static final int ROWS = 5;
    public static final int SLOT_WEST = 45;
    public static final int SLOT_NORTH = 46;
    public static final int SLOT_SOUTH = 47;
    public static final int SLOT_EAST = 48;
    public static final int SLOT_CENTER = 49;
    public static final int SLOT_INFO = 50;
    public static final int SLOT_CLOSE = 53;
    private static final int STEP_X = 4;
    private static final int STEP_Z = 2;

    private final ClaimManager claims;
    private final Player viewer;
    private final String world;
    private final Inventory inventory;
    private final Map<Integer, ChunkPos> slots = new HashMap<>();
    private int centerX;
    private int centerZ;

    public ClaimMap(ClaimManager claims, Player viewer) {
        this.claims = claims;
        this.viewer = viewer;
        ChunkPos here = ClaimManager.posOf(viewer.getLocation());
        this.world = here.world();
        this.centerX = here.x();
        this.centerZ = here.z();
        this.inventory = Bukkit.createInventory(this, 54, Msg.mm("<dark_gray>Chunk-Karte"));
    }

    public void open() {
        render();
        viewer.openInventory(inventory);
    }

    public ChunkPos chunkAt(int slot) {
        return slots.get(slot);
    }

    /** Karte verschieben, aber nie weiter als die Claim-Reichweite vom Spieler weg. */
    public void pan(int dx, int dz) {
        ChunkPos here = ClaimManager.posOf(viewer.getLocation());
        int range = claims.mapRange();
        centerX = Math.clamp(centerX + dx * STEP_X, here.x() - range, here.x() + range);
        centerZ = Math.clamp(centerZ + dz * STEP_Z, here.z() - range, here.z() + range);
        render();
    }

    public void recenter() {
        ChunkPos here = ClaimManager.posOf(viewer.getLocation());
        centerX = here.x();
        centerZ = here.z();
        render();
    }

    public void render() {
        inventory.clear();
        slots.clear();
        World w = Bukkit.getWorld(world);
        ChunkPos here = ClaimManager.posOf(viewer.getLocation());
        UUID me = viewer.getUniqueId();

        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                ChunkPos pos = new ChunkPos(world, centerX + col - COLS / 2, centerZ + row - ROWS / 2);
                int slot = row * COLS + col;
                slots.put(slot, pos);
                inventory.setItem(slot, chunkIcon(w, pos, pos.equals(here), me));
            }
        }

        inventory.setItem(SLOT_WEST, button(Material.ARROW, "<white>Westen"));
        inventory.setItem(SLOT_NORTH, button(Material.ARROW, "<white>Norden"));
        inventory.setItem(SLOT_SOUTH, button(Material.ARROW, "<white>Sueden"));
        inventory.setItem(SLOT_EAST, button(Material.ARROW, "<white>Osten"));
        inventory.setItem(SLOT_CENTER, button(Material.COMPASS, "<white>Zu meiner Position"));

        List<Component> info = new ArrayList<>();
        info.add(Msg.mm("<!italic><gray>Geclaimt: <white>" + claims.count(viewer) + "/" + claims.limit(viewer)));
        info.add(Msg.mm("<!italic><gray>Vertraute: <white>" + trustedNames()));
        info.add(Msg.mm("<!italic><dark_gray>---------------"));
        info.add(Msg.mm("<!italic><gray>Klick auf freien Chunk: <white>claimen"));
        info.add(Msg.mm("<!italic><gray>Shift-Klick auf eigenen: <white>freigeben"));
        info.add(Msg.mm("<!italic><gray>Freunde: <white>/claim trust <Spieler>"));
        ItemStack book = button(Material.BOOK, "<gold>Deine Claims");
        ItemMeta meta = book.getItemMeta();
        meta.lore(info);
        book.setItemMeta(meta);
        inventory.setItem(SLOT_INFO, book);

        inventory.setItem(SLOT_CLOSE, button(Material.BARRIER, "<red>Schliessen"));
    }

    private ItemStack chunkIcon(World w, ChunkPos pos, boolean isHere, UUID me) {
        UUID owner = claims.ownerOf(pos);
        boolean inRange = ClaimManager.distance(viewer, pos) <= claims.mapRange();
        List<Component> lore = new ArrayList<>();
        lore.add(Msg.mm("<!italic><dark_gray>Chunk " + pos.x() + ", " + pos.z()
                + " (Bloecke " + (pos.x() * 16) + ", " + (pos.z() * 16) + ")"));

        Material material;
        String title;
        if (owner != null && owner.equals(me)) {
            material = Material.LIME_CONCRETE;
            title = "<green>Dein Chunk";
            lore.add(Msg.mm("<!italic><gray>Shift-Klick: <white>freigeben"));
        } else if (owner != null) {
            boolean trusted = claims.trusts(owner, me);
            material = trusted ? Material.YELLOW_CONCRETE : Material.RED_CONCRETE;
            title = (trusted ? "<yellow>" : "<red>") + "Chunk von " + claims.nameOf(owner);
            if (trusted) {
                lore.add(Msg.mm("<!italic><gray>Du darfst hier bauen."));
            }
        } else if (claims.overlapsLobby(pos)) {
            material = Material.GRAY_CONCRETE;
            title = "<gray>Lobby";
        } else if (!inRange) {
            material = Material.BLACK_STAINED_GLASS_PANE;
            title = "<dark_gray>Zu weit weg";
        } else {
            material = surface(w, pos);
            title = "<white>Freier Chunk";
            lore.add(Msg.mm("<!italic><gray>Klick: <white>claimen"));
        }

        ItemStack item;
        if (isHere) {
            item = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta skull = (SkullMeta) item.getItemMeta();
            skull.setOwningPlayer(viewer);
            item.setItemMeta(skull);
            lore.add(1, Msg.mm("<!italic><aqua>Du stehst hier"));
        } else {
            item = new ItemStack(material);
        }
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Msg.mm("<!italic>" + title));
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    /** Oberflaechen-Block in der Chunk-Mitte, nur fuer geladene Chunks. */
    private static Material surface(World w, ChunkPos pos) {
        if (w == null || !w.isChunkLoaded(pos.x(), pos.z())) {
            return Material.LIGHT_GRAY_STAINED_GLASS_PANE;
        }
        Material m = w.getHighestBlockAt(pos.x() * 16 + 8, pos.z() * 16 + 8).getType();
        if (m == Material.WATER) {
            return Material.BLUE_STAINED_GLASS;
        }
        if (m == Material.LAVA) {
            return Material.ORANGE_STAINED_GLASS;
        }
        return m.isItem() && !m.isAir() ? m : Material.GRASS_BLOCK;
    }

    private String trustedNames() {
        List<String> names = new ArrayList<>();
        for (UUID id : claims.trustedBy(viewer)) {
            names.add(claims.nameOf(id));
        }
        return names.isEmpty() ? "-" : String.join(", ", names);
    }

    private static ItemStack button(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Msg.mm("<!italic>" + name));
        item.setItemMeta(meta);
        return item;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
