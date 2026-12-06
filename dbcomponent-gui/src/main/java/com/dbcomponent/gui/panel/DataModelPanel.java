package com.dbcomponent.gui.panel;

import com.dbcomponent.api.DataModelOperations;
import com.dbcomponent.api.exception.DataModelException;
import com.dbcomponent.api.model.ColumnDefinition;
import com.dbcomponent.api.model.DataModel;
import com.dbcomponent.api.model.ForeignKeyDefinition;
import com.dbcomponent.api.model.TableDefinition;

import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTree;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.io.InputStream;
import java.nio.file.Path;

/**
 * Sección 5: cargar el modelo de datos YAML y mostrar su interpretación en forma de árbol.
 * Si el archivo es inválido, se listan todos los errores encontrados. No requiere conexión.
 */
public final class DataModelPanel extends AbstractDemoPanel {

    private static final long serialVersionUID = 1L;
    private static final String EXAMPLE_RESOURCE = "/Model.yml";

    private final transient DataModelOperations dataModel;
    private final JTree tree = new JTree(new DefaultMutableTreeNode("Sin modelo cargado"));
    private final JTextArea messagesArea = new JTextArea(6, 60);
    private final JLabel sourceLabel = new JLabel("No se ha cargado ningún archivo.");

    /**
     * @param dataModel operaciones de modelo de datos del componente
     */
    public DataModelPanel(DataModelOperations dataModel) {
        this.dataModel = dataModel;

        JButton exampleButton = new JButton("Cargar Model.yml de ejemplo");
        exampleButton.addActionListener(e -> loadExample());
        JButton openButton = new JButton("Abrir archivo YAML...");
        openButton.addActionListener(e -> openFile());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(exampleButton);
        buttons.add(openButton);
        buttons.add(sourceLabel);

        JPanel top = new JPanel(new BorderLayout());
        top.add(hint("El componente lee el archivo, valida su coherencia (columnas, claves primarias y "
                + "foráneas) y lo interpreta como un modelo de tablas."), BorderLayout.NORTH);
        top.add(buttons, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);

        messagesArea.setEditable(false);
        messagesArea.setLineWrap(true);
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                titled("Modelo interpretado", new JScrollPane(tree)),
                titled("Validación", new JScrollPane(messagesArea)));
        split.setResizeWeight(0.75);
        add(split, BorderLayout.CENTER);
    }

    @Override
    public String getTitle() {
        return "5. Modelo de datos";
    }

    private void loadExample() {
        runTask(() -> {
            try (InputStream in = getClass().getResourceAsStream(EXAMPLE_RESOURCE)) {
                if (in == null) {
                    throw new IllegalStateException("No se encontró el recurso " + EXAMPLE_RESOURCE);
                }
                return dataModel.loadDataModel(in);
            }
        }, model -> show(model, "Ejemplo incluido (Model.yml)"), error -> showFailure(error, "Model.yml"));
    }

    private void openFile() {
        JFileChooser chooser = new JFileChooser(System.getProperty("user.dir"));
        chooser.setFileFilter(new FileNameExtensionFilter("Modelos YAML (*.yml, *.yaml)", "yml", "yaml"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            Path file = chooser.getSelectedFile().toPath();
            runTask(() -> dataModel.loadDataModel(file), model -> show(model, file.getFileName().toString()),
                    error -> showFailure(error, file.getFileName().toString()));
        }
    }

    private void show(DataModel model, String source) {
        sourceLabel.setText("Cargado: " + source);
        tree.setModel(new DefaultTreeModel(buildTree(model)));
        for (int i = 0; i < tree.getRowCount(); i++) {
            tree.expandRow(i);
        }
        int columns = model.tables().stream().mapToInt(t -> t.columns().size()).sum();
        messagesArea.setForeground(new Color(0, 110, 0));
        messagesArea.setText("✔ Modelo válido: " + model.tables().size() + " tabla(s), " + columns + " columna(s).");
    }

    private void showFailure(Throwable error, String source) {
        sourceLabel.setText("Error al cargar: " + source);
        tree.setModel(new DefaultTreeModel(new DefaultMutableTreeNode("Modelo no válido")));
        messagesArea.setForeground(new Color(170, 0, 0));
        if (error instanceof DataModelException e) {
            messagesArea.setText("✘ " + e.getErrors().size() + " error(es):\n - " + String.join("\n - ", e.getErrors()));
        } else {
            messagesArea.setText("✘ " + describe(error));
        }
    }

    /** Construye el árbol: modelo → tablas → columnas / clave primaria / claves foráneas. */
    static DefaultMutableTreeNode buildTree(DataModel model) {
        DefaultMutableTreeNode root = new DefaultMutableTreeNode("Modelo: " + model.name()
                + (model.version() == null ? "" : "  (versión " + model.version() + ")"));
        for (TableDefinition table : model.tables()) {
            DefaultMutableTreeNode tableNode = new DefaultMutableTreeNode("Tabla " + table.name());
            DefaultMutableTreeNode columnsNode = new DefaultMutableTreeNode("Columnas (" + table.columns().size() + ")");
            for (ColumnDefinition column : table.columns()) {
                String pk = table.primaryKey().contains(column.name()) ? "  [PK]" : "";
                columnsNode.add(new DefaultMutableTreeNode(column.name() + " : " + column.fullType()
                        + (column.nullable() ? "" : " NOT NULL") + pk));
            }
            tableNode.add(columnsNode);
            tableNode.add(new DefaultMutableTreeNode("Clave primaria: "
                    + (table.primaryKey().isEmpty() ? "(ninguna)" : String.join(", ", table.primaryKey()))));
            if (!table.foreignKeys().isEmpty()) {
                DefaultMutableTreeNode fkNode = new DefaultMutableTreeNode("Claves foráneas (" + table.foreignKeys().size() + ")");
                for (ForeignKeyDefinition fk : table.foreignKeys()) {
                    fkNode.add(new DefaultMutableTreeNode(fk.column() + " → " + fk.referencedTable() + "." + fk.referencedColumn()));
                }
                tableNode.add(fkNode);
            }
            root.add(tableNode);
        }
        return root;
    }
}
