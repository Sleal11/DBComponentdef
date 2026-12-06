package com.dbcomponent.gui.panel;

import com.dbcomponent.api.QueryOperations;
import com.dbcomponent.api.QueryResult;
import com.dbcomponent.gui.util.ParameterParser;
import com.dbcomponent.gui.util.ResultTableModel;

import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.ActionEvent;

/**
 * Sección 2: escribir y ejecutar cualquier sentencia SQL y ver el resultado.
 *
 * <p>Usa {@link QueryOperations#execute}, que decide por sí mismo si la sentencia devuelve filas o
 * un recuento: la GUI no necesita analizar el SQL.</p>
 */
public final class SqlQueryPanel extends AbstractDemoPanel {

    private static final long serialVersionUID = 1L;

    private final transient QueryOperations queries;
    private final JTextArea sqlArea = new JTextArea("SELECT * FROM usuarios WHERE id > ?", 6, 60);
    private final JTextField paramsField = new JTextField("0", 40);
    private final ResultTableModel resultModel = new ResultTableModel();
    private final JLabel statusLabel = new JLabel(" ");

    /**
     * @param queries operaciones de consulta del componente
     */
    public SqlQueryPanel(QueryOperations queries) {
        this.queries = queries;
        sqlArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));

        add(hint("Escriba una sentencia SQL (SELECT, INSERT, UPDATE, DELETE, CREATE...). Use <b>?</b> para los "
                + "parámetros y escriba sus valores separados por comas: <code>1, 'Ana', null, 25.5</code>. "
                + "Ctrl+Enter ejecuta (solo el texto seleccionado, si lo hay)."), BorderLayout.NORTH);

        JButton executeButton = new JButton("Ejecutar");
        executeButton.addActionListener(e -> execute());
        JButton clearButton = new JButton("Limpiar resultado");
        clearButton.addActionListener(e -> {
            resultModel.clear();
            statusLabel.setText(" ");
        });
        sqlArea.getInputMap().put(KeyStroke.getKeyStroke("ctrl ENTER"), "ejecutar");
        sqlArea.getActionMap().put("ejecutar", new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                execute();
            }
        });

        JPanel paramsRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
        paramsRow.add(new JLabel("Parámetros:"));
        paramsRow.add(paramsField);
        paramsRow.add(executeButton);
        paramsRow.add(clearButton);

        JPanel editor = new JPanel(new BorderLayout());
        editor.add(new JScrollPane(sqlArea), BorderLayout.CENTER);
        editor.add(paramsRow, BorderLayout.SOUTH);

        JComponent results = titled("Resultado", new JScrollPane(ResultTableModel.createTable(resultModel)));
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, editor, results);
        split.setResizeWeight(0.3);
        add(split, BorderLayout.CENTER);
        add(statusLabel, BorderLayout.SOUTH);
    }

    @Override
    public String getTitle() {
        return "2. Consultas SQL";
    }

    private void execute() {
        String selection = sqlArea.getSelectedText();
        String sql = selection != null && !selection.isBlank() ? selection : sqlArea.getText();
        Object[] params;
        try {
            params = ParameterParser.parse(paramsField.getText());
        } catch (IllegalArgumentException e) {
            showError(e);
            return;
        }
        long start = System.nanoTime();
        runTask(() -> queries.execute(sql.trim(), params), result -> show(result, start));
    }

    private void show(QueryResult result, long start) {
        long millis = (System.nanoTime() - start) / 1_000_000;
        resultModel.setResult(result);
        statusLabel.setText(result.isResultSet()
                ? result.getRowCount() + " fila(s) obtenida(s) en " + millis + " ms"
                : result.updateCount() + " fila(s) afectada(s) en " + millis + " ms");
    }
}
