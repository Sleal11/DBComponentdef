package com.dbcomponent.gui.panel;

import com.dbcomponent.api.QueryOperations;
import com.dbcomponent.api.QueryResult;
import com.dbcomponent.api.TransactionOperations;
import com.dbcomponent.gui.util.ResultTableModel;
import com.dbcomponent.gui.util.SqlScriptSplitter;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Sección 4: demostración de transacciones con {@code COMMIT} y {@code ROLLBACK}.
 *
 * <ul>
 *   <li><b>Modo explícito</b>: botones BEGIN / COMMIT / ROLLBACK y sentencias sueltas entre medias.</li>
 *   <li><b>Modo automático</b>: un guion de varias sentencias se ejecuta con
 *       {@link TransactionOperations#executeInTransaction}; si alguna falla, se revierten todas.</li>
 * </ul>
 * Todas las acciones quedan registradas en el historial.
 */
public final class TransactionPanel extends AbstractDemoPanel {

    private static final long serialVersionUID = 1L;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private static final String EXAMPLE_SCRIPT = """
            -- Si TODAS las sentencias funcionan se hace COMMIT.
            -- Si alguna falla se hace ROLLBACK de todas. Pruebe a ejecutarlo dos veces:
            -- la segunda vez los id ya existen y no se inserta nada.
            INSERT INTO usuarios (id, nombre, email) VALUES (100, 'Transacción A', 'a@demo.com');
            INSERT INTO usuarios (id, nombre, email) VALUES (101, 'Transacción B', 'b@demo.com');
            UPDATE usuarios SET email = 'cambiado@demo.com' WHERE id = 100;
            """;

    private final transient TransactionOperations transactions;
    private final transient QueryOperations queries;

    private final JLabel stateLabel = new JLabel();
    private final JButton beginButton = new JButton("BEGIN");
    private final JButton commitButton = new JButton("COMMIT");
    private final JButton rollbackButton = new JButton("ROLLBACK");
    private final JTextField statementField =
            new JTextField("INSERT INTO usuarios (id, nombre) VALUES (200, 'Prueba explícita')", 50);
    private final JTextArea scriptArea = new JTextArea(EXAMPLE_SCRIPT, 7, 60);
    private final JTextField checkField = new JTextField("SELECT * FROM usuarios ORDER BY id", 40);
    private final JTextArea logArea = new JTextArea(8, 60);
    private final ResultTableModel resultModel = new ResultTableModel();

    /**
     * @param transactions operaciones de transacción del componente
     * @param queries      operaciones de consulta (para ejecutar sentencias y verificar los datos)
     */
    public TransactionPanel(TransactionOperations transactions, QueryOperations queries) {
        this.transactions = transactions;
        this.queries = queries;

        Font mono = new Font(Font.MONOSPACED, Font.PLAIN, 13);
        scriptArea.setFont(mono);
        statementField.setFont(mono);
        logArea.setFont(mono);
        logArea.setEditable(false);
        logArea.setLineWrap(true);
        logArea.setWrapStyleWord(true);
        stateLabel.setFont(stateLabel.getFont().deriveFont(Font.BOLD));

        JTabbedPane modes = new JTabbedPane();
        modes.addTab("Modo explícito (BEGIN / COMMIT / ROLLBACK)", buildExplicitMode());
        modes.addTab("Modo automático (executeInTransaction)", buildAutomaticMode());

        JPanel top = new JPanel(new BorderLayout());
        JPanel state = new JPanel(new FlowLayout(FlowLayout.LEFT));
        state.add(new JLabel("Estado:"));
        state.add(stateLabel);
        top.add(state, BorderLayout.NORTH);
        top.add(modes, BorderLayout.CENTER);

        JButton checkButton = new JButton("Ver datos");
        checkButton.addActionListener(e -> check());
        JPanel checkRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
        checkRow.add(new JLabel("Verificar con:"));
        checkRow.add(checkField);
        checkRow.add(checkButton);
        JPanel data = new JPanel(new BorderLayout());
        data.add(checkRow, BorderLayout.NORTH);
        data.add(new JScrollPane(ResultTableModel.createTable(resultModel)), BorderLayout.CENTER);

        JSplitPane bottom = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                titled("Historial", new JScrollPane(logArea)), titled("Datos", data));
        bottom.setResizeWeight(0.5);
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, top, bottom);
        split.setResizeWeight(0.45);
        add(split, BorderLayout.CENTER);

        onConnectionChanged(false);
    }

    @Override
    public String getTitle() {
        return "4. Transacciones";
    }

    private JPanel buildExplicitMode() {
        beginButton.addActionListener(e -> action("BEGIN", () -> transactions.beginTransaction()));
        commitButton.addActionListener(e -> action("COMMIT", () -> transactions.commit()));
        rollbackButton.addActionListener(e -> action("ROLLBACK", () -> transactions.rollback()));
        JButton executeButton = new JButton("Ejecutar sentencia");
        executeButton.addActionListener(e -> executeStatement());
        statementField.addActionListener(e -> executeStatement());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(beginButton);
        buttons.add(commitButton);
        buttons.add(rollbackButton);
        JPanel statementRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
        statementRow.add(new JLabel("Sentencia:"));
        statementRow.add(statementField);
        statementRow.add(executeButton);

        JPanel rows = new JPanel(new GridLayout(2, 1));
        rows.add(buttons);
        rows.add(statementRow);
        JPanel panel = new JPanel(new BorderLayout());
        panel.add(hint("1) Pulse BEGIN. 2) Ejecute una o varias sentencias. 3) Pulse \"Ver datos\": los cambios se "
                + "ven dentro de la transacción. 4) Pulse ROLLBACK para descartarlos o COMMIT para guardarlos. "
                + "En PostgreSQL, tras un error dentro de la transacción solo se admite ROLLBACK."), BorderLayout.NORTH);
        JPanel top = new JPanel(new BorderLayout());
        top.add(rows, BorderLayout.NORTH);
        panel.add(top, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildAutomaticMode() {
        scriptArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        JButton runButton = new JButton("Ejecutar guion en una transacción");
        runButton.addActionListener(e -> runScript());
        JPanel panel = new JPanel(new BorderLayout());
        panel.add(new JScrollPane(scriptArea), BorderLayout.CENTER);
        JPanel south = new JPanel(new FlowLayout(FlowLayout.LEFT));
        south.add(runButton);
        south.add(hint("Sentencias separadas por <b>;</b> — todas o ninguna."));
        panel.add(south, BorderLayout.SOUTH);
        return panel;
    }

    private void action(String name, Runnable operation) {
        runTask(() -> {
            operation.run();
            return null;
        }, ignored -> {
            log(name + " ✔");
            refreshState();
        }, error -> {
            log(name + " ✘ " + describe(error));
            refreshState();
            showError(error);
        });
    }

    private void executeStatement() {
        String sql = statementField.getText().trim();
        runTask(() -> queries.execute(sql), result -> {
            log(sql + "  →  " + summary(result));
            if (result.isResultSet()) {
                resultModel.setResult(result);
            }
            refreshState();
        }, error -> {
            log(sql + "  ✘  " + describe(error));
            refreshState();
            showError(error);
        });
    }

    private void runScript() {
        List<String> statements = SqlScriptSplitter.split(scriptArea.getText());
        if (statements.isEmpty()) {
            return;
        }
        log("executeInTransaction: " + statements.size() + " sentencia(s)");
        runTask(() -> transactions.executeInTransaction(ops -> {
            int total = 0;
            for (String sql : statements) {
                QueryResult result = ops.execute(sql);
                total += result.isResultSet() ? 0 : result.updateCount();
            }
            return total;
        }), total -> {
            log("   COMMIT ✔ (" + total + " fila(s) afectada(s) en total)");
            refreshState();
            check();
        }, error -> {
            log("   ROLLBACK automático ✘ " + describe(error));
            refreshState();
            check();
            showError(new IllegalArgumentException("Una sentencia falló y se hizo ROLLBACK automático: "
                    + "ningún cambio del guion se ha guardado.\n\nCausa: " + describe(error)));
        });
    }

    private void check() {
        String sql = checkField.getText().trim();
        runTask(() -> queries.executeQuery(sql), result -> {
            resultModel.setResult(result);
            refreshState();
        });
    }

    private void refreshState() {
        runTask(transactions::isTransactionActive, this::showState, error -> showState(false));
    }

    private void showState(boolean active) {
        stateLabel.setText(active ? "TRANSACCIÓN ACTIVA (cambios sin confirmar)" : "Sin transacción (auto-commit)");
        stateLabel.setForeground(active ? new Color(200, 100, 0) : new Color(0, 110, 0));
        beginButton.setEnabled(!active);
        commitButton.setEnabled(active);
        rollbackButton.setEnabled(active);
    }

    private void log(String message) {
        logArea.append(LocalTime.now().format(TIME) + "  " + message + "\n");
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }

    private static String summary(QueryResult result) {
        return result.isResultSet() ? result.getRowCount() + " fila(s)" : result.updateCount() + " fila(s) afectada(s)";
    }

    @Override
    public void onConnectionChanged(boolean connected) {
        if (connected) {
            refreshState();
        } else {
            showState(false);
            beginButton.setEnabled(false);
        }
    }
}
