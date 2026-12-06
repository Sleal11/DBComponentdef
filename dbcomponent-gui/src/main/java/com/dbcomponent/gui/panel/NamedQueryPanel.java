package com.dbcomponent.gui.panel;

import com.dbcomponent.api.QueryOperations;
import com.dbcomponent.gui.util.ParameterParser;
import com.dbcomponent.gui.util.ResultTableModel;

import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Set;

/**
 * Sección 3: cargar {@code Queries.json} y ejecutar sus consultas por nombre.
 *
 * <p>La GUI solo conoce los <b>nombres</b> de las consultas y cuántos parámetros esperan; nunca ve
 * su SQL.</p>
 */
public final class NamedQueryPanel extends AbstractDemoPanel {

    private static final long serialVersionUID = 1L;
    private static final String EXAMPLE_RESOURCE = "/Queries.json";

    private final transient QueryOperations queries;
    private final DefaultListModel<String> namesModel = new DefaultListModel<>();
    private final JList<String> namesList = new JList<>(namesModel);
    private final JLabel sourceLabel = new JLabel("No se ha cargado ningún archivo.");
    private final JLabel paramCountLabel = new JLabel("Seleccione una consulta.");
    private final JTextField paramsField = new JTextField(30);
    private final JButton executeButton = new JButton("Ejecutar consulta");
    private final ResultTableModel resultModel = new ResultTableModel();
    private final JLabel statusLabel = new JLabel(" ");

    /**
     * @param queries operaciones de consulta del componente
     */
    public NamedQueryPanel(QueryOperations queries) {
        this.queries = queries;

        JButton exampleButton = new JButton("Cargar Queries.json de ejemplo");
        exampleButton.addActionListener(e -> loadExample());
        JButton openButton = new JButton("Abrir archivo JSON...");
        openButton.addActionListener(e -> openFile());
        JPanel top = new JPanel(new BorderLayout());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(exampleButton);
        buttons.add(openButton);
        buttons.add(sourceLabel);
        top.add(hint("Las consultas se identifican por su nombre. Primero cree las tablas de ejemplo con "
                + "<b>crearTablaUsuarios</b> y <b>crearTablaPedidos</b>."), BorderLayout.NORTH);
        top.add(buttons, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);

        namesList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        namesList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateSelection();
            }
        });
        JScrollPane namesScroll = new JScrollPane(namesList);
        namesScroll.setPreferredSize(new Dimension(230, 200));

        executeButton.setEnabled(false);
        executeButton.addActionListener(e -> execute());
        paramsField.addActionListener(e -> execute());
        JPanel paramsRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
        paramsRow.add(paramCountLabel);
        paramsRow.add(new JLabel("  Valores:"));
        paramsRow.add(paramsField);
        paramsRow.add(executeButton);

        JPanel right = new JPanel(new BorderLayout());
        right.add(paramsRow, BorderLayout.NORTH);
        right.add(titled("Resultado", new JScrollPane(ResultTableModel.createTable(resultModel))), BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, titled("Consultas", namesScroll), right);
        split.setResizeWeight(0.2);
        add(split, BorderLayout.CENTER);
        add(statusLabel, BorderLayout.SOUTH);
    }

    @Override
    public String getTitle() {
        return "3. Named Queries";
    }

    private void loadExample() {
        runTask(() -> {
            try (InputStream in = getClass().getResourceAsStream(EXAMPLE_RESOURCE)) {
                if (in == null) {
                    throw new IllegalStateException("No se encontró el recurso " + EXAMPLE_RESOURCE);
                }
                queries.loadNamedQueries(in);
            }
            return queries.getNamedQueryNames();
        }, names -> showNames(names, "Ejemplo incluido (Queries.json)"));
    }

    private void openFile() {
        JFileChooser chooser = new JFileChooser(System.getProperty("user.dir"));
        chooser.setFileFilter(new FileNameExtensionFilter("Consultas JSON (*.json)", "json"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            Path file = chooser.getSelectedFile().toPath();
            runTask(() -> {
                queries.loadNamedQueries(file);
                return queries.getNamedQueryNames();
            }, names -> showNames(names, file.getFileName().toString()));
        }
    }

    private void showNames(Set<String> names, String source) {
        namesModel.clear();
        names.forEach(namesModel::addElement);
        sourceLabel.setText("Cargadas " + names.size() + " consultas de: " + source);
        if (!namesModel.isEmpty()) {
            namesList.setSelectedIndex(0);
        }
    }

    private void updateSelection() {
        String name = namesList.getSelectedValue();
        executeButton.setEnabled(name != null);
        if (name == null) {
            paramCountLabel.setText("Seleccione una consulta.");
            return;
        }
        int count = queries.getNamedQueryParameterCount(name);
        paramCountLabel.setText("Parámetros requeridos: " + count);
        paramsField.setEnabled(count > 0);
        if (count == 0) {
            paramsField.setText("");
        }
    }

    private void execute() {
        String name = namesList.getSelectedValue();
        if (name == null) {
            return;
        }
        Object[] params;
        try {
            params = ParameterParser.parse(paramsField.getText());
        } catch (IllegalArgumentException e) {
            showError(e);
            return;
        }
        runTask(() -> queries.executeNamed(name, params), result -> {
            resultModel.setResult(result);
            statusLabel.setText("'" + name + "': " + (result.isResultSet()
                    ? result.getRowCount() + " fila(s) obtenida(s)"
                    : result.updateCount() + " fila(s) afectada(s)"));
        });
    }
}
