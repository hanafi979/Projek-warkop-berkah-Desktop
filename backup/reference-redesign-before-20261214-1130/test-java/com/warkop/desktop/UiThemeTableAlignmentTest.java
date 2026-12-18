package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;

import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import org.junit.jupiter.api.Test;

class UiThemeTableAlignmentTest {
    @Test
    void centersEveryHeaderAndCellRegardlessOfColumnMeaning() {
        JTable table = new JTable(new DefaultTableModel(new Object[]{
            "ID", "Nama Pegawai", "Nama Pesanan", "Harga", "Status", "Deskripsi"}, 0));
        UiTheme.styleTable(table);

        for (int column = 0; column < table.getColumnCount(); column++) {
            var tableColumn = table.getColumnModel().getColumn(column);
            var cellRenderer = (DefaultTableCellRenderer) tableColumn.getCellRenderer();
            var headerRenderer = table.getTableHeader().getDefaultRenderer();
            JLabel cell = (JLabel) cellRenderer.getTableCellRendererComponent(table, "contoh", false,
                    false, 0, column);
            JLabel header = (JLabel) headerRenderer.getTableCellRendererComponent(table,
                    table.getColumnName(column), false, false, column, column);
            assertEquals(SwingConstants.CENTER, cell.getHorizontalAlignment(), "cell col " + column);
            assertEquals(SwingConstants.CENTER, header.getHorizontalAlignment(), "header col " + column);
        }
    }
}
