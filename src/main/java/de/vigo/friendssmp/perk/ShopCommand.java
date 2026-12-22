package de.vigo.friendssmp.perk;

import de.vigo.friendssmp.util.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * /shop - Echtgeld-Raenge Prime und Suprime. Bezahlt wird im Web-Shop (z. B. Tebex),
 * der danach "rang give <Spieler> prime" auf dem Server ausfuehrt.
 */
public class ShopCommand implements CommandExecutor, Listener {

    private final PerkManager perks;

    public ShopCommand(PerkManager perks) {
        this.perks = perks;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Msg.send(sender, "<red>Nur Spieler.");
            return true;
        }
        open(player);
        return true;
    }

    private void open(Player player) {
        ShopHolder holder = new ShopHolder();
        Inventory inv = Bukkit.createInventory(holder, 27, Msg.mm("<gradient:#55FFFF:#FFAA00><bold>Premium-Shop</bold></gradient>"));
        holder.setInventory(inv);
        ItemStack filler = item(Material.BLACK_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < inv.getSize(); i++) {
            inv.setItem(i, filler);
        }
        PerkManager.PremiumTier own = perks.tierOf(player.getUniqueId());
        int[] slots = {11, 15, 13, 10, 16};
        int i = 0;
        for (PerkManager.PremiumTier tier : perks.tiers().values()) {
            if (i >= slots.length) {
                break;
            }
            List<String> lore = new ArrayList<>();
            lore.add("<gray>Preis: <gold>" + tier.price() + " <gray>(Echtgeld)");
            lore.add("<gray>Abzeichen: " + tier.tag());
            for (Ability a : tier.abilities()) {
                lore.add("<aqua>+ " + a.label() + " <dark_gray>" + a.command());
            }
            lore.add("<dark_gray>Rein kosmetisch - dein normaler Rang bleibt.");
            lore.add("<dark_gray>---------------");
            lore.add(own != null && own.id().equals(tier.id()) ? "<green>Hast du schon!" : "<yellow>Klicken: Link zum Shop");
            inv.setItem(slots[i], item(tier.icon(), "<bold>" + tier.tag() + tier.name() + "</bold>", lore));
            holder.mapSlot(slots[i], tier.id());
            i++;
        }
        inv.setItem(22, item(Material.BOOK, "<aqua>So geht's", List.of(
                "<gray>1. Rang anklicken, Link oeffnen",
                "<gray>2. Im Shop deinen Minecraft-Namen",
                "<gray>   angeben und bezahlen",
                "<gray>3. Der Rang kommt automatisch.",
                "<dark_gray>Vorteile ansehen: /faehigkeiten")));
        player.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof ShopHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() == null
                || !event.getClickedInventory().equals(event.getView().getTopInventory())) {
            return;
        }
        String tierId = holder.tierAt(event.getSlot());
        if (tierId == null) {
            return;
        }
        player.closeInventory();
        String url = perks.storeUrl();
        if (url == null || url.isBlank()) {
            Msg.send(player, "<red>Der Shop ist noch nicht eingerichtet. Frag den Owner.");
            return;
        }
        PerkManager.PremiumTier tier = perks.tier(tierId);
        Component link = Msg.mm("<green><underlined>» Hier klicken: " + (tier != null ? tier.name() : tierId) + " kaufen «</underlined>")
                .clickEvent(ClickEvent.openUrl(url))
                .hoverEvent(HoverEvent.showText(Component.text(url)));
        player.sendMessage(Msg.pre("<gray>Gib im Shop deinen Namen <white>" + player.getName() + "<gray> an:"));
        player.sendMessage(link);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof ShopHolder) {
            event.setCancelled(true);
        }
    }

    private static ItemStack item(Material mat, String name, List<String> lines) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Msg.mm("<!italic>" + name));
        if (!lines.isEmpty()) {
            List<Component> lore = new ArrayList<>();
            for (String l : lines) {
                lore.add(Msg.mm("<!italic>" + l));
            }
            meta.lore(lore);
        }
        stack.setItemMeta(meta);
        return stack;
    }
}
