package com.dbcomponent.gui.panel;

import com.dbcomponent.api.exception.DBComponentException;
import com.dbcomponent.gui.util.BackgroundTasks;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.Dimension;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/**
 * Clase base de los paneles de la aplicación (herencia en la GUI).
 *
 * <p>Centraliza lo que todos los paneles necesitan:</p>
 * <ul>
 *   <li>Ejecutar operaciones del componente en segundo plano ({@link #runTask}).</li>
 *   <li>Mostrar los errores de forma uniforme ({@link #showError}).</li>
 *   <li>Reaccionar a los cambios de conexión ({@link #onConnectionChanged}) y a la apertura de su
 *       pestaña ({@link #onShown}), métodos que cada panel redefine si lo necesita (polimorfismo).</li>
 * </ul>
 */
public abstract class AbstractDemoPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    @SuppressWarnings("this-escape")
    protected AbstractDemoPanel() {
        super(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
    }

    /**
     * @return título de la pestaña
     */
    public abstract String getTitle();

    /**
     * Se invoca cuando la aplicación se conecta o se desconecta. Por defecto no hace nada.
     *
     * @param connected {@code true} si hay conexión activa
     */
    public void onConnectionChanged(boolean connected) {
        // Los paneles que dependen de la conexión lo redefinen.
    }

    /**
     * Se invoca cada vez que el usuario abre la pestaña de este panel. Por defecto no hace nada.
     */
    public void onShown() {
        // Los paneles que muestran información que puede cambiar lo redefinen.
    }

    /**
     * Ejecuta una operación en segundo plano y procesa su resultado en el hilo de Swing.
     * Si la operación falla, se muestra el error.
     *
     * @param task      operación (normalmente una llamada al componente)
     * @param onSuccess acción con el resultado
     * @param <T>       tipo del resultado
     */
    protected <T> void runTask(Callable<T> task, Consumer<T> onSuccess) {
        runTask(task, onSuccess, this::showError);
    }

    /**
     * Igual que {@link #runTask(Callable, Consumer)} pero con un tratamiento de error propio.
     */
    protected <T> void runTask(Callable<T> task, Consumer<T> onSuccess, Consumer<Throwable> onError) {
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        BackgroundTasks.run(task, result -> {
            setCursor(Cursor.getDefaultCursor());
            onSuccess.accept(result);
        }, error -> {
            setCursor(Cursor.getDefaultCursor());
            onError.accept(error);
        });
    }

    /**
     * Muestra un error en un cuadro de diálogo. Los errores del componente ya traen un mensaje
     * descriptivo; los demás se muestran con su tipo.
     *
     * @param error error a mostrar
     */
    protected void showError(Throwable error) {
        JTextArea text = new JTextArea(describe(error));
        text.setEditable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setOpaque(false);
        JScrollPane scroll = new JScrollPane(text);
        scroll.setBorder(null);
        scroll.setPreferredSize(new Dimension(520, Math.min(260, 40 + 18 * text.getLineCount())));
        JOptionPane.showMessageDialog(this, scroll, title(error), JOptionPane.ERROR_MESSAGE);
    }

    /**
     * @param error error
     * @return mensaje para el usuario
     */
    protected static String describe(Throwable error) {
        if (error instanceof DBComponentException || error instanceof IllegalArgumentException) {
            return error.getMessage();
        }
        return error.getClass().getSimpleName() + ": " + error.getMessage();
    }

    private static String title(Throwable error) {
        return error instanceof DBComponentException ? error.getClass().getSimpleName() : "Error";
    }

    /**
     * @param text texto de ayuda
     * @return etiqueta con estilo de ayuda
     */
    protected static JLabel hint(String text) {
        JLabel label = new JLabel("<html>" + text + "</html>");
        label.setForeground(new java.awt.Color(80, 80, 80));
        return label;
    }

    /**
     * @param title     título del recuadro
     * @param component contenido
     * @return el componente envuelto en un recuadro con título
     */
    protected static JComponent titled(String title, JComponent component) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createTitledBorder(title));
        panel.add(component, BorderLayout.CENTER);
        return panel;
    }
}
