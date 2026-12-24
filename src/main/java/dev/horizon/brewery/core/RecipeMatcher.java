package dev.horizon.brewery.core;

import java.util.Map;
import java.util.Objects;

/**
 * Pure recipe matching logic. Kept Bukkit-free so it can be unit tested without a server.
 */
public final class RecipeMatcher {
    private RecipeMatcher() { }

    public static boolean canStillMatch(Map<String, Integer> partial, Map<String, Integer> required) {
        Objects.requireNonNull(partial, "partial");
        Objects.requireNonNull(required, "required");
        if (partial.isEmpty()) return true;
        for (Map.Entry<String, Integer> entry : partial.entrySet()) {
            int amount = entry.getValue() == null ? 0 : entry.getValue();
            if (amount < 1 || amount > required.getOrDefault(entry.getKey(), 0)) {
                return false;
            }
        }
        return true;
    }

    public static boolean exactMatch(Map<String, Integer> supplied, Map<String, Integer> required) {
        return Objects.requireNonNull(supplied, "supplied").equals(
                Objects.requireNonNull(required, "required"));
    }
}
