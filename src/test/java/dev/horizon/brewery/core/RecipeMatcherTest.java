package dev.horizon.brewery.core;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RecipeMatcherTest {
    private final Map<String, Integer> cider = Map.of("APPLE", 8, "SUGAR", 2);

    @Test
    void acceptsValidPartialIngredientSet() {
        assertTrue(RecipeMatcher.canStillMatch(Map.of("APPLE", 3), cider));
        assertTrue(RecipeMatcher.canStillMatch(Map.of("APPLE", 8, "SUGAR", 1), cider));
    }

    @Test
    void rejectsUnknownOrExcessIngredient() {
        assertFalse(RecipeMatcher.canStillMatch(Map.of("CARROT", 1), cider));
        assertFalse(RecipeMatcher.canStillMatch(Map.of("APPLE", 9), cider));
    }

    @Test
    void acceptsOnlyExactFinalIngredientSet() {
        assertTrue(RecipeMatcher.exactMatch(cider, Map.of("APPLE", 8, "SUGAR", 2)));
        assertFalse(RecipeMatcher.exactMatch(Map.of("APPLE", 8), cider));
        assertFalse(RecipeMatcher.exactMatch(Map.of("APPLE", 8, "SUGAR", 3), cider));
    }
}
