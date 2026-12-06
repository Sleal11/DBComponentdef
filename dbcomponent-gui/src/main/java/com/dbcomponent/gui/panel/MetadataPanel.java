package com.dbcomponent.gui.panel;

import com.dbcomponent.api.MetadataOperations;
import com.dbcomponent.api.metadata.ColumnMetadata;
import com.dbcomponent.api.metadata.DatabaseInfo;
import com.dbcomponent.api.metadata.ForeignKeyMetadata;
import com.dbcomponent.api.metadata.TableMetadata;

import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.List;

/**
 * Sección 6: metadatos de la base de datos conectada (gestor, versión, tablas, columnas, tipos,
 * clave primaria y claves foráneas).
 */
public final class MetadataPanel extends AbstractDemoPanel {

    private static final long serialVersionUID = 1L;

    private final transient MetadataOperations metadata;
    private final JLabel productLabel = new JLabel("-");
    private final JLabel versionLabel = new JLabel("-");
    private final JLabel driverLabel = new JLabel("-");
    private final DefaultListModel<String> tablesModel = new DefaultListModel<>();
    private final JList<String> tablesList = new JList<>(tablesModel);
    private final DefaultTableModel columnsModel =
            readOnlyModel("Columna", "Tipo", "Tamaño", "Admite NULL", "Clave primaria");
    private final DefaultTableModel foreignKeysModel =
            readOnlyModel("Restricción", "Columna", "Tabla referenciada", "Columna referenciada");
    private final JButton refreshButton = new JButton("Actualizar");

    /**
     * @param metadata operaciones de metadatos del componente
     */
    public MetadataPanel(MetadataOperations metadata) {
        this.metadata = metadata;

        JPanel info = new JPanel(new GridBagLayout());
        addInfoRow(info, 0, "Gestor:", productLabel);
        addInfoRow(info, 1, "Versión:", versionLabel);
        addInfoRow(info, 2, "Driver JDBC:", driverLabel);
        refreshButton.addActionListener(e -> refresh());
        JPanel top = new JPanel(new BorderLayout());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(refreshButton);
        top.add(titled("Base de datos", info), BorderLayout.CENTER);
        top.add(buttons, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);

        tablesList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tablesList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                describeSelected();
            }
        });
        JScrollPane tablesScroll = new JScrollPane(tablesList);
        tablesScroll.setPreferredSize(new Dimension(200, 200));

        JSplitPane details = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                titled("Columnas", new JScrollPane(table(columnsModel))),
                titled("Claves foráneas", new JScrollPane(table(foreignKeysModel))));
        details.setResizeWeight(0.65);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, titled("Tablas", tablesScroll), details);
        split.setResizeWeight(0.2);
        add(split, BorderLayout.CENTER);

        onConnectionChanged(false);
    }

    @Override
    public String getTitle() {
        return "6. Metadatos";
    }

    @Override
    public void onConnectionChanged(boolean connected) {
        refreshButton.setEnabled(connected);
        if (connected) {
            refresh();
        } else {
            productLabel.setText("-");
            versionLabel.setText("-");
            driverLabel.setText("-");
            tablesModel.clear();
            columnsModel.setRowCount(0);
            foreignKeysModel.setRowCount(0);
        }
    }

    /** Al abrir la pestaña se vuelven a leer los metadatos: las tablas pueden haber cambiado. */
    @Override
    public void onShown() {
        if (refreshButton.isEnabled()) {
            refresh();
        }
    }

    private record Snapshot(DatabaseInfo info, List<String> tables) {
    }

    private void refresh() {
        String previous = tablesList.getSelectedValue();
        runTask(() -> new Snapshot(metadata.getDatabaseInfo(), metadata.listTables()), snapshot -> {
            productLabel.setText(snapshot.info().productName());
            versionLabel.setText(snapshot.info().productVersion());
            driverLabel.setText(snapshot.info().driverName() + " " + snapshot.info().driverVersion());
            tablesModel.clear();
            snapshot.tables().forEach(tablesModel::addElement);
            columnsModel.setRowCount(0);
            foreignKeysModel.setRowCount(0);
            if (previous != null && snapshot.tables().contains(previous)) {
                tablesList.setSelectedValue(previous, true);
            } else if (!tablesModel.isEmpty()) {
                tablesList.setSelectedIndex(0);
            }
        });
    }

    private void describeSelected() {
        String table = tablesList.getSelectedValue();
        if (table == null) {
            return;
        }
        runTask(() -> metadata.describeTable(table), this::show);
    }

    private void show(TableMetadata table) {
        columnsModel.setRowCount(0);
        for (ColumnMetadata c : table.columns()) {
            columnsModel.addRow(new Object[]{c.name(), c.typeName(), c.size(), c.nullable() ? "Sí" : "No",
                    table.isPrimaryKey(c.name()) ? "Sí" : ""});
        }
        foreignKeysModel.setRowCount(0);
        for (ForeignKeyMetadata fk : table.foreignKeys()) {
            foreignKeysModel.addRow(new Object[]{fk.name(), fk.column(), fk.referencedTable(), fk.referencedColumn()});
        }
    }

    private static void addInfoRow(JPanel panel, int row, String label, JLabel value) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.anchor = GridBagConstraints.LINE_START;
        c.insets = new Insets(1, 4, 1, 12);
        panel.add(new JLabel(label), c);
        c.gridx = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        panel.add(value, c);
    }

    private static DefaultTableModel readOnlyModel(String... columns) {
        return new DefaultTableModel(columns, 0) {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    private static JTable table(DefaultTableModel model) {
        JTable table = new JTable(model);
        table.setFillsViewportHeight(true);
        return table;
    }
}
