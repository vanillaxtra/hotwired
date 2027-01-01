package dev.vanillaxtra.hotwired.features.gui;

import dev.vanillaxtra.hotwired.HotwiredPlugin;
import dev.vanillaxtra.hotwired.Msg;
import dev.vanillaxtra.hotwired.features.manage.Jars;
import dev.vanillaxtra.hotwired.features.manage.Risk;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

public final class Menus {
    private static final int PAGE_SIZE = 45;
    private static final int PREVIOUS = 45;
    private static final int APPLY = 49;
    private static final int NEXT = 53;
    private static final int RELOAD = 11;
    private static final int INFO = 13;
    private static final int TOGGLE = 15;
    private static final int BACK = 22;
    private static final int YES = 11;
    private static final int NO = 15;

    private static final TextColor DESCRIPTION = TextColor.color(0xAAAAAA);
    private static final TextColor DANGER = TextColor.color(0xFF5555);
    private static final TextColor GOOD = TextColor.color(0x55FF55);
    private static final TextColor WARNING = TextColor.color(0xFFAA00);

    private final HotwiredPlugin hotwired;

    public Menus(HotwiredPlugin hotwired) {
        this.hotwired = hotwired;
    }

    // --- screens ---

    public void openList(Player player, int page) {
        List<Plugin> plugins = plugins();
        List<String> off = hotwired.operations().notLoaded();
        int total = plugins.size() + off.size();
        int pages = Math.max(1, (total + PAGE_SIZE - 1) / PAGE_SIZE);
        int current = Math.max(0, Math.min(page, pages - 1));
        Inventory inv = create(new MenuHolder(MenuHolder.Type.LIST, current, null, false), 54, "Hotwired");

        for (int slot = 0; slot < PAGE_SIZE; slot++) {
            int index = current * PAGE_SIZE + slot;
            if (index >= total) break;
            if (index < plugins.size()) inv.setItem(slot, pluginItem(plugins.get(index)));
            else inv.setItem(slot, item(Material.GRAY_DYE, text(off.get(index - plugins.size()), DESCRIPTION),
                    text("Not loaded. Click to load.", DESCRIPTION)));
        }
        if (current > 0) inv.setItem(PREVIOUS, item(Material.ARROW, text("Previous page", NamedTextColor.WHITE)));
        if (current < pages - 1) inv.setItem(NEXT, item(Material.ARROW, text("Next page", NamedTextColor.WHITE)));
        int waiting = Jars.in(Jars.updateFolder()).size();
        if (waiting > 0) inv.setItem(APPLY, item(Material.CHEST, text("Apply " + waiting + " waiting update(s)", GOOD),
                text("From plugins/update/", DESCRIPTION)));
        show(player, inv, Sound.BLOCK_BARREL_OPEN, 0.6f);
    }

    private void openDetail(Player player, String name, int page) {
        Plugin target = Bukkit.getPluginManager().getPlugin(name);
        if (target == null) {
            openList(player, page);
            return;
        }
        Inventory inv = create(new MenuHolder(MenuHolder.Type.DETAIL, page, name, false), 27, name);
        inv.setItem(INFO, pluginItem(target));
        if (target != hotwired) {
            inv.setItem(RELOAD, item(Material.CLOCK, text("Reload", GOOD), text("Also applies a waiting update.", DESCRIPTION)));
            inv.setItem(TOGGLE, item(Material.RED_CONCRETE, text("Turn off", DANGER), text("Stays off after a restart.", DESCRIPTION)));
        }
        inv.setItem(BACK, item(Material.ARROW, text("Back", NamedTextColor.WHITE)));
        show(player, inv, Sound.UI_BUTTON_CLICK, 0.5f);
    }

    private void openConfirm(Player player, String name, int page, boolean turnOff) {
        Plugin target = Bukkit.getPluginManager().getPlugin(name);
        if (target == null) return;
        Inventory inv = create(new MenuHolder(MenuHolder.Type.CONFIRM, page, name, turnOff), 27,
                (turnOff ? "Turn off " : "Reload ") + name + "?");
        inv.setItem(YES, item(Material.LIME_CONCRETE, text("Confirm", GOOD)));
        inv.setItem(NO, item(Material.RED_CONCRETE, text("Cancel", DANGER)));
        List<Component> lore = new ArrayList<>();
        Risk risk = hotwired.operations().risk(target);
        for (String reason : risk.reasons()) lore.add(text("⚠ " + reason, WARNING));
        (turnOff ? hotwired.operations().dependentsOf(target) : hotwired.operations().reloadsWith(target)).forEach(p -> lore.add(text("→ also affects " + p.getName(), DESCRIPTION)));
        inv.setItem(INFO, item(Material.PAPER, text(name, NamedTextColor.YELLOW), lore.toArray(Component[]::new)));
        show(player, inv, Sound.BLOCK_CHEST_LOCKED, 0.6f);
    }

    // --- clicks ---

    public void click(Player player, MenuHolder holder, int slot) {
        if (!player.hasPermission("hotwired.admin")) {
            player.closeInventory();
            return;
        }
        switch (holder.type) {
            case LIST -> clickList(player, holder, slot);
            case DETAIL -> {
                if (slot == BACK) {
                    openList(player, holder.page);
                } else if ((slot == RELOAD || slot == TOGGLE) && holder.inventory.getItem(slot) != null) {
                    openConfirm(player, holder.plugin, holder.page, slot == TOGGLE);
                }
            }
            case CONFIRM -> {
                if (slot == NO) openDetail(player, holder.plugin, holder.page);
                else if (slot == YES) confirmed(player, holder);
            }
        }
    }

    private void clickList(Player player, MenuHolder holder, int slot) {
        if (slot == PREVIOUS && holder.inventory.getItem(slot) != null) {
            openList(player, holder.page - 1);
        } else if (slot == NEXT && holder.inventory.getItem(slot) != null) {
            openList(player, holder.page + 1);
        } else if (slot == APPLY && holder.inventory.getItem(slot) != null) {
            player.closeInventory();
            hotwired.operations().applyAll(reply(player));
        } else if (slot >= 0 && slot < PAGE_SIZE) {
            List<Plugin> plugins = plugins();
            List<String> off = hotwired.operations().notLoaded();
            int index = holder.page * PAGE_SIZE + slot;
            ItemStack clicked = holder.inventory.getItem(slot);
            if (clicked == null) return;
            // The list may have changed since it was drawn, so read the name from the icon's slot again.
            if (index < plugins.size()) {
                openDetail(player, plugins.get(index).getName(), holder.page);
            } else if (index - plugins.size() < off.size()) {
                player.closeInventory();
                hotwired.operations().load(off.get(index - plugins.size()), reply(player));
            }
        }
    }

    private void confirmed(Player player, MenuHolder holder) {
        player.closeInventory();
        Plugin target = Bukkit.getPluginManager().getPlugin(holder.plugin);
        if (target == null) return;
        player.playSound(player.getLocation(), holder.keepOff ? Sound.ENTITY_ITEM_BREAK : Sound.BLOCK_SMITHING_TABLE_USE, 0.7f, 1f);
        if (holder.keepOff) {
            hotwired.operations().unload(target, true, reply(player));
        } else if (Jars.find(Jars.in(Jars.updateFolder()), holder.plugin) != null) {
            hotwired.operations().apply(target, reply(player));
        } else {
            hotwired.operations().reload(target, reply(player));
        }
    }

    public void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof MenuHolder) player.closeInventory();
        }
    }

    // --- pieces ---

    private java.util.function.Consumer<String> reply(Player player) {
        return line -> Msg.send(hotwired, player, "<line>", Msg.value("line", line));
    }

    private static List<Plugin> plugins() {
        return Arrays.stream(Bukkit.getPluginManager().getPlugins())
                .sorted(Comparator.comparing(Plugin::getName, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    private ItemStack pluginItem(Plugin target) {
        Risk risk = hotwired.operations().risk(target);
        Material material = switch (risk.level()) {
            case SAFE -> Material.LIME_DYE;
            case CAUTION -> Material.YELLOW_DYE;
            case RESTART -> Material.RED_DYE;
        };
        List<Component> lore = new ArrayList<>();
        lore.add(text("Version " + target.getDescription().getVersion(), DESCRIPTION));
        switch (risk.level()) {
            case SAFE -> lore.add(text("✔ Live swap looks safe", GOOD));
            case CAUTION -> risk.reasons().forEach(r -> lore.add(text("⚠ " + r, WARNING)));
            case RESTART -> risk.reasons().forEach(r -> lore.add(text("✘ " + r, DANGER)));
        }
        var update = hotwired.modrinth().updates().get(target.getName());
        if (update != null) lore.add(text("→ " + update.version() + " is out", NamedTextColor.AQUA));
        return item(material, text(target.getName(), NamedTextColor.YELLOW), lore.toArray(Component[]::new));
    }

    private static Component text(String value, TextColor color) {
        return Component.text(value, color).decoration(TextDecoration.ITALIC, false);
    }

    private static ItemStack item(Material material, Component name, Component... lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(name);
        meta.lore(List.of(lore));
        stack.setItemMeta(meta);
        return stack;
    }

    private static Inventory create(MenuHolder holder, int size, String title) {
        holder.inventory = Bukkit.createInventory(holder, size, Component.text(title));
        ItemStack filler = item(Material.BLACK_STAINED_GLASS_PANE, Component.text(" "));
        // The list keeps its plugin area empty; only the bottom row is filled.
        for (int slot = holder.type == MenuHolder.Type.LIST ? PAGE_SIZE : 0; slot < size; slot++) {
            holder.inventory.setItem(slot, filler);
        }
        return holder.inventory;
    }

    private static void show(Player player, Inventory inventory, Sound sound, float volume) {
        player.openInventory(inventory);
        player.playSound(player.getLocation(), sound, volume, 1f);
    }
}
