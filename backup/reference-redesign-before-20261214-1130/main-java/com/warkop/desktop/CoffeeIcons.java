package com.warkop.desktop;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import javax.swing.Icon;

/** Small dependency-free vector icons for the Coffee Modern Swing shell. */
final class CoffeeIcons {
    private CoffeeIcons() { }

    static Icon section(String section, Color color) {
        return new SectionIcon(section == null ? "" : section.toLowerCase(java.util.Locale.ROOT), color);
    }

    private static final class SectionIcon implements Icon {
        private final String section;
        private final Color color;
        private SectionIcon(String section, Color color) { this.section = section; this.color = color; }
        @Override public int getIconWidth() { return 18; }
        @Override public int getIconHeight() { return 18; }

        @Override public void paintIcon(java.awt.Component component, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.translate(x, y);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(color);
            g.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            if (section.contains("dashboard")) {
                g.drawRoundRect(2, 2, 5, 5, 2, 2); g.drawRoundRect(11, 2, 5, 5, 2, 2);
                g.drawRoundRect(2, 11, 5, 5, 2, 2); g.drawRoundRect(11, 11, 5, 5, 2, 2);
            } else if (section.contains("produk")) {
                g.drawRoundRect(2, 3, 14, 12, 3, 3); g.drawLine(2, 7, 16, 7);
                g.drawLine(6, 10, 12, 10); g.drawLine(6, 13, 10, 13);
            } else if (section.contains("kategori")) {
                g.drawOval(2, 3, 5, 5); g.drawOval(11, 3, 5, 5);
                g.drawLine(4, 11, 14, 11); g.drawLine(4, 15, 14, 15);
            } else if (section.contains("pegawai")) {
                g.drawOval(6, 2, 6, 6); g.drawArc(2, 9, 14, 9, 0, 180);
            } else if (section.contains("penjualan") || section.contains("kasir")) {
                g.draw(new RoundRectangle2D.Float(3, 5, 12, 10, 2, 2));
                g.drawLine(4, 3, 14, 3); g.drawLine(5, 15, 13, 15);
            } else if (section.contains("belum") || section.contains("tertunda")) {
                g.drawOval(2, 2, 14, 14); g.drawLine(9, 5, 9, 9); g.drawLine(9, 9, 12, 11);
            } else if (section.contains("riwayat")) {
                g.drawRoundRect(4, 2, 10, 14, 2, 2); g.drawLine(6, 6, 12, 6);
                g.drawLine(6, 9, 12, 9); g.drawLine(6, 12, 10, 12);
            } else if (section.contains("laporan")) {
                g.drawLine(2, 15, 16, 15); g.drawLine(3, 14, 3, 10); g.drawLine(8, 14, 8, 6);
                g.drawLine(13, 14, 13, 3);
            } else {
                g.drawOval(3, 3, 12, 12);
            }
            g.dispose();
        }
    }
}
