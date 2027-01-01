package dev.vanillaxtra.hotwired.features.gui;

import dev.vanillaxtra.hotwired.features.manage.Risk;
import dev.vanillaxtra.hotwired.features.manage.Tested;
import org.bukkit.Material;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Icons, colours and wording shared by the menu's screens. */
final class Look {
    private Look() {}

    /** A Modrinth category: how the menu shows it, and words that give it away in a description. */
    record Kind(String label, Material icon, List<String> words) {}

    /** Every icon is a flat item, so the same name works as a picture inside button text. */
    static final Map<String, Kind> KINDS = new LinkedHashMap<>();

    static {
        kind("economy", "Economy", Material.GOLD_INGOT, "economy", "money", "shop", "auction", "currency");
        kind("social", "Chat and social", Material.WRITABLE_BOOK, "chat", "discord", "message", "voice", "party");
        kind("management", "Admin tools", Material.NAME_TAG, "permission", "moderation", "ban", "admin", "essentials", "anticheat");
        kind("utility", "Utility", Material.SHEARS, "tool", "utility", "placeholder", "command", "script");
        kind("game-mechanics", "Gameplay", Material.REDSTONE, "gameplay", "mechanic", "skill", "enchant");
        kind("minigame", "Minigames", Material.FIREWORK_ROCKET, "minigame", "arena", "parkour", "bedwars");
        kind("adventure", "Adventure", Material.MAP, "quest", "dungeon", "adventure", "rpg");
        kind("equipment", "Equipment", Material.IRON_SWORD, "weapon", "armor", "combat", "pvp");
        kind("mobs", "Mobs", Material.BONE, "mob", "pet", "npc", "animal");
        kind("storage", "Storage", Material.BUNDLE, "backpack", "storage", "vault", "chest");
        kind("transportation", "Transport", Material.MINECART, "teleport", "warp", "home", "portal", "vehicle");
        kind("worldgen", "World generation", Material.WHEAT_SEEDS, "world", "terrain", "biome", "map", "chunk", "generat");
        kind("optimization", "Performance", Material.SUGAR, "lag", "performance", "optimi");
        kind("decoration", "Decoration", Material.PAINTING, "hologram", "cosmetic", "particle", "decoration");
        kind("food", "Food", Material.BREAD, "food", "cook", "farm");
        kind("magic", "Magic", Material.BLAZE_POWDER, "magic", "spell", "wand");
        kind("technology", "Technology", Material.REPEATER, "machine", "automation", "web");
        kind("library", "Libraries", Material.BOOK, "library", "api", "protocol", "addon", "add-on");
    }

    private static void kind(String id, String label, Material icon, String... words) {
        KINDS.put(id, new Kind(label, icon, List.of(words)));
    }

    /** From the categories Modrinth gives. */
    static Material icon(List<String> categories) {
        return categories.stream().map(KINDS::get).filter(java.util.Objects::nonNull).map(Kind::icon).findFirst().orElse(Material.PAPER);
    }

    /** From its own words, for a plugin that is already installed. */
    static Material guess(String name, String description) {
        String text = (name + " " + (description == null ? "" : description)).toLowerCase(Locale.ROOT);
        return KINDS.values().stream().filter(k -> k.words().stream().anyMatch(text::contains)).map(Kind::icon).findFirst().orElse(Material.PAPER);
    }

    /** The item's picture as text. */
    static String sprite(Material item) {
        return "<sprite:\"minecraft:items\":\"item/" + item.getKey().getKey() + "\"> ";
    }

    /** One plain sentence, its colour, and the technical reasons behind it, or an empty string. */
    record Verdict(String color, String text, String details) {}

    static Verdict verdict(Tested.Entry tested, Risk risk) {
        String details = risk == null ? "" : String.join("\n", risk.reasons().stream().map(r -> r.substring(0, 1).toUpperCase(Locale.ROOT) + r.substring(1)).toList());
        if (risk != null && risk.level() == Risk.Level.RESTART) return new Verdict("<red>", "Needs a server restart to change.", details);
        if (tested == null) {
            return risk == null ? null : risk.level() == Risk.Level.SAFE ? new Verdict("<white>", "Not tested, but nothing risky found.", details)
                    : new Verdict("<white>", "Not tested yet. It will probably reload fine.", details);
        }
        String note = tested.note().isEmpty() ? details : tested.note() + (details.isEmpty() ? "" : "\n" + details);
        return switch (tested.result()) {
            case WORKS -> new Verdict("<green>", "Tested: reloads live without problems.", note);
            case MEMORY -> new Verdict("<green>", "Tested: reloads live, but holds some memory until a restart.", note);
            case ERRORS -> new Verdict("<yellow>", "Tested: reloads live, but can log an error.", note);
            case RESTART -> new Verdict("<red>", "Tested: restart the server instead of reloading it.", note);
        };
    }
}
