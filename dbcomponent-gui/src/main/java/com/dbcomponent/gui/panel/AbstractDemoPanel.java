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

public abstract class AbstractDemoPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    @SuppressWarnings("this-escape")
    protected AbstractDemoPanel() {
        super(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
    }

    public abstract String getTitle();

    public void onConnectionChanged(boolean connected) {
    }

    public void onShown() {
    }

    protected <T> void runTask(Callable<T> task, Consumer<T> onSuccess) {
        runTask(task, onSuccess, this::showError);
    }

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

    protected static String describe(Throwable error) {
        if (error instanceof DBComponentException || error instanceof IllegalArgumentException) {
            return error.getMessage();
        }
        return error.getClass().getSimpleName() + ": " + error.getMessage();
    }

    private static String title(Throwable error) {
        return error instanceof DBComponentException ? error.getClass().getSimpleName() : "Error";
    }

    protected static JLabel hint(String text) {
        JLabel label = new JLabel("<html>" + text + "</html>");
        label.setForeground(new java.awt.Color(80, 80, 80));
        return label;
    }

    protected static JComponent titled(String title, JComponent component) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createTitledBorder(title));
        panel.add(component, BorderLayout.CENTER);
        return panel;
    }
}
