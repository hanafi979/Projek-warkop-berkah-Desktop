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
