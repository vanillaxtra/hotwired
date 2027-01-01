package dev.vanillaxtra.hotwired.features.manage;

import java.util.List;

/** How safely a plugin can be swapped while the server runs. */
public record Risk(Level level, List<String> reasons) {
    public enum Level { SAFE, CAUTION, RESTART }
}
