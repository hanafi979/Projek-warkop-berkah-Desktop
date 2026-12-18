package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Dimension;
import java.util.Map;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.Scrollable;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class ResponsiveLayoutTest {

    @Test
    void sidebarUsesCompactAccessibleWidthOnSmallWindows() {
        assertEquals(76, MainFrame.sidebarWidthFor(760));
        assertEquals(164, MainFrame.sidebarWidthFor(1024));
        assertEquals(188, MainFrame.sidebarWidthFor(1366));
        assertEquals(212, MainFrame.sidebarWidthFor(1920));
        assertEquals("Pesanan", MainFrame.navigationLabel(RoleAccess.PENDING_SALES, 1024));
        assertEquals(RoleAccess.PENDING_SALES, MainFrame.navigationLabel(RoleAccess.PENDING_SALES, 1366));
    }

    @Test
    void adaptiveGridFitsContentAtLaptopAndMonitorViewportWidths() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Map<Integer, Integer> contentWidths = Map.of(
                    1280, 1034, // frame minus compact sidebar and content margins
                    1366, 1120,
                    1600, 1316,
                    1920, 1636);
            contentWidths.forEach((resolution, width) -> assertDashboardGrid(resolution, width));
        });
    }

    @Test
    void scrollableContentTracksViewportWidthAndAllowsVerticalScrolling() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JPanel content = UiTheme.responsiveScrollablePanel(UiTheme.responsiveGrid(180, 10, 10, 3));
            for (int i = 0; i < 7; i++) content.add(new JPanel() {
                @Override public Dimension getPreferredSize() { return new Dimension(180, 120); }
            });
            JScrollPane scroll = new JScrollPane(content);
            scroll.setSize(420, 300);
            scroll.doLayout();
            scroll.getViewport().doLayout();
            assertTrue(content instanceof Scrollable);
            assertTrue(((Scrollable) content).getScrollableTracksViewportWidth());
            assertEquals(scroll.getViewport().getExtentSize().width, content.getWidth());
            assertTrue(content.getPreferredSize().height > scroll.getViewport().getExtentSize().height);
        });
    }

    @Test
    void actionControlsWrapInsteadOfClippingOnNarrowWindows() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JPanel actions = new JPanel(UiTheme.wrappingFlow(java.awt.FlowLayout.RIGHT, 8, 6));
            for (int i = 0; i < 4; i++) {
                javax.swing.JButton button = new javax.swing.JButton("Aksi panjang " + i);
                button.setPreferredSize(new Dimension(118, 38));
                actions.add(button);
            }
            actions.setSize(270, 130);
            actions.doLayout();
            int firstRowY = actions.getComponent(0).getY();
            boolean wrapped = false;
            for (Component control : actions.getComponents()) {
                assertTrue(control.getX() >= 0);
                assertTrue(control.getX() + control.getWidth() <= actions.getWidth());
                if (control.getY() > firstRowY) wrapped = true;
            }
            assertTrue(wrapped, "Toolbar controls should wrap into a second row on narrow widths.");
            assertTrue(actions.getPreferredSize().height >= 2 * 38);
        });
    }

    @Test
    void cashRegisterNavigationLabelUsesKasirAcrossWidths() {
        assertEquals("Kasir", MainFrame.navigationLabel(RoleAccess.SALES, 1600));
        assertEquals("Kasir", MainFrame.navigationLabel(RoleAccess.SALES, 1100));
        assertEquals("Kasir", MainFrame.navigationLabel(RoleAccess.SALES, 800));
    }

    private static void assertDashboardGrid(int resolution, int width) {
        JPanel panel = new JPanel(new DashboardPanel.ResponsiveCardLayout(12, 12, 260, 154));
        for (int i = 0; i < 7; i++) panel.add(new JPanel() {
            @Override public Dimension getPreferredSize() { return new Dimension(260, 154); }
        });
        panel.setSize(width, 700);
        panel.doLayout();
        int firstRowY = panel.getComponent(0).getY();
        for (Component child : panel.getComponents()) {
            assertTrue(child.getX() >= 0);
            assertTrue(child.getX() + child.getWidth() <= width,
                    "Dashboard card exceeds viewport for display width " + resolution);
        }
        assertEquals(7, panel.getComponentCount());
        assertTrue(panel.getPreferredSize().height > 154, "Dashboard cards should adapt into multiple rows");
    }
}
