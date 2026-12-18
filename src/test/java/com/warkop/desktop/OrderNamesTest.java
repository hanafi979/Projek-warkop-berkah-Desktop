package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class OrderNamesTest {
    @Test
    void formatsSingleProductName() {
        assertEquals("Kopi Hitam", OrderNames.fromSale(Map.of("detail", List.of(
                Map.of("namaProduk", "Kopi Hitam")))));
    }

    @Test
    void joinsAllDistinctNamesFromMultipleDetails() {
        assertEquals("Kopi Hitam, Kentang Goreng", OrderNames.fromSale(Map.of("detail", List.of(
                Map.of("namaProduk", "Kopi Hitam"), Map.of("namaProduk", "Kentang Goreng")))));
    }

    @Test
    void suppressesRepeatedProductNamesIgnoringCaseAndSurroundingSpace() {
        assertEquals("Kopi Hitam, Kentang Goreng", OrderNames.fromSale(Map.of("detail", List.of(
                Map.of("namaProduk", "Kopi Hitam"), Map.of("namaProduk", " kopi hitam "),
                Map.of("namaProduk", "Kentang Goreng")))));
    }

    @Test
    void missingOrEmptyDetailsUsePlaceholder() {
        assertEquals("-", OrderNames.fromSale(Map.of()));
        assertEquals("-", OrderNames.fromSale(Map.of("detail", List.of())));
        assertEquals("-", OrderNames.fromSale(null));
    }
}
