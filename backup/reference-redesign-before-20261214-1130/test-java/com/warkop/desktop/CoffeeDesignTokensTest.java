package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import javax.swing.JButton;
import javax.swing.plaf.basic.BasicButtonUI;
import org.junit.jupiter.api.Test;

class CoffeeDesignTokensTest {
    @Test
    void lightPaletteMatchesApprovedCoffeeModernHandoff() {
        assertEquals(new Color(0xF7F2EA), UiTheme.BACKGROUND);
        assertEquals(new Color(0xFFFDF9), UiTheme.CARD);
        assertEquals(new Color(0x2B231C), UiTheme.TEXT);
        assertEquals(new Color(0x2F4A3A), UiTheme.PRIMARY);
        assertEquals(new Color(0xE8A33C), UiTheme.ACCENT);
        assertEquals(new Color(0x2F6B4F), UiTheme.SUCCESS);
        assertEquals(new Color(0xA63A2E), UiTheme.DANGER);
    }

    @Test
    void themeUsesReadableBodyAndControlFonts() {
        assertTrue(UiTheme.pageSubtitleFont().getSize() >= 14);
        assertTrue(UiTheme.sectionTitleFont().getSize() >= 16);
    }

    @Test
    void sidebarNavigationHasDarkShellAndClearActiveState() {
        JButton navigation = new JButton("Kasir");
        UiTheme.styleNavigationButton(navigation);
        assertTrue(navigation.getUI() instanceof BasicButtonUI,
                "The native Windows delegate must not override Coffee navigation colors.");
        assertEquals(UiTheme.PRIMARY, navigation.getBackground());
        assertEquals(new Color(0xF8F4EC), navigation.getForeground());

        UiTheme.setNavigationActive(navigation, true);
        assertEquals(UiTheme.PRIMARY_SOFT, navigation.getBackground());
        assertEquals(UiTheme.PRIMARY, navigation.getForeground());
    }
}
