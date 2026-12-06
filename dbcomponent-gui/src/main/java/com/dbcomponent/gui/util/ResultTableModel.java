package com.dbcomponent.gui.util;

import com.dbcomponent.api.QueryResult;

import javax.swing.JTable;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.util.List;

/**
 * Adapta un {@link QueryResult} del componente al modelo de tabla de Swing (herencia de
 * {@link AbstractTableModel}).
 */
public class ResultTableModel extends AbstractTableModel {

    private static final long serialVersionUID = 1L;

    private transient QueryResult result = QueryResult.ofRows(List.of(), List.of());

    /**
     * @param result resultado a mostrar; si es un recuento, se muestra una sola celda
     */
    public void setResult(QueryResult result) {
        this.result = result.isResultSet() ? result
                : QueryResult.ofRows(List.of("Filas afectadas"), List.of(List.of(result.updateCount())));
        fireTableStructureChanged();
    }

    /** Vacía la tabla. */
    public void clear() {
        setResult(QueryResult.ofRows(List.of(), List.of()));
    }

    @Override
    public int getRowCount() {
        return result.getRowCount();
    }

    @Override
    public int getColumnCount() {
        return result.getColumnCount();
    }

    @Override
    public String getColumnName(int column) {
        return result.columnNames().get(column);
    }

    @Override
    public Object getValueAt(int row, int column) {
        Object value = result.getValue(row, column);
        if (value instanceof byte[] bytes) {
            return "<binario, " + bytes.length + " bytes>";
        }
        return value;
    }

    /**
     * Crea una tabla que muestra los {@code NULL} en gris y cursiva para distinguirlos del texto vacío.
     *
     * @param model modelo de la tabla
     * @return tabla configurada
     */
    public static JTable createTable(ResultTableModel model) {
        JTable table = new JTable(model);
        table.setAutoCreateRowSorter(true);
        table.setFillsViewportHeight(true);
        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            private static final long serialVersionUID = 1L;

            @Override
            public Component getTableCellRendererComponent(JTable t, Object value, boolean selected, boolean focus,
                                                           int row, int column) {
                Component c = super.getTableCellRendererComponent(t, value == null ? "NULL" : value,
                        selected, focus, row, column);
                c.setFont(c.getFont().deriveFont(value == null ? Font.ITALIC : Font.PLAIN));
                if (!selected) {
                    c.setForeground(value == null ? Color.GRAY : t.getForeground());
                }
                return c;
            }
        });
        return table;
    }
}
