package dev.vanillaxtra.hotwired.features.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** Identifies our menus and carries their state. Plugins are held by name, never by reference. */
public final class MenuHolder implements InventoryHolder {
    public enum Type { LIST, DETAIL, CONFIRM }

    final Type type;
    final int page;
    final String plugin;
    final boolean keepOff;
    Inventory inventory;

    MenuHolder(Type type, int page, String plugin, boolean keepOff) {
        this.type = type;
        this.page = page;
        this.plugin = plugin;
        this.keepOff = keepOff;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
